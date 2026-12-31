package id.natarastudio.sonorafx.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import id.natarastudio.sonorafx.data.Update
import kotlinx.coroutines.delay
import java.io.File

/** Mengunduh APK terbaru lalu membuka layar pemasangan Android. */
object Installer {
    private fun file(context: Context, u: Update) = File(context.getExternalFilesDir("updates"), "sonora-fx-${u.versionName}.apk")

    suspend fun download(context: Context, u: Update, onProgress: (Int) -> Unit): File {
        val target = file(context, u)
        if (target.exists() && u.size > 0 && target.length() == u.size) return target
        target.delete()
        val manager = context.getSystemService(DownloadManager::class.java)
        val id = manager.enqueue(
            DownloadManager.Request(Uri.parse(u.apkUrl))
                .setTitle("SONORA FX ${u.versionName}")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(context, "updates", target.name),
        )
        while (true) {
            manager.query(DownloadManager.Query().setFilterById(id)).use { c ->
                if (!c.moveToFirst()) error("Unduhan dibatalkan")
                when (c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                    DownloadManager.STATUS_SUCCESSFUL -> return target
                    DownloadManager.STATUS_FAILED -> error("Unduhan gagal")
                    else -> {
                        val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        if (total > 0) onProgress((done * 100 / total).toInt())
                    }
                }
            }
            delay(500)
        }
    }

    /** Mengembalikan false bila pengguna masih harus memberi izin pasang aplikasi. */
    fun install(context: Context, apk: File): Boolean {
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        return true
    }
}
