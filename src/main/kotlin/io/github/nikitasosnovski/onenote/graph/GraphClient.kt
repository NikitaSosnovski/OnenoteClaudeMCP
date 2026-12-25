package io.github.nikitasosnovski.onenote.graph

import io.ktor.client.HttpClient
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.coroutines.delay
import kotlinx.serialization.json.*
import java.net.URI

class GraphException(val status: Int) : RuntimeException(when (status) {
    401 -> "Microsoft session expired; run login again."
    403 -> "Microsoft denied access. Check consent and notebook permissions."
    404 -> "The OneNote item was not found."
    413 -> "Document exceeds the Microsoft Graph request limit."
    429 -> "Microsoft Graph is throttling requests. Try again later."
    else -> "Microsoft Graph returned HTTP $status."
})

class GraphClient(private val http: HttpClient, private val token: () -> String) {
    companion object {
        const val ROOT = "https://graph.microsoft.com/v1.0/me/onenote/"
        fun validateUrl(url: String): String {
            val uri = URI(url)
            require(uri.scheme == "https" && uri.host == "graph.microsoft.com" && uri.port == -1 && uri.userInfo == null &&
                uri.fragment == null && uri.path.startsWith("/v1.0/me/onenote/")) { "Invalid Graph continuation URL." }
            return url
        }
        fun id(value: String): String {
            require(value.isNotBlank() && value.length <= 1024) { "Invalid OneNote ID." }
            return value.encodeURLPathPart()
        }
    }

    suspend fun get(path: String): String {
        val url = validateUrl(if (path.startsWith("https://")) path else ROOT + path)
        repeat(3) { attempt ->
            val response = http.get(url) { bearerAuth(token()); accept(ContentType.Application.Json) }
            if (response.status.value in listOf(429, 503) && attempt < 2) {
                val seconds = response.headers["Retry-After"]?.toLongOrNull() ?: (attempt + 1).toLong()
                if (seconds > 10) throw GraphException(response.status.value)
                delay(seconds.coerceAtLeast(1) * 1000)
            } else {
                if (!response.status.isSuccess()) throw GraphException(response.status.value)
                return response.bodyAsText()
            }
        }
        error("Graph retry limit reached.")
    }

    suspend fun getJson(path: String): JsonObject = Json.parseToJsonElement(get(path)).jsonObject

    /** Writes are deliberately never automatically retried after an ambiguous outcome. */
    suspend fun createPage(sectionId: String, contentType: String, body: ByteArray): JsonObject {
        val response = http.post(ROOT + "sections/${id(sectionId)}/pages") {
            bearerAuth(token())
            header(HttpHeaders.ContentType, contentType)
            setBody(body)
        }
        if (response.status.value != 201) throw GraphException(response.status.value)
        return Json.parseToJsonElement(response.bodyAsText()).jsonObject
    }
}
