package com.vinylla.tv.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.GlassButton
import com.vinylla.tv.designsystem.GlassButtonKind
import com.vinylla.tv.designsystem.GlassChip
import com.vinylla.tv.designsystem.GlassListRow
import com.vinylla.tv.designsystem.GlassSectionTitle
import com.vinylla.tv.designsystem.GlassStateCard
import com.vinylla.tv.designsystem.GlassSurface
import com.vinylla.tv.designsystem.GlassTier
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.GlassTrackRow
import com.vinylla.tv.designsystem.focusScale
import com.vinylla.tv.designsystem.formatDuration
import com.vinylla.tv.metadata.model.MusicMetadata

/**
 * 搜索页三态：输入前（键盘 + 热搜 + 历史）/ 结果 / 无结果。
 *
 * 搜索走 [SearchRepository]（酷我 provider）；本模块只负责展示与遥控器焦点。
 *
 * 遥控器导航：
 * - 进页焦点落在虚拟键盘的第一个字母；方向键在键盘内移动。
 * - 底部「清空 / 空格 / 删除 / 搜索」一行，「搜索」为默认主操作。
 * - 热搜条目可直接点，点了就以该关键词搜索。
 * - 提交后焦点落在第一条结果上（设计稿：提交后焦点落到第一条结果）。
 */
