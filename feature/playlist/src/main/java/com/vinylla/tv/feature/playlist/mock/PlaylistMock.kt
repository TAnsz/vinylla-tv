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
    /** 封面上的小字标签，如「LATE NIGHT MANDOPOP」。 */
    val tag: String,
    val subtitle: String,
    val description: String,
    val trackCount: Int,
    val totalDuration: String,
    val coverUrl: String? = null,
)

data class PlaylistDetailData(
    val playlist: MockPlaylistDetail,
    val tracks: List<Track>,
)

/** 封面占位渐变色板，真实封面接入后替换。 */
val PlaylistPalette: List<Pair<Color, Color>> = listOf(
    Color(0xFF5B6BFF) to Color(0xFF8B7BFF),
    Color(0xFF2ED3C6) to Color(0xFF7BE8D8),
    Color(0xFFFF8A6B) to Color(0xFFFFC9E0),
    Color(0xFF7BE8D8) to Color(0xFFB9CBFF),
    Color(0xFF8B7BFF) to Color(0xFFFFC9E0),
    Color(0xFFFFD3C4) to Color(0xFFFF8A6B),
)

object PlaylistMock {

    val data: PlaylistDetailData = PlaylistDetailData(
        playlist = MockPlaylistDetail(
            id = "p1",
            title = "深夜华语 · 一个人的房间",
            tag = "LATE NIGHT MANDOPOP",
            subtitle = "编辑推荐 · 128.6 万次播放 · 32 首",
            description = "夜深人静时，让温柔的华语旋律陪你度过独处时光。精选舒缓民谣与都市 R&B，在清澈通透的声场里卸下一天的疲惫。",
            trackCount = 32,
            totalDuration = "2 小时 14 分",
        ),
        tracks = listOf(
            Track(songmid = "pt1", name = "晴天", singer = "周杰伦", albumName = "叶惠美", interval = "04:29"),
            Track(songmid = "pt2", name = "七里香", singer = "周杰伦", albumName = "七里香", interval = "04:59"),
            Track(songmid = "pt3", name = "江南", singer = "林俊杰", albumName = "第二天堂", interval = "04:28"),
            Track(songmid = "pt4", name = "富士山下", singer = "陈奕迅", albumName = "What's Going On...?", interval = "04:19"),
            Track(songmid = "pt5", name = "遇见", singer = "孙燕姿", albumName = "The Moment", interval = "03:28"),
            Track(songmid = "pt6", name = "爱人错过", singer = "告五人", albumName = "我肯定在几百年前就说过爱你", interval = "04:52"),
            Track(songmid = "pt7", name = "小幸运", singer = "田馥甄", albumName = "我的少女时代", interval = "04:25"),
            Track(songmid = "pt8", name = "年少有为", singer = "李荣浩", albumName = "耳朵", interval = "04:39"),
            Track(songmid = "pt9", name = "回声走廊", singer = "沈夏", albumName = "空房间", interval = "03:48"),
            Track(songmid = "pt10", name = "把灯调暗", singer = "木南", albumName = "夜读", interval = "04:22"),
            Track(songmid = "pt11", name = "远方来信", singer = "白桃汽水", albumName = "夏夜延长线", interval = "03:33"),
            Track(songmid = "pt12", name = "纸飞机航线", singer = "林屿", albumName = "潮汐记录", interval = "04:47"),
        ),
    )
}
