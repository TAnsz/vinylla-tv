package com.vinylla.tv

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.tv.material3.Surface
import com.vinylla.tv.designsystem.AuroraBackground
import com.vinylla.tv.designsystem.GlassMiniPlayer
import com.vinylla.tv.designsystem.GlassRemoteHint
import com.vinylla.tv.designsystem.GlassTabItem
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.LocalGlassQualityPolicy
import com.vinylla.tv.designsystem.VinyllaTopBar
import com.vinylla.tv.designsystem.rememberGlassQualityPolicy
import com.vinylla.tv.feature.home.HomeScreen
import com.vinylla.tv.feature.home.mock.MockPlaylist
import com.vinylla.tv.feature.player.PlayerScreen
import com.vinylla.tv.feature.playlist.PlaylistDetailScreen
import com.vinylla.tv.feature.search.SearchScreen
import com.vinylla.tv.feature.settings.SettingsScreen
import com.vinylla.tv.ui.theme.VinyllaTheme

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

/** 迷你播放器占位状态：接 core:player 时整体替换来源。 */
private data class MiniPlayerState(
    val title: String = "晴天",
    val artist: String = "周杰伦",
    val positionText: String = "01:12",
    val durationText: String = "03:45",
    val isPlaying: Boolean = false,
)

@Composable
private fun AppRoot() {
    var route by remember { mutableStateOf<Route>(Route.Tabs) }
    var selectedTab by remember { mutableIntStateOf(TAB_HOME) }
    val miniPlayer = remember { MiniPlayerState() }

    when (val current = route) {
        Route.Tabs -> TabsRoot(
            selectedTab = selectedTab,
            miniPlayer = miniPlayer,
            onTabSelected = { selectedTab = it },
            onOpenPlayer = { route = Route.Player },
            onOpenPlaylist = { route = Route.Playlist(it.id) },
        )

        Route.Player -> PlayerScreen(onBack = { route = Route.Tabs })
        is Route.Playlist -> PlaylistDetailScreen(
            onPlayAllClick = { route = Route.Player },
            onTrackClick = { _, _ -> route = Route.Player },
        )
    }
}

@Composable
private fun TabsRoot(
    selectedTab: Int,
    miniPlayer: MiniPlayerState,
    onTabSelected: (Int) -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenPlaylist: (MockPlaylist) -> Unit,
) {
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
                    // 返回键逐级退出：内容退到 Tab 行，Tab 行上交系统退出应用。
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
                        title = miniPlayer.title,
                        artist = miniPlayer.artist,
                        positionText = miniPlayer.positionText,
                        durationText = miniPlayer.durationText,
                        isPlaying = miniPlayer.isPlaying,
                        focusRequester = miniPlayerFocus,
                        onClick = onOpenPlayer,
                    )
                },
            )
            Box(modifier = Modifier.fillMaxSize()) {
                when (selectedTab) {
                    TAB_HOME -> HomeScreen(
                        entryFocus = contentFocus,
                        onFeaturedClick = { onOpenPlayer() },
                        onPlaylistClick = { onOpenPlaylist(it) },
                        onTrackClick = { onOpenPlayer() },
                        onRecentClick = { onOpenPlayer() },
                    )

                    TAB_SEARCH -> SearchScreen(
                        entryFocus = contentFocus,
                        onTrackClick = { onOpenPlayer() },
                    )

                    TAB_PLAYLIST -> PlaylistDetailScreen(
                        onPlayAllClick = onOpenPlayer,
                        onTrackClick = { _, _ -> onOpenPlayer() },
                    )

                    TAB_SETTINGS -> SettingsScreen(
                        entryFocus = contentFocus,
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

/** 轻量路由：Tabs 是首页容器；播放器与歌单详情为全屏页，返回回 Tab 首页。 */
private sealed interface Route {
    data object Tabs : Route
    data object Player : Route
    data class Playlist(val id: String) : Route
}
