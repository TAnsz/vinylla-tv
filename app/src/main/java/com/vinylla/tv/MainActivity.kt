package com.vinylla.tv

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.LocalGlassQualityPolicy
import com.vinylla.tv.designsystem.rememberGlassQualityPolicy
import com.vinylla.tv.ui.theme.VinyllaTheme
import com.vinylla.tv.feature.home.HomeScreen
import com.vinylla.tv.feature.home.mock.MockPlaylist
import com.vinylla.tv.feature.player.PlayerScreen
import com.vinylla.tv.feature.playlist.PlaylistDetailScreen
import com.vinylla.tv.feature.search.SearchScreen
import com.vinylla.tv.feature.settings.SettingsScreen
import com.vinylla.tv.metadata.MusicProvider
import com.vinylla.tv.metadata.kw.KwProvider
import com.vinylla.tv.metadata.model.PlaybackResolver
import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.toTrack
import com.vinylla.tv.player.PlayerController
import com.vinylla.tv.player.model.Track
import com.vinylla.tv.player.model.withMedia
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 应用入口：玻璃档位全局注入一次，页面切换用轻量 route 状态（sealed class + when）。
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
                        AppRoot()
                    }
                }
            }
        }
    }
}

/** 顶部 Tab 下标：与 [tabs] 顺序一致（搜索页从首页右上角入口进入，不占 Tab）。 */
private const val TAB_HOME = 0
private const val TAB_PLAYLIST = 1
private const val TAB_SETTINGS = 2
private val tabs = listOf("首页", "歌单", "设置")

/** 验出声用的固定关键词（完整搜索页本轮不做，先用真实入口把链路打穿）。 */
private const val VERIFY_KEYWORD = "周杰伦"

/**
 * 点歌接线（总管裁定的唯一入口口径）：
 * MusicMetadata → toTrack() → resolvePlayback(meta, quality) → PlayableMedia
 * → track.withMedia(url, headers, quality) → PlayerController.play → 跳播放页。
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
            PlayerController.get(context).play(
                track.withMedia(url = media.url, headers = media.headers, quality = media.quality)
            )
        } else {
            // 本轮不建错误页：失败原文进 logcat，装机验证时从这里看。
            android.util.Log.w("PlaybackWiring", "resolvePlayback 失败: ${resolved.error}")
            // 失败原文同时写进 PlayerController.state.error，界面 collect 后原样显示。
            PlayerController.get(context).reportError(resolved.error.toString())
        }
        onReady()
    }
}

/** 验出声入口：拉 kw 真实搜索第一条并走 playMetadata。 */
private fun playVerifyTrack(
    context: Context,
    scope: CoroutineScope,
    onReady: () -> Unit,
) {
    scope.launch {
        val searched = verifyProvider.search(VERIFY_KEYWORD, 1)
        val first = searched.data?.list?.firstOrNull()
        if (first == null) {
            android.util.Log.w("PlaybackWiring", "搜索「$VERIFY_KEYWORD」无结果: ${searched.error}")
            onReady()
        } else {
            playMetadata(context, first, scope, onReady)
        }
    }
}

private val verifyProvider: MusicProvider = KwProvider()

