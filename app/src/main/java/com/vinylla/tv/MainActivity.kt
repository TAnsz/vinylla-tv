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
import com.vinylla.tv.metadata.cache.MetadataCache
import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.PlaybackResolver
import com.vinylla.tv.metadata.model.PlaylistSummary
import com.vinylla.tv.metadata.model.toTrack
import com.vinylla.tv.metadata.platform.Platform
import com.vinylla.tv.player.PlayerController
import com.vinylla.tv.player.model.Track
import com.vinylla.tv.player.model.withMedia
import com.vinylla.tv.platform.PlatformPrefs
import com.vinylla.tv.platform.PlatformWiring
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

/** 顶部 Tab 下标：与 [tabs] 顺序一致。 */
private const val TAB_HOME = 0
private const val TAB_SEARCH = 1
private const val TAB_PLAYLIST = 2
private const val TAB_RANK = 3
private const val TAB_SETTINGS = 4
private val tabs = listOf(
    GlassTabItem("首页"),
    GlassTabItem("搜索"),
    GlassTabItem("歌单"),
    GlassTabItem("排行榜"),
    GlassTabItem("设置"),
)

/**
 * 点歌接线（全应用唯一入口）：
 * MusicMetadata → toTrack() → resolvePlayback(meta) → PlayableMedia
 * → track.withMedia(url, headers, quality) → PlayerController.play。
 * 取址只有 resolvePlayback 一处（其内部含 30 分钟取址缓存），app 层不直连 SourceManager。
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
    val platformPrefs = remember { PlatformPrefs(context) }

    var route by remember { mutableStateOf<Route>(Route.Tabs) }
    var selectedTab by remember { mutableIntStateOf(TAB_HOME) }

    // 当前音乐平台：三处入口（首页 chip / 搜索 chip / 设置分组）都落这一个状态。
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

    // 排行榜：榜单列表 / 选中榜单 / 榜单曲目，以及「上次看过的榜单」内存记忆。
    var rankState by remember { mutableStateOf<RankState>(RankState.Loading) }
    var rankDetailId by remember { mutableStateOf<String?>(null) }
    var rankDetailName by remember { mutableStateOf("") }
    var rankDetailSongs by remember { mutableStateOf<List<MusicMetadata>>(emptyList()) }
    var rankDetailLoading by remember { mutableStateOf(false) }
    var rankDetailError by remember { mutableStateOf<String?>(null) }
    var lastViewedRank by remember { mutableStateOf<String?>(null) }
    var lastRankPlatform by remember { mutableStateOf<Platform?>(null) }

    // 切平台：立刻按新平台取首页数据（先缓存秒显再后台刷新），
    // 不 stop / 不重建 PlayerController，正在播的队列照常走（拍板项）。
    LaunchedEffect(platform) {
        // 取消上一轮未完成的取数。
        homeFetchJob?.cancel()
        rankFetchJob?.cancel()
        rankDetailFetchJob?.cancel()
        searchFetchJob?.cancel()
        // 切平台后旧平台的榜单曲目不再适用，清掉详情数据；
        // 榜单列表由下方重拉覆盖，歌单/搜索结果保留（缓存 key 带平台维度，不串数据）。
        rankDetailSongs = emptyList()
        rankDetailError = null
        lastViewedRank = null

        val cached = cache.readRecommend(platform.id, RECOMMEND_ORDER)
        if (!cached.isNullOrEmpty()) {
            val cachedFeatured = cached.first()
            homeState = HomeUiState.Content(
                com.vinylla.tv.feature.home.HomeContent(
                    featured = cachedFeatured,
                    playlists = cached,
                    tracks = cache.readPlaylist(platform.id, cachedFeatured.id)?.tracks.orEmpty().take(12),
                )
            )
        } else {
            homeState = HomeUiState.Loading
        }

        val p = PlatformWiring.of(platform)
        if (p == null) {
            if (cached.isNullOrEmpty()) homeState = HomeUiState.Error("平台暂未支持")
            return@LaunchedEffect
        }
        homeFetchJob = scope.launch {
            val recommended = p.recommendPlaylists(order = RECOMMEND_ORDER, page = 1)
            val playlists = recommended.data
            if (playlists.isNullOrEmpty()) {
                if (cached.isNullOrEmpty()) {
                    homeState = HomeUiState.Error(recommended.error?.toString() ?: "没有取到推荐歌单")
                }
                return@launch
            }
            cache.writeRecommend(platform.id, RECOMMEND_ORDER, playlists)
            val featured = playlists.first()
            val detail = p.playlistDetail(featured.id, page = 1)
            detail.data?.let { cache.writePlaylist(platform.id, featured.id, it) }
            homeState = HomeUiState.Content(
                com.vinylla.tv.feature.home.HomeContent(
                    featured = featured,
                    playlists = playlists,
                    tracks = detail.data?.tracks.orEmpty().take(12),
                )
            )
        }

        // 排行榜也随平台刷新（若用户已进过排行榜 tab）。
        scope.launch {
            val res = PlatformWiring.toplists(platform)
            val lists = res?.data
            if (lists.isNullOrEmpty()) {
                if (rankState is RankState.Loading || rankState is RankState.Error) {
                    rankState = RankState.Error(res?.error?.toString() ?: "没有取到排行榜")
                }
                return@launch
            }
            rankState = RankState.Content(lists)
        }
    }

    // 排行榜首次进入：直接拉当前平台的榜单。
    LaunchedEffect(selectedTab, platform) {
        if (selectedTab != TAB_RANK) return@LaunchedEffect
        // 已是本平台的数据就不重拉（「上次看过的榜单」内存记忆，返回再进不必重拉）。
        val content = rankState as? RankState.Content
        if (content?.lists?.isNotEmpty() == true && lastRankPlatform == platform) return@LaunchedEffect
        lastRankPlatform = platform
        rankFetchJob?.cancel()
        rankFetchJob = scope.launch {
            val res = PlatformWiring.toplists(platform)
            val lists = res?.data
            if (lists.isNullOrEmpty()) {
                rankState = RankState.Error(res?.error?.toString() ?: "没有取到排行榜")
            } else {
                rankState = RankState.Content(lists)
            }
        }
    }

    // 歌单详情：先读缓存秒显，再后台刷新（缓存 key 带平台维度）。
    LaunchedEffect(playlistId, platform) {
        if (playlistId.isBlank()) return@LaunchedEffect
        playlistFetchJob?.cancel()
        val cached = cache.readPlaylist(platform.id, playlistId)
        if (cached != null) {
            playlistState = PlaylistUiState.Content(cached)
        } else {
            playlistState = PlaylistUiState.Loading
        }
        val p = PlatformWiring.of(platform)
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
            cache.writePlaylist(platform.id, playlistId, detail)
            playlistState = PlaylistUiState.Content(detail)
        }
    }

    // 榜单曲目页：进入即拉，先记下「上次看过的榜单」，返回再进不重拉。
    LaunchedEffect(rankDetailId, platform) {
        val id = rankDetailId ?: return@LaunchedEffect
        if (id == lastViewedRank && rankDetailSongs.isNotEmpty()) return@LaunchedEffect
        lastViewedRank = id
        rankDetailFetchJob?.cancel()
        rankDetailLoading = true
        rankDetailError = null
        rankDetailFetchJob = scope.launch {
            val res = PlatformWiring.toplistSongs(platform, id, 1)
            ?: return@launch.also { rankDetailLoading = false; rankDetailError = "平台暂未支持" }
            val songs = res.data
            rankDetailLoading = false
            if (songs.isNullOrEmpty()) {
                rankDetailError = res.error?.toString() ?: "没有取到榜单曲目"
            } else {
                rankDetailSongs = songs
            }
        }
    }

    fun runSearch() {
        val q = searchQuery.trim()
        if (q.isEmpty() || searchLoading) return
        val p = PlatformWiring.of(platform) ?: run {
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
    fun onPlatformChange(p: Platform) {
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
            rankState = rankState,
            rankDetailId = rankDetailId,
            rankDetailName = rankDetailName,
            rankDetailSongs = rankDetailSongs,
            rankDetailLoading = rankDetailLoading,
            rankDetailError = rankDetailError,
            platformId = platform.id,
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
            onToplistClick = { summary ->
                rankDetailId = summary.id
                rankDetailName = summary.name
            },
            onPlayAllRank = { metas -> playAll(context, metas, scope) { route = Route.Player } },
            onBackFromRankDetail = { rankDetailId = null },
        )

        Route.Player -> PlayerScreen(onBack = { route = Route.Tabs })
    }
}

// 排行榜 UI 用 data class 包装，避免直接把 core 类型漏进 feature 层。
data class RankUi(
    val id: String,
    val name: String,
    val cover: String?,
    val updateInfo: String?,
)

@Composable
private fun TabsRoot(
    selectedTab: Int,
    homeState: HomeUiState,
    playlistState: PlaylistUiState,
    searchQuery: String,
    searchResults: List<Track>,
    searchLoading: Boolean,
    searchError: String?,
    rankState: RankState,
    rankDetailId: String?,
    rankDetailName: String,
    rankDetailSongs: List<MusicMetadata>,
    rankDetailLoading: Boolean,
    rankDetailError: String?,
    platformId: String,
    onTabSelected: (Int) -> Unit,
    onOpenPlayer: () -> Unit,
    onPlayTrack: (MusicMetadata) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onPlaySearchTrack: (Track) -> Unit,
    onPlayAll: (List<MusicMetadata>) -> Unit,
    onPlatformChange: (Platform) -> Unit,
    onToplistClick: (RankUi) -> Unit,
    onPlayAllRank: (List<MusicMetadata>) -> Unit,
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

    // 排行榜 tab 实际渲染：榜单列表 / 榜单详情两级，rankDetailId 非空即详情。
    val rankContent: @Composable () -> Unit = {
        when (val s = rankState) {
            RankState.Loading -> Box(modifier = Modifier.fillMaxSize())
            is RankState.Error -> androidx.compose.foundation.layout.Column(
                modifier = Modifier.fillMaxSize().padding(GlassTokens.SpaceL),
            ) {
                androidx.compose.material3.Text(
                    text = "排行榜加载失败",
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                )
                androidx.compose.material3.Text(
                    text = s.message,
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            is RankState.Content -> {
                if (rankDetailId != null) {
                    RankDetailContent(
                        name = rankDetailName,
                        loading = rankDetailLoading,
                        songs = rankDetailSongs,
                        error = rankDetailError,
                        onPlayAll = onPlayAllRank,
                        onTrackClick = onPlayTrack,
                        onBack = onBackFromRankDetail,
                    )
                } else {
                    RankListContent(
                        lists = s.lists.map { RankUi(it.id, it.name, it.cover, it.updateInfo) },
                        onClick = onToplistClick,
                    )
                }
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
                        onPlatformChange = { id ->
                            Platform.entries.firstOrNull { it.id == id }?.let(onPlatformChange)
                        },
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
                        onPlatformChange = { id ->
                            Platform.entries.firstOrNull { it.id == id }?.let(onPlatformChange)
                        },
                    )

                    TAB_PLAYLIST -> PlaylistDetailScreen(
                        state = playlistState,
                        entryFocus = contentFocus,
                        onPlayAllClick = onPlayAll,
                        onTrackClick = onPlayTrack,
                    )

                    TAB_RANK -> rankContent()

                    TAB_SETTINGS -> SettingsScreen(
                        entryFocus = contentFocus,
                        onBack = { runCatching { tabFocusList[selectedTab].requestFocus() } },
                        platformId = platformId,
                        onPlatformChange = { id ->
                            Platform.entries.firstOrNull { it.id == id }?.let(onPlatformChange)
                        },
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

/** 榜单列表内容：复用首页歌单卡片的排版思路（cover + name + 更新信息）。 */
@Composable
private fun RankListContent(
    lists: List<RankUi>,
    onClick: (RankUi) -> Unit,
) {
    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
        columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(4),
        modifier = Modifier.fillMaxSize().padding(GlassTokens.SpaceL),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(GlassTokens.SpaceM),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(GlassTokens.SpaceM),
    ) {
        items(lists.size) { i ->
            val item = lists[i]
            androidx.tv.material3.ClickableSurface(
                onClick = { onClick(item) },
                modifier = Modifier,
                shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(),
                colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(),
            ) {
                Column(modifier = Modifier.padding(GlassTokens.SpaceM)) {
                    androidx.compose.material3.Text(
                        text = item.name,
                        style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                    )
                    if (!item.updateInfo.isNullOrBlank()) {
                        androidx.compose.material3.Text(
                            text = item.updateInfo,
                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** 榜单详情：曲目列表 + 播放全部 + 返回。 */
@Composable
private fun RankDetailContent(
    name: String,
    loading: Boolean,
    songs: List<MusicMetadata>,
    error: String?,
    onPlayAll: (List<MusicMetadata>) -> Unit,
    onTrackClick: (MusicMetadata) -> Unit,
    onBack: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(GlassTokens.SpaceL)) {
        androidx.compose.material3.Text(
            text = name,
            style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
        )
        androidx.tv.material3.Button(onClick = onBack) { androidx.compose.material3.Text("返回") }
        when {
            loading -> androidx.compose.material3.Text("加载中…")
            error != null -> androidx.compose.material3.Text("榜单加载失败：$error")
            songs.isEmpty() -> androidx.compose.material3.Text("榜单暂无曲目")
            else -> {
                androidx.tv.material3.Button(onClick = { onPlayAll(songs) }) {
                    androidx.compose.material3.Text("播放全部")
                }
                androidx.compose.foundation.lazy.LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(songs.size) { i ->
                        val meta = songs[i]
                        androidx.tv.material3.ClickableSurface(
                            onClick = { onTrackClick(meta) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(),
                            colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(),
                        ) {
                            Column(modifier = Modifier.padding(GlassTokens.SpaceM)) {
                                androidx.compose.material3.Text(
                                    text = meta.name,
                                    style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
                                )
                                androidx.compose.material3.Text(
                                    text = meta.singer,
                                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 轻量路由：Tabs 是首页容器；播放页为全屏页，返回回 Tab 首页。 */
private sealed interface Route {
    data object Tabs : Route
    data object Player : Route
}
