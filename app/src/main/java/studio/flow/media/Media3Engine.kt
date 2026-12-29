package studio.flow.media

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer

/**
 * 路线 B 引入的 AndroidX Media3 ExoPlayer 核心引擎封装。
 * 统一提供抗抖动缓冲（LoadControl）、系统音频焦点、耳机拔出暂停与严谨的 STATE_ENDED 事件回调。
 */
@OptIn(UnstableApi::class)
class Media3Engine(context: Context) {
    private val appContext = context.applicationContext
    private var player: ExoPlayer? = null
    var onEnded: (() -> Unit)? = null
    var onError: ((String) -> Unit)? = null
    var onStateChanged: ((Boolean, Boolean) -> Unit)? = null

    fun ensurePlayer(): ExoPlayer {
        player?.let { return it }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 50_000, 1_500, 3_000)
            .build()
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        return ExoPlayer.Builder(appContext)
            .setLoadControl(loadControl)
            .setAudioAttributes(attrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build().also { exo ->
                exo.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        val buffering = state == Player.STATE_BUFFERING
                        onStateChanged?.invoke(exo.isPlaying, buffering)
                        if (state == Player.STATE_ENDED) {
                            onEnded?.invoke()
                        }
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        onStateChanged?.invoke(isPlaying, exo.playbackState == Player.STATE_BUFFERING)
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        onError?.invoke(error.errorCodeName)
                    }
                })
                player = exo
            }
    }

    fun playUri(uri: Uri, startMs: Long = 0L) {
        val exo = ensurePlayer()
        exo.setMediaItem(MediaItem.fromUri(uri), startMs.coerceAtLeast(0L))
        exo.prepare()
        exo.play()
    }

    fun toggle() {
        val exo = player ?: return
        if (exo.isPlaying) exo.pause() else exo.play()
    }

    fun seekTo(ms: Long) {
        player?.seekTo(ms.coerceAtLeast(0L))
    }

    fun release() {
        player?.release()
        player = null
    }
}
