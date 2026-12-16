package com.vinylla.tv.designsystem

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.rounded.ArrowRightAlt
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SpaceBar

/**
 * 图标封装层：内部引用官方 Material Icons（material-icons-extended，Apache 2.0），
 * 调用方只认这里的名字，以后换 vector XML 只改这一个文件。
 */
object VinyllaIcons {
    val SkipPrevious = Icons.Filled.SkipPrevious
    val Play = Icons.Filled.PlayArrow
    val Pause = Icons.Filled.Pause
    /** 加载中占位图标（播放键 loading 态用：禁用防连按 + 图标换成本图标表意「正在加载」）。 */
    val Loading = Icons.Filled.Autorenew
    val SkipNext = Icons.Filled.SkipNext
    val Repeat = Icons.Filled.Repeat
    val RepeatOne = Icons.Filled.RepeatOne
    val Sequential = Icons.Rounded.ArrowRightAlt
    val Shuffle = Icons.Filled.Shuffle
    val FavoriteFilled = Icons.Filled.Favorite
    val FavoriteBorder = Icons.Filled.FavoriteBorder
    val QueueMusic = Icons.Filled.QueueMusic
    val Lyrics = Icons.Rounded.Lyrics
    val Subtitles = Icons.Rounded.Subtitles
    val Remove = Icons.Rounded.Close
    val Clear = Icons.Rounded.Clear
    // rail 六项（按稿：home/music_note/queue_music/leaderboard/search/settings）。
    val Home = Icons.Filled.Home
    val MusicNote = Icons.Rounded.MusicNote
    val Leaderboard = Icons.Filled.Leaderboard
    val Search = Icons.Filled.Search
    val Settings = Icons.Filled.Settings
    val ErrorOutline = Icons.Rounded.ErrorOutline
    // 界面二模块需要的 4 个（feature:search / feature:settings 调用点直连官方图标，统一从这里走）。
    val QrCode2 = Icons.Rounded.QrCode2
    // 方向性图标必须 AutoMirrored（RTL 镜像），官方推荐口径。
    val Backspace = Icons.AutoMirrored.Rounded.Backspace
    val SpaceBar = Icons.Rounded.SpaceBar
    val ChevronRight = Icons.Rounded.ChevronRight
}
