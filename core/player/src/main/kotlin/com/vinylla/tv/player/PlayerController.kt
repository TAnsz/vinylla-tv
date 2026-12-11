package com.vinylla.tv.player

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.vinylla.tv.player.model.ErrorKind
import com.vinylla.tv.player.model.PlaybackState
import com.vinylla.tv.player.model.PlayerError
import com.vinylla.tv.player.model.PlayerState
import com.vinylla.tv.player.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * 播放内核单例：ExoPlayer + OkHttpDataSource + 音频焦点 + 队列。
 * feature 层只消费 [state] 与 play/pause/seek/skip 方法，不接触 Media3 类型。
 * 注意：本类不做 MediaSessionService，服务层见 [VinyllaMediaSessionService]。
 */
@OptIn(UnstableApi::class)
class PlayerController private constructor(
    private val context: Context,
    private val httpClient: OkHttpClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    /** 当前队列（feature 层 setQueue 后持有，用于上一首/下一首与通知栏）。 */
    var queue: List<Track> = emptyList()
        private set

    private var currentIndex = -1
    private var retriedCurrent = false
    private var ducked = false
    private var pollerJob: Job? = null

    private val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(15_000, 60_000, 2_500, 5_000)
        .build()

    private val player: ExoPlayer = ExoPlayer.Builder(context)
        .setLoadControl(loadControl)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true,
        )
        .setHandleAudioBecomingNoisy(true)
        .build()

    private val focusHelper = PlayerAudioFocus(player, context) { loss -> onAudioFocusChange(loss) }

    // playerListener 声明在下方，init 块必须在它之后才能引用；
    // 把 addListener 移到 playerListener 声明之后。
    init {
        player.addListener(focusHelper)
    }

    // ---- 对外接口 ----

    fun setQueue(tracks: List<Track>, startIndex: Int = 0) {
        queue = tracks
        playAt(startIndex)
    }

    fun play(track: Track) = setQueue(listOf(track), 0)

    fun playAt(index: Int) {
        if (index < 0 || index >= queue.size) return
        currentIndex = index
        retriedCurrent = false
        loadCurrent()
    }

    fun togglePlay() {
        if (player.isPlaying) player.pause() else player.play()
    }

    fun playPause() = togglePlay()
    fun pause() = player.pause()
    fun play() = player.play()

    /** 供 app 层上报播放链路失败：message 原文直接进 state.error（不改写不翻译），下次成功起播由 loadCurrent() 清空。 */
    fun reportError(message: String) {
        _state.update {
            it.copy(
                state = PlaybackState.Stopped,
                isPlaying = false,
                error = PlayerError(ErrorKind.Unknown, message, 0),
            )
        }
    }

    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs.coerceAtLeast(0))
    }

    fun skipNext() = playAt(currentIndex + 1)

    /**
     * 上一首：基准是 ExoPlayer 的 currentPosition（track 起点起算，seek 后跟随 seek 位置）。
     * currentPosition > 3 秒 → 回本曲开头；否则 → 上一首。
     * 对齐 lx-music-mobile src/core/player/player.ts 的 findIndex-1 向前索引语义，
     * 3 秒规则是本 App 的补充，基准时刻写死为 currentPosition，不引入别的语义。
     */
    fun skipPrevious() {
        if (player.currentPosition > 3_000) seekTo(0) else playAt(currentIndex - 1)
    }

    /** 供 MediaSessionService 转发按键/通知操作。 */
    fun hasQueue() = queue.isNotEmpty()

    fun currentTrack(): Track? = queue.getOrNull(currentIndex)

    /** 仅供本模块的 MediaSessionService 使用；feature 层不要调用。返回 ExoPlayer 具体类型，保证 MediaSession 真绑定。 */
    internal fun playerForSession(): ExoPlayer = player

    fun release() {
        pollerJob?.cancel()
        focusHelper.release()
        player.removeListener(playerListener)
        player.removeListener(focusHelper)
        player.release()
        scope.coroutineContext[Job]?.cancel()
    }

    // ---- 内部 ----

    private fun loadCurrent() {
        val track = queue.getOrNull(currentIndex) ?: return
        // 全局共享一个 OkHttpClient（对齐 lx-music-mobile src/utils/request.js：一处
        // defaultHeaders、单个 httpFetch 实例，所有音源共用）。逐曲 UA/Referer 不新建
        // client，而是为本曲单独建一个轻量 OkHttpDataSource.Factory（无独立连接池/线程池），
        // header 经 setDefaultRequestProperties 注入（Media3 1.4.1 官方 API）。
        val dsFactory = OkHttpDataSource.Factory(httpClient)
            .setUserAgent(track.headers["User-Agent"] ?: DEFAULT_UA)
            .setDefaultRequestProperties(track.headers)
        val msFactory = DefaultMediaSourceFactory(dsFactory)
        player.setMediaSource(msFactory.createMediaSource(track.toMediaItem()))
        player.prepare()
        _state.update {
            it.copy(
                state = PlaybackState.Loading,
                track = track,
                positionMs = 0,
                bufferedMs = 0,
                durationMs = 0, // lx 的 interval 是格式化字符串，时长以播放器解析结果为准
                isPrepared = false,
                isPlaying = false,
                error = null,
            )
        }
        focusHelper.requestFocus()
        player.playWhenReady = true
        startPoller()
    }

    private fun Track.toMediaItem(): MediaItem = MediaItem.Builder()
        .setUri(url)
        .setMediaId(lxId)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(name)
                .setArtist(singer)
                .setAlbumTitle(albumName)
                .setIsPlayable(true)
                .build(),
        )
        .build()

    private val playerListener = object : Player.Listener {
        init { player.addListener(this) }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> _state.update { it.copy(state = PlaybackState.Buffering) }
                Player.STATE_READY -> _state.update {
                    it.copy(
                        state = if (player.isPlaying) PlaybackState.Playing else PlaybackState.Paused,
                        isPrepared = true,
                        durationMs = player.duration.coerceAtLeast(0),
                    )
                }
                Player.STATE_ENDED -> {
                    _state.update { it.copy(state = PlaybackState.Stopped, isPlaying = false) }
                    if (currentIndex + 1 < queue.size) skipNext() else _state.update { it.copy(isPlaying = false) }
                }
                Player.STATE_IDLE -> _state.update { it.copy(state = PlaybackState.Idle) }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update {
                it.copy(
                    isPlaying = isPlaying,
                    state = when {
                        it.state == PlaybackState.Loading -> PlaybackState.Loading
                        isPlaying -> PlaybackState.Playing
                        it.isPrepared -> PlaybackState.Paused
                        else -> it.state
                    },
                )
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val kind = classify(error)
            val detail = describeError(error)
            // 首次错误原文必须落日志：下面自动重试一次，失败态不会写进 state，只有日志能查。
            Log.w(TAG, "播放失败 kind=$kind 第${if (retriedCurrent) 2 else 1}次 $detail", error)
            // 网络 / 5xx 自动重试一次
            if (!retriedCurrent && (kind == ErrorKind.Network || kind == ErrorKind.Http5xx)) {
                retriedCurrent = true
                _state.update {
                    it.copy(
                        state = PlaybackState.Loading,
                        isPlaying = false,
                        isPrepared = false,
                        error = PlayerError(kind, "首次播放失败，正在自动重试一次：$detail", 0),
                    )
                }
                scope.launch {
                    delay(800)
                    loadCurrent()
                }
                return
            }
            _state.update {
                it.copy(
                    state = PlaybackState.Error,
                    isPlaying = false,
                    error = PlayerError(kind, detail, if (retriedCurrent) 1 else 0),
                )
            }
        }
    }

    /**
     * 把 [PlaybackException] 拼成一行可读文本，给播放页原样显示：
     * `errorCode=ERROR_CODE_IO_BAD_HTTP_STATUS：… ← InvalidResponseCodeException: 403`。
     * 原文为空时不留空串，根因链最多取 3 层。
     */
    private fun describeError(error: PlaybackException): String {
        val sb = StringBuilder("errorCode=").append(error.errorCodeName)
        error.message?.takeIf { it.isNotBlank() }?.let { sb.append("：").append(it.trim()) }
        var cause: Throwable? = error.cause
        var depth = 0
        while (cause != null && depth < 3) {
            sb.append(" ← ").append(cause.javaClass.simpleName)
            cause.message?.takeIf { it.isNotBlank() }?.let { sb.append(": ").append(it.trim()) }
            cause = cause.cause
            depth++
        }
        return sb.toString()
    }

    private fun classify(error: PlaybackException): ErrorKind = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        -> ErrorKind.Network

        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
            if (error.message?.contains(Regex("\\b4\\d{2}\\b")) == true) ErrorKind.Http4xx else ErrorKind.Http5xx

        PlaybackException.ERROR_CODE_DECODING_FAILED -> ErrorKind.Decode

        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
        -> ErrorKind.Network

        PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> ErrorKind.Unknown
        else -> if (error.cause != null) ErrorKind.Network else ErrorKind.Unknown
    }

    private fun onAudioFocusChange(loss: FocusLoss) {
        when (loss) {
            FocusLoss.DUCK -> {
                if (player.isPlaying) { ducked = true; player.volume = 0.2f }
            }
            FocusLoss.PAUSE -> {
                if (player.isPlaying) player.pause()
            }
            FocusLoss.GAIN -> {
                if (ducked) { player.volume = 1f; ducked = false }
            }
        }
    }

    private fun startPoller() {
        pollerJob?.cancel()
        pollerJob = scope.launch {
            while (true) {
                _state.update {
                    it.copy(
                        positionMs = player.currentPosition.coerceAtLeast(0),
                        bufferedMs = player.bufferedPosition.coerceAtLeast(0),
                        durationMs = player.duration.coerceAtLeast(0),
                    )
                }
                delay(500)
            }
        }
    }

    companion object {
        private const val TAG = "PlayerController"
        private const val DEFAULT_UA = "VinyllaTV/0.1 (Android TV)"

        @Volatile
        private var instance: PlayerController? = null

        /** 全局唯一 OkHttpClient：对齐 lx-music-mobile src/utils/request.js 的单实例形态。 */
        private val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
        }

        fun get(context: Context): PlayerController = instance ?: synchronized(this) {
            instance ?: PlayerController(context.applicationContext, sharedClient).also { instance = it }
        }
    }
}

enum class FocusLoss { DUCK, PAUSE, GAIN }
