package id.natarastudio.sonorafx.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

data class Account(val uid: String, val email: String, val name: String)

/**
 * Firebase Authentication dan Cloud Firestore lewat REST API resminya.
 * Konfigurasi (Web API key + project id) dikirim oleh server, jadi bisa diaktifkan tanpa membangun ulang APK.
 */
class Firebase(private val prefs: Prefs) {
    private suspend fun apiKey() = prefs.get("fbApiKey")
    private suspend fun projectId() = prefs.get("fbProject")

    suspend fun configure(apiKey: String, project: String) { prefs.put("fbApiKey", apiKey); prefs.put("fbProject", project) }
    suspend fun isConfigured() = apiKey().isNotEmpty() && projectId().isNotEmpty()

    suspend fun current(): Account? {
        val uid = prefs.get("uid")
        return if (uid.isEmpty()) null else Account(uid, prefs.get("email"), prefs.get("name"))
    }

    private suspend fun auth(action: String, body: JSONObject) =
        Http.json("https://identitytoolkit.googleapis.com/v1/accounts:$action?key=${apiKey()}", "POST", body = body)

    private suspend fun store(o: JSONObject, name: String) {
        prefs.put("uid", o.getString("localId"))
        prefs.put("email", o.optString("email"))
        prefs.put("name", o.optString("displayName").ifEmpty { name })
        prefs.put("refresh", o.getString("refreshToken"))
    }

    suspend fun signIn(email: String, password: String) {
        store(auth("signInWithPassword", JSONObject().put("email", email).put("password", password).put("returnSecureToken", true)), "")
    }

    suspend fun register(name: String, email: String, password: String) {
        val o = auth("signUp", JSONObject().put("email", email).put("password", password).put("returnSecureToken", true))
        auth("update", JSONObject().put("idToken", o.getString("idToken")).put("displayName", name))
        store(o, name)
        document("users/${o.getString("localId")}", "PATCH", JSONObject().put("fields", JSONObject()
            .put("uid", string(o.getString("localId"))).put("displayName", string(name)).put("email", string(email))
            .put("role", string("user")).put("plan", string("free")).put("status", string("active"))
            .put("createdAt", string(System.currentTimeMillis().toString()))))
    }

    suspend fun resetPassword(email: String) {
        auth("sendOobCode", JSONObject().put("requestType", "PASSWORD_RESET").put("email", email))
    }

    suspend fun signOut() { listOf("uid", "email", "name", "refresh").forEach { prefs.put(it, "") } }

    suspend fun idToken(): String {
        val refresh = prefs.get("refresh")
        if (refresh.isEmpty()) return ""
        val form = "grant_type=refresh_token&refresh_token=${URLEncoder.encode(refresh, "UTF-8")}"
        val o = JSONObject(Http.request("https://securetoken.googleapis.com/v1/token?key=${apiKey()}", "POST",
            body = form.toByteArray(), contentType = "application/x-www-form-urlencoded"))
        prefs.put("refresh", o.getString("refresh_token"))
        return o.getString("id_token")
    }

    suspend fun deleteAccount() {
        val uid = prefs.get("uid")
        runCatching { document("users/$uid/private/library", "DELETE", null) }
        runCatching { document("users/$uid", "DELETE", null) }
        auth("delete", JSONObject().put("idToken", idToken()))
        signOut()
    }

    private suspend fun document(path: String, method: String, body: JSONObject?) = Http.json(
        "https://firestore.googleapis.com/v1/projects/${projectId()}/databases/(default)/documents/$path",
        method, mapOf("Authorization" to "Bearer ${idToken()}"), body,
    )

    private fun string(s: String) = JSONObject().put("stringValue", s)

    /** Gabungkan favorit dan koleksi lokal dengan yang tersimpan di akun, lalu simpan hasilnya. */
    suspend fun sync(dao: LibraryDao) {
        val uid = current()?.uid ?: return
        val path = "users/$uid/private/library"
        val remote = try { document(path, "GET", null) } catch (e: ApiException) { if (e.status == 404) JSONObject() else throw e }
        val fields = remote.optJSONObject("fields")
        val favJson = fields?.optJSONObject("favorites")?.optString("stringValue").orEmpty()
        if (favJson.isNotEmpty()) JSONArray(favJson).strings().forEach { dao.addFavorite(Favorite(it)) }
        val colJson = fields?.optJSONObject("collections")?.optString("stringValue").orEmpty()
        if (colJson.isNotEmpty()) {
            val local = dao.collectionsNow().associateBy { it.name }
            JSONArray(colJson).objects().forEach { c ->
                val name = c.getString("name")
                val old = local[name]
                val ids = ((old?.ids ?: emptyList()) + c.getJSONArray("soundIds").strings()).distinct()
                dao.saveCollection((old ?: SoundCollection(name = name)).copy(soundIds = ids.joinToString(",")))
            }
        }
        upload(dao)
    }

    suspend fun upload(dao: LibraryDao) {
        val uid = current()?.uid ?: return
        val favorites = JSONArray(dao.favoritesNow().map { it.soundId })
        val collections = JSONArray(dao.collectionsNow().map { JSONObject().put("name", it.name).put("soundIds", JSONArray(it.ids)) })
        document("users/$uid/private/library", "PATCH", JSONObject().put("fields",
            JSONObject().put("favorites", string(favorites.toString())).put("collections", string(collections.toString()))))
    }
}
