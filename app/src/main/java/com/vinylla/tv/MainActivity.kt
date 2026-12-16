package com.vinylla.tv

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.sample
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.AuroraBackground
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.GlassTabItem
import com.vinylla.tv.designsystem.M3NavigationRail
import com.vinylla.tv.designsystem.perf.PerfCounters
import com.vinylla.tv.designsystem.M3NowPlayingBar
import com.vinylla.tv.designsystem.LocalGlassQualityPolicy
import com.vinylla.tv.designsystem.VinyllaTopBar
import com.vinylla.tv.designsystem.formatDuration
import com.vinylla.tv.designsystem.rememberGlassQualityPolicy
import com.vinylla.tv.feature.home.HomeScreen
import com.vinylla.tv.feature.home.HomeUiState
import com.vinylla.tv.feature.player.PlayerScreen
import com.vinylla.tv.feature.playlist.PlaylistDetailScreen
import com.vinylla.tv.feature.playlist.PlaylistUiState
import com.vinylla.tv.feature.search.SearchScreen
import com.vinylla.tv.feature.settings.SettingsScreen
import com.vinylla.tv.feature.library.LibraryScreen
import com.vinylla.tv.feature.toplist.ToplistDetailUiState
import com.vinylla.tv.feature.toplist.ToplistUiState
import com.vinylla.tv.feature.toplist.ToplistScreen
import com.vinylla.tv.library.LibraryStore
import com.vinylla.tv.metadata.cache.MetadataCache
import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.PlaybackResolver
import com.vinylla.tv.metadata.model.PlaylistSummary
import com.vinylla.tv.metadata.model.toTrack
import com.vinylla.tv.metadata.platform.MusicProviders
import com.vinylla.tv.metadata.platform.Platform
import com.vinylla.tv.metadata.platform.PlatformPrefs
import com.vinylla.tv.player.PlayerController
import com.vinylla.tv.player.cache.AudioCache
import com.vinylla.tv.player.model.Track
import com.vinylla.tv.player.model.withMedia
import com.vinylla.tv.ui.theme.VinyllaTheme
import com.vinylla.tv.update.UpdateChecker
import com.vinylla.tv.update.UpdateInstaller
import com.vinylla.tv.update.UpdateParser
import com.vinylla.tv.update.UpdateState
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job

/**
 * 应用入口：玻璃档位全局注入一次，页面切换用轻量 route 状态（sealed interface + when）。
 * 仓库构建配置里没有 navigation-compose 依赖，故先不引 NavHost；
 * 后续若引入，只需把 AppRoot 内部替换掉，页面回调签名不变。
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 帧诊断打点：只在 debug 构建挂 JankStats，release 不装（省电与日志噪音）。
        // 必须 DecorView 建立后再装（0.12.3 在 onCreate 同步调用导致启动即崩），
        // 且 Installer 内部全程 runCatching，诊断失败绝不影响主流程。
        if (BuildConfig.DEBUG) {
            window.decorView.post { PerfWireInstaller.install(this) }
        }
        // P6 打点：进程冷启动 → onCreate，装机后与「首屏上屏」对账（PerfWire 口径）。
        if (BuildConfig.DEBUG) {
            android.util.Log.i("PerfWire", "activityCreate ${android.os.SystemClock.elapsedRealtime()}ms")
        }
        // P1：启动前台媒体会话服务（媒体键/通知栏/蓝牙耳机键经它分发）。
        runCatching {
            startForegroundService(
                android.content.Intent(this, com.vinylla.tv.player.VinyllaMediaSessionService::class.java),
            )
        }
        handleVoiceIntent(intent)
        // 自动更新：启动后延迟检查一次（节流 24h，只检查+提示，用户点才下载）。
        val bootChecker = UpdateChecker(applicationContext)
        UpdateInstaller.purgeStale(applicationContext)
        if (bootChecker.shouldAutoCheck()) {
            lifecycleScope.launch {
                kotlinx.coroutines.delay(15_000)
                bootChecker.check(manual = false)
            }
        }
        setContent {
            VinyllaTheme {
                // 全局玻璃档位：按机型能力一次决定，只降不升，全程沿用。
                val glassPolicy = rememberGlassQualityPolicy(this)
                // P6：首帧后清掉窗口背景（theme 的纯色背景每帧多一次全屏填充，
                // 首帧之后 Compose 已全屏绘制，背景不再可见——Aerial 同款减法）。
                val view = window.decorView
                view.post {
                    runCatching { window.setBackgroundDrawable(null) }
                    // P6 打点：首帧上屏（decorView 首次 draw 完成 post 回调）。
                    if (BuildConfig.DEBUG) {
                        android.util.Log.i(
                            "PerfWire",
                            "firstFrame ${android.os.SystemClock.elapsedRealtime()}ms",
                        )
                    }
                }
                CompositionLocalProvider(LocalGlassQualityPolicy provides glassPolicy) {
                    // 重组计数（debug only）：根内容每次重组 +1，R8 在 release 删掉死分支
                    // perf: debug counter
                    SideEffect { PerfCounters.bump(PerfCounters.Counter.ROOT) }
                    Surface(modifier = Modifier.fillMaxSize()) {
                        AuroraBackground {
                            AppRoot()
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleVoiceIntent(intent)
    }

    /** P2：小爱/助手 MEDIA_PLAY_FROM_SEARCH → 语音点歌路径（与调试广播同一条代码路径）。 */
    private fun handleVoiceIntent(intent: Intent?) {
        val query = intent?.getStringExtra(android.app.SearchManager.QUERY)
        if (intent?.action == "android.media.action.MEDIA_PLAY_FROM_SEARCH" && !query.isNullOrBlank()) {
            VoiceSearchReceiver.playFromSearch(applicationContext, query)
        }
    }
}

/** 顶部 Tab 下标：与 [tabs] 顺序一致（按界面 rail：首页/播放列表/歌单/排行榜/搜索/设置）。 */
private const val TAB_HOME = 0
private const val TAB_LIBRARY = 1
private const val TAB_PLAYLIST = 2
private const val TAB_RANK = 3
private const val TAB_SEARCH = 4
private const val TAB_SETTINGS = 5
private val tabs = listOf(
    GlassTabItem("首页"),
    GlassTabItem("播放列表"),
    GlassTabItem("歌单"),
    GlassTabItem("排行榜"),
    GlassTabItem("搜索"),
    GlassTabItem("设置"),
)

/**
 * 点歌接线（全应用唯一入口）：
 * MusicMetadata → toTrack() → resolvePlayback(meta) → PlayableMedia
 * → track.withMedia(url, headers, quality) → PlayerController.play。
 * 取址只有 resolvePlayback 一处（内部含 30 分钟内存取址缓存），app 层不直连 SourceManager。
 *
 * 播放列表语义（lx「试听列表」）：当前播放队列就是「临时播放列表」（LibraryStore.TEMP_ID）。
 * 单曲点播：先 addToTemp（已存在复用不重复），再以 temp 为队列从该曲起播。
 */
private fun playMetadata(
    context: Context,
    meta: MusicMetadata,
    scope: CoroutineScope,
    onReady: () -> Unit,
) {
    val track = meta.toTrack()
    scope.launch {
        // 音质偏好：auto → null（自动挑），其余档位原样传。
        val quality = com.vinylla.tv.settings.QualityPrefs.get(context).selected()
        val resolved = PlaybackResolver.get(context).resolvePlayback(meta, quality)
        val media = resolved.data
        if (media != null) {
            val resolvedTrack = track.withMedia(url = media.url, headers = media.headers, quality = media.quality)
            val library = LibraryStore.get(context)
            library.addToTemp(
                LibraryStore.LibraryTrack(
                    songmid = resolvedTrack.songmid, source = resolvedTrack.source,
                    name = resolvedTrack.name, singer = resolvedTrack.singer,
                    albumName = resolvedTrack.albumName.ifBlank { null },
                    img = resolvedTrack.img?.ifBlank { null },
                    durationSec = resolvedTrack.intervalSec,
                ),
            )
            LibraryRef.bump()
            // 以 temp 为队列从该曲起播（temp 里该曲的下标）。
            val tempTracks = library.temp().tracks
            val startIndex = tempTracks.indexOfFirst {
                it.songmid == resolvedTrack.songmid && it.source == resolvedTrack.source
            }.coerceAtLeast(0)
            val queue = tempTracks.map { t ->
                com.vinylla.tv.player.model.Track(
                    songmid = t.songmid, source = t.source, name = t.name, singer = t.singer,
                    albumName = t.albumName.orEmpty(), img = t.img.orEmpty(),
                    intervalSec = t.durationSec,
                )
            }
            val controller = PlayerController.get(context)
            controller.setQueue(queue, startIndex)
            controller.play() // 已装载曲目的起播指令（setQueue 已 loadCurrent，play 幂等）
        } else {
            // 失败原文同时写进 PlayerController.state.error，播放页 collect 后原样显示。
            android.util.Log.w("PlaybackWiring", "resolvePlayback 失败: ${resolved.error}")
            PlayerController.get(context).reportError(resolved.error.toString())
        }
        onReady()
    }
}

