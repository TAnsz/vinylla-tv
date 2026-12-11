package com.vinylla.tv.feature.home.mock

import androidx.compose.ui.graphics.Color
import com.vinylla.tv.player.model.Track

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

data class HomeData(
    val featured: List<MockFeatured>,
    val playlists: List<MockPlaylist>,
    val tracks: List<Track>,
    val recent: List<Track>,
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
            Track(songmid = "t1", name = "海面信号", singer = "林屿", interval = "04:12"),
            Track(songmid = "t2", name = "晚风便利店", singer = "白桃汽水", interval = "03:41"),
            Track(songmid = "t3", name = "折返跑", singer = "北纬三十度", interval = "03:58"),
            Track(songmid = "t4", name = "铅笔与雨", singer = "苏杭", interval = "04:36"),
            Track(songmid = "t5", name = "夜班公交", singer = "无名乐队", interval = "05:02"),
            Track(songmid = "t6", name = "第七次日出", singer = "海岸线", interval = "03:27"),
        ),
        recent = listOf(
            Track(songmid = "r1", name = "旧磁带", singer = "阿澈", interval = "03:19"),
            Track(songmid = "r2", name = "二月来信", singer = "青柠", interval = "04:05"),
            Track(songmid = "r3", name = "回声走廊", singer = "沈夏", interval = "03:48"),
            Track(songmid = "r4", name = "把灯调暗", singer = "木南", interval = "04:22"),
            Track(songmid = "r5", name = "远方来信", singer = "白桃汽水", interval = "03:33"),
        ),
    )
}
