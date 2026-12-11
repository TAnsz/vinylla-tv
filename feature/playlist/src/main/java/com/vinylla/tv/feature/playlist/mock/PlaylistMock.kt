package com.vinylla.tv.feature.playlist.mock

import androidx.compose.ui.graphics.Color
import com.vinylla.tv.player.model.Track

/**
 * 歌单详情页 mock 数据。
 *
 * 只存在于 feature/playlist 内部，真实曲目模型字段轮廓由总管统一下发后替换，
 * 不对外暴露、也不进 core 下任何模块。
 */

data class MockPlaylistDetail(
    val id: String,
    val title: String,
    val subtitle: String,
    val description: String,
    val trackCount: Int,
)

data class PlaylistDetailData(
    val playlist: MockPlaylistDetail,
    val tracks: List<Track>,
)

/** 封面占位渐变色板，真实封面接入后替换。 */
val PlaylistPalette: List<Pair<Color, Color>> = listOf(
    Color(0xFF3A6BFF) to Color(0xFF8E5CFF),
    Color(0xFF00B7C3) to Color(0xFF3A6BFF),
    Color(0xFFFF5C8A) to Color(0xFFFF9A4D),
    Color(0xFF35C27A) to Color(0xFF00A6B7),
    Color(0xFF9A6BFF) to Color(0xFFFF6FB5),
    Color(0xFFFFB347) to Color(0xFFFF5C5C),
)

object PlaylistMock {

    val data: PlaylistDetailData = PlaylistDetailData(
        playlist = MockPlaylistDetail(
            id = "p1",
            title = "华语独立",
            subtitle = "新歌与冷门好歌",
            description = "每周更新一次的独立乐队与唱作人合辑，兼顾新发行与被低估的旧作。",
            trackCount = 12,
        ),
        tracks = listOf(
            Track(songmid = "pt1", name = "海面信号", singer = "林屿", albumName = "潮汐记录", interval = "04:12"),
            Track(songmid = "pt2", name = "晚风便利店", singer = "白桃汽水", albumName = "夏夜延长线", interval = "03:41"),
            Track(songmid = "pt3", name = "折返跑", singer = "北纬三十度", albumName = "城市切片", interval = "03:58"),
            Track(songmid = "pt4", name = "铅笔与雨", singer = "苏杭", albumName = "雨天手稿", interval = "04:36"),
            Track(songmid = "pt5", name = "夜班公交", singer = "无名乐队", albumName = "末班车之后", interval = "05:02"),
            Track(songmid = "pt6", name = "第七次日出", singer = "海岸线", albumName = "灯塔与雾", interval = "03:27"),
            Track(songmid = "pt7", name = "旧磁带", singer = "阿澈", albumName = "慢放", interval = "03:19"),
            Track(songmid = "pt8", name = "二月来信", singer = "青柠", albumName = "冬季邮局", interval = "04:05"),
            Track(songmid = "pt9", name = "回声走廊", singer = "沈夏", albumName = "空房间", interval = "03:48"),
            Track(songmid = "pt10", name = "把灯调暗", singer = "木南", albumName = "夜读", interval = "04:22"),
            Track(songmid = "pt11", name = "远方来信", singer = "白桃汽水", albumName = "夏夜延长线", interval = "03:33"),
            Track(songmid = "pt12", name = "纸飞机航线", singer = "林屿", albumName = "潮汐记录", interval = "04:47"),
        ),
    )
}
