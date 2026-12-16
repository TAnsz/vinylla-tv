package com.vinylla.tv.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import com.vinylla.tv.designsystem.perf.PerfCounters
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import coil.compose.AsyncImage

/**
 * 通用控件：顶栏 Tab 胶囊、按钮、开关、标签、封面、波形、迷你播放器、遥控器提示条、状态卡。
 *
 * 约定与 [GlassLists] 一致：组件自己持有焦点状态并把 `focused` 交给
 * [GlassSurface]，调用方不写焦点分支；所有尺寸、颜色、字阶取自 [GlassTokens]。
 */

/** 主色渐变画刷：主按钮、进度已完成段、波形。 */
val PrimaryGradient: Brush
    get() = Brush.horizontalGradient(listOf(GlassTokens.PrimaryStart, GlassTokens.PrimaryEnd))

/** 次色渐变画刷：进度渐变尾、薄荷状态。 */
val SecondaryGradient: Brush
    get() = Brush.horizontalGradient(listOf(GlassTokens.SecondaryStart, GlassTokens.SecondaryEnd))

/**
 * 封面：有图走 Coil 加载，失败或无图退到渐变占位。
 * 业务层只需要给 URL，不需要判断「有没有图」。
 *
 * P3 预烘（对照 Aerial AppTile.kt:417）：圆角裁切不再走 `Modifier.clip`（每帧
 * path/mask 裁切在 MiTV 上单帧 11ms→15-72ms），改 `drawWithCache`——尺寸不变时
 * 缓存渐变笔刷与圆角 Outline，每帧只做「单次 drawImage + clipPath」，内容变化
 * （尺寸/圆角/配色）才失效重烘。
 */
