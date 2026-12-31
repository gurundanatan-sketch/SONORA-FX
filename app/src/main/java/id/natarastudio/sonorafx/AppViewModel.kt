package id.natarastudio.sonorafx

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import id.natarastudio.sonorafx.data.*
import id.natarastudio.sonorafx.download.Downloads
import id.natarastudio.sonorafx.player.PlayerController
import id.natarastudio.sonorafx.player.Soundboard
import id.natarastudio.sonorafx.update.Installer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val context get() = getApplication<Application>()
    val prefs = Prefs(app)
    val backend = Backend(BuildConfig.API_BASE, prefs)
    private val firebase = Firebase(prefs)
    private val dao = AppDb.get(app).dao()
    val player = PlayerController(app)
    private val soundboard = Soundboard(app)

    private val eager = SharingStarted.Eagerly
    val settings = prefs.settings.stateIn(viewModelScope, eager, Settings())
    val favorites = dao.favorites().map { list -> list.map { it.soundId } }.stateIn(viewModelScope, eager, emptyList())
    val collections = dao.collections().stateIn(viewModelScope, eager, emptyList())
    val history = dao.history().stateIn(viewModelScope, eager, emptyList())
    val downloads = dao.downloads().stateIn(viewModelScope, eager, emptyList())
    val pads = dao.pads().stateIn(viewModelScope, eager, emptyList())

    val catalog = MutableStateFlow(Catalog())
    val loading = MutableStateFlow(true)
    val offline = MutableStateFlow(false)
    val account = MutableStateFlow<Account?>(null)
    val accountReady = MutableStateFlow(false)
    val update = MutableStateFlow<Update?>(null)
    val updatePrompt = MutableStateFlow(false)
    val updateProgress = MutableStateFlow<Int?>(null)
    val mySubmissions = MutableStateFlow<List<JSONObject>>(emptyList())
    val messages = Channel<String>(Channel.BUFFERED)

    private var bundled = Catalog()
    private var boardJob: Job? = null

    fun t(id: String, en: String) = if (settings.value.language == "en") en else id
    fun say(message: String) { messages.trySend(message) }

    init {
        refresh()
        checkUpdate(manual = false)
        sendCrashReport()
    }

    private fun run(block: suspend () -> Unit) = viewModelScope.launch {
        try {
            block()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: ApiException) {
            say(friendly(e.message.orEmpty()))
        } catch (e: java.io.IOException) {
            say(t("Tidak bisa terhubung. Periksa internet.", "Cannot connect. Check your internet."))
        } catch (e: Exception) {
            say(e.message ?: t("Terjadi kesalahan", "Something went wrong"))
        }
    }

    private fun friendly(code: String) = when {
        code.startsWith("EMAIL_EXISTS") -> t("Email sudah terdaftar", "Email already registered")
        code.startsWith("INVALID_LOGIN") || code.startsWith("INVALID_PASSWORD") || code.startsWith("EMAIL_NOT_FOUND") ->
            t("Email atau kata sandi salah", "Wrong email or password")
        code.startsWith("WEAK_PASSWORD") -> t("Kata sandi minimal 6 karakter", "Password needs 6+ characters")
        code.startsWith("INVALID_EMAIL") -> t("Format email salah", "Invalid email")
        else -> code
    }

    fun refresh() = run {
        loading.value = true
        if (bundled.sounds.isEmpty()) {
            bundled = withContext(Dispatchers.IO) {
                Catalog.parse(JSONObject(context.assets.open("catalog.json").bufferedReader().use { it.readText() }))
            }
            catalog.value = backend.cachedCatalog()?.let { bundled.merge(it) } ?: bundled
        }
        account.value = firebase.current()
        accountReady.value = firebase.isConfigured()
        loading.value = false
        try {
            catalog.value = bundled.merge(backend.catalog())
            val config = backend.get("/v1/config")
            firebase.configure(config.optString("firebaseApiKey"), config.optString("firebaseProjectId"))
            accountReady.value = firebase.isConfigured()
            offline.value = false
        } catch (e: java.io.IOException) {
            offline.value = true
        }
    }

    // ---------- pemutar ----------
    private fun uriOf(s: Sound): String {
        val d = downloads.value.firstOrNull { it.soundId == s.id && it.status == "DONE" }
        return if (d != null && File(d.path).exists()) Uri.fromFile(File(d.path)).toString() else s.playUri
    }

    fun play(s: Sound) {
        if (player.state.value.id != s.id) run { dao.addHistory(History(soundId = s.id, type = "listen")) }
        player.toggle(s.id, s.title, uriOf(s))
    }

    fun preview(id: String, title: String, url: String) = player.toggle(id, title, url)

    // ---------- favorit & koleksi ----------
    private suspend fun syncQuietly() { if (account.value != null) runCatching { firebase.upload(dao) } }

    fun toggleFavorite(s: Sound) = run {
        if (s.id in favorites.value) {
            dao.removeFavorite(s.id); say(t("Dihapus dari favorit: ${s.title}", "Removed from favorites: ${s.title}"))
        } else {
            dao.addFavorite(Favorite(s.id)); say(t("Ditambahkan ke favorit: ${s.title}", "Added to favorites: ${s.title}"))
        }
        syncQuietly()
    }

    fun saveCollection(c: SoundCollection) = run { dao.saveCollection(c.copy(updatedAt = System.currentTimeMillis())); syncQuietly() }

    fun newCollection(name: String, soundId: String? = null) = saveCollection(
        SoundCollection(name = name.trim(), soundIds = soundId.orEmpty(), position = collections.value.size),
    )

    fun addToCollection(c: SoundCollection, s: Sound) {
        if (s.id in c.ids) { say(t("Sudah ada di ${c.name}", "Already in ${c.name}")); return }
        saveCollection(c.copy(soundIds = (c.ids + s.id).joinToString(",")))
        say(t("Disimpan ke ${c.name}", "Saved to ${c.name}"))
    }

    fun moveCollection(c: SoundCollection, delta: Int) = run {
        val list = collections.value.toMutableList()
        val i = list.indexOfFirst { it.id == c.id }
        val j = i + delta
        if (i < 0 || j !in list.indices) return@run
        list.add(j, list.removeAt(i))
        list.forEachIndexed { n, item -> dao.saveCollection(item.copy(position = n)) }
    }

    fun deleteCollection(c: SoundCollection) = run { dao.deleteCollection(c); syncQuietly() }
    fun clearHistory() = run { dao.clearHistory(); say(t("Riwayat dihapus", "History cleared")) }

    // ---------- unduhan ----------
    fun download(sounds: List<Sound>) = run {
        sounds.forEach { s ->
            val version = catalog.value.license(s.licenseId)?.version.orEmpty()
            Downloads.enqueue(context, s, version, settings.value.wifiOnly, settings.value.saveToPhone, BuildConfig.API_BASE)
            if (s.asset.isEmpty()) runCatching { backend.post("/v1/downloads", JSONObject().put("soundId", s.id)) }
        }
        say(
            if (sounds.size == 1) t("Mengunduh ${sounds[0].title}", "Downloading ${sounds[0].title}")
            else t("Mengunduh ${sounds.size} file", "Downloading ${sounds.size} files"),
        )
    }

    fun removeDownload(id: String) = run { Downloads.remove(context, id); say(t("Unduhan dihapus", "Download removed")) }

    fun shareFile(s: Sound) {
        val d = downloads.value.firstOrNull { it.soundId == s.id && it.status == "DONE" } ?: return
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", File(d.path))
        val send = Intent(Intent.ACTION_SEND).setType("audio/*").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, s.title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    fun shareText(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(send, "SONORA FX").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // ---------- papan suara ----------
    fun addPad(board: String, s: Sound) = run {
        dao.savePad(Pad(board = board, soundId = s.id, position = (pads.value.maxOfOrNull { it.position } ?: 0) + 1))
        say(t("${s.title} ditambahkan ke $board", "${s.title} added to $board"))
    }
    fun savePad(p: Pad) = run { dao.savePad(p) }
    fun deletePad(p: Pad) = run { dao.deletePad(p) }
    fun movePad(board: String, p: Pad, delta: Int) = run {
        val list = pads.value.filter { it.board == board }.toMutableList()
        val i = list.indexOfFirst { it.id == p.id }
        val j = i + delta
        if (i < 0 || j !in list.indices) return@run
        list.add(j, list.removeAt(i))
        list.forEachIndexed { n, item -> dao.savePad(item.copy(position = n)) }
    }
    fun trigger(p: Pad) { catalog.value.sound(p.soundId)?.let { soundboard.play(uriOf(it), p.volume) } }
    fun playSequence(list: List<Pad>) {
        boardJob?.cancel()
        boardJob = viewModelScope.launch {
            for (p in list) {
                val s = catalog.value.sound(p.soundId) ?: continue
                trigger(p)
                delay((s.duration * 1000).toLong() + p.delayMs)
            }
        }
    }
    fun stopBoard() { boardJob?.cancel(); soundboard.stopAll() }

    // ---------- akun ----------
    fun signIn(email: String, password: String) = run {
        firebase.signIn(email.trim(), password)
        account.value = firebase.current()
        say(t("Berhasil masuk", "Signed in"))
        firebase.sync(dao)
    }
    fun register(name: String, email: String, password: String) = run {
        firebase.register(name.trim(), email.trim(), password)
        account.value = firebase.current()
        say(t("Akun dibuat", "Account created"))
        firebase.sync(dao)
    }
    fun resetPassword(email: String) = run { firebase.resetPassword(email.trim()); say(t("Tautan reset dikirim ke email", "Reset link sent to your email")) }
    fun syncNow() = run { firebase.sync(dao); say(t("Sinkron selesai", "Sync done")) }
    fun signOut() = run { firebase.signOut(); account.value = null; say(t("Sudah keluar", "Signed out")) }
    fun deleteAccount() = run { firebase.deleteAccount(); account.value = null; say(t("Akun dihapus", "Account deleted")) }
    fun deleteLocalData() = run {
        downloads.value.forEach { Downloads.remove(context, it.soundId) }
        pads.value.forEach { dao.deletePad(it) }
        dao.clearFavorites(); dao.clearCollections(); dao.clearHistory()
        say(t("Data di perangkat dihapus", "Device data deleted"))
    }

    // ---------- pengaturan ----------
    fun save(s: Settings) = run { prefs.save(s) }

    // ---------- kontributor & laporan ----------
    fun report(s: Sound, reason: String, details: String) = run {
        backend.post("/v1/reports", JSONObject().put("soundId", s.id).put("reason", reason).put("details", details))
        say(t("Laporan terkirim", "Report sent"))
    }

    fun loadMySubmissions() = run { mySubmissions.value = backend.get("/v1/submissions/mine").optJSONArray("items").objects() }

    fun submit(file: Uri, metadata: JSONObject, adminKey: String?, onDone: () -> Unit) = run {
        val resolver = context.contentResolver
        var name = "audio"
        resolver.query(file, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) name = it.getString(0) }
        val bytes = withContext(Dispatchers.IO) {
            resolver.openInputStream(file)?.use { input ->
                val limit = 5 * 1024 * 1024
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > limit) error(t("File terlalu besar (maksimal 5 MB)", "File too large (max 5 MB)"))
                }
                out.toByteArray()
            } ?: error(t("File tidak bisa dibaca", "Cannot read file"))
        }
        val duration = withContext(Dispatchers.IO) {
            val retriever = android.media.MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, file)
                (retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000.0
            } catch (e: RuntimeException) {
                0.0
            } finally {
                retriever.release()
            }
        }
        metadata.put("duration", duration)
        val token = if (account.value != null) firebase.idToken() else null
        backend.submit(metadata, name, resolver.getType(file) ?: "audio/mpeg", bytes, token, adminKey)
        say(t("Terkirim. Menunggu moderasi.", "Sent. Waiting for review."))
        onDone()
        loadMySubmissions()
    }

    fun admin(block: suspend () -> Unit) = run { block() }

    // ---------- pembaruan aplikasi ----------
    fun checkUpdate(manual: Boolean) = run {
        if (!manual && !prefs.settings.first().autoUpdateCheck) return@run
        val found = try {
            Updates.check(BuildConfig.UPDATE_REPO, BuildConfig.VERSION_CODE)
        } catch (e: java.io.IOException) {
            if (manual) throw e else return@run
        }
        update.value = found
        updatePrompt.value = found != null
        if (manual && found == null) say(t("Aplikasi sudah versi terbaru", "You have the latest version"))
    }

    fun installUpdate() {
        val u = update.value ?: return
        if (updateProgress.value != null) return
        run {
            updateProgress.value = 0
            try {
                val apk = Installer.download(context, u) { updateProgress.value = it }
                if (!Installer.install(context, apk)) {
                    say(t("Aktifkan 'Izinkan dari sumber ini', kembali, lalu tekan Unduh lagi.", "Allow 'Install unknown apps', come back, then tap Download again."))
                }
            } finally {
                updateProgress.value = null
            }
        }
    }

    private fun sendCrashReport() = run {
        val file = File(context.filesDir, "crash.txt")
        if (!file.exists() || !prefs.settings.first().crashReports) return@run
        runCatching {
            backend.post("/v1/crash", JSONObject().put("log", file.readText()).put("version", BuildConfig.VERSION_NAME).put("android", Build.VERSION.SDK_INT))
            file.delete()
        }
    }

    override fun onCleared() {
        player.release()
        soundboard.stopAll()
    }
}
