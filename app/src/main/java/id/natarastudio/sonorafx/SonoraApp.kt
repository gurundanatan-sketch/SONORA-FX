package id.natarastudio.sonorafx

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import id.natarastudio.sonorafx.update.UpdateWorker
import java.io.File

class SonoraApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { File(filesDir, "crash.txt").writeText(error.stackTraceToString().take(4000)) }
            previous?.uncaughtException(thread, error)
        }
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(UpdateWorker.CHANNEL, "Pembaruan aplikasi", NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        UpdateWorker.schedule(this)
    }
}