@Composable
private fun AppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var route by remember { mutableStateOf<Route>(Route.Tabs) }
    var selectedTab by remember { mutableIntStateOf(TAB_HOME) }
    // 每个 Tab 各自一个 requester，切 Tab 后聚焦的是「刚选中的」Tab。
    val tabFocusList = remember { List(tabs.size) { FocusRequester() } }
    // 内容区确定性入口：Tab 行按 Down 时把焦点送进内容区首个可聚焦控件。
    val contentFocus = remember { FocusRequester() }
    // 焦点是否在顶部 Tab 行上：决定返回键是「退到 Tab」还是「退出应用」。
    var focusOnTabs by remember { mutableStateOf(false) }
    // 左右键切 Tab 时焦点要留在 Tab 行上；页面自身会抢初始焦点，
    // 切换后把焦点要回来（等两帧，让页面侧的 LaunchedEffect 先跑完）。
    var keepFocusOnTabs by remember { mutableStateOf(false) }

    // 搜索页状态：query 回显 / 结果（Track）/ 对应 MusicMetadata / 加载态 / 失败原文。
    // 结果与元数据并行保存，点歌时按 songmid+source 找回 meta 走 playMetadata。
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<Track>>(emptyList()) }
    var searchMetaList by remember { mutableStateOf<List<MusicMetadata>>(emptyList()) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    fun runSearch() {
        val q = searchQuery.trim()
        if (q.isEmpty() || searchLoading) return
        searchLoading = true
        searchError = null
        scope.launch {
            val res = verifyProvider.search(q, 1)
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

    // 非首页面的返回键统一回 Tab 首页；Tab 首页内的返回由按键处理逐级退。
    BackHandler(enabled = route != Route.Tabs) { route = Route.Tabs }

    LaunchedEffect(selectedTab) {
        if (keepFocusOnTabs) {
            repeat(2) { withFrameNanos { } }
            if (keepFocusOnTabs) {
                runCatching { tabFocusList[selectedTab].requestFocus() }
                keepFocusOnTabs = false
            }
        }
    }

    when (val current = route) {
        Route.Tabs -> TabsRoot(
            selectedTab = selectedTab,
            tabFocusList = tabFocusList,
            contentFocus = contentFocus,
            focusOnTabs = focusOnTabs,
            onFocusOnTabsChange = { focusOnTabs = it },
            onTabSelected = { selectedTab = it; keepFocusOnTabs = true },
            // featured = 验出声入口：拉 kw 真实第一条 → resolvePlayback → play → 跳播放页。
            onFeaturedPlay = { playVerifyTrack(context, scope) { route = Route.Player } },
            onSearchClick = { route = Route.Search },
            onOpenPlaylist = { route = Route.Playlist(it.id) },
            onOpenMockPlayer = { route = Route.Player },
        )
        Route.Player -> PlayerScreen(onBack = { route = Route.Tabs })
        Route.Search -> SearchScreen(
            query = searchQuery,
            results = searchResults,
            isLoading = searchLoading,
            errorMessage = searchError,
            onQueryChange = { searchQuery = it },
            onSubmit = { runSearch() },
            onPlay = { playSearchTrack(it) },
            onBack = { route = Route.Tabs },
        )
        is Route.Playlist -> PlaylistDetailScreen(
            onPlayAllClick = { route = Route.Player },
            // mock 曲目没有真实播放地址，本轮只跳页；真实接线走 featured 验出声。
            onTrackClick = { _, _ -> route = Route.Player },
        )
    }
}

@Composable
private fun TabsRoot(
    selectedTab: Int,
    tabFocusList: List<FocusRequester>,
    contentFocus: FocusRequester,
    focusOnTabs: Boolean,
    onFocusOnTabsChange: (Boolean) -> Unit,
    onTabSelected: (Int) -> Unit,
    onFeaturedPlay: () -> Unit,
    onSearchClick: () -> Unit,
    onOpenPlaylist: (MockPlaylist) -> Unit,
    onOpenMockPlayer: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                // 返回键逐级退出：内容退到 Tab 行，Tab 行上交系统退出应用。
                if (event.type == KeyEventType.KeyDown && event.key == Key.Back && !focusOnTabs) {
                    runCatching { tabFocusList[selectedTab].requestFocus() }
                    true
                } else {
                    false
                }
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 64.dp, vertical = 24.dp)
                .onFocusChanged { onFocusOnTabsChange(it.hasFocus) }
                .onKeyEvent { event ->
                    // 焦点在 Tab 上时左右键切 Tab，焦点不离开 Tab 行。
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (event.key) {
                        Key.DirectionLeft -> {
                            onTabSelected((selectedTab - 1).coerceAtLeast(0)); true
                        }
                        Key.DirectionRight -> {
                            onTabSelected((selectedTab + 1).coerceAtMost(tabs.lastIndex)); true
                        }
                        Key.DirectionDown -> {
                            // 确定性入口：Down 直接把焦点送进内容区，不靠默认焦点搜索。
                            runCatching { contentFocus.requestFocus() }
                            true
                        }
                        else -> false
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            tabs.forEachIndexed { index, label ->
                TopTab(
                    label = label,
                    selected = index == selectedTab,
                    modifier = Modifier.focusRequester(tabFocusList[index]),
                    onClick = { onTabSelected(index) },
                )
            }
        }
        Box(modifier = Modifier.fillMaxSize()) {
            when (selectedTab) {
                TAB_HOME -> HomeScreen(
                    entryFocus = contentFocus,
                    onSearchClick = onSearchClick,
                    onFeaturedClick = { onFeaturedPlay() },
                    onPlaylistClick = { onOpenPlaylist(it) },
                    onTrackClick = { onOpenMockPlayer() },
                    onRecentClick = { onOpenMockPlayer() },
                )
                TAB_PLAYLIST -> PlaylistDetailScreen(
                    onPlayAllClick = onOpenMockPlayer,
                    onTrackClick = { _, _ -> onOpenMockPlayer() },
                )
                TAB_SETTINGS -> SettingsScreen(
                    entryFocus = contentFocus,
                    onBack = { runCatching { tabFocusList[selectedTab].requestFocus() } },
                )
            }
        }
    }
}

@Composable
private fun TopTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Button(onClick = onClick, modifier = modifier) {
        Text(
            text = label,
            style = if (selected) {
                MaterialTheme.typography.titleLarge
            } else {
                MaterialTheme.typography.titleMedium
            },
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

/** 轻量路由：Tabs 是首页容器；播放器与歌单详情为全屏页，返回回 Tab 首页。 */
private sealed interface Route {
    data object Tabs : Route
    data object Player : Route
    data object Search : Route
    data class Playlist(val id: String) : Route
}