@Composable
fun SearchScreen(
    modifier: Modifier = Modifier,
    entryFocus: FocusRequester? = null,
    repository: SearchRepository = remember { KwSearchRepository() },
    onTrackClick: (MusicMetadata) -> Unit = {},
) {
    var query by remember { mutableStateOf("") }
    var state by remember { mutableStateOf<SearchUiState>(SearchUiState.Idle) }
    // 每次提交自增，用来在结果就绪时把焦点交给第一条结果。
    var submitCount by remember { mutableIntStateOf(0) }
    val resultFocus = remember { FocusRequester() }
    val keyFocusList = remember { List(KEYS.size) { FocusRequester() } }
    val firstFocus = remember { FocusRequester() }
    // 外层传入的入口焦点优先（Tab 行 Down 键直接进来），否则用页内兜底。
    val entry = entryFocus ?: firstFocus

    // 页内兜底时自己抢初始焦点；外层传了入口焦点就交给外层（Tab 行 Down / 切 Tab）。
    LaunchedEffect(Unit) {
        if (entryFocus == null) runCatching { firstFocus.requestFocus() }
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(
                start = GlassTokens.SafeMargin,
                end = GlassTokens.SafeMargin,
                top = GlassTokens.SpaceS,
                bottom = GlassTokens.SpaceXl,
            ),
        horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXl),
    ) {
        // 左：搜索面板（输入框 + 键盘）。
        GlassSurface(
            modifier = Modifier.width(640.dp),
            shape = RoundedCornerShape(GlassTokens.RadiusPanel),
            tier = GlassTier.L2,
            contentPadding = GlassTokens.SpaceXl,
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
            ) {
                Text(text = "搜索", color = GlassTokens.Ink, style = GlassTokens.TypeHeadline)
                SearchField(query = query)

                Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
                    KEYS.chunked(6).forEachIndexed { rowIndex, row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
                            row.forEachIndexed { colIndex, key ->
                                val flatIndex = rowIndex * 6 + colIndex
                                KeyCap(
                                    label = key,
                                    focusRequester = if (flatIndex == 0) entry else keyFocusList[flatIndex],
                                    onClick = { query += key },
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
                    GlassButton(
                        label = "清空",
                        onClick = {
                            query = ""
                            state = SearchUiState.Idle
                        },
                        modifier = Modifier.weight(1f),
                    )
                    GlassButton(
                        label = "空格",
                        onClick = { query += " " },
                        modifier = Modifier.weight(1f),
                    )
                    GlassButton(
                        label = "删除",
                        onClick = { query = query.dropLast(1) },
                        modifier = Modifier.weight(1f),
                    )
                    GlassButton(
                        label = "搜索",
                        kind = GlassButtonKind.Primary,
                        onClick = {
                            submitCount++
                            state = SearchUiState.Loading
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // 右：输入前 / 结果 / 无结果。
        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
            when (val current = state) {
                SearchUiState.Idle -> SearchIdlePanel(
                    hot = HOT_SEARCHES,
                    history = EMPTY_HISTORY,
                    onKeywordClick = { keyword ->
                        query = keyword
                        submitCount++
                        state = SearchUiState.Loading
                    },
                )

                SearchUiState.Loading -> SearchLoadingPanel(query = query)

                is SearchUiState.Results -> SearchResultsPanel(
                    query = current.query,
                    results = current.items,
                    total = current.total,
                    focusRequester = resultFocus,
                    onTrackClick = onTrackClick,
                )

                is SearchUiState.Empty -> GlassStateCard(
                    title = "没有找到「${current.query}」",
                    description = "换个关键词试试，或从下面的推荐词开始。",
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
                        RECOMMENDED_KEYWORDS.take(2).forEach { keyword ->
                            GlassButton(
                                label = keyword,
                                onClick = {
                                    query = keyword
                                    submitCount++
                                    state = SearchUiState.Loading
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    // 提交搜索：以 submitCount 为 key，同一关键词连续提交两次也会重新请求。
    LaunchedEffect(submitCount) {
        if (submitCount == 0) return@LaunchedEffect
        val keyword = query.trim()
        if (keyword.isEmpty()) {
            state = SearchUiState.Idle
            return@LaunchedEffect
        }
        state = SearchUiState.Loading
        val result = repository.search(keyword)
        state = if (result.isEmpty()) {
            SearchUiState.Empty(keyword)
        } else {
            SearchUiState.Results(keyword, result, result.size)
        }
    }

    // 结果就绪后把焦点交给第一条结果。
    LaunchedEffect(state) {
        if (state is SearchUiState.Results) runCatching { resultFocus.requestFocus() }
    }
}

/** 搜索页 UI 状态。 */
sealed interface SearchUiState {
    data object Idle : SearchUiState
    data object Loading : SearchUiState
    data class Results(val query: String, val items: List<MusicMetadata>, val total: Int) : SearchUiState
    data class Empty(val query: String) : SearchUiState
}

/** 搜索仓库：把 provider 细节挡在 feature 之外。 */
interface SearchRepository {
    suspend fun search(keyword: String): List<MusicMetadata>
}

/** 输入框：只读展示当前关键词，不可聚焦（遥控器用虚拟键盘输入）。 */
@Composable
private fun SearchField(query: String) {
    GlassSurface(
        modifier = Modifier.fillMaxWidth().height(72.dp),
        shape = RoundedCornerShape(GlassTokens.RadiusPill),
        tier = GlassTier.L3,
        contentPadding = GlassTokens.SpaceL,
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
        ) {
            Text(text = "🔍", color = GlassTokens.PrimaryStart, style = GlassTokens.TypeBodyLarge)
            Text(
                text = query.ifEmpty { "输入歌名、歌手或首字母拼音…" },
                color = if (query.isEmpty()) GlassTokens.InkMuted else GlassTokens.Ink,
                style = GlassTokens.TypeBodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 虚拟键盘的单个键帽。 */
@Composable
private fun KeyCap(
    label: String,
    focusRequester: FocusRequester,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }

    GlassSurface(
        modifier = Modifier
            .size(width = 88.dp, height = 72.dp)
            .focusRequester(focusRequester)
            .focusScale(focused)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(GlassTokens.RadiusChip),
        tier = if (focused) GlassTier.L3 else GlassTier.L2,
        focused = focused,
        contentPadding = GlassTokens.SpaceS,
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = if (focused) GlassTokens.PrimaryStart else GlassTokens.Ink,
                style = GlassTokens.TypeCardTitle,
            )
        }
    }
}

/** 输入前：热搜榜 + 最近搜索。 */
@Composable
private fun SearchIdlePanel(
    hot: List<HotSearch>,
    history: List<String>,
    onKeywordClick: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL)) {
        GlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(GlassTokens.RadiusPanel),
            tier = GlassTier.L2,
            contentPadding = GlassTokens.SpaceXl,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
                GlassSectionTitle(
                    title = "热搜榜",
                    trailing = {
                        Text(
                            text = "实时更新",
                            color = GlassTokens.InkMuted,
                            style = GlassTokens.TypeCaption,
                        )
                    },
                )
                Spacer(modifier = Modifier.height(GlassTokens.SpaceS))
                hot.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
                        pair.forEach { item ->
                            HotSearchRow(
                                item = item,
                                modifier = Modifier.weight(1f),
                                onClick = { onKeywordClick(item.keyword) },
                            )
                        }
                    }
                }
            }
        }

        GlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(GlassTokens.RadiusPanel),
            tier = GlassTier.L2,
            contentPadding = GlassTokens.SpaceXl,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
                GlassSectionTitle(title = "最近搜索")
                if (history.isEmpty()) {
                    Text(
                        text = "还没有搜索记录",
                        color = GlassTokens.InkMuted,
                        style = GlassTokens.TypeCaption,
                    )
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
                        items(history, key = { it }) { keyword ->
                            GlassChip(label = keyword)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HotSearchRow(
    item: HotSearch,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    GlassListRow(
        title = item.keyword,
        subtitle = item.artist,
        modifier = modifier.height(80.dp),
        leading = {
            Text(
                text = item.rank.toString().padStart(2, '0'),
                color = GlassTokens.PrimaryStart,
                style = GlassTokens.TypeNumeric,
                modifier = Modifier.width(40.dp),
            )
        },
        onClick = onClick,
    )
}

/** 搜索中。 */
@Composable
private fun SearchLoadingPanel(query: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = "正在搜索「$query」…",
            color = GlassTokens.InkMuted,
            style = GlassTokens.TypeBodyLarge,
        )
    }
}

/** 结果页：标题 + 单曲列表 + 「已显示 n / N 条」。 */
@Composable
private fun SearchResultsPanel(
    query: String,
    results: List<MusicMetadata>,
    total: Int,
    focusRequester: FocusRequester,
    onTrackClick: (MusicMetadata) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "搜索「$query」",
                color = GlassTokens.Ink,
                style = GlassTokens.TypeTitle,
                modifier = Modifier.weight(1f),
            )
            // 一期只接酷我一个源；多源筛选 UI 留到 M3 扩源后。
            GlassChip(label = "酷我", tone = GlassTokens.PrimaryStart)
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            contentPadding = PaddingValues(bottom = GlassTokens.SpaceL),
        ) {
            itemsIndexed(results, key = { _, item -> item.songmid }) { index, item ->
                GlassTrackRow(
                    title = item.name,
                    subtitle = "${item.singer} · ${item.albumName}",
                    duration = formatDuration(item.intervalSec),
                    index = index + 1,
                    focusRequester = if (index == 0) focusRequester else null,
                    onClick = { onTrackClick(item) },
                )
            }
        }
        Text(
            text = "已显示 ${results.size} / $total 条",
            color = GlassTokens.InkMuted,
            style = GlassTokens.TypeCaption,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

/** 热搜条目。 */
data class HotSearch(val rank: Int, val keyword: String, val artist: String)

private val HOT_SEARCHES = listOf(
    HotSearch(1, "晴天", "周杰伦"),
    HotSearch(2, "七里香", "周杰伦"),
    HotSearch(3, "稻香", "周杰伦"),
    HotSearch(4, "夜曲", "周杰伦"),
    HotSearch(5, "花海", "周杰伦"),
    HotSearch(6, "告白气球", "周杰伦"),
    HotSearch(7, "她说", "林俊杰"),
    HotSearch(8, "爱人错过", "告五人"),
)

private val RECOMMENDED_KEYWORDS = listOf("周杰伦", "林俊杰", "告五人", "陈奕迅")

private val EMPTY_HISTORY: List<String> = emptyList()

/** 虚拟键盘字母表：遥控器输入首字母拼音。 */
private val KEYS = ('A'..'Z').map { it.toString() }