/** 把整张歌单写进临时播放列表（整单替换）并从第一首开始播。 */
private fun playAll(
    context: Context,
    metas: List<MusicMetadata>,
    scope: CoroutineScope,
    onReady: () -> Unit,
) {
    if (metas.isEmpty()) return
    val first = metas.first()
    scope.launch {
        val quality = com.vinylla.tv.settings.QualityPrefs.get(context).selected()
        val resolved = PlaybackResolver.get(context).resolvePlayback(first, quality)
        val media = resolved.data
        if (media == null) {
            android.util.Log.w("PlaybackWiring", "播放全部取址失败: ${resolved.error}")
            PlayerController.get(context).reportError(resolved.error.toString())
            onReady()
            return@launch
        }
        // 整张歌单替换 temp（顺序保持），从第一首开始播；其余曲目点播时再逐首取址。
        val library = LibraryStore.get(context)
        library.replaceTemp(
            metas.map { m ->
                val t = m.toTrack()
                LibraryStore.LibraryTrack(
                    songmid = t.songmid, source = t.source, name = t.name, singer = t.singer,
                    albumName = t.albumName.ifBlank { null },
                    img = t.img?.ifBlank { null },
                    durationSec = t.intervalSec,
                )
            },
        )
        LibraryRef.bump()
        val queue = library.temp().tracks.map { t ->
            com.vinylla.tv.player.model.Track(
                songmid = t.songmid, source = t.source, name = t.name, singer = t.singer,
                albumName = t.albumName.orEmpty(), img = t.img.orEmpty(),
                intervalSec = t.durationSec,
            )
        }
        val resolvedTrack = first.toTrack().withMedia(url = media.url, headers = media.headers, quality = media.quality)
        PlayerController.get(context).setQueue(
            queue,
            queue.indexOfFirst { it.songmid == resolvedTrack.songmid && it.source == resolvedTrack.source }.coerceAtLeast(0),
        )
        onReady()
    }
}

/** 首页推荐歌单的排序口径，缓存 key 的一部分。 */
private const val RECOMMEND_ORDER = "hot"
/** 播放列表数据版本号：LibraryStore 写操作后 bump，AppRoot 的 LaunchedEffect 据此重映射 UI。 */
internal object LibraryRef {
    private val counter = androidx.compose.runtime.mutableIntStateOf(0)
    val version: Int get() = counter.intValue
    fun bump() { counter.intValue++ }
}

/** 首屏耗时打点（真机验「冷启动→首帧有内容」），验完可留。 */
internal object HomeWire {
    const val TAG = "HomeWire"
}

