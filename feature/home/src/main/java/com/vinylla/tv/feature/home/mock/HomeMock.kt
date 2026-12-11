package com.vinylla.tv.feature.home.mock

import androidx.compose.ui.graphics.Color
import com.vinylla.tv.player.model.Track

/**
 * 首页 mock 数据。
 *
 * 只存在于 feature/home 内部，真实曲目模型字段轮廓由总管统一下发后替换，
 * 不对外暴露、也不进 core 下任何模块。
 */

/** 主视觉大卡：左封面 + 歌名 + 歌手/年份/专辑 + 描述 + 两颗胶囊。 */
data class MockFeatured(
    val id: String,
    val title: String,
    val subtitle: String,
    val description: String,
    val coverUrl: String? = null,
)

data class MockPlaylist(
    val id: String,
    val title: String,
    val subtitle: String,
    val trackCount: Int,
    val coverUrl: String? = null,
)

data class HomeData(
    val featured: List<MockFeatured>,
    val playlists: List<MockPlaylist>,
    val tracks: List<Track>,
    val recent: List<Track>,
)

/** 卡片封面的渐变色板（占位图，真实封面接入后替换）。 */
val HomePalette: List<Pair<Color, Color>> = listOf(
    Color(0xFF5B6BFF) to Color(0xFF8B7BFF),
    Color(0xFF2ED3C6) to Color(0xFF7BE8D8),
    Color(0xFFFF8A6B) to Color(0xFFFFC9E0),
    Color(0xFF7BE8D8) to Color(0xFFB9CBFF),
    Color(0xFF8B7BFF) to Color(0xFFFFC9E0),
    Color(0xFFFFD3C4) to Color(0xFFFF8A6B),
)

object HomeMock {

    val data: HomeData = HomeData(
        featured = listOf(
            MockFeatured(
                id = "f1",
                title = "七里香",
                subtitle = "周杰伦 · 2004 · 专辑",
                description = "窗外的麻雀在电线杆上多嘴，你说这一句很有夏天的感觉。以诗意吉他与东方旋律勾勒出盛夏午后的温柔记忆。",
            ),
            MockFeatured(
                id = "f2",
                title = "通勤循环",
                subtitle = "编辑精选 · 42 首",
                description = "二十分钟一组的轻快律动，地铁上刚好一轮。",
            ),
            MockFeatured(
                id = "f3",
                title = "周末现场",
                subtitle = "现场录音 · 18 首",
                description = "不插电与小型 Livehouse 现场，保留欢呼声。",
            ),
            MockFeatured(
                id = "f4",
                title = "深夜钢琴",
                subtitle = "纯音乐 · 25 首",
                description = "低饱和度的钢琴与弦乐，屏幕调暗一点更好。",
            ),
        ),
        playlists = listOf(
            MockPlaylist("p1", "盛夏夜曲集", "Vinylla 精选", 32),
            MockPlaylist("p2", "薄荷微风电音", "Vinylla 精选", 32),
            MockPlaylist("p3", "日落蜜桃律动", "Vinylla 精选", 32),
            MockPlaylist("p4", "藕粉复古黑胶", "Vinylla 精选", 32),
            MockPlaylist("p5", "青蓝深海漫游", "Vinylla 精选", 32),
            MockPlaylist("p6", "后摇长篇", "十分钟以上", 22),
        ),
        tracks = listOf(
            Track(songmid = "t1", name = "稻香", singer = "周杰伦", albumName = "魔杰座", interval = "03:43"),
            Track(songmid = "t2", name = "晴天", singer = "周杰伦", albumName = "叶惠美", interval = "04:29"),
            Track(songmid = "t3", name = "花海", singer = "周杰伦", albumName = "魔杰座", interval = "04:24"),
            Track(songmid = "t4", name = "告白气球", singer = "周杰伦", albumName = "周杰伦的床边故事", interval = "03:35"),
            Track(songmid = "t5", name = "夜曲", singer = "周杰伦", albumName = "十一月的萧邦", interval = "03:46"),
            Track(songmid = "t6", name = "七里香", singer = "周杰伦", albumName = "七里香", interval = "04:59"),
        ),
        recent = listOf(
            Track(songmid = "r1", name = "夜曲", singer = "周杰伦", albumName = "十一月的萧邦", interval = "03:46"),
            Track(songmid = "r2", name = "搁浅", singer = "周杰伦", albumName = "七里香", interval = "04:00"),
            Track(songmid = "r3", name = "简单爱", singer = "周杰伦", albumName = "范特西", interval = "04:30"),
            Track(songmid = "r4", name = "一路向北", singer = "周杰伦", albumName = "十一月的萧邦", interval = "04:55"),
            Track(songmid = "r5", name = "远方来信", singer = "白桃汽水", albumName = "夏夜延长线", interval = "03:33"),
        ),
    )
}
