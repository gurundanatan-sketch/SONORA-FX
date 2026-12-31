package id.natarastudio.sonorafx.data

import org.json.JSONObject
import java.io.ByteArrayOutputStream

/** Klien untuk API Cloudflare Workers SONORA FX. */
class Backend(private val base: String, private val prefs: Prefs) {
    private suspend fun headers(idToken: String? = null, adminKey: String? = null): Map<String, String> = buildMap {
        put("X-Device-Id", prefs.deviceId())
        if (!idToken.isNullOrEmpty()) put("Authorization", "Bearer $idToken")
        if (!adminKey.isNullOrEmpty()) put("X-Admin-Key", adminKey)
    }

    suspend fun get(path: String, adminKey: String? = null) = Http.json("$base$path", headers = headers(adminKey = adminKey))

    suspend fun post(path: String, body: JSONObject, adminKey: String? = null, method: String = "POST") =
        Http.json("$base$path", method, headers(adminKey = adminKey), body)

    /** Katalog server; disimpan agar tetap tersedia saat offline. */
    suspend fun catalog(): JSONObject = get("/v1/catalog").also { prefs.put("catalogCache", it.toString()) }

    suspend fun cachedCatalog(): JSONObject? = prefs.get("catalogCache").takeIf { it.isNotEmpty() }?.let { runCatching { JSONObject(it) }.getOrNull() }

    /** URL unduhan berbatas waktu dari server. */
    suspend fun downloadUrl(soundId: String): String = get("/v1/download/$soundId").getString("url")

    suspend fun submit(metadata: JSONObject, fileName: String, mime: String, data: ByteArray, idToken: String?, adminKey: String?): JSONObject {
        val boundary = "----sonora${System.currentTimeMillis()}"
        val out = ByteArrayOutputStream()
        fun line(s: String) = out.write("$s\r\n".toByteArray())
        line("--$boundary")
        line("Content-Disposition: form-data; name=\"metadata\"")
        line("")
        line(metadata.toString())
        line("--$boundary")
        line("Content-Disposition: form-data; name=\"file\"; filename=\"${fileName.replace("\"", "_")}\"")
        line("Content-Type: $mime")
        line("")
        out.write(data)
        line("")
        line("--$boundary--")
        val text = Http.request("$base/v1/submissions", "POST", headers(idToken, adminKey), out.toByteArray(), "multipart/form-data; boundary=$boundary")
        return JSONObject(text)
    }
}
