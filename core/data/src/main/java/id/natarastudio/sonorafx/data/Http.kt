package id.natarastudio.sonorafx.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class ApiException(val status: Int, message: String) : IOException(message)

object Http {
    suspend fun request(
        url: String, method: String = "GET", headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null, contentType: String = "application/json",
    ): String = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 12_000
            c.readTimeout = 30_000
            if (method == "PATCH") {
                c.requestMethod = "POST"
                c.setRequestProperty("X-HTTP-Method-Override", "PATCH")
            } else c.requestMethod = method
            c.setRequestProperty("User-Agent", "SonoraFX-Android")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", contentType)
                c.outputStream.use { it.write(body) }
            }
            val code = c.responseCode
            val text = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code >= 400) {
                val message = runCatching {
                    val e = JSONObject(text).get("error")
                    if (e is JSONObject) e.optString("message") else e.toString()
                }.getOrDefault("HTTP $code")
                throw ApiException(code, message)
            }
            text
        } finally {
            c.disconnect()
        }
    }

    suspend fun json(url: String, method: String = "GET", headers: Map<String, String> = emptyMap(), body: JSONObject? = null): JSONObject {
        val text = request(url, method, headers, body?.toString()?.toByteArray())
        return if (text.isBlank()) JSONObject() else JSONObject(text)
    }
}