@Composable
private fun AppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cache = remember { MetadataCache.get(context) }
    val platformPrefs = remember { PlatformPrefs.get(context) }
    // 播放器单例：Route.Player 与 TabsRoot 共用（attachModePrefs 恢复上次播放模式）。
    val controller = remember {
        PlayerController.get(context).also { ctrl ->
            ctrl.attachModePrefs(context)
            // 按需取址：playAll/列表点播的队列曲目只有元数据（url 空），loadCurrent
            // 发现空 url 时调 resolvePlayback 换出带地址的 Track（结果进 30 分钟 UrlCache）。
            ctrl.setUrlResolver { track ->
                val meta = com.vinylla.tv.metadata.model.MusicMetadata(
                    source = track.source, songmid = track.songmid, name = track.name,
                    singer = track.singer, albumName = track.albumName, img = track.img,
                    intervalSec = track.intervalSec,
                )
                val quality = com.vinylla.tv.settings.QualityPrefs.get(context).selected()
                val resolved = PlaybackResolver.get(context).resolvePlayback(meta, quality)
                val media = resolved.data ?: return@setUrlResolver null
                track.withMedia(url = media.url, headers = media.headers, quality = media.quality)
            }
        }
    }

    var route by remember { mutableStateOf<Route>(Route.Tabs) }
    var selectedTab by remember { mutableIntStateOf(TAB_HOME) }
    // 帧诊断场景标注：切 Tab 即切场景（PerfWire.scene 是 volatile 赋值，零开销）
    LaunchedEffect(selectedTab) {
        PerfWire.scene(
            when (selectedTab) {
                TAB_HOME -> "home"
                TAB_LIBRARY -> "library"
                TAB_PLAYLIST -> "queue"
                TAB_RANK -> "scroll-grid"
                TAB_SEARCH -> "search"
                TAB_SETTINGS -> "settings"
                else -> "home"
            },
        )
    }

    // 播放列表/收藏（core/library）：LibraryStore 单例 + UI state 映射。
    val library = remember { LibraryStore.get(context) }
    var libraryState by remember { mutableStateOf<com.vinylla.tv.feature.library.LibraryUiState>(
        com.vinylla.tv.feature.library.LibraryUiState.Loading,
    ) }
    var librarySelectedId by remember { mutableStateOf<String?>(LibraryStore.FAVORITES_ID) }
    // 写库后递增触发 UI 重映射。
    var libraryVersion by remember { mutableIntStateOf(0) }
    // 播放页抽屉「加入播放列表」：待加入的曲目（非空时弹出列表选择）。
    var addToListTarget by remember { mutableStateOf<Track?>(null) }

    // 焦点恢复（用户要求：从播放返回歌单页光标还在之前点播那首）：
    // lastPlayedKey = "source|songmid"，只在用户主动点选时更新（自动切歌不写）；
    // playOrigin 记发起播放的页面，返回时按它回 tab。
    var lastPlayedKey by remember { mutableStateOf<String?>(null) }
    var playOrigin by remember { mutableStateOf(FocusRestore.Origin.HOME) }
    fun markPlayed(meta: MusicMetadata, origin: FocusRestore.Origin) {
        lastPlayedKey = FocusRestore.encodeKey(meta.source, meta.songmid)
        playOrigin = origin
    }

    // 设置页需要的快照值（读一次即可；写操作后各自刷新对应字段）。
    val qualityPrefs = remember { com.vinylla.tv.settings.QualityPrefs.get(context) }
    var quality by remember { mutableStateOf(qualityPrefs.selected() ?: "auto") }

    // 更新（自动更新）：UpdateChecker 状态 → UpdateUiState。
    val updateChecker = remember { UpdateChecker(context) }
    var updateUi by remember { mutableStateOf(com.vinylla.tv.feature.settings.UpdateUiState()) }
    var updateAvailableInfo by remember { mutableStateOf<UpdateParser.UpdateInfo?>(null) }
    var updateReadyApk by remember { mutableStateOf<java.io.File?>(null) }
    var lastCheckText by remember { mutableStateOf<String?>(null) }

    fun refreshLastCheck() {
        val at = updateChecker.lastCheckAt()
        lastCheckText = if (at <= 0) "从未检查" else {
            val mins = ((System.currentTimeMillis() - at) / 60000).toInt()
            when {
                mins < 1 -> "刚刚"
                mins < 60 -> "$mins 分钟前"
                mins < 24 * 60 -> "${mins / 60} 小时前"
                else -> "${mins / 60 / 24} 天前"
            }
        }
    }
    LaunchedEffect(Unit) { refreshLastCheck() }

    fun mapUpdateState(s: UpdateState) {
        when (s) {
            UpdateState.Idle -> {}
            is UpdateState.Checking -> updateUi = com.vinylla.tv.feature.settings.UpdateUiState(checking = true)
            is UpdateState.Available -> {
                updateAvailableInfo = s.info
                updateUi = com.vinylla.tv.feature.settings.UpdateUiState(
                    availableVersion = s.info.tagName,
                    notes = s.info.releaseNotes,
                    sizeText = s.info.apkSize?.let { formatBytes(it) },
                )
                refreshLastCheck()
            }
            is UpdateState.UpToDate -> {
                updateAvailableInfo = null
                updateUi = com.vinylla.tv.feature.settings.UpdateUiState()
                refreshLastCheck()
            }
            is UpdateState.Downloading -> updateUi = updateUi.copy(
                downloading = true,
                progressPercent = (s.fraction * 100).toInt().coerceIn(0, 100),
            )
            is UpdateState.ReadyToInstall -> {
                updateReadyApk = java.io.File(java.io.File(context.filesDir, "updates"), s.info.apkName ?: "vinylla-tv.apk")
                updateUi = updateUi.copy(downloading = false, readyToInstall = true)
            }
            is UpdateState.Failed -> updateUi = updateUi.copy(downloading = false, error = s.message)
        }
    }

    val audioCacheDir = remember { java.io.File(context.filesDir, AudioCache.CACHE_DIR_NAME) }
    var audioCacheSizeText by remember { mutableStateOf(formatBytes(AudioCache.sizeBytes())) }
    var audioCacheLimit by remember { mutableStateOf(AudioCache.limitBytes()) }
    // 音质缓存上限偏好：落 SharedPreferences（key=audio_cache_limit，0=不限）。
    val cacheLimitPrefs = remember {
        context.getSharedPreferences("audio_cache_prefs", Context.MODE_PRIVATE)
    }
    // 启动恢复音频缓存上限（上次设置页选的档位；没存过用 AudioCache 默认值）。
    LaunchedEffect(Unit) {
        val saved = cacheLimitPrefs.getLong("audio_cache_limit", AudioCache.DEFAULT_LIMIT_BYTES)
        if (saved != AudioCache.limitBytes()) AudioCache.setLimitBytes(saved)
        audioCacheSizeText = formatBytes(AudioCache.sizeBytes())
        audioCacheLimit = AudioCache.limitBytes()
    }

    fun refreshAudioCache() {
        audioCacheSizeText = formatBytes(AudioCache.sizeBytes())
        audioCacheLimit = AudioCache.limitBytes()
    }

    // LibraryStore → LibraryUiState 的映射（libraryVersion 或选中变化时重算）。
    LaunchedEffect(LibraryRef.version, librarySelectedId) {
        val playlists = library.playlists()
        val selectedId = librarySelectedId?.takeIf { id -> playlists.any { it.id == id } }
            ?: playlists.firstOrNull()?.id
        val detail = playlists.firstOrNull { it.id == selectedId }?.let { pl ->
            com.vinylla.tv.feature.library.PlaylistDetailUi(
                playlist = com.vinylla.tv.feature.library.UserPlaylistUi(
                    id = pl.id, name = pl.name, trackCount = pl.tracks.size,
                    updatedAt = pl.updatedAt, isFavorites = pl.id == LibraryStore.FAVORITES_ID,
                ),
                tracks = pl.tracks.map { t ->
                    com.vinylla.tv.feature.library.LibraryTrackUi(
                        songmid = t.songmid, source = t.source, name = t.name, singer = t.singer,
                        albumName = t.albumName,
                        durationText = t.durationSec?.let { formatDuration(it) } ?: "",
                        isFavorite = library.isFavorite(t.songmid, t.source),
                    )
                },
            )
        }
        libraryState = com.vinylla.tv.feature.library.LibraryUiState.Content(
            playlists = playlists.map { pl ->
                com.vinylla.tv.feature.library.UserPlaylistUi(
                    id = pl.id, name = pl.name, trackCount = pl.tracks.size,
                    updatedAt = pl.updatedAt, isFavorites = pl.id == LibraryStore.FAVORITES_ID,
                )
            },
            selectedId = selectedId,
            detail = detail,
        )
    }

    // 当前音乐平台：首页 chip / 搜索 chip / 设置分组三处切换都落这一个状态 + PlatformPrefs。
    var platform by remember { mutableStateOf(platformPrefs.selected()) }

    // 切平台 / 换页时取消上一轮未完成的取数，避免旧平台响应盖掉新平台数据。
    var homeFetchJob by remember { mutableStateOf<Job?>(null) }
    var playlistFetchJob by remember { mutableStateOf<Job?>(null) }
    var searchFetchJob by remember { mutableStateOf<Job?>(null) }
    var rankFetchJob by remember { mutableStateOf<Job?>(null) }
    var rankDetailFetchJob by remember { mutableStateOf<Job?>(null) }

    // 首页内容：推荐歌单 + 主视觉歌单里的曲目。
    var homeState by remember { mutableStateOf<HomeUiState>(HomeUiState.Loading) }
    // 歌单详情：当前打开的歌单 id + 状态。
    var playlistId by remember { mutableStateOf("") }
    var playlistState by remember { mutableStateOf<PlaylistUiState>(PlaylistUiState.Loading) }

    // 搜索页状态：query 回显 / 结果（Track）/ 对应 MusicMetadata / 加载态 / 失败原文。
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<Track>>(emptyList()) }
    var searchMetaList by remember { mutableStateOf<List<MusicMetadata>>(emptyList()) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    // 排行榜：榜单列表 / 榜单曲目两段三态（feature/toplist 的 UI 模型）。
    var rankListState by remember { mutableStateOf<ToplistUiState>(ToplistUiState.Loading) }
    var rankDetailId by remember { mutableStateOf<String?>(null) }
    var rankDetailName by remember { mutableStateOf("") }
    var rankDetailState by remember { mutableStateOf<ToplistDetailUiState?>(null) }
    // 上次拉取榜单列表 / 打开榜单详情的平台：同平台进页不重拉（内存记忆）。
    var lastRankListPlatform by remember { mutableStateOf<Platform?>(null) }
    var lastRankDetailPlatform by remember { mutableStateOf<Platform?>(null) }

    // 切平台：立刻按新平台取首页/榜单数据（先缓存秒显再后台刷新），
    // 不 stop / 不重建 PlayerController，正在播的队列照常走（拍板项）。
    LaunchedEffect(platform) {
        homeFetchJob?.cancel()
        playlistFetchJob?.cancel()
        searchFetchJob?.cancel()
        rankFetchJob?.cancel()
        rankDetailFetchJob?.cancel()
        // 旧平台的榜单详情不再适用，回到列表页重新取。
        rankDetailId = null
        rankDetailName = ""
        rankDetailState = null

        // 先缓存后刷新：缓存读取在 IO 线程（冷启动首屏不阻塞主线程），
        // 有缓存立即渲染（哪怕后台还在刷新）；只有「无缓存」才显示加载态。
        launch(Dispatchers.IO) {
            val t0 = System.currentTimeMillis()
            val cached = cache.readRecommend(platform, RECOMMEND_ORDER)
            val cachedTracks = cached?.firstOrNull()?.let {
                cache.readPlaylist(platform, it.id)?.tracks.orEmpty().take(12)
            }
            android.util.Log.i(HomeWire.TAG, "缓存读取 ${System.currentTimeMillis() - t0}ms platform=${platform.id} ${if (cached.isNullOrEmpty()) "无缓存" else "${cached.size} 条"}")
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                if (!cached.isNullOrEmpty()) {
                    val cachedFeatured = cached.first()
                    homeState = HomeUiState.Content(
                        com.vinylla.tv.feature.home.HomeContent(
                            featured = cachedFeatured,
                            playlists = cached,
                            tracks = cachedTracks.orEmpty(),
                        ),
                    )
                } else {
                    homeState = HomeUiState.Loading
                }
            }
        }

        val p = MusicProviders.of(platform)
        if (p == null) {
            homeState = HomeUiState.Error("平台暂未支持")
            rankListState = ToplistUiState.Error("平台暂未支持")
            return@LaunchedEffect
        }
        homeFetchJob = scope.launch {
            val t0 = System.currentTimeMillis()
            val timedOut = kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                // 并发拉取：推荐歌单与首个歌单详情并行，谁先回来先渲染谁（不再串行等）。
                val recommended = async {
                    runCatching { p.recommendPlaylists(order = RECOMMEND_ORDER, page = 1) }
                        .getOrElse { com.vinylla.tv.metadata.model.ProviderResult(null, com.vinylla.tv.metadata.model.MetadataError.Network(it.message ?: "异常")) }
                }.await()
                val playlists = recommended.data
                if (playlists.isNullOrEmpty()) {
                    // 已有缓存就不覆盖成错误页：网络抖动不该让首页白屏；顶部提示由界面按三态渲染。
                    kotlinx.coroutines.withContext(Dispatchers.Main) {
                        val hasCache = cache.readRecommend(platform, RECOMMEND_ORDER)?.isNotEmpty() == true
                        if (!hasCache) {
                            homeState = HomeUiState.Error(recommended.error?.toString() ?: "没有取到推荐歌单")
                        }
                    }
                } else {
                    cache.writeRecommend(platform, RECOMMEND_ORDER, playlists)
                    val featured = playlists.first()
                    // 先渲染歌单列表（不卡在详情上），详情回来再补 tracks。
                    kotlinx.coroutines.withContext(Dispatchers.Main) {
                        homeState = HomeUiState.Content(
                            com.vinylla.tv.feature.home.HomeContent(
                                featured = featured,
                                playlists = playlists,
                                tracks = cache.readPlaylist(platform, featured.id)?.tracks.orEmpty().take(12),
                            ),
                            // 网络刷新覆盖快照：界面保持 Content，不显示骨架。
                            refreshing = true,
                        )
                        android.util.Log.i(HomeWire.TAG, "推荐歌单上屏 ${System.currentTimeMillis() - t0}ms（缓存 or 网络）")
                        // 首帧渲染打点：从 Content 首次设置到组合完成由界面侧组合耗时决定，
                        // 这里记录「数据就绪」时刻，供与 HomeWire 快照读取段对账。
                        android.util.Log.i(HomeWire.TAG, "数据就绪 ${System.currentTimeMillis() - t0}ms")
                    }
                    val detail = async {
                        runCatching { p.playlistDetail(featured.id, page = 1) }
                            .getOrElse { com.vinylla.tv.metadata.model.ProviderResult(null, com.vinylla.tv.metadata.model.MetadataError.Network(it.message ?: "异常")) }
                    }.await()
                    detail.data?.let {
                        cache.writePlaylist(platform, featured.id, it)
                        kotlinx.coroutines.withContext(Dispatchers.Main) {
                            homeState = HomeUiState.Content(
                                com.vinylla.tv.feature.home.HomeContent(
                                    featured = featured,
                                    playlists = playlists,
                                    tracks = it.tracks.take(12),
                                ),
                                refreshing = true,
                            )
                        }
                    }
                }
                Unit
            } == null
            if (timedOut) {
                // 超时：缓存存在就继续用缓存 + 顶部提示由界面渲染；无缓存给错误态。
                val hasCache = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    cache.readRecommend(platform, RECOMMEND_ORDER)?.isNotEmpty() == true
                }
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    if (!hasCache) {
                        homeState = HomeUiState.Error("取数超时（10s），请检查网络后重试")
                    }
                }
                android.util.Log.w(HomeWire.TAG, "首页取数超时 10s hasCache=$hasCache")
            }
            android.util.Log.i(HomeWire.TAG, "首页取数完成 总耗时 ${System.currentTimeMillis() - t0}ms")
        }

        // 排行榜列表也随平台刷新。
        rankFetchJob = scope.launch {
            val res = p.toplists()
            val lists = res.data
            if (lists.isNullOrEmpty()) {
                rankListState = ToplistUiState.Error(res.error?.toString() ?: "没有取到排行榜")
            } else {
                rankListState = ToplistUiState.Content(
                    lists.map { com.vinylla.tv.feature.toplist.ToplistUi(it.id, it.name, it.cover, it.updateInfo) },
                )
                lastRankListPlatform = platform
            }
        }
    }

    // 歌单详情：先读缓存秒显，再后台刷新（缓存 key 带平台维度）。
    LaunchedEffect(playlistId, platform) {
        if (playlistId.isBlank()) return@LaunchedEffect
        playlistFetchJob?.cancel()
        val cached = cache.readPlaylist(platform, playlistId)
        if (cached != null) {
            playlistState = PlaylistUiState.Content(cached)
        } else {
            playlistState = PlaylistUiState.Loading
        }
        val p = MusicProviders.of(platform)
        if (p == null) {
            if (cached == null) playlistState = PlaylistUiState.Error("平台暂未支持")
            return@LaunchedEffect
        }
        playlistFetchJob = scope.launch {
            val res = p.playlistDetail(playlistId, page = 1)
            val detail = res.data
            if (detail == null) {
                if (cached == null) {
                    playlistState = PlaylistUiState.Error(res.error?.toString() ?: "没有取到歌单内容")
                }
                return@launch
            }
            cache.writePlaylist(platform, playlistId, detail)
            playlistState = PlaylistUiState.Content(detail)
        }
    }

    // 排行榜 tab 进入：同平台且已有数据不重拉；换平台或首次进入才取。
    LaunchedEffect(selectedTab, platform) {
        if (selectedTab != TAB_RANK) return@LaunchedEffect
        val content = rankListState as? ToplistUiState.Content
        if (content?.toplists?.isNotEmpty() == true && lastRankListPlatform == platform) return@LaunchedEffect
        val p = MusicProviders.of(platform) ?: return@LaunchedEffect
        rankFetchJob?.cancel()
        rankFetchJob = scope.launch {
            val res = p.toplists()
            val lists = res.data
            if (lists.isNullOrEmpty()) {
                rankListState = ToplistUiState.Error(res.error?.toString() ?: "没有取到排行榜")
            } else {
                rankListState = ToplistUiState.Content(
                    lists.map { com.vinylla.tv.feature.toplist.ToplistUi(it.id, it.name, it.cover, it.updateInfo) },
                )
                lastRankListPlatform = platform
            }
        }
    }

    // 榜单曲目页：进入即拉（同平台同榜单且已有数据不重拉）。
    LaunchedEffect(rankDetailId, platform) {
        val id = rankDetailId ?: return@LaunchedEffect
        val content = rankDetailState as? ToplistDetailUiState.Content
        if (content?.content?.listId == id && lastRankDetailPlatform == platform) return@LaunchedEffect
        val p = MusicProviders.of(platform)
        if (p == null) {
            rankDetailState = ToplistDetailUiState.Error("平台暂未支持")
            return@LaunchedEffect
        }
        rankDetailFetchJob?.cancel()
        rankDetailState = ToplistDetailUiState.Loading
        rankDetailFetchJob = scope.launch {
            val res = p.toplistSongs(id, 1)
            val songs = res.data
            rankDetailState = if (songs.isNullOrEmpty()) {
                ToplistDetailUiState.Error(res.error?.toString() ?: "没有取到榜单曲目")
            } else {
                lastRankDetailPlatform = platform
                ToplistDetailUiState.Content(
                    com.vinylla.tv.feature.toplist.ToplistDetailContent(
                        listId = id,
                        listName = rankDetailName,
                        tracks = songs,
                    ),
                )
            }
        }
    }

    fun runSearch() {
        val q = searchQuery.trim()
        if (q.isEmpty() || searchLoading) return
        val p = MusicProviders.of(platform) ?: run {
            searchError = "平台暂未支持"
            return
        }
        searchLoading = true
        searchError = null
        searchFetchJob?.cancel()
        searchFetchJob = scope.launch {
            val res = p.search(q, 1)
            val metas = res.data?.list.orEmpty()
            searchResults = metas.map { it.toTrack() }
            searchMetaList = metas
            searchLoading = false
            searchError = res.error?.toString()
        }
    }

    fun playSearchTrack(track: Track) {
        val meta = searchMetaList.firstOrNull { it.songmid == track.songmid && it.source == track.source }
        if (meta == null) {
            android.util.Log.w("PlaybackWiring", "搜索结果未找到对应元数据: ${track.songmid}")
            return
        }
        markPlayed(meta, FocusRestore.Origin.SEARCH)
        playMetadata(context, meta, scope) { route = Route.Player }
    }

    // 三处切换都落 PlatformPrefs.select + 同一状态，显示保持同步。
    fun onPlatformChange(id: String) {
        val p = Platform.fromId(id) ?: return
        platformPrefs.select(p)
        platform = p
    }

    when (route) {
        Route.Tabs -> TabsRoot(
            selectedTab = selectedTab,
            homeState = homeState,
            playlistState = playlistState,
            searchQuery = searchQuery,
            searchResults = searchResults,
            searchLoading = searchLoading,
            searchError = searchError,
            rankListState = rankListState,
            rankDetailId = rankDetailId,
            rankDetailState = rankDetailState,            platformId = platform.id,
            onTabSelected = { selectedTab = it },
            onOpenPlayer = { route = Route.Player },
            onPlayTrack = { meta ->
                markPlayed(meta, FocusRestore.Origin.HOME)
                playMetadata(context, meta, scope) { route = Route.Player }
            },
            onOpenPlaylist = { summary ->
                playlistId = summary.id
                selectedTab = TAB_PLAYLIST
            },
            onQueryChange = { searchQuery = it },
            onSubmitSearch = { runSearch() },
            onPlaySearchTrack = { playSearchTrack(it) },
            onPlayAll = { metas ->
                metas.firstOrNull()?.let { markPlayed(it, FocusRestore.Origin.PLAYLIST_DETAIL) }
                playAll(context, metas, scope) { route = Route.Player }
            },
            onPlatformChange = { onPlatformChange(it) },
            onToplistClick = { id ->
                // 榜单名从列表 state 里取（ToplistScreen 只回传 id）。
                rankDetailName = (rankListState as? ToplistUiState.Content)
                    ?.toplists?.firstOrNull { it.id == id }?.name.orEmpty()
                rankDetailId = id
            },
            onPlayAllRank = { _, metas ->
                metas.firstOrNull()?.let { markPlayed(it, FocusRestore.Origin.RANK_DETAIL) }
                playAll(context, metas, scope) { route = Route.Player }
            },
            onBackFromRankDetail = {
                // 诊断（总管 12-16 Bug2 证据链）：详情 BACK 是否真的被调到、状态是否变化。
                if (BuildConfig.DEBUG) {
                    android.util.Log.i(
                        "KeyWire",
                        "rank-back detail->list rankDetailId was=${rankDetailId}",
                    )
                }
                rankDetailId = null
                // v0129f 实证：rankDetailId 清了但画面仍停详情——ToplistScreen 的
                // 渲染分支吃的是 rankDetailState（Loading/Content/Error），它不随
                // rankDetailId 自动清（LaunchedEffect(rankDetailId) 对 null 直接
                // return）。详情→列表必须同清 rankDetailState，否则详情态永远留着。
                rankDetailState = null
            },
            
            focusTrackKey = lastPlayedKey,
            controller = controller,
            libraryState = libraryState,
            librarySelectedId = librarySelectedId,
            onLibrarySelect = { librarySelectedId = it },
            onLibraryCreate = { name ->
                library.create(name)
                LibraryRef.bump()
            },
            onLibraryRename = { id, name ->
                library.rename(id, name)
                LibraryRef.bump()
            },
            onLibraryDelete = { id ->
                library.delete(id)
                if (librarySelectedId == id) librarySelectedId = null
                LibraryRef.bump()
            },
            onLibraryPlayAll = { playlistId ->
                val tracks = library.playlist(playlistId)?.tracks.orEmpty()
                val metas = tracks.map { t ->
                    MusicMetadata(
                        source = t.source, songmid = t.songmid, name = t.name, singer = t.singer,
                        albumName = t.albumName.orEmpty(), img = t.img.orEmpty(),
                    )
                }
                metas.firstOrNull()?.let { markPlayed(it, FocusRestore.Origin.LIBRARY) }
                playAll(context, metas, scope) { route = Route.Player }
            },
            onLibraryTrackClick = { _, trackUi ->
                val meta = MusicMetadata(
                    source = trackUi.source, songmid = trackUi.songmid, name = trackUi.name,
                    singer = trackUi.singer, albumName = trackUi.albumName.orEmpty(),
                )
                markPlayed(meta, FocusRestore.Origin.LIBRARY)
                playMetadata(context, meta, scope) { route = Route.Player }
            },
            onLibraryToggleFavorite = { trackUi ->
                library.toggleFavorite(
                    LibraryStore.LibraryTrack(
                        songmid = trackUi.songmid, source = trackUi.source, name = trackUi.name,
                        singer = trackUi.singer, albumName = trackUi.albumName,
                        img = null, durationSec = null,
                    ),
                )
                LibraryRef.bump()
            },
            onLibraryRemoveTrack = { playlistId, trackUi ->
                library.remove(playlistId, trackUi.songmid, trackUi.source)
                LibraryRef.bump()
            },
            quality = quality,
            onQualityChange = { q ->
                qualityPrefs.select(q)
                quality = q
            },
            onClearAddressCache = {
                com.vinylla.tv.metadata.model.UrlCache.get().clear()
            },
            audioCacheSizeText = audioCacheSizeText,
            cacheLimitBytes = audioCacheLimit,
            onCacheLimitChange = { bytes ->
                AudioCache.setLimitBytes(bytes)
                cacheLimitPrefs.edit().putLong("audio_cache_limit", bytes).apply()
                refreshAudioCache()
            },
            onClearAudioCache = {
                AudioCache.clear()
                AudioCache.purgeDirectory(audioCacheDir)
                audioCacheSizeText = formatBytes(AudioCache.sizeBytes())
                audioCacheLimit = AudioCache.limitBytes()
            },
            lastCheckText = lastCheckText,
            updateState = updateUi,
            onCheckUpdate = {
                scope.launch { mapUpdateState(updateChecker.check(manual = true)) }
            },
            onDismissUpdate = { updateUi = com.vinylla.tv.feature.settings.UpdateUiState() },
            onStartDownload = {
                val info = updateAvailableInfo ?: return@TabsRoot
                scope.launch {
                    mapUpdateState(UpdateState.Downloading(0f))
                    val file = updateChecker.download(info) { frac -> mapUpdateState(UpdateState.Downloading(frac)) }
                    if (file != null) updateReadyApk = file
                }
            },
            onCancelDownload = {
                updateUi = updateUi.copy(downloading = false)
                UpdateInstaller.purgeStale(context)
            },
            onInstallUpdate = {
                updateReadyApk?.let { apk -> UpdateInstaller.install(context, apk) }
            },
        )

        Route.Player -> PlayerScreen(
            onBack = {
                // 焦点恢复：回到发起播放的页面（不是永远回首页），焦点 key 由各页面用
                // lastPlayedKey 匹配（界面的 focusTrackKey 参数）。
                route = Route.Tabs
                selectedTab = FocusRestore.returnTab(playOrigin)
            },
            favoriteSongmids = library.playlists()
                .firstOrNull { it.id == LibraryStore.FAVORITES_ID }
                ?.tracks?.map { it.songmid }?.toSet().orEmpty(),
            onAddFavorite = { track ->
                library.toggleFavorite(
                    LibraryStore.LibraryTrack(
                        songmid = track.songmid, source = track.source, name = track.name,
                        singer = track.singer,
                    ),
                )
                LibraryRef.bump()
            },
            onAddToPlaylist = { track ->
                // 打开「加入播放列表」选择弹层：由下方 ChoosePlaylistDialog 承接。
                addToListTarget = track
            },
            playbackMode = controller.mode.collectAsState().value,
            onCycleMode = {
                val modes = com.vinylla.tv.player.PlaybackMode.entries
                val next = modes[(modes.indexOf(controller.mode.value) + 1) % modes.size]
                controller.setMode(next)
            },
            isFavorite = library.isFavorite(
                controller.state.value.track?.songmid.orEmpty(),
                controller.state.value.track?.source.orEmpty(),
            ).let { liked -> if (controller.state.value.track == null) false else liked },
            onToggleFavorite = {
                controller.state.value.track?.let { t ->
                    library.toggleFavorite(
                        LibraryStore.LibraryTrack(
                            songmid = t.songmid, source = t.source, name = t.name, singer = t.singer,
                        ),
                    )
                    LibraryRef.bump()
                }
            },
        )    }

    // 「加入播放列表」选择弹层：播放页抽屉与播放列表页共用。
    addToListTarget?.let { target ->
        val playlists = library.playlists()
        ChoosePlaylistDialog(
            playlists = playlists.map { it.name },
            favoritesFirst = true,
            onPick = { index ->
                val pl = playlists.getOrNull(index)
                if (pl != null) {
                    library.add(
                        pl.id,
                        LibraryStore.LibraryTrack(
                            songmid = target.songmid, source = target.source,
                            name = target.name, singer = target.singer,
                        ),
                    )
                    LibraryRef.bump()
                }
                addToListTarget = null
            },
            onDismiss = { addToListTarget = null },
        )
    }
}

