package io.github.nikitasosnovski.onenote

import io.github.nikitasosnovski.onenote.config.AppConfig
import io.github.nikitasosnovski.onenote.desktop.*
import io.github.nikitasosnovski.onenote.documents.DocumentService
import io.github.nikitasosnovski.onenote.mcp.McpServer
import io.github.nikitasosnovski.onenote.onenote.*
import io.github.nikitasosnovski.onenote.operations.OperationStore
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    System.setProperty("org.slf4j.simpleLogger.logFile", "System.err")
    System.setProperty("org.slf4j.simpleLogger.defaultLogLevel", "warn")
    try {
        val config = AppConfig.load()
        val desktop = PowerShellBackend(config.dataDir)
        when (args.firstOrNull() ?: "help") {
            "help", "--help", "-h" -> println("""
                OnenoteClaudeMCP 0.2.0 — local OneNote desktop
                Commands:
                  status                Verify OneNote desktop access (read-only)
                  serve-stdio           Run the MCP server for Claude Desktop
                  render-pdf INPUT.md OUTPUT.pdf  Render a PDF locally
                  setup-test-notebook PATH  Create/open a local notebook and MCP Tests section
                No app registration, Microsoft Graph, API key or separate login required.
                Open your notebooks in OneNote desktop, then connect Claude.
                See docs/desktop-setup.md and docs/claude-desktop-setup.md.
            """.trimIndent())
            "status" -> runBlocking {
                val root = OneNoteXml.parse(desktop.hierarchy("", 2)).documentElement
                println("OneNote desktop connected. Open notebooks: ${OneNoteXml.children(root).count { it.localName == "Notebook" }}")
            }
            "setup-test-notebook" -> runBlocking {
                require(args.size == 2) { "Usage: setup-test-notebook ABSOLUTE_NOTEBOOK_PATH" }
                val path = Path.of(args[1]).toAbsolutePath()
                Files.createDirectories(path.parent)
                println("Test section ID: ${desktop.setupTestNotebook(path)}")
            }
            "login", "logout" -> println("This version uses OneNote desktop. Sign in or switch accounts inside OneNote itself; no separate MCP login is needed.")
            "render-pdf" -> {
                require(args.size == 3) { "Usage: render-pdf INPUT.md OUTPUT.pdf" }
                val input = Path.of(args[1]); val output = Path.of(args[2])
                require(!Files.exists(output)) { "Output already exists; choose another filename." }
                val pdf = DocumentService(config.fontPath).pdf(input.fileName.toString().substringBeforeLast('.'), Files.readString(input))
                Files.createDirectories(output.toAbsolutePath().parent)
                Files.write(output, pdf, java.nio.file.StandardOpenOption.CREATE_NEW)
                println("Created ${output.toAbsolutePath()} (${pdf.size} bytes)")
            }
            "serve-stdio" -> runBlocking {
                val protocolOutput = System.out
                System.setOut(System.err)
                Files.createDirectories(config.dataDir)
                java.nio.channels.FileChannel.open(config.dataDir.resolve("server.lock"), java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.WRITE).use { channel ->
                    val lock = channel.tryLock() ?: error("Another OneNote server is already running for this data directory.")
                    lock.use {
                        OperationStore(config.dataDir.resolve("desktop-operations.db")).use { operations ->
                            McpServer(NoteReader(desktop), PagePublisher(desktop, DocumentService(config.fontPath), operations, config.dataDir), protocolOutput).serve()
                        }
                    }
                }
            }
            else -> error("Unknown command. Run --help.")
        }
    } catch (error: Exception) {
        System.err.println("Error: " + when (error) {
            is IllegalArgumentException, is IllegalStateException -> error.message
            else -> "${error.javaClass.simpleName}. Check OneNote desktop and setup instructions."
        })
        exitProcess(1)
    }
}
