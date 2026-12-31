package id.natarastudio.sonorafx.data

data class Update(val versionCode: Int, val versionName: String, val apkUrl: String, val notes: String, val size: Long)

/** Memeriksa versi terbaru dari GitHub Releases. */
object Updates {
    fun codeFromTag(tag: String): Int = tag.substringAfterLast('.').filter { it.isDigit() }.toIntOrNull() ?: 0

    suspend fun check(repo: String, currentCode: Int): Update? {
        val o = try {
            Http.json("https://api.github.com/repos/$repo/releases/latest", headers = mapOf("Accept" to "application/vnd.github+json"))
        } catch (e: ApiException) {
            if (e.status == 404) return null else throw e
        }
        val code = codeFromTag(o.getString("tag_name"))
        if (code <= currentCode) return null
        val apk = o.getJSONArray("assets").objects().firstOrNull { it.getString("name").endsWith(".apk") } ?: return null
        return Update(code, o.getString("tag_name").removePrefix("v"), apk.getString("browser_download_url"), o.optString("body"), apk.optLong("size"))
    }
}
