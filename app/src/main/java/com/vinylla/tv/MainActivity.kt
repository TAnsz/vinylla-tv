package com.vinylla.tv

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import com.vinylla.tv.designsystem.AuroraBackground
import com.vinylla.tv.designsystem.GlassMiniPlayer
import com.vinylla.tv.designsystem.GlassRemoteHint
import com.vinylla.tv.designsystem.GlassTabItem
import com.vinylla.tv.designsystem.GlassTokens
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
import com.vinylla.tv.metadata.MusicProvider
import com.vinylla.tv.metadata.cache.MetadataCache
import com.vinylla.tv.metadata.kw.KwProvider
import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.PlaybackResolver
import com.vinylla.tv.metadata.model.PlaylistSummary
import com.vinylla.tv.metadata.model.toTrack
import com.vinylla.tv.player.PlayerController
import com.vinylla.tv.player.model.Track
import com.vinylla.tv.player.model.withMedia
import com.vinylla.tv.ui.theme.VinyllaTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 应用入口：玻璃档位全局注入一次，页面切换用轻量 route 状态（sealed interface + when）。
 * 仓库构建配置里没有 navigation-compose 依赖，故先不引 NavHost；
 * 后续若引入，只需把 AppRoot 内部替换掉，页面回调签名不变。
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            VinyllaTheme {
                // 全局玻璃档位：按机型能力一次决定，只降不升，全程沿用。
                val glassPolicy = rememberGlassQualityPolicy(this)
                CompositionLocalProvider(LocalGlassQualityPolicy provides glassPolicy) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        AuroraBackground {
                            AppRoot()
                        }
                    }
                }
            }
        }
    }
}

/** 顶部 Tab 下标：与 [tabs] 顺序一致。 */
private const val TAB_HOME = 0
private const val TAB_SEARCH = 1
private const val TAB_PLAYLIST = 2
private const val TAB_SETTINGS = 3
private val tabs = listOf(
    GlassTabItem("首页"),
    GlassTabItem("搜索"),
    GlassTabItem("歌单"),
    GlassTabItem("设置"),
)

/**
 * 点歌接线（全应用唯一入口）：
 * MusicMetadata → toTrack() → resolvePlayback(meta) → PlayableMedia
 * → track.withMedia(url, headers, quality) → PlayerController.play。
 * 取址只有 resolvePlayback 一处，app 层不直连 SourceManager。
 */
private fun playMetadata(
    context: Context,
    meta: MusicMetadata,
    scope: CoroutineScope,
    onReady: () -> Unit,
) {
    val track = meta.toTrack()
    scope.launch {
        val resolved = PlaybackResolver.get(context).resolvePlayback(meta)
        val media = resolved.data
        if (media != null) {
            android.util.Log.d("PLAYDBG", "MainActivity.playMetadata resolvePlayback 成功, track=${track.name}, url=${media.url}")
            PlayerController.get(context).play(
                track.withMedia(url = media.url, headers = media.headers, quality = media.quality)
            )
        } else {
            // 失败原文同时写进 PlayerController.state.error，播放页 collect 后原样显示。
            android.util.Log.w("PlaybackWiring", "resolvePlayback 失败: ${resolved.error}")
            PlayerController.get(context).reportError(resolved.error.toString())
        }
        onReady()
    }
}

/** 把整张歌单塞进队列并从第一首开始播。 */
private fun playAll(
    context: Context,
    metas: List<MusicMetadata>,
    scope: CoroutineScope,
    onReady: () -> Unit,
) {
    if (metas.isEmpty()) return
    val first = metas.first()
    scope.launch {
        val resolved = PlaybackResolver.get(context).resolvePlayback(first)
        val media = resolved.data
        if (media == null) {
            android.util.Log.w("PlaybackWiring", "播放全部取址失败: ${resolved.error}")
            PlayerController.get(context).reportError(resolved.error.toString())
            onReady()
            return@launch
        }
        // 队列先放第一首（已取址），其余曲目在播放页点播时再逐首取址。
        android.util.Log.d("PLAYDBG", "MainActivity.playAll resolvePlayback 成功, first=${first.name}, url=${media.url}")
        PlayerController.get(context).play(
            first.toTrack().withMedia(url = media.url, headers = media.headers, quality = media.quality)
        )
        onReady()
    }
}

private val provider: MusicProvider = KwProvider()

