package io.github.nikitasosnovski.onenote

import io.github.nikitasosnovski.onenote.auth.MicrosoftAuth
import io.github.nikitasosnovski.onenote.config.AppConfig
import io.github.nikitasosnovski.onenote.documents.DocumentService
import io.github.nikitasosnovski.onenote.graph.GraphClient
import io.github.nikitasosnovski.onenote.mcp.McpServer
import io.github.nikitasosnovski.onenote.onenote.*
import io.github.nikitasosnovski.onenote.operations.OperationStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    System.setProperty("org.slf4j.simpleLogger.logFile", "System.err")
    System.setProperty("org.slf4j.simpleLogger.defaultLogLevel", "warn")
    try {
        val config = AppConfig.load()
        val auth = MicrosoftAuth(config)
        when (args.firstOrNull() ?: "help") {
            "help", "--help", "-h" -> println("""
                OnenoteClaudeMCP 0.1.0
                Commands:
                  login                 Sign in with Microsoft (Windows)
                  logout                Remove the local encrypted token cache
                  status                Show local configuration/cache status
                  serve-stdio           Run the MCP server for Claude Desktop
                  render-pdf INPUT.md OUTPUT.pdf  Render a PDF locally without sign-in
                Configure config.local.properties or MICROSOFT_CLIENT_ID.
                See docs/microsoft-setup.md and docs/claude-desktop-setup.md.
            """.trimIndent())
            "status" -> println("Client ID configured: ${config.clientId != null}\n${auth.status()}")
            "login" -> println("Signed in as ${auth.login()}")
            "logout" -> { auth.logout(); println("Local token cache removed. Stop any running server before signing in again.") }
            "render-pdf" -> {
                require(args.size == 3) { "Usage: render-pdf INPUT.md OUTPUT.pdf" }
                val input = Path.of(args[1])
                val output = Path.of(args[2])
                require(!Files.exists(output)) { "Output already exists; choose another filename." }
                val pdf = DocumentService(config.fontPath).pdf(input.fileName.toString().substringBeforeLast('.'), Files.readString(input))
                output.toAbsolutePath().parent?.let(Files::createDirectories)
                Files.write(output, pdf, java.nio.file.StandardOpenOption.CREATE_NEW)
                println("Created ${output.toAbsolutePath()} (${pdf.size} bytes)")
            }
            "serve-stdio" -> runBlocking {
                // Preserve the protocol stream, then isolate third-party println/startup banners.
                val protocolOutput = System.out
                System.setOut(System.err)
                // One process owns token-cache and operation lifecycle for this data directory.
                Files.createDirectories(config.dataDir)
                java.nio.channels.FileChannel.open(config.dataDir.resolve("server.lock"), java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.WRITE).use { channel ->
                    val lock = channel.tryLock() ?: error("Another OneNote server is already running for this data directory.")
                    lock.use {
                        HttpClient(CIO) {
                            followRedirects = false
                            install(HttpTimeout) { requestTimeoutMillis = 90_000; connectTimeoutMillis = 15_000 }
                        }.use { http ->
                            OperationStore(config.dataDir.resolve("operations.db")).use { operations ->
                                val graph = GraphClient(http, auth::accessToken)
                                McpServer(NoteReader(graph), PagePublisher(graph, DocumentService(config.fontPath), operations), protocolOutput).serve()
                            }
                        }
                    }
                }
            }
            else -> error("Unknown command. Run --help.")
        }
    } catch (error: Exception) {
        System.err.println("Error: " + when (error) {
            is IllegalArgumentException, is IllegalStateException -> error.message
            else -> "${error.javaClass.simpleName}. Check configuration, connectivity and setup instructions."
        })
        exitProcess(1)
    }
}
