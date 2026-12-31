package id.natarastudio.sonorafx.download

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.work.*
import id.natarastudio.sonorafx.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val dao = AppDb.get(applicationContext).dao()
        val id = inputData.getString("id") ?: return@withContext Result.failure()
        val record = dao.download(id) ?: return@withContext Result.failure()
        val format = inputData.getString("format").orEmpty().lowercase()
        val title = inputData.getString("title").orEmpty().replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifEmpty { id }
        val dir = File(applicationContext.filesDir, "sounds").apply { mkdirs() }
        val target = File(dir, "$id.$format")
        val part = File(dir, "$id.part")
        try {
            dao.saveDownload(record.copy(status = "DOWNLOADING", progress = 0, error = ""))
            val asset = inputData.getString("asset").orEmpty()
            if (asset.isNotEmpty()) {
                applicationContext.assets.open(asset).use { input -> part.outputStream().use { input.copyTo(it) } }
            } else {
                var url = inputData.getString("url").orEmpty()
                val api = inputData.getString("api").orEmpty()
                if (api.isNotEmpty()) url = Backend(api, Prefs(applicationContext)).downloadUrl(id)
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 15_000
                c.readTimeout = 30_000
                try {
                    if (c.responseCode >= 400) error("HTTP ${c.responseCode}")
                    val total = c.contentLengthLong
                    if (total > 0 && dir.usableSpace < total * 2) error("Penyimpanan tidak cukup")
                    var done = 0L
                    var last = 0
                    c.inputStream.use { input ->
                        part.outputStream().use { out ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                out.write(buffer, 0, n)
                                done += n
                                val pct = if (total > 0) (done * 100 / total).toInt() else 0
                                if (pct >= last + 10) {
                                    last = pct
                                    dao.saveDownload(record.copy(status = "DOWNLOADING", progress = pct))
                                }
                            }
                        }
                    }
                } finally {
                    c.disconnect()
                }
            }
            if (!part.renameTo(target)) error("Gagal menyimpan file")
            if (inputData.getBoolean("saveToPhone", true)) exportToPhone(target, "$title.$format", format)
            dao.saveDownload(record.copy(status = "DONE", progress = 100, path = target.absolutePath, bytes = target.length()))
            dao.addHistory(History(soundId = id, type = "download", licenseVersion = record.licenseVersion))
            Result.success()
        } catch (e: kotlinx.coroutines.CancellationException) {
            part.delete()
            throw e
        } catch (e: Exception) {
            part.delete()
            val retry = runAttemptCount < 2 && e is java.io.IOException
            dao.saveDownload(record.copy(status = if (retry) "QUEUED" else "FAILED", error = e.message.orEmpty()))
            if (retry) Result.retry() else Result.failure()
        }
    }

    /** Salin ke folder Download/SONORA FX agar bisa dipakai di editor video. */
    private fun exportToPhone(file: File, name: String, format: String) {
        if (Build.VERSION.SDK_INT < 29) return
        val resolver = applicationContext.contentResolver
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val folder = "${Environment.DIRECTORY_DOWNLOADS}/SONORA FX/"
        resolver.delete(collection, "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?", arrayOf(name, folder))
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, when (format) { "mp3" -> "audio/mpeg"; "wav" -> "audio/x-wav"; else -> "audio/ogg" })
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
        }
        val uri = resolver.insert(collection, values) ?: return
        resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
    }
}

object Downloads {
    suspend fun enqueue(context: Context, s: Sound, licenseVersion: String, wifiOnly: Boolean, saveToPhone: Boolean, apiBase: String) {
        AppDb.get(context).dao().saveDownload(
            Download(s.id, "QUEUED", bytes = s.fileSize, licenseId = s.licenseId, licenseVersion = licenseVersion),
        )
        val remote = s.asset.isEmpty()
        val data = workDataOf(
            "id" to s.id, "title" to s.title, "format" to s.format, "asset" to s.asset, "url" to s.url,
            "api" to if (remote) apiBase else "", "saveToPhone" to saveToPhone,
        )
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (!remote) NetworkType.NOT_REQUIRED else if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "dl-${s.id}", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<DownloadWorker>().setInputData(data).setConstraints(constraints).build(),
        )
    }

    suspend fun remove(context: Context, id: String) {
        WorkManager.getInstance(context).cancelUniqueWork("dl-$id")
        val dao = AppDb.get(context).dao()
        dao.download(id)?.path?.takeIf { it.isNotEmpty() }?.let { File(it).delete() }
        dao.deleteDownload(id)
    }
}
