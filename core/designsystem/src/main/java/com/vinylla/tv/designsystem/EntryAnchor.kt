package com.vinylla.tv.designsystem

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp

/**
 * 进内容锚点（trampoline，焦点契约 §「Loading 态页面进不去」修复）：
 *
 * 背景：`entryFocus`（容器 contentFocus）挂在页内首项上，而首项在 Loading/
 * 错误/空态不存在 → requestFocus 必然失败（0.12.7 真机 KeyWire `failed (final)
 * after 30 frames`）。
 *
 * 本组件是页面根容器上一个**始终存在**的可聚焦锚点（1dp 透明）：
 * - 容器请求焦点 → 锚点拿到（不再依赖首项是否已挂载）；
 * - 锚点拿到焦点后**转交一次**给页内首项（[firstItemFocus]）；首项未就绪时
 *   保持 pending，[readyKey] 变化（Loading→Content）后再转交一次——**只转交一次**
 *   （[transferred] 防重，用户在锚点/首项间手动移动后不再抢）。
 * - 锚点获得焦点这个事实经 [onAnchored] 上报容器（事件驱动，容器据此清 pending，
 *   不再限时放弃）。
 *
 * 纯展示级组件：1dp 透明、无视觉、不画环（它不是用户目标，只是中转站）。
 */
@Composable
fun EntryAnchor(
    /** 容器请求进内容用的 requester（= 页面 entryFocus）。 */
    entryFocus: FocusRequester,
    /** 页内首项的 requester；null = 该页首焦点常驻（锚点自身就是终点）。 */
    firstItemFocus: FocusRequester?,
    /** 页内容就绪信号：Loading→Content 变化时再尝试一次转交。 */
    readyKey: Any?,
    /** 锚点拿到焦点时回调（容器清 pendingEnterContent 用）。 */
    onAnchored: () -> Unit = {},
    /**
     * 转交判据（总管 12-16 契约第 1 条）：只有容器**显式进入内容**
     * （→ / 确定键置 pendingEnterContent）时，锚点拿到焦点才把焦点转交给
     * 页内首项；rail ↑/↓ 切页绝不允许转交（焦点必须留在 rail 新项）。
     * 默认 { true } 兼容旧调用；容器传 { pendingEnterContent } 即收紧。
     */
    canTransfer: () -> Boolean = { true },
    /**
     * 兜底（总管 12-16 Bug1）：canTransfer 为 false 但锚点确实拿到焦点
     * （rail 钉焦点竞争失败的时序差）时回调——容器把焦点还给当前 rail 项，
     * 别让焦点停在 1dp 透明锚点上。
     */
    onRejectTransfer: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var transferred by remember { mutableStateOf(false) }
    var anchored by remember { mutableStateOf(false) }

    LaunchedEffect(entryFocus, firstItemFocus) { transferred = false }

    // 内容就绪（或 readyKey 变化）时：若还没转交过且锚点仍持有焦点，再试一次。
    // 注意：进入时 pendingEnterContent 已被 onAnchored 清掉，这里不能再依赖 canTransfer()
    // ——锚点仍持焦本身就说明容器把焦点送了进来（被拒绝的路径 onRejectTransfer 已把焦点还回 rail，
    // anchored 会变 false）。否则 Loading 期间按 → 会永远停在 1dp 锚点上。
    LaunchedEffect(readyKey) {
        if (anchored && !transferred && firstItemFocus != null) {
            val ok = runCatching { firstItemFocus.requestFocus() }.isSuccess
            if (ok) transferred = true
        }
    }

    Box(
        modifier = modifier
            .size(1.dp)
            .focusRequester(entryFocus)
            .onFocusChanged {
                if (it.isFocused && !anchored) {
                    anchored = true
                    // 顺序契约（Bug1 修法）：先判 canTransfer 并转交，**最后**才
                    // onAnchored() 清 pending——此前反着写，onAnchored 把
                    // pendingEnterContent 清成 false 后 canTransfer() 恒 false，
                    // 焦点停在 1dp 透明锚点上（→ 进内容「像没进」的真因）。
                    val mayTransfer = canTransfer()
                    if (mayTransfer && !transferred && firstItemFocus != null) {
                        val ok = runCatching { firstItemFocus.requestFocus() }.isSuccess
                        if (ok) transferred = true
                    }
                    onAnchored()
                    // 异常路径兜底：不允许转交但锚点拿到了焦点——焦点还回 rail。
                    if (!mayTransfer) onRejectTransfer()
                }
                if (!it.isFocused) anchored = false
            }
            .focusable(),
    )
}