@Composable
private fun TabsRoot(
    selectedTab: Int,
    homeState: HomeUiState,
    playlistState: PlaylistUiState,
    searchQuery: String,
    searchResults: List<Track>,
    searchLoading: Boolean,
    searchError: String?,
    rankListState: ToplistUiState,
    rankDetailId: String?,
    rankDetailState: ToplistDetailUiState?,
    platformId: String,
    libraryState: com.vinylla.tv.feature.library.LibraryUiState,
    librarySelectedId: String?,
    onLibrarySelect: (String?) -> Unit,
    onLibraryCreate: (String) -> Unit,
    onLibraryRename: (String, String) -> Unit,
    onLibraryDelete: (String) -> Unit,
    onLibraryPlayAll: (String) -> Unit,
    onLibraryTrackClick: (String, com.vinylla.tv.feature.library.LibraryTrackUi) -> Unit,
    onLibraryToggleFavorite: (com.vinylla.tv.feature.library.LibraryTrackUi) -> Unit,
    onLibraryRemoveTrack: (String, com.vinylla.tv.feature.library.LibraryTrackUi) -> Unit,
    onTabSelected: (Int) -> Unit,
    onOpenPlayer: () -> Unit,
    onPlayTrack: (MusicMetadata) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onPlaySearchTrack: (Track) -> Unit,
    onPlayAll: (List<MusicMetadata>) -> Unit,
    onPlatformChange: (String) -> Unit,
    onToplistClick: (String) -> Unit,
    onPlayAllRank: (String, List<MusicMetadata>) -> Unit,
    onBackFromRankDetail: () -> Unit,
    focusTrackKey: String?,
    quality: String,
    onQualityChange: (String) -> Unit,
    onClearAddressCache: () -> Unit,
    audioCacheSizeText: String,
    cacheLimitBytes: Long,
    onCacheLimitChange: (Long) -> Unit,
    onClearAudioCache: () -> Unit,
    lastCheckText: String?,
    updateState: com.vinylla.tv.feature.settings.UpdateUiState,
    onCheckUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallUpdate: () -> Unit,
    controller: PlayerController,
) {
    val context = LocalContext.current
    val playerState by controller.state.collectAsState()
    // 播放模式（底部浮动播放栏第 4 键）：与播放页共用同一个 controller.mode。
    val playbackMode by controller.mode.collectAsState()

    // 每个 Tab 各自一个 requester，切 Tab 后聚焦的是「刚选中的」Tab。
    val tabFocusList = remember { List(tabs.size) { FocusRequester() } }
    // 内容区确定性入口：显式 → / 确定时才把焦点送进内容区首焦点。
    val contentFocus = remember { FocusRequester() }
    val miniPlayerFocus = remember { FocusRequester() }

    // rail ↔ 内容区焦点状态机（纯函数 RailFocusState，规则见其 KDoc）。
    var railFocus by remember { mutableStateOf(RailFocusState.initial(selectedTab)) }
    val focusOnTabs = railFocus.focusOnRail
    // P5：播放条进度采样（≤2Hz）。controller.state 每 tick 推 positionMs，
    // 直接读会拖着底部条每 tick 重组；这里 snapshotFlow+sample(500ms) 只把
    // 进度值喂给播放条，播放页内部仍用全量 state（歌词随行需要逐行精度）。
    var sampledProgress by remember { mutableStateOf(0f) }
    LaunchedEffect(controller) {
        snapshotFlow {
                if (playerState.durationMs > 0) {
                    playerState.positionMs.toFloat() / playerState.durationMs
                } else {
                    0f
                }
            }
            .sample(500)
            .collect { sampledProgress = it }
    }
    // 显式进内容的标记：→ / 确定时置位，LaunchedEffect 消费。
    var pendingEnterContent by remember { mutableStateOf(false) }
    // 双击返回退出：时间戳用 elapsedRealtime（不随重组丢失）。
    var lastBackAt by remember { mutableLongStateOf(0L) }
    var showExitHint by remember { mutableStateOf(false) }

    LaunchedEffect(showExitHint) {
        if (showExitHint) {
            kotlinx.coroutines.delay(2_000L)
            showExitHint = false
        }
    }

    // P6 打点：首屏上屏 = 首页数据首次可用（快照命中即计，不等网络）。
    LaunchedEffect(homeState) {
        if (homeState is HomeUiState.Content) {
            android.util.Log.i("PerfWire", "firstScreen ${android.os.SystemClock.elapsedRealtime()}ms")
        }
    }

    // 事件驱动（0.12.8）：pendingEnterContent 不再限时数帧——由页面 EntryAnchor
    // 拿到焦点后回调 onAnchored 清零；锚点常驻（1dp focusable），Loading/错误/空态
    // 都能挂上。失败日志保留（KeyWire），但「最终放弃」分支退化为兜底告警。
    LaunchedEffect(pendingEnterContent) {
        if (pendingEnterContent) {
            repeat(2) { withFrameNanos { } }
            if (!pendingEnterContent) return@LaunchedEffect
            val ok = runCatching { contentFocus.requestFocus() }.isSuccess
            if (ok) {
                if (BuildConfig.DEBUG) {
                    android.util.Log.i("KeyWire", "enter-content -> ${tabs.getOrNull(selectedTab)?.label ?: selectedTab}")
                }
            } else if (BuildConfig.DEBUG) {
                android.util.Log.w("KeyWire", "enter-content requestFocus failed (first): entry anchor not attached tab=$selectedTab")
                // 锚点常驻，理论上不该失败；失败说明页面级 bug，打日志即可，
                // pending 留给 onAnchored 事件清（下次锚点获得焦点时自然收敛）。
            }
        }
    }

    // 切页后焦点钉在 rail 对应项上：进二级页/加载态若无内容焦点可落，
    // 焦点回落也不再触发任何切页（onItemFocused 只同步事实）。
    LaunchedEffect(selectedTab) {
        val ok = runCatching { tabFocusList[selectedTab].requestFocus() }.isSuccess
        if (!ok && BuildConfig.DEBUG) {
            android.util.Log.w("KeyWire", "rail-focus requestFocus failed: tab=$selectedTab not attached")
        }
    }

    // 内容区 BACK 处理器注册口（总管 12-16 最小方案）：页面进入二级态时设置、
    // 退出时清空；容器 BACK 分支先调它，返回 true 就消费、否则兜底回 rail。
    // 不做成 CompositionLocal（页面在 TabsRoot 的 when 分支里，直接透传 lambda
    // 更简单）——这里用一个可观察的 holder，页面通过 onContentBackChange 回调注册。
    var contentBackHandler by remember { mutableStateOf<(() -> Boolean)?>(null) }

    // 切页/详情态变化时清空注册（防止上一页的处理器残留到下一页）。
    LaunchedEffect(selectedTab, rankDetailId) { contentBackHandler = null }

    // 当前 tab 的实时值：TabsRoot 的 selectedTab 是参数快照，离页后的迟到回调
    // （DisposableEffect 清理）捕获到的是旧值，不能拿它判定回调是否仍属当前页。
    val liveSelectedTab by rememberUpdatedState(selectedTab)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    // 返回键三级退（总管 12-16 终版）：
                    // ① 内容区二级态（如榜单详情）→ 页面注册的处理器消费（详情→列表）；
                    // ② 内容区无二级态 → 兜底回 rail（backToRail 幂等）；
                    // ③ rail 上 → 双击退出。
                    // 背景：页面级 onPreviewKeyEvent 在某些焦点路径上不触发
                    // （v0129 KeyWire 实证：放行 false 后无人消费、直落 Activity
                    // finish），所以逐级退必须由容器触达，不依赖页面 Column。
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                        // 诊断（总管 12-16 三级退）：钉死 BACK 到达时 focusOnRail 与
                        // handler 的真实值——v0129d 里详情 BACK 无 rank-back 日志、
                        // 画面不动，疑 focusOnRail 在详情态为 true 走了双击分支。
                        if (BuildConfig.DEBUG) {
                            android.util.Log.i(
                                "KeyWire",
                                "back received railOnRail=${railFocus.focusOnRail} handler=${contentBackHandler != null} tab=$selectedTab detail=${rankDetailId != null}",
                            )
                        }
                        // 三级退分级（总管 12-16 终版）：**handler 优先于 focusOnRail**——
                        // v0129e 实证：详情态 railOnRail=true（进详情时 rail 项仍持焦点、
                        // onItemFocused 把状态翻回 true），若先判 focusOnRail 会走双击
                        // 退出分支，详情→列表永远轮不到。有页面注册的二级态处理器就先问它。
                        val handler = contentBackHandler
                        if (handler != null && runCatching { handler() }.getOrDefault(false)) {
                            true
                        } else if (railFocus.focusOnRail) {
                            // rail 根层：双击窗口内才退出；否则只提示，事件吃掉。
                            val now = android.os.SystemClock.elapsedRealtime()
                            when (ExitBackPress.maybeExit(now, lastBackAt)) {
                                ExitBackPressResult.EXIT -> (context as? android.app.Activity)?.exitApp()
                                ExitBackPressResult.SHOW_HINT -> {
                                    lastBackAt = now
                                    showExitHint = true
                                }
                            }
                            true
                        } else {
                            // 内容区无二级态：兜底回 rail 当前项（不切页）。
                            railFocus = railFocus.backToRail()
                            if (BuildConfig.DEBUG) {
                                android.util.Log.i(
                                    "KeyWire",
                                    "back content fallback tab=$selectedTab -> rail idx=${railFocus.selectedIndex}",
                                )
                            }
                            val ok = runCatching {
                                tabFocusList[railFocus.selectedIndex].requestFocus()
                            }.isSuccess
                            if (BuildConfig.DEBUG && !ok) {
                                android.util.Log.w(
                                    "KeyWire",
                                    "back content fallback requestFocus FAILED idx=${railFocus.selectedIndex}",
                                )
                            }
                            true
                        }
                    } else {
                        false
                    }
                },
        ) {
            // slim top bar：右侧「搜索提示 chip + 状态 chip」。
            // 左上角品牌只保留 rail 里的 VinyllaBrandHeader（带 logo），顶栏不再重复 VINYLLA TV 字标。
            // 安全边：左右 24dp、顶部 24dp（稿 px-margin/py-margin）。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = GlassTokens.SafeMargin,
                        vertical = GlassTokens.SpaceS,
                    )
                    .padding(top = GlassTokens.SpaceL),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            ) {
                Spacer(modifier = Modifier.weight(1f))
                // 搜索提示 chip：点击切到搜索页（走 VinyllaFilterChip 组件口径，形状/描边/焦点一致）。
                com.vinylla.tv.designsystem.VinyllaFilterChip(
                    label = "按搜索键查找音乐",
                    selected = false,
                    onClick = { onTabSelected(TAB_SEARCH); pendingEnterContent = true },
                )
                // 状态 chip：播放中显示「正在播放」，否则「Hi-Fi 已连接」。
                val playingNow = playerState.track != null && playerState.isPlaying
                Box(
                    modifier = Modifier
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(GlassTokens.RadiusPill))
                        .background(if (playingNow) GlassTokens.SurfaceL3 else GlassTokens.SurfaceL1)
                        .padding(horizontal = GlassTokens.SpaceL, vertical = GlassTokens.SpaceS),
                ) {
                    Text(
                        text = if (playingNow) "正在播放" else "Hi-Fi 已连接",
                        color = GlassTokens.InkMuted,
                        style = GlassTokens.TypeCaption,
                    )
                }
            }

            // 左 rail + 内容区 + 底部常驻播放条。
            Column(modifier = Modifier.fillMaxSize()) {
                // rail+内容行：weight(1f) 吃掉顶栏与底条之间的全部高度。
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                // perf: debug counter
                SideEffect { PerfCounters.bump(PerfCounters.Counter.RAIL) }
                M3NavigationRail(
                    items = tabs.map { it.label },
                    selectedIndex = selectedTab,
                    // 稿：六项 Material 图标（home/music_note/queue_music/leaderboard/search/settings）。
                    itemIcons = listOf(
                        com.vinylla.tv.designsystem.VinyllaIcons.Home,
                        com.vinylla.tv.designsystem.VinyllaIcons.QueueMusic,
                        com.vinylla.tv.designsystem.VinyllaIcons.MusicNote,
                        com.vinylla.tv.designsystem.VinyllaIcons.Leaderboard,
                        com.vinylla.tv.designsystem.VinyllaIcons.Search,
                        com.vinylla.tv.designsystem.VinyllaIcons.Settings,
                    ),
                    // rail ↑↓ = 显式按键才切页（RailFocusState.onRailMove），焦点由系统自然移动；
                    // 落焦点（含页面切换后的焦点回落）只同步状态机、不改 selectedTab——
                    // P0：原「焦点即切换」让进详情页后焦点回落 rail 把页弹回首页。
                    // → 或确定 = 进内容区（显式 pendingEnterContent）；← 回 rail 走页面侧回调。
                    onSelected = { index ->
                        // 确定键语义（总管 12-14 细分）：非当前项 = 只切页（用户还在选页，
                        // 不进内容）；当前项 = 进内容（与 → 等价）。判定只看 index==selectedTab。
                        if (index == selectedTab) {
                            railFocus = railFocus.onEnterContent()
                            pendingEnterContent = true
                        } else {
                            onTabSelected(index)
                            railFocus = railFocus.copy(
                                selectedIndex = index,
                                lastRailIndex = index,
                                focusOnRail = true,
                            )
                        }
                    },
                    onRailMove = { delta ->
                        val next = (railFocus.selectedIndex + delta).coerceIn(0, tabs.size - 1)
                        if (next != railFocus.selectedIndex) {
                            railFocus = railFocus.onRailMove(delta, tabs.size)
                            onTabSelected(next)
                        }
                    },
                    onMoveToContent = {
                        railFocus = railFocus.onEnterContent()
                        pendingEnterContent = true
                    },
                    itemFocusRequesters = tabFocusList,
                    onItemFocused = { index ->
                        // 只同步焦点事实，绝不写 selectedTab（内容区焦点回流不改页）；
                        // index=-1（rail 容器整体失焦）→ focusOnRail=false，
                        // 否则进内容后 BACK 的「focusOnRail 为 false 才回 rail」判断永远不成立。
                        railFocus = if (index >= 0) {
                            railFocus.copy(selectedIndex = index, lastRailIndex = index, focusOnRail = true)
                        } else {
                            railFocus.copy(focusOnRail = false)
                        }
                    },
                    header = { com.vinylla.tv.designsystem.VinyllaBrandHeader() },
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        // 安全边：内容区右 24dp（左缘由 rail 右侧起算）；底部距底条 16dp。
                        .padding(
                            end = GlassTokens.SafeMargin,
                            bottom = GlassTokens.SpaceL,
                        ),
                ) {
                    when (selectedTab) {
                        TAB_HOME -> HomeScreen(
                            state = homeState,
                            entryFocus = contentFocus,
                            onAnchored = { pendingEnterContent = false },
                            // 契约第 1 条：锚点转交只在容器显式进入内容时发生（rail 切页不转交）。
                            canEnterContent = { pendingEnterContent },
                            // Bug1 兜底：锚点不该拿焦点却拿了（rail 切页时序差）→ 焦点还回 rail。
                            onRejectTransfer = { runCatching { tabFocusList[selectedTab].requestFocus() } },
                            // 出口契约：chip 行按 ← 回 rail 当前项（不触发切页）。
                            onReturnToRail = {
                                railFocus = railFocus.backToRail()
                                runCatching { tabFocusList[railFocus.selectedIndex].requestFocus() }
                            },
                            onPlayTrack = onPlayTrack,
                            onOpenPlaylist = onOpenPlaylist,
                            onOpenSearch = { onTabSelected(TAB_SEARCH); pendingEnterContent = true },
                            platformId = platformId,
                            onPlatformChange = onPlatformChange,
                        )

                        TAB_LIBRARY -> LibraryScreen(
                            state = libraryState,
                            // 出口契约：左栏顶行按 ↑ 回 rail 当前项（不触发切页）。
                            onReturnToRail = {
                                railFocus = railFocus.backToRail()
                                runCatching { tabFocusList[railFocus.selectedIndex].requestFocus() }
                            },
                            onSelectPlaylist = onLibrarySelect,
                            onCreatePlaylist = onLibraryCreate,
                            onRenamePlaylist = onLibraryRename,
                            onDeletePlaylist = onLibraryDelete,
                            onPlayAll = onLibraryPlayAll,
                            onTrackClick = { trackUi -> onLibraryTrackClick(librarySelectedId.orEmpty(), trackUi) },
                            onToggleFavorite = onLibraryToggleFavorite,
                            onRemoveTrack = onLibraryRemoveTrack,
                            // BACK 语义（总管 12-16）：内容区任意位置 BACK 回 rail 当前项。
                            onBack = {
                                railFocus = railFocus.backToRail()
                                runCatching { tabFocusList[railFocus.selectedIndex].requestFocus() }
                            },
                            entryFocus = contentFocus,
                            onAnchored = { pendingEnterContent = false },
                            canEnterContent = { pendingEnterContent },
                            onRejectTransfer = { runCatching { tabFocusList[selectedTab].requestFocus() } },
                            
                        )

                        TAB_PLAYLIST -> PlaylistDetailScreen(
                            state = playlistState,
                            entryFocus = contentFocus,
                            onAnchored = { pendingEnterContent = false },
                            canEnterContent = { pendingEnterContent },
                            onRejectTransfer = { runCatching { tabFocusList[selectedTab].requestFocus() } },
                            onPlayAllClick = onPlayAll,
                            onTrackClick = onPlayTrack,
                            // 出口契约：歌单内容区按 BACK 回 rail 当前项（不触发切页）。
                            onReturnToRail = {
                                railFocus = railFocus.backToRail()
                                runCatching { tabFocusList[railFocus.selectedIndex].requestFocus() }
                            },
                        )

                        TAB_RANK -> ToplistScreen(
                            listState = rankListState,
                            detailState = rankDetailState,
                            platformId = platformId,
                            onToplistClick = onToplistClick,
                            onPlayAll = onPlayAllRank,
                            onTrackClick = onPlayTrack,
                            // 榜单页 BACK 分级（总管 12-16 Bug2）：详情态 → 回列表
                            // （rankDetailId 置 null，页面随 state 撤详情）；列表态
                            onBack = onBackFromRankDetail,
                            // 三级退注册（总管 12-16）：ToplistScreen 在详情态变化时回调
                            // （SideEffect，detailState null↔非 null 各一次）；详情态 →
                            // 注册「详情→列表」处理器，容器 BACK 分支先调它（页面级
                            // onPreviewKeyEvent 在某些焦点路径不触发，v0129 实证）。
                            onContentBackChange = { inDetail ->
                                contentBackHandler = if (inDetail && selectedTab == TAB_RANK) {
                                    {
                                        android.util.Log.i(
                                            "KeyWire",
                                            "rank-back detail->list rankDetailId was=$rankDetailId",
                                        )
                                        onBackFromRankDetail()
                                        true
                                    }
                                } else {
                                    null
                                }
                            },
                            // 网格出口契约：首行 ↑ / 首列 ← 回 rail 当前项（不触发切页）。
                            onReturnToRail = {
                                railFocus = railFocus.backToRail()
                                runCatching { tabFocusList[railFocus.selectedIndex].requestFocus() }
                            },
                            entryFocus = contentFocus,
                            onAnchored = { pendingEnterContent = false },
                            canEnterContent = { pendingEnterContent },
                            onRejectTransfer = { runCatching { tabFocusList[selectedTab].requestFocus() } },
                            
                        )

                        TAB_SEARCH -> SearchScreen(
                            query = searchQuery,
                            results = searchResults,
                            isLoading = searchLoading,
                            errorMessage = searchError,
                            onQueryChange = onQueryChange,
                            onSubmit = onSubmitSearch,
                            onPlay = onPlaySearchTrack,
                            // BACK 语义（总管 12-16）：搜索框 BACK = 离开本页回 rail。
                            onBack = {
                                railFocus = railFocus.backToRail()
                                runCatching { tabFocusList[railFocus.selectedIndex].requestFocus() }
                            },
                            platformId = platformId,
                            onPlatformChange = onPlatformChange,
                            platforms = MusicProviders.items().map {
                                com.vinylla.tv.feature.search.PlatformOption(
                                    id = it.platform.id,
                                    label = it.platform.displayName,
                                    enabled = it.platform.supported,
                                    badge = if (it.platform.supported) null else "即将支持",
                                )
                            },
                            entryFocus = contentFocus,
                            onAnchored = { pendingEnterContent = false },
                            canEnterContent = { pendingEnterContent },
                            onRejectTransfer = { runCatching { tabFocusList[selectedTab].requestFocus() } },
                            onFocusPlayerBar = { runCatching { miniPlayerFocus.requestFocus() } },
                            // BACK 二级态注册（总管 12-16）：搜索页在键盘/结果列表时
                            // 上送「焦点回搜索框」handler，回到搜索框或离页时上送 null。
                            // 与榜单详情共用 contentBackHandler：只有搜索页仍是当前 tab
                            // 才写入（含清空），防止离页迟到清理抹掉别的页的处理器。
                            onContentBackHandlerChange = { h ->
                                contentBackHandler = assignContentBackHandler(
                                    current = contentBackHandler,
                                    registeringTab = TAB_SEARCH,
                                    activeTab = liveSelectedTab,
                                    incoming = h,
                                )
                            },
                        )

                        TAB_SETTINGS -> SettingsScreen(
                            entryFocus = contentFocus,
                            onAnchored = { pendingEnterContent = false },
                            canEnterContent = { pendingEnterContent },
                            onRejectTransfer = { runCatching { tabFocusList[selectedTab].requestFocus() } },
                            // BACK 语义（总管 12-16）：设置页 BACK 回 rail 当前项。
                            onBack = {
                                railFocus = railFocus.backToRail()
                                runCatching { tabFocusList[railFocus.selectedIndex].requestFocus() }
                            },
                            platformId = platformId,
                            onPlatformChange = onPlatformChange,
                            onOpenLibrary = { onTabSelected(TAB_LIBRARY); pendingEnterContent = true },
                            quality = quality,
                            onQualityChange = onQualityChange,
                            onClearAddressCache = onClearAddressCache,
                            audioCacheSizeText = audioCacheSizeText,
                            cacheLimitBytes = cacheLimitBytes,
                            onCacheLimitChange = onCacheLimitChange,
                            onClearAudioCache = onClearAudioCache,
                            appVersionName = BuildConfig.VERSION_NAME,
                            appVersionCode = BuildConfig.VERSION_CODE.toLong(),
                            availablePlatformCount = Platform.entries.size,
                            lastCheckText = lastCheckText,
                            updateState = updateState,
                            onCheckUpdate = onCheckUpdate,
                            onShowUpdate = {
                                // 打开更新弹层：无可用更新时先触发一次检查，有则弹 Available。
                                if (updateState.availableVersion != null) {
                                    updateState.copy() // 已有状态直接显示（dialogVisible 已 true）
                                } else {
                                    onCheckUpdate()
                                }
                            },
                            onDismissUpdate = onDismissUpdate,
                            onStartDownload = onStartDownload,
                            onCancelDownload = onCancelDownload,
                            onInstallUpdate = onInstallUpdate,
                        )
                    }
                }
                }
                // 浏览页底部播放栏（12-16 新版）：居中浮动圆角胶囊，距 rail 右缘 12dp、
                // 屏幕右缘 12dp、底 12dp（稿 settings-v4.html footer: left-[304px] right-6 bottom-6）。
                // 播放页（Route.Player）渲染 PlayerScreen，不渲染本组件 → 播放页不显示。
                // perf: debug counter
                SideEffect { PerfCounters.bump(PerfCounters.Counter.BAR) }
                M3NowPlayingBar(
                    modifier = Modifier.padding(
                        start = com.vinylla.tv.designsystem.VinyllaRailSpec.Width +
                            com.vinylla.tv.designsystem.NowPlayingBarSpec.SIDE_INSET,
                        end = com.vinylla.tv.designsystem.NowPlayingBarSpec.SIDE_INSET,
                        bottom = com.vinylla.tv.designsystem.NowPlayingBarSpec.BOTTOM_INSET,
                    ),
                    title = playerState.track?.name.orEmpty(),
                    artist = playerState.track?.singer.orEmpty(),
                    positionText = formatDuration(playerState.positionMs / 1000),
                    durationText = formatDuration(playerState.durationMs / 1000),
                    isPlaying = playerState.isPlaying,
                    coverUrl = playerState.track?.img,
                    // P5：播放条进度 ≤2Hz——playerState 每 tick 都变会拖着整条重组，
                    // 这里对「进度三元组」单独采样 500ms，条内三键/文字只在采样值变化时重组。
                    progress = sampledProgress,
                    isLoading = playerState.state == com.vinylla.tv.player.model.PlaybackState.Loading ||
                        playerState.state == com.vinylla.tv.player.model.PlaybackState.Buffering,
                    onOpenPlayer = onOpenPlayer,
                    onSkipPrevious = { controller.skipPrevious() },
                    onTogglePlay = { controller.togglePlay() },
                    onSkipNext = { controller.skipNext() },
                    playPauseFocus = miniPlayerFocus,
                    // 稿 footer 第 4 键（repeat）：按当前模式换图标，确定键轮换模式（与播放页同源）。
                    modeIcon = when (playbackMode) {
                        com.vinylla.tv.player.PlaybackMode.LIST_LOOP -> com.vinylla.tv.designsystem.VinyllaIcons.Repeat
                        com.vinylla.tv.player.PlaybackMode.SINGLE_LOOP -> com.vinylla.tv.designsystem.VinyllaIcons.RepeatOne
                        com.vinylla.tv.player.PlaybackMode.SEQUENTIAL -> com.vinylla.tv.designsystem.VinyllaIcons.Sequential
                        com.vinylla.tv.player.PlaybackMode.SHUFFLE -> com.vinylla.tv.designsystem.VinyllaIcons.Shuffle
                    },
                    modeContentDescription = "播放模式：" + when (playbackMode) {
                        com.vinylla.tv.player.PlaybackMode.LIST_LOOP -> "列表循环"
                        com.vinylla.tv.player.PlaybackMode.SINGLE_LOOP -> "单曲循环"
                        com.vinylla.tv.player.PlaybackMode.SEQUENTIAL -> "顺序播放"
                        com.vinylla.tv.player.PlaybackMode.SHUFFLE -> "随机播放"
                    },
                    onCycleMode = {
                        val modes = com.vinylla.tv.player.PlaybackMode.entries
                        val next = modes[(modes.indexOf(controller.mode.value) + 1) % modes.size]
                        controller.setMode(next)
                    },
                )
                // 双击返回退出提示：底部播放条上方居中，2 秒自动消失（LaunchedEffect）。
                // 独立最小实现（Caption + 实色底 + 圆角），不复用已删调用点的 GlassRemoteHint。
                if (showExitHint) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 88.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(GlassTokens.RadiusPill))
                                .background(GlassTokens.SurfaceL2)
                                .border(
                                    androidx.compose.foundation.BorderStroke(GlassTokens.StrokeWidth, GlassTokens.StrokeColor),
                                    androidx.compose.foundation.shape.RoundedCornerShape(GlassTokens.RadiusPill),
                                )
                                .padding(horizontal = GlassTokens.SpaceL, vertical = GlassTokens.SpaceM),
                        ) {
                            androidx.tv.material3.Text(
                                text = "再按一次返回退出",
                                color = GlassTokens.InkMuted,
                                style = GlassTokens.TypeCaption,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** rail 根层双击返回：真正退出 App（在容器层做，不散在页面里）。 */
private fun android.app.Activity.exitApp() {
    finish()
}
/** 轻量路由：Tabs 是首页容器；播放页为全屏页，返回回 Tab 首页。 */
private sealed interface Route {
    data object Tabs : Route
    data object Player : Route
}

/** 字节数 → 可读文本（B/MB/GB，一位小数去尾零）。 */
internal fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "%.1f GB".format(bytes / 1024f / 1024 / 1024)
    bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / 1024f / 1024)
    bytes > 0 -> "$bytes B"
    else -> "0 MB"
}

