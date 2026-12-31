package id.natarastudio.sonorafx.update

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.*
import id.natarastudio.sonorafx.BuildConfig
import id.natarastudio.sonorafx.MainActivity
import id.natarastudio.sonorafx.R
import id.natarastudio.sonorafx.data.Prefs
import id.natarastudio.sonorafx.data.Updates
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/** Memeriksa versi baru di latar belakang dan memberi tahu pengguna. */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val prefs = Prefs(applicationContext)
        if (!prefs.settings.first().autoUpdateCheck) return Result.success()
        val update = runCatching { Updates.check(BuildConfig.UPDATE_REPO, BuildConfig.VERSION_CODE) }.getOrNull() ?: return Result.success()
        if (prefs.get("notifiedVersion") == update.versionName) return Result.success()
        if (Build.VERSION.SDK_INT >= 33 &&
            applicationContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()
        val open = PendingIntent.getActivity(
            applicationContext, 0, Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_foreground)
            .setContentTitle("SONORA FX ${update.versionName} sudah tersedia")
            .setContentText("Disarankan mengunduh versi terbaru. Ketuk untuk membuka aplikasi.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Disarankan mengunduh versi terbaru. Ketuk untuk membuka aplikasi."))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(1001, notification)
        prefs.put("notifiedVersion", update.versionName)
        return Result.success()
    }

    companion object {
        const val CHANNEL = "updates"
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UpdateWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("update-check", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