@Composable
fun GlassCover(
    url: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(GlassTokens.RadiusCard),
    accent: Pair<Color, Color> = GlassTokens.PrimaryStart to GlassTokens.PrimaryEnd,
    contentDescription: String? = null,
) {
    // perf: debug counter —— 封面每次重组 +1（release 由 enabled 开关短路）
    SideEffect { PerfCounters.bump(PerfCounters.Counter.COVER) }
    Box(
        modifier = modifier
            // perf: debug counter —— 封面每次绘制 +1（区分重组 vs 绘制；先计数再画，
            // 不改绘制路径本身）
            .drawWithContent {
                PerfCounters.bump(PerfCounters.Counter.COVER_DRAW)
                drawContent()
            }
            .drawWithCache {
                // 缓存段：尺寸/shape/accent 不变只执行一次（P3 预烘，对照 Aerial AppTile）。
                // toPath 是 designsystem 同包共用 helper（FocusRing.kt:183）。
                val path = shape.toPath(size, layoutDirection, this)
                val placeholder = Brush.linearGradient(listOf(accent.first, accent.second))
                onDrawWithContent {
                    // 渐变占位底（有图时被图像盖住，无图/加载中可见）。
                    drawRect(placeholder)
                    // 子内容（AsyncImage）画进圆角 path：等效 clip 但 path 只烘一次。
                    clipPath(path) {
                        this@onDrawWithContent.drawContent()
                    }
                }
            },
    ) {
        if (!url.isNullOrBlank()) {
            // P1 卡顿优化：全局 ImageLoader 在 VinyllaApp 配置（内存 25%/磁盘 200MB/
            // 无 crossfade）；AsyncImage 按最终绘制尺寸解码（Coil 内建 resolveSize），
            // 同 URL 不同尺寸的请求 key 自带目标尺寸，互不混缓存。
            AsyncImage(
                model = url,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/**
 * 顶栏 Tab 胶囊：高 56dp，未选中白 45%，选中白 78% + 主色描边 + 主色文字。
 * 自绘而不是 `tv-material3.Button`，避免 Material 默认深色 ripple。
 */
@Composable
fun GlassTabPill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(GlassTokens.RadiusPill)

    Box(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            // 设计稿 56px / 最小宽 120px（px ÷ 2 见 GlassTokens 尺寸口径）
            .height(28.dp)
            .defaultMinSize(minWidth = 60.dp)
            .vinyllaFocusScale(focused)
            .onFocusChanged { focused = it.isFocused }
            // 不加 focusable()：clickable 已让节点可聚焦，再加会出现两个 focus target，
            // 导致方向键导航异常（对齐 JetStream 的 Button(focusable(enabled = false))）。
            .clickable(onClick = onClick)
            .semantics { contentDescription = label }
            .vinyllaFocusBorder(focused = focused, shape = shape)
            .clip(shape)
            .background(
                if (selected || focused) GlassTokens.SurfaceL3 else GlassTokens.SurfaceL1,
            )
            .border(
                border = BorderStroke(
                    width = if (selected) 1.dp else GlassTokens.StrokeWidth,
                    color = if (selected) GlassTokens.PrimaryStart else GlassTokens.StrokeColor,
                ),
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) GlassTokens.PrimaryStart else GlassTokens.Ink,
            style = GlassTokens.TypeRow,
            modifier = Modifier.padding(horizontal = GlassTokens.SpaceXl),
        )
    }
}

/** 按钮三种形态：主按钮=主色实心胶囊；次按钮=白玻璃胶囊；文字按钮=主色文字。 */
enum class GlassButtonKind { Primary, Secondary, Text }

@Composable
fun GlassButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: GlassButtonKind = GlassButtonKind.Secondary,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(GlassTokens.RadiusPill)

    val base = modifier
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .vinyllaFocusScale(focused)
        .onFocusChanged { focused = it.isFocused }
        // 不加 focusable()：clickable 已让节点可聚焦，再加会出现两个 focus target。
        .clickable(enabled = enabled, onClick = onClick)
        .semantics { contentDescription = label }

    if (kind == GlassButtonKind.Text) {
        Box(
            modifier = base
                // 设计稿 56px / 最小宽 96px
                .height(28.dp)
                .defaultMinSize(minWidth = 48.dp)
                .vinyllaFocusBorder(focused = focused, shape = shape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = if (enabled) GlassTokens.PrimaryStart else GlassTokens.InkMuted,
                style = GlassTokens.TypeRow,
                modifier = Modifier.padding(horizontal = GlassTokens.SpaceL),
            )
        }
        return
    }

    val primary = kind == GlassButtonKind.Primary
    Box(
        modifier = base
            // 设计稿 72px / 最小宽 180px
            .height(36.dp)
            .defaultMinSize(minWidth = 90.dp)
            .vinyllaFocusScale(focused)
            .vinyllaFocusBorder(focused = focused, shape = shape)
            .clip(shape)
            .then(
                if (primary) {
                    Modifier.background(
                        if (enabled) {
                            PrimaryGradient
                        } else {
                            Brush.horizontalGradient(
                                listOf(
                                    GlassTokens.InkMuted.copy(alpha = 0.35f),
                                    GlassTokens.InkMuted.copy(alpha = 0.35f),
                                ),
                            )
                        },
                    )
                } else {
                    Modifier
                        .background(
                            if (focused) GlassTokens.SurfaceL3 else GlassTokens.SurfaceL2,
                        )
                        .border(BorderStroke(GlassTokens.StrokeWidth, GlassTokens.StrokeColor), shape)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS),
            modifier = Modifier.padding(horizontal = GlassTokens.SpaceXl),
        ) {
            leading?.invoke()
            Text(
                text = label,
                color = if (primary) GlassTokens.OnPrimary else GlassTokens.Ink,
                style = GlassTokens.TypeRow,
                maxLines = 1,
            )
        }
    }
}

/** 开关：56×32 胶囊，开=主色渐变，关=白 45% + 灰描边。
 * P2：进度动画值只在 draw/offset-lambda 层读（offset{} 是 draw 阶段回调），
 * 不进 composition——动画期间不重组本组件。 */
@Composable
fun GlassSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(GlassTokens.MotionMillis, easing = GlassMotionEasing),
        label = "switch",
    )
    Box(
        modifier = modifier
            // 设计稿 56×32px
            .size(width = 28.dp, height = 16.dp)
            .clip(CircleShape)
            .background(GlassTokens.SurfaceL1)
            .border(BorderStroke(1.dp, GlassTokens.StrokeColor), CircleShape)
            .drawWithContent {
                // 填充层并入 draw：alpha 随动画走，不重组。
                drawContent()
                drawRect(brush = PrimaryGradient, alpha = progress)
            },
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                // 轨道宽 28、滑块宽 13、左右各留 1.5：滑块可移动 12dp。
                .offset { IntOffset(x = kotlin.math.round(12.dp.roundToPx() * progress).toInt(), 0) }
                .size(13.dp)
                .clip(CircleShape)
                .background(GlassTokens.SurfaceL2),
        )
    }
}

/** 标签：音质、来源、状态等小胶囊。[tone] 为 null 时用中性白玻璃。 */
@Composable
fun GlassChip(
    label: String,
    modifier: Modifier = Modifier,
    tone: Color? = null,
) {
    val shape = RoundedCornerShape(GlassTokens.RadiusPill)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                if (tone != null) {
                    tone.copy(alpha = 0.16f)
                } else {
                    GlassTokens.SurfaceL2
                },
            )
            .border(BorderStroke(1.dp, GlassTokens.StrokeColor), shape)
            .padding(horizontal = GlassTokens.SpaceM, vertical = 3.dp),
    ) {
        Text(
            text = label,
            color = tone ?: GlassTokens.InkMuted,
            style = GlassTokens.TypeCaption,
            maxLines = 1,
        )
    }
}

