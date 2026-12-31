package id.natarastudio.sonorafx.player

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/** Memutar beberapa suara sekaligus untuk papan suara. */
class Soundboard(context: Context) {
    private val app = context.applicationContext
    private val active = mutableListOf<ExoPlayer>()

    fun play(uri: String, volume: Float) {
        while (active.size >= 8) active.removeAt(0).release()
        val p = ExoPlayer.Builder(app).build()
        active += p
        p.volume = volume
        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && active.remove(p)) p.release()
            }
        })
        p.setMediaItem(MediaItem.fromUri(uri))
        p.prepare()
        p.play()
    }

    fun stopAll() {
        active.forEach { it.release() }
        active.clear()
    }
}
