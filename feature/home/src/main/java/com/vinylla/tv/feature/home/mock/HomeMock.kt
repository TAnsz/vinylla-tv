package com.vinylla.tv.feature.home.mock

import androidx.compose.ui.graphics.Color

/**
 * 首页 mock 数据。
 *
 * 只存在于 feature/home 内部，真实曲目模型字段轮廓由总管统一下发后替换，
 * 不对外暴露、也不进 core 下任何模块。
 */

data class MockFeatured(
    val id: String,
    val title: String,
    val subtitle: String,
    val description: String,
)

data class MockPlaylist(
    val id: String,
    val title: String,
    val subtitle: String,
    val trackCount: Int,
)

data class MockTrack(
    val id: String,
    val title: String,
    val artist: String,
    val duration: String,
)

data class HomeData(
    val featured: List<MockFeatured>,
    val playlists: List<MockPlaylist>,
    val tracks: List<MockTrack>,
    val recent: List<MockTrack>,
)

/** 卡片封面的渐变色板（占位图，真实封面接入后替换）。 */
val HomePalette: List<Pair<Color, Color>> = listOf(
    Color(0xFF3A6BFF) to Color(0xFF8E5CFF),
    Color(0xFF00B7C3) to Color(0xFF3A6BFF),
    Color(0xFFFF5C8A) to Color(0xFFFF9A4D),
    Color(0xFF35C27A) to Color(0xFF00A6B7),
    Color(0xFF9A6BFF) to Color(0xFFFF6FB5),
    Color(0xFFFFB347) to Color(0xFFFF5C5C),
)

object HomeMock {

    val data: HomeData = HomeData(
        featured = listOf(
            MockFeatured(
                id = "f1",
                title = "夜色漫游",
                subtitle = "每日推荐 · 30 首",
                description = "合成器与慢节拍，适合夜里一个人听完。",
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
            MockPlaylist("p1", "华语独立", "新歌与冷门好歌", 48),
            MockPlaylist("p2", "合成器浪潮", "复古电子精选", 36),
            MockPlaylist("p3", "城市民谣", "慢速与叙事", 52),
            MockPlaylist("p4", "电影原声", "配乐与主题", 29),
            MockPlaylist("p5", "爵士夜话", "小编制与即兴", 41),
            MockPlaylist("p6", "后摇长篇", "十分钟以上", 22),
        ),
        tracks = listOf(
            MockTrack("t1", "海面信号", "林屿", "04:12"),
            MockTrack("t2", "晚风便利店", "白桃汽水", "03:41"),
            MockTrack("t3", "折返跑", "北纬三十度", "03:58"),
            MockTrack("t4", "铅笔与雨", "苏杭", "04:36"),
            MockTrack("t5", "夜班公交", "无名乐队", "05:02"),
            MockTrack("t6", "第七次日出", "海岸线", "03:27"),
        ),
        recent = listOf(
            MockTrack("r1", "旧磁带", "阿澈", "03:19"),
            MockTrack("r2", "二月来信", "青柠", "04:05"),
            MockTrack("r3", "回声走廊", "沈夏", "03:48"),
            MockTrack("r4", "把灯调暗", "木南", "04:22"),
            MockTrack("r5", "远方来信", "白桃汽水", "03:33"),
        ),
    )
}
