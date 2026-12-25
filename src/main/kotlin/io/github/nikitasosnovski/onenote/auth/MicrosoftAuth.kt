package io.github.nikitasosnovski.onenote.auth

import com.microsoft.aad.msal4j.*
import com.sun.jna.platform.win32.Crypt32Util
import io.github.nikitasosnovski.onenote.config.AppConfig
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit

/** Authentication is interactive only through the explicit login command. */
class MicrosoftAuth(private val config: AppConfig) {
    private val cachePath = config.dataDir.resolve("tokens.dpapi")
    private val scopes = setOf("https://graph.microsoft.com/Notes.Read", "https://graph.microsoft.com/Notes.Create")
    private val app by lazy {
        check(System.getProperty("os.name").startsWith("Windows")) {
            "Persistent Microsoft sign-in currently supports Windows DPAPI only."
        }
        val clientId = config.clientId?.takeUnless { it == "YOUR_ENTRA_APPLICATION_CLIENT_ID" }
            ?: error("Configure MICROSOFT_CLIENT_ID or config.local.properties, then run login.")
        PublicClientApplication.builder(clientId)
            .authority("https://login.microsoftonline.com/${config.tenantId}")
            .setTokenCacheAccessAspect(object : ITokenCacheAccessAspect {
                override fun beforeCacheAccess(context: ITokenCacheAccessContext) {
                    if (Files.exists(cachePath)) {
                        context.tokenCache().deserialize(String(Crypt32Util.cryptUnprotectData(Files.readAllBytes(cachePath)), Charsets.UTF_8))
                    }
                }
                override fun afterCacheAccess(context: ITokenCacheAccessContext) {
                    if (!context.hasCacheChanged()) return
                    Files.createDirectories(config.dataDir)
                    val temp = Files.createTempFile(config.dataDir, "token-", ".tmp")
                    try {
                        Files.write(temp, Crypt32Util.cryptProtectData(context.tokenCache().serialize().toByteArray(Charsets.UTF_8)))
                        Files.move(temp, cachePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                    } finally { Files.deleteIfExists(temp) }
                }
            }).build()
    }

    fun login(): String {
        // The application deliberately supports one signed-in account at a time.
        app.accounts.get(30, TimeUnit.SECONDS).forEach { app.removeAccount(it).get(30, TimeUnit.SECONDS) }
        return app.acquireToken(InteractiveRequestParameters.builder(URI("http://localhost"))
            .scopes(scopes).build()).get(5, TimeUnit.MINUTES).account().username()
    }

    fun accessToken(): String {
        val account = app.accounts.get(30, TimeUnit.SECONDS).singleOrNull()
            ?: error("Not signed in. Stop the server and run login first.")
        return try {
            app.acquireTokenSilently(SilentParameters.builder(scopes, account).build())
                .get(60, TimeUnit.SECONDS).accessToken()
        } catch (_: Exception) {
            error("Microsoft session could not be refreshed. Stop the server and run login again.")
        }
    }

    fun status(): String = if (Files.exists(cachePath)) "Encrypted cache exists; run a Graph tool to verify access." else "Not signed in."
    fun logout() { Files.deleteIfExists(cachePath) }
}