/** 首页推荐歌单的排序口径，缓存 key 的一部分。 */
private const val RECOMMEND_ORDER = "hot"

@Composable
private fun AppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cache = remember { MetadataCache.get(context) }

    var route by remember { mutableStateOf<Route>(Route.Tabs) }
    var selectedTab by remember { mutableIntStateOf(TAB_HOME) }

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

    // 首页：先读磁盘缓存秒显，再后台静默刷新。
    LaunchedEffect(Unit) {
        val cached = cache.readRecommend(RECOMMEND_ORDER)
        if (!cached.isNullOrEmpty()) {
            val cachedFeatured = cached.first()
            homeState = HomeUiState.Content(
                com.vinylla.tv.feature.home.HomeContent(
                    featured = cachedFeatured,
                    playlists = cached,
                    tracks = cache.readPlaylist(cachedFeatured.id)?.tracks.orEmpty().take(12),
                )
            )
        }

        val recommended = provider.recommendPlaylists(order = RECOMMEND_ORDER, page = 1)
        val playlists = recommended.data
        if (playlists.isNullOrEmpty()) {
            // 已有缓存就不覆盖成错误页：网络抖动不该让首页白屏。
            if (cached.isNullOrEmpty()) {
                homeState = HomeUiState.Error(recommended.error?.toString() ?: "没有取到推荐歌单")
            }
            return@LaunchedEffect
        }
        cache.writeRecommend(RECOMMEND_ORDER, playlists)
        val featured = playlists.first()
        val detail = provider.playlistDetail(featured.id, page = 1)
        detail.data?.let { cache.writePlaylist(featured.id, it) }
        homeState = HomeUiState.Content(
            com.vinylla.tv.feature.home.HomeContent(
                featured = featured,
                playlists = playlists,
                tracks = detail.data?.tracks.orEmpty().take(12),
            )
        )
    }

    // 歌单详情：先读缓存秒显，再后台刷新。
    LaunchedEffect(playlistId) {
        if (playlistId.isBlank()) return@LaunchedEffect
        val cached = cache.readPlaylist(playlistId)
        if (cached != null) {
            playlistState = PlaylistUiState.Content(cached)
        } else {
            playlistState = PlaylistUiState.Loading
        }

        val res = provider.playlistDetail(playlistId, page = 1)
        val detail = res.data
        if (detail == null) {
            // 已有缓存就不覆盖成错误页。
            if (cached == null) {
                playlistState = PlaylistUiState.Error(res.error?.toString() ?: "没有取到歌单内容")
            }
            return@LaunchedEffect
        }
        cache.writePlaylist(playlistId, detail)
        playlistState = PlaylistUiState.Content(detail)
    }

    fun runSearch() {
        val q = searchQuery.trim()
        if (q.isEmpty() || searchLoading) return
        searchLoading = true
        searchError = null
        scope.launch {
            val res = provider.search(q, 1)
            val metas = res.data?.list.orEmpty()
            searchResults = metas.map { it.toTrack() }
            searchMetaList = metas
            searchLoading = false
            // 失败原文原样透出，不改写不翻译。
            searchError = res.error?.toString()
        }
    }

    fun playSearchTrack(track: Track) {
        val meta = searchMetaList.firstOrNull { it.songmid == track.songmid && it.source == track.source }
        if (meta == null) {
            android.util.Log.w("PlaybackWiring", "搜索结果未找到对应元数据: ${track.songmid}")
            return
        }
        playMetadata(context, meta, scope) { route = Route.Player }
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
            onTabSelected = { selectedTab = it },
            onOpenPlayer = { route = Route.Player },
            onPlayTrack = { meta -> playMetadata(context, meta, scope) { route = Route.Player } },
            onOpenPlaylist = { summary ->
                playlistId = summary.id
                selectedTab = TAB_PLAYLIST
            },
            onQueryChange = { searchQuery = it },
            onSubmitSearch = { runSearch() },
            onPlaySearchTrack = { playSearchTrack(it) },
            onPlayAll = { metas -> playAll(context, metas, scope) { route = Route.Player } },
        )

        Route.Player -> PlayerScreen(onBack = { route = Route.Tabs })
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
    onTabSelected: (Int) -> Unit,
    onOpenPlayer: () -> Unit,
    onPlayTrack: (MusicMetadata) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onPlaySearchTrack: (Track) -> Unit,
    onPlayAll: (List<MusicMetadata>) -> Unit,
) {
    val context = LocalContext.current
    val controller = remember { PlayerController.get(context) }
    val playerState by controller.state.collectAsState()

    // 每个 Tab 各自一个 requester，切 Tab 后聚焦的是「刚选中的」Tab。
    val tabFocusList = remember { List(tabs.size) { FocusRequester() } }
    // 内容区确定性入口：Tab 行按 Down 时把焦点送进内容区首个可聚焦控件。
    val contentFocus = remember { FocusRequester() }
    val miniPlayerFocus = remember { FocusRequester() }
    // 焦点是否在顶部 Tab 行上：决定返回键是「退到 Tab」还是「退出应用」。
    var focusOnTabs by remember { mutableStateOf(false) }
    // 左右键切 Tab 时焦点要留在 Tab 行上；页面自身会抢初始焦点，
    // 切换后把焦点要回来（等两帧，让页面侧的 LaunchedEffect 先跑完）。
    var keepFocusOnTabs by remember { mutableStateOf(false) }

    LaunchedEffect(selectedTab) {
        if (keepFocusOnTabs) {
            repeat(2) { withFrameNanos { } }
            if (keepFocusOnTabs) {
                runCatching { tabFocusList[selectedTab].requestFocus() }
                keepFocusOnTabs = false
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    // 返回键逐级退出：内容区 → Tab 行 → 退出应用。
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Back && !focusOnTabs) {
                        runCatching { tabFocusList[selectedTab].requestFocus() }
                        true
                    } else {
                        false
                    }
                },
        ) {
            VinyllaTopBar(
                tabs = tabs,
                selectedIndex = selectedTab,
                tabFocusRequesters = tabFocusList,
                onTabSelected = { onTabSelected(it); keepFocusOnTabs = true },
                onFocusOnTabsChange = { focusOnTabs = it },
                onEnterContent = { runCatching { contentFocus.requestFocus() } },
                onMoveToMiniPlayer = { runCatching { miniPlayerFocus.requestFocus() } },
                miniPlayer = {
                    GlassMiniPlayer(
                        title = playerState.track?.name?.takeIf { it.isNotBlank() } ?: "未在播放",
                        artist = playerState.track?.singer.orEmpty(),
                        positionText = formatDuration(playerState.positionMs / 1000),
                        durationText = formatDuration(playerState.durationMs / 1000),
                        isPlaying = playerState.isPlaying,
                        coverUrl = playerState.track?.img,
                        focusRequester = miniPlayerFocus,
                        onClick = onOpenPlayer,
                    )
                },
            )
            Box(modifier = Modifier.fillMaxSize()) {
                when (selectedTab) {
                    TAB_HOME -> HomeScreen(
                        state = homeState,
                        entryFocus = contentFocus,
                        onPlayTrack = onPlayTrack,
                        onOpenPlaylist = onOpenPlaylist,
                        onOpenSearch = { onTabSelected(TAB_SEARCH); keepFocusOnTabs = true },
                    )

                    TAB_SEARCH -> SearchScreen(
                        query = searchQuery,
                        results = searchResults,
                        isLoading = searchLoading,
                        errorMessage = searchError,
                        onQueryChange = onQueryChange,
                        onSubmit = onSubmitSearch,
                        onPlay = onPlaySearchTrack,
                        onBack = { runCatching { tabFocusList[selectedTab].requestFocus() } },
                    )

                    TAB_PLAYLIST -> PlaylistDetailScreen(
                        state = playlistState,
                        entryFocus = contentFocus,
                        onPlayAllClick = onPlayAll,
                        onTrackClick = onPlayTrack,
                    )

                    TAB_SETTINGS -> SettingsScreen(
                        entryFocus = contentFocus,
                        onBack = { runCatching { tabFocusList[selectedTab].requestFocus() } },
                    )
                }
            }
        }

        // 遥控器提示条：右下角常驻，不抢焦点。
        GlassRemoteHint(
            text = "← → ↑ ↓ 移动 · 确定 选择 · 返回 上一级",
            modifier = Modifier.align(Alignment.BottomEnd).padding(GlassTokens.SpaceL),
        )
    }
}

/** 轻量路由：Tabs 是首页容器；播放页为全屏页，返回回 Tab 首页。 */
private sealed interface Route {
    data object Tabs : Route
    data object Player : Route
}