/**
 * 波形：迷你播放器与队列当前曲的播放指示。
 * 纯装饰，不可聚焦；[playing] 为 false 时静态。
 */
@Composable
fun GlassWaveform(
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    barCount: Int = 5,
) {
    val transition = rememberInfiniteTransition(label = "wave")
    Row(
        modifier = modifier.height(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(barCount) { index ->
            val phase by transition.animateFloat(
                initialValue = 0.35f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 600 + index * 130, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "wave$index",
            )
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(if (playing) 14.dp * phase else 4.dp)
                    .clip(CircleShape)
                    .background(PrimaryGradient),
            )
        }
    }
}

/**
 * 迷你播放器胶囊：44×44 封面 + 曲名 + 歌手 + 波形 + 时间 + 圆形播放键；点击进入播放页。
 * 焦点落在整颗胶囊上，播放键是胶囊的主操作。
 */
@Composable
fun GlassMiniPlayer(
    title: String,
    artist: String,
    positionText: String,
    durationText: String,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    coverUrl: String? = null,
    focusRequester: FocusRequester? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(GlassTokens.RadiusPill)

    Row(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            // 设计稿 72px
            .height(36.dp)
            .vinyllaFocusScale(focused)
            .onFocusChanged { focused = it.isFocused }
            // 不加 focusable()：clickable 已让节点可聚焦，再加会出现两个 focus target。
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = "迷你播放器：$title - $artist，按确定进入播放页"
            }
            .vinyllaFocusScale(focused)
            .vinyllaFocusBorder(focused = focused, shape = shape)
            .clip(shape)
            .background(if (focused) GlassTokens.SurfaceL3 else GlassTokens.SurfaceL2)
            .border(BorderStroke(GlassTokens.StrokeWidth, GlassTokens.StrokeColor), shape)
            .padding(horizontal = GlassTokens.SpaceM),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
    ) {
        GlassCover(url = coverUrl, modifier = Modifier.size(GlassTokens.IconMd), shape = CircleShape)
        Column(modifier = Modifier.width(100.dp)) {
            Text(
                text = title,
                color = GlassTokens.Ink,
                style = GlassTokens.TypeBody,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$artist · $positionText / $durationText",
                color = GlassTokens.InkMuted,
                style = GlassTokens.TypeCaption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        GlassWaveform(playing = isPlaying)
        Box(
            modifier = Modifier.size(GlassTokens.IconMd).clip(CircleShape).background(PrimaryGradient),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (isPlaying) "❚❚" else "▶",
                color = GlassTokens.OnPrimary,
                style = GlassTokens.TypeBody,
            )
        }
    }
}

/** 遥控器提示条：右下角小玻璃胶囊，按页面切换文案。不可聚焦，只做提示。 */
@Composable
fun GlassRemoteHint(text: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(GlassTokens.RadiusPill)
    Box(
        modifier = modifier
            .clip(shape)
            .background(GlassTokens.SurfaceL1)
            .border(BorderStroke(1.dp, GlassTokens.StrokeColor), shape)
            .padding(horizontal = GlassTokens.SpaceL, vertical = GlassTokens.SpaceM),
    ) {
        Text(text = text, color = GlassTokens.InkMuted, style = GlassTokens.TypeCaption)
    }
}

/**
 * 空 / 错误状态卡：图标 + 标题 + 说明 + 1–2 颗按钮。
 * 状态文案由调用方给，组件不判断状态。
 * 12-13 反色/图标化修正：圆形底色改 SurfaceL3 浅底 + primary 图标（原 primary 渐变底上
 * 深色 glyph 文字反色不稳、且「♪」「!」文字当图标）；[glyphIcon] 为 null 时退回
 * 图标位不渲染，不再显示字符。
 */
@Composable
fun GlassStateCard(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    glyphIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    actions: (@Composable BoxScope.() -> Unit)? = null,
) {
    Column(
        modifier = modifier.width(360.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
    ) {
        if (glyphIcon != null) {
            Box(
                modifier = Modifier.size(48.dp).clip(CircleShape).background(GlassTokens.SurfaceL3),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Icon(
                    imageVector = glyphIcon,
                    contentDescription = null,
                    tint = GlassTokens.PrimaryStart,
                    modifier = Modifier.size(GlassTokens.IconLg),
                )
            }
        }
        Text(
            text = title,
            color = GlassTokens.Ink,
            style = GlassTokens.TypeSection,
            textAlign = TextAlign.Center,
        )
        Text(
            text = description,
            color = GlassTokens.InkMuted,
            style = GlassTokens.TypeBody,
            textAlign = TextAlign.Center,
        )
        if (actions != null) Box(content = actions)
    }
}

/** 区块标题：不可聚焦，纯文字；右侧可挂「查看全部」之类的文字按钮。 */
@Composable
fun GlassSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = GlassTokens.Ink,
            style = GlassTokens.TypeTitle,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}