/**
 * 容器 `contentBackHandler` 的分派口径（搜索页与榜单详情共用同一格）：
 * 只有注册方仍是当前 tab 时才写入（含上送 null 清空）；其它 tab 的迟到回调
 * （如离页 DisposableEffect 清理）一律忽略，不能抹掉新页刚注册的处理器。
 */
internal fun assignContentBackHandler(
    current: (() -> Boolean)?,
    registeringTab: Int,
    activeTab: Int,
    incoming: (() -> Boolean)?,
): (() -> Boolean)? = if (registeringTab == activeTab) incoming else current

/**
 * 「加入播放列表」选择弹层：列出全部播放列表（收藏固定第一），点选加入。
 * app 层极简实现（复用 feature 侧的弹层样式不是本页职责，聚焦逻辑后续并入界面线）。
 */
@Composable
private fun ChoosePlaylistDialog(
    playlists: List<String>,
    favoritesFirst: Boolean,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        androidx.tv.material3.Surface(
            modifier = Modifier.padding(GlassTokens.SpaceL),
        ) {
            Column(modifier = Modifier.padding(GlassTokens.SpaceL)) {
                androidx.tv.material3.Text("加入播放列表", style = androidx.tv.material3.MaterialTheme.typography.titleMedium)
                androidx.compose.foundation.layout.Spacer(
                    modifier = Modifier.padding(GlassTokens.SpaceS),
                )
                androidx.compose.foundation.lazy.LazyColumn {
                    items(playlists.size) { i ->
                        androidx.tv.material3.Text(
                            text = playlists[i],
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = { onPick(i) })
                                .padding(GlassTokens.SpaceM),
                        )
                        androidx.compose.foundation.layout.Spacer(
                            modifier = Modifier.padding(GlassTokens.SpaceS),
                        )
                    }
                }
            }
        }
    }
}
