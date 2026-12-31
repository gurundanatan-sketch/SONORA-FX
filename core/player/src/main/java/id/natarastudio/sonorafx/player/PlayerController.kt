package id.natarastudio.sonorafx.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PlayerState(
    val id: String = "", val title: String = "", val playing: Boolean = false,
    val positionMs: Long = 0, val durationMs: Long = 0, val error: String = "",
)

class PlayerController(context: Context) {
    private val app = context.applicationContext
    private var controller: MediaController? = null
    private var pending: (() -> Unit)? = null
    private val mutable = MutableStateFlow(PlayerState())
    val state = mutable.asStateFlow()

    private val future = MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java))).buildAsync()

    init {
        future.addListener({
            val c = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = c
            c.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) = refresh()
                override fun onPlayerError(error: PlaybackException) {
                    mutable.value = mutable.value.copy(error = error.message.orEmpty(), playing = false)
                }
            })
            pending?.invoke()
            pending = null
        }, ContextCompat.getMainExecutor(app))
    }

    fun refresh() {
        val c = controller ?: return
        mutable.value = PlayerState(
            id = c.currentMediaItem?.mediaId.orEmpty(),
            title = c.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty(),
            playing = c.isPlaying,
            positionMs = c.currentPosition.coerceAtLeast(0),
            durationMs = c.duration.coerceAtLeast(0),
            error = c.playerError?.message.orEmpty(),
        )
    }

    /** Putar suara; bila suara yang sama sedang aktif, jeda atau lanjutkan. */
    fun toggle(id: String, title: String, uri: String) {
        val c = controller
        if (c == null) { pending = { toggle(id, title, uri) }; return }
        if (c.currentMediaItem?.mediaId == id && c.playerError == null) {
            when {
                c.isPlaying -> c.pause()
                c.playbackState == Player.STATE_ENDED -> { c.seekTo(0); c.play() }
                else -> c.play()
            }
        } else {
            c.setMediaItem(
                MediaItem.Builder().setMediaId(id).setUri(uri)
                    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(Uri.parse(uri)).build())
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist("SONORA FX").build()).build(),
            )
            c.prepare()
            c.play()
        }
    }

    fun seekTo(ms: Long) { controller?.seekTo(ms); refresh() }
    fun stop() { controller?.run { stop(); clearMediaItems() } }
    fun release() { MediaController.releaseFuture(future) }
}
