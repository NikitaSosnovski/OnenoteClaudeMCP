package io.github.nikitasosnovski.onenote.operations

import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager

/** Reserve before sending a write; leave ambiguous outcomes pending rather than duplicate pages. */
class OperationStore(path: Path) : AutoCloseable {
    private val connection = run {
        Files.createDirectories(path.toAbsolutePath().parent)
        DriverManager.getConnection("jdbc:sqlite:${path.toAbsolutePath()}")
    }
    init {
        connection.createStatement().use {
            it.execute("PRAGMA busy_timeout=5000")
            it.execute("CREATE TABLE IF NOT EXISTS operations (id TEXT PRIMARY KEY, fingerprint TEXT NOT NULL, result TEXT, page_id TEXT)")
        }
    }
    @Synchronized fun reserve(id: String, fingerprint: String): String? {
        require(id.matches(Regex("[A-Za-z0-9_-]{8,100}"))) { "request_id must contain 8–100 letters, digits, underscores or hyphens." }
        connection.prepareStatement("INSERT OR IGNORE INTO operations(id,fingerprint) VALUES (?,?)").use {
            it.setString(1, id); it.setString(2, fingerprint)
            if (it.executeUpdate() == 1) return null
        }
        connection.prepareStatement("SELECT fingerprint,result,page_id FROM operations WHERE id=?").use {
            it.setString(1, id)
            it.executeQuery().use { row ->
                check(row.next())
                require(row.getString(1) == fingerprint) { "request_id was already used for different input." }
                return row.getString(2) ?: error("Previous creation has an uncertain outcome. Page ID: ${row.getString(3) ?: "unknown"}. Inspect OneNote before attempting a new request ID.")
            }
        }
    }
    @Synchronized fun pageCreated(id: String, pageId: String) {
        connection.prepareStatement("UPDATE operations SET page_id=? WHERE id=?").use {
            it.setString(1, pageId); it.setString(2, id); it.executeUpdate()
        }
    }
    @Synchronized fun complete(id: String, result: String) {
        connection.prepareStatement("UPDATE operations SET result=? WHERE id=?").use {
            it.setString(1, result); it.setString(2, id); it.executeUpdate()
        }
    }
    override fun close() { connection.close() }
}
