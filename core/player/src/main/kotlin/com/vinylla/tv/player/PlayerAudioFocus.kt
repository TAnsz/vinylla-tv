package com.vinylla.tv.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Player

/**
 * 音频焦点管理：GAIN 请求，失去焦点时按类型降档（duck / pause），恢复后回调。
 * 作为 [Player.Listener] 挂载，监听 [Player.Listener.onIsPlayingChanged] 之外的
 * 焦点回调并翻译成 [FocusLoss]。API 26+ 用 AudioFocusRequest，低版本走兼容路径。
 */
class PlayerAudioFocus(
    private val player: Player,
    context: Context,
    private val onLoss: (FocusLoss) -> Unit,
) : Player.Listener {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val handler = Handler(Looper.getMainLooper())
    private var request: AudioFocusRequest? = null
    private var granted = false

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                granted = true
                onLoss(FocusLoss.GAIN)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> onLoss(FocusLoss.DUCK)
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS,
            -> onLoss(FocusLoss.PAUSE)
        }
    }

    fun requestFocus() {
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setAcceptsDelayedFocusGain(false)
                .setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener(focusListener, handler)
                .build()
            request = req
            audioManager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
        granted = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    fun abandonFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            request?.let { audioManager.abandonAudioFocusRequest(it) }
            request = null
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(focusListener)
        }
        granted = false
    }

    fun release() {
        abandonFocus()
    }

    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
        // 播放出错时主动让出焦点，避免占着茅坑
        abandonFocus()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        // 播放彻底结束时释放焦点
        if (playbackState == Player.STATE_IDLE && granted) abandonFocus()
    }
}