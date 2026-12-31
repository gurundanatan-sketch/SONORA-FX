package id.natarastudio.sonorafx.data

import org.json.JSONArray
import org.json.JSONObject

data class Category(val id: String, val name: String, val nameEn: String, val sortOrder: Int = 0)

data class License(
    val id: String, val name: String, val version: String,
    val commercialUse: Boolean, val attributionRequired: Boolean,
    val permissions: String, val restrictions: String,
)

data class Sound(
    val id: String, val title: String, val titleEn: String, val description: String,
    val categoryId: String, val tags: List<String>, val mood: String, val intensity: String,
    val duration: Double, val format: String, val fileSize: Long, val sampleRate: Int,
    /** Path di dalam assets APK; kosong untuk suara dari server. */
    val asset: String,
    /** URL audio di server; kosong untuk suara bawaan. */
    val url: String,
    val creator: String, val licenseId: String, val createdAt: String,
    val popularity: Int, val editorPick: Boolean, val demo: Boolean, val peaks: List<Int>,
) {
    val playUri: String get() = if (asset.isNotEmpty()) "asset:///$asset" else url
}

data class Announcement(val id: String, val title: String, val body: String, val date: String)

data class Catalog(
    val categories: List<Category> = emptyList(),
    val licenses: List<License> = emptyList(),
    val sounds: List<Sound> = emptyList(),
    val announcements: List<Announcement> = emptyList(),
    val banner: String = "",
) {
    fun sound(id: String) = sounds.firstOrNull { it.id == id }
    fun category(id: String) = categories.firstOrNull { it.id == id }
    fun license(id: String) = licenses.firstOrNull { it.id == id }

    /** Gabungkan katalog bawaan dengan data server. */
    fun merge(remote: JSONObject): Catalog {
        val r = parse(remote)
        val hidden = remote.optJSONArray("hidden").strings().toSet()
        return Catalog(
            categories = (r.categories + categories).distinctBy { it.id }.sortedBy { it.sortOrder },
            licenses = (r.licenses + licenses).distinctBy { it.id },
            sounds = (r.sounds + sounds).distinctBy { it.id }.filterNot { it.id in hidden },
            announcements = r.announcements,
            banner = r.banner,
        )
    }

    companion object {
        fun parse(o: JSONObject) = Catalog(
            categories = o.optJSONArray("categories").objects().map {
                Category(it.getString("categoryId"), it.getString("name"), it.optString("nameEn", it.getString("name")), it.optInt("sortOrder", 99))
            },
            licenses = o.optJSONArray("licenses").objects().map {
                License(it.getString("licenseId"), it.getString("name"), it.optString("version", "1.0"), it.optBoolean("commercialUse"),
                    it.optBoolean("attributionRequired"), it.optString("permissions"), it.optString("restrictions"))
            },
            sounds = o.optJSONArray("sounds").objects().map { s ->
                Sound(
                    s.getString("soundId"), s.getString("title"), s.optString("titleEn"), s.optString("description"),
                    s.optString("categoryId", "other"), s.optJSONArray("tags").strings(), s.optString("mood", "netral"),
                    s.optString("intensity", "sedang"), s.optDouble("duration", 0.0), s.optString("format", "OGG"),
                    s.optLong("fileSize"), s.optInt("sampleRate"), s.optString("asset"), s.optString("url"),
                    s.optString("creator"), s.optString("licenseId", "cc0"), s.optString("createdAt"),
                    s.optInt("popularity"), s.optBoolean("editorPick"), s.optBoolean("demo"),
                    s.optJSONArray("peaks").let { a -> if (a == null) emptyList() else List(a.length()) { i -> a.optInt(i) } },
                )
            },
            announcements = o.optJSONArray("announcements").objects().map {
                Announcement(it.optString("id"), it.optString("title"), it.optString("body"), it.optString("date"))
            },
            banner = o.optString("banner"),
        )
    }
}

fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else List(length()) { getJSONObject(it) }
fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else List(length()) { getString(it) }
