package com.vinylla.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.LocalGlassQualityPolicy
import com.vinylla.tv.designsystem.rememberGlassQualityPolicy
import com.vinylla.tv.ui.theme.VinyllaTheme
import com.vinylla.tv.feature.home.HomeScreen
import com.vinylla.tv.feature.player.PlayerScreen
import com.vinylla.tv.feature.playlist.PlaylistDetailScreen
import com.vinylla.tv.feature.settings.SettingsScreen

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

@Composable
private fun AppRoot() {
    var route by remember { mutableStateOf<Route>(Route.Entry) }

    // 返回键逐级退出：所有子页返回都回入口页，入口页交系统退出应用。
    val backToEntry: () -> Unit = { route = Route.Entry }
    BackHandler(enabled = route != Route.Entry) { backToEntry() }

    when (val current = route) {
        Route.Entry -> EntryScreen(
            onOpenHome = { route = Route.Home },
            onOpenPlayer = { route = Route.Player },
            onOpenPlaylist = { route = Route.Playlist("mock") },
            onOpenSettings = { route = Route.Settings },
        )
        Route.Home -> HomeScreen(
            onFeaturedClick = { route = Route.Player },
            onPlaylistClick = { route = Route.Playlist(it.id) },
            onTrackClick = { route = Route.Player },
            onRecentClick = { route = Route.Player },
        )
        Route.Player -> PlayerScreen(onBack = backToEntry)
        is Route.Playlist -> PlaylistDetailScreen(
            onPlayAllClick = { route = Route.Player },
            onTrackClick = { _, _ -> route = Route.Player },
        )
        Route.Settings -> SettingsScreen(onBack = backToEntry)
    }
}

/** 轻量路由：与 Screen 现有入参对齐，playlist 带歌单 id（详情页数据层接入后消费）。 */
private sealed interface Route {
    data object Entry : Route
    data object Home : Route
    data object Player : Route
    data class Playlist(val id: String) : Route
    data object Settings : Route
}

@Composable
private fun EntryScreen(
    onOpenHome: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenPlaylist: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 64.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "黑胶 TV",
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "入口 · 用遥控器方向键移动焦点，按确定键进入页面，返回键回到这里",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(40.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            SkeletonButton("首页", Modifier.focusRequester(firstFocus), onOpenHome)
            SkeletonButton("播放器", onClick = onOpenPlayer)
            SkeletonButton("歌单", onClick = onOpenPlaylist)
            SkeletonButton("设置", onClick = onOpenSettings)
        }
    }
    LaunchedEffect(Unit) { firstFocus.requestFocus() }
}

@Composable
private fun SkeletonButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    Button(
        onClick = onClick,
        modifier = modifier,
    ) {
        Text(text = text, style = MaterialTheme.typography.titleMedium)
    }
}
