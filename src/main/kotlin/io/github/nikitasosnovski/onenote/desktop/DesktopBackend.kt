package io.github.nikitasosnovski.onenote.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

interface DesktopBackend {
    suspend fun hierarchy(id: String, scope: Int): String
    suspend fun page(id: String): String
    suspend fun createPage(sectionId: String): String
    suspend fun updatePage(xml: String)
    suspend fun link(id: String): String
}

class DesktopException(message: String) : IllegalStateException(message)

class PowerShellBackend(private val dataDir: Path) : DesktopBackend {
    override suspend fun hierarchy(id: String, scope: Int) = call("hierarchy", "id" to id, "scope" to scope.toString())
    override suspend fun page(id: String) = call("page", "id" to id)
    override suspend fun createPage(sectionId: String) = call("create", "id" to sectionId)
    override suspend fun updatePage(xml: String) { call("update", "xml" to xml) }
    override suspend fun link(id: String) = call("link", "id" to id)
    suspend fun setupTestNotebook(path: Path) = call("testNotebook", "path" to path.toAbsolutePath().toString())

    private suspend fun call(action: String, vararg fields: Pair<String, String>): String = withContext(Dispatchers.IO) {
        check(System.getProperty("os.name").startsWith("Windows")) { "Local OneNote automation requires Windows and OneNote desktop." }
        Files.createDirectories(dataDir)
        val script = Files.createTempFile(dataDir, "desktop-bridge-", ".ps1")
        checkNotNull(javaClass.getResourceAsStream("/onenote-bridge.ps1")).use { Files.write(script, it.readBytes()) }
        var process: Process? = null
        try {
            val executable = Path.of(System.getenv("SystemRoot") ?: "C:/Windows", "System32", "WindowsPowerShell", "v1.0", "powershell.exe")
            val child = ProcessBuilder(executable.toString(), "-NoProfile", "-NonInteractive", "-STA", "-File", script.toString()).start()
            process = child
            val stdout = CompletableFuture.supplyAsync { child.inputStream.use { it.readNBytes(32 * 1024 * 1024 + 1) } }
            val stderr = CompletableFuture.supplyAsync { child.errorStream.use { it.readNBytes(1024 * 1024) } }
            val request = buildJsonObject { put("action", action); fields.forEach { put(it.first, it.second) } }
            child.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(request.toString()) }
            if (!child.waitFor(90, TimeUnit.SECONDS)) {
                child.destroyForcibly()
                throw DesktopException("OneNote did not respond within 90 seconds. Creation may have partially completed; inspect OneNote before retrying.")
            }
            val bytes = stdout.get(5, TimeUnit.SECONDS)
            stderr.get(5, TimeUnit.SECONDS)
            check(bytes.size <= 32 * 1024 * 1024) { "OneNote response exceeds the 32 MB limit." }
            val response = try { Json.parseToJsonElement(bytes.toString(Charsets.UTF_8).trim().removePrefix("\uFEFF")).jsonObject }
            catch (_: Exception) { throw DesktopException("Desktop helper failed. Check Windows PowerShell script policy and OneNote installation; no policy was changed by this app.") }
            if (response["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                throw DesktopException("${response["message"]?.jsonPrimitive?.content} (${response["code"]?.jsonPrimitive?.content})")
            }
            response.getValue("value").jsonPrimitive.content
        } finally {
            process?.takeIf { it.isAlive }?.destroyForcibly()
            Files.deleteIfExists(script)
        }
    }
}
