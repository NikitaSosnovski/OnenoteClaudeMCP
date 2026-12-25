package io.github.nikitasosnovski.onenote.config

import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

data class AppConfig(val clientId: String?, val tenantId: String, val dataDir: Path, val fontPath: Path?) {
    companion object {
        fun load(): AppConfig {
            val properties = Properties()
            val file = Path.of(System.getenv("ONENOTE_CONFIG") ?: "config.local.properties")
            if (Files.isRegularFile(file)) Files.newInputStream(file).use(properties::load)
            fun setting(env: String, key: String) = System.getenv(env)?.takeIf { it.isNotBlank() }
                ?: properties.getProperty(key)?.takeIf { it.isNotBlank() }
            val data = System.getenv("ONENOTE_DATA_DIR")?.let(Path::of)
                ?: Path.of(System.getenv("LOCALAPPDATA") ?: System.getProperty("java.io.tmpdir"), "OnenoteClaudeMCP")
            val tenant = setting("MICROSOFT_TENANT_ID", "microsoft.tenantId") ?: "common"
            require(tenant.matches(Regex("[A-Za-z0-9.-]+"))) { "Invalid Microsoft tenant ID." }
            val font = setting("PDF_FONT_PATH", "pdf.fontPath")?.let(Path::of)
                ?: Path.of("C:/Windows/Fonts/arial.ttf").takeIf(Files::isRegularFile)
            return AppConfig(setting("MICROSOFT_CLIENT_ID", "microsoft.clientId"), tenant, data, font)
        }
    }
}
