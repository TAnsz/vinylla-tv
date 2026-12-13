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
import com.vinylla.tv.feature.toplist.ToplistDetailUiState
import com.vinylla.tv.feature.toplist.ToplistUiState
import com.vinylla.tv.feature.toplist.ToplistScreen
import com.vinylla.tv.metadata.cache.MetadataCache
import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.PlaybackResolver
import com.vinylla.tv.metadata.model.PlaylistSummary
import com.vinylla.tv.metadata.model.toTrack
import com.vinylla.tv.metadata.platform.MusicProviders
import com.vinylla.tv.metadata.platform.Platform
import com.vinylla.tv.metadata.platform.PlatformPrefs
import com.vinylla.tv.player.PlayerController
import com.vinylla.tv.player.model.Track
import com.vinylla.tv.player.model.withMedia
import com.vinylla.tv.ui.theme.VinyllaTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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

/** 顶部 Tab 下标：与 [tabs] 顺序一致（按界面 rail：首页/歌单/排行榜/搜索/设置）。 */
private const val TAB_HOME = 0
private const val TAB_PLAYLIST = 1
private const val TAB_RANK = 2
private const val TAB_SEARCH = 3
private const val TAB_SETTINGS = 4
private val tabs = listOf(
    GlassTabItem("首页"),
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
        val quality = com.vinylla.tv.settings.QualityPrefs.get(context).selected()
        val resolved = PlaybackResolver.get(context).resolvePlayback(first, quality)
        val media = resolved.data
        if (media == null) {
            android.util.Log.w("PlaybackWiring", "播放全部取址失败: ${resolved.error}")
            PlayerController.get(context).reportError(resolved.error.toString())
            onReady()
            return@launch
        }
        // 队列先放第一首（已取址），其余曲目在播放页点播时再逐首取址。
        PlayerController.get(context).play(
            first.toTrack().withMedia(url = media.url, headers = media.headers, quality = media.quality)
        )
        onReady()
    }
}

/** 首页推荐歌单的排序口径，缓存 key 的一部分。 */
private const val RECOMMEND_ORDER = "hot"

@Composable
private fun AppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cache = remember { MetadataCache.get(context) }
    val platformPrefs = remember { PlatformPrefs.get(context) }

    var route by remember { mutableStateOf<Route>(Route.Tabs) }
    var selectedTab by remember { mutableIntStateOf(TAB_HOME) }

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

        val cached = cache.readRecommend(platform, RECOMMEND_ORDER)
        if (!cached.isNullOrEmpty()) {
            val cachedFeatured = cached.first()
            homeState = HomeUiState.Content(
                com.vinylla.tv.feature.home.HomeContent(
                    featured = cachedFeatured,
                    playlists = cached,
                    tracks = cache.readPlaylist(platform, cachedFeatured.id)?.tracks.orEmpty().take(12),
                )
            )
        } else {
            homeState = HomeUiState.Loading
        }

        val p = MusicProviders.of(platform)
        if (p == null) {
            if (cached.isNullOrEmpty()) homeState = HomeUiState.Error("平台暂未支持")
            rankListState = ToplistUiState.Error("平台暂未支持")
            return@LaunchedEffect
        }
        homeFetchJob = scope.launch {
            val recommended = p.recommendPlaylists(order = RECOMMEND_ORDER, page = 1)
            val playlists = recommended.data
            if (playlists.isNullOrEmpty()) {
                // 已有缓存就不覆盖成错误页：网络抖动不该让首页白屏。
                if (cached.isNullOrEmpty()) {
                    homeState = HomeUiState.Error(recommended.error?.toString() ?: "没有取到推荐歌单")
                }
                return@launch
            }
            cache.writeRecommend(platform, RECOMMEND_ORDER, playlists)
            val featured = playlists.first()
            val detail = p.playlistDetail(featured.id, page = 1)
            detail.data?.let { cache.writePlaylist(platform, featured.id, it) }
            homeState = HomeUiState.Content(
                com.vinylla.tv.feature.home.HomeContent(
                    featured = featured,
                    playlists = playlists,
                    tracks = detail.data?.tracks.orEmpty().take(12),
                )
            )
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
            onPlayTrack = { meta -> playMetadata(context, meta, scope) { route = Route.Player } },
            onOpenPlaylist = { summary ->
                playlistId = summary.id
                selectedTab = TAB_PLAYLIST
            },
            onQueryChange = { searchQuery = it },
            onSubmitSearch = { runSearch() },
            onPlaySearchTrack = { playSearchTrack(it) },
            onPlayAll = { metas -> playAll(context, metas, scope) { route = Route.Player } },
            onPlatformChange = { onPlatformChange(it) },
            onToplistClick = { id ->
                // 榜单名从列表 state 里取（ToplistScreen 只回传 id）。
                rankDetailName = (rankListState as? ToplistUiState.Content)
                    ?.toplists?.firstOrNull { it.id == id }?.name.orEmpty()
                rankDetailId = id
            },
            onPlayAllRank = { _, metas -> playAll(context, metas, scope) { route = Route.Player } },
            onBackFromRankDetail = { rankDetailId = null },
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
    rankListState: ToplistUiState,
    rankDetailId: String?,
    rankDetailState: ToplistDetailUiState?,
    platformId: String,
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
                        platformId = platformId,
                        onPlatformChange = onPlatformChange,
                    )

                    TAB_PLAYLIST -> PlaylistDetailScreen(
                        state = playlistState,
                        entryFocus = contentFocus,
                        onPlayAllClick = onPlayAll,
                        onTrackClick = onPlayTrack,
                    )

                    TAB_RANK -> ToplistScreen(
                        listState = rankListState,
                        detailState = rankDetailState,
                        platformId = platformId,
                        onToplistClick = onToplistClick,
                        onPlayAll = onPlayAllRank,
                        onTrackClick = onPlayTrack,
                        onBack = onBackFromRankDetail,
                        entryFocus = contentFocus,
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
                        platformId = platformId,
                        onPlatformChange = onPlatformChange,
                    )

                    TAB_SETTINGS -> SettingsScreen(
                        entryFocus = contentFocus,
                        onBack = { runCatching { tabFocusList[selectedTab].requestFocus() } },
                        platformId = platformId,
                        onPlatformChange = onPlatformChange,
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
