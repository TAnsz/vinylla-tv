package com.vinylla.tv.feature.playlist.mock

import androidx.compose.ui.graphics.Color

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

data class MockPlaylistTrack(
    val id: String,
    val index: Int,
    val title: String,
    val artist: String,
    val album: String,
    val duration: String,
)

data class PlaylistDetailData(
    val playlist: MockPlaylistDetail,
    val tracks: List<MockPlaylistTrack>,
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
            MockPlaylistTrack("pt1", 1, "海面信号", "林屿", "潮汐记录", "04:12"),
            MockPlaylistTrack("pt2", 2, "晚风便利店", "白桃汽水", "夏夜延长线", "03:41"),
            MockPlaylistTrack("pt3", 3, "折返跑", "北纬三十度", "城市切片", "03:58"),
            MockPlaylistTrack("pt4", 4, "铅笔与雨", "苏杭", "雨天手稿", "04:36"),
            MockPlaylistTrack("pt5", 5, "夜班公交", "无名乐队", "末班车之后", "05:02"),
            MockPlaylistTrack("pt6", 6, "第七次日出", "海岸线", "灯塔与雾", "03:27"),
            MockPlaylistTrack("pt7", 7, "旧磁带", "阿澈", "慢放", "03:19"),
            MockPlaylistTrack("pt8", 8, "二月来信", "青柠", "冬季邮局", "04:05"),
            MockPlaylistTrack("pt9", 9, "回声走廊", "沈夏", "空房间", "03:48"),
            MockPlaylistTrack("pt10", 10, "把灯调暗", "木南", "夜读", "04:22"),
            MockPlaylistTrack("pt11", 11, "远方来信", "白桃汽水", "夏夜延长线", "03:33"),
            MockPlaylistTrack("pt12", 12, "纸飞机航线", "林屿", "潮汐记录", "04:47"),
        ),
    )
}
