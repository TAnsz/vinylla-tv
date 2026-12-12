package com.vinylla.tv.metadata.model

/**
 * LRC 文本 -> [LyricLine] 列表的纯函数解析器。
 *
 * 行为（与 lx-music 的 kw/lyric.js 一致部分照抄，其余按契约 A2）：
 * - 只认行首连续出现的时间戳，正文里的 `[xx]` 不当时间戳；
 * - 时间戳支持 `[mm:ss]`、`[mm:ss.xx]`、`[mm:ss.xxx]`（小数位 1~3 位，按毫秒归一：
 *   "3" -> 300ms，"34" -> 340ms，"345" -> 345ms）；
 * - 不带时间戳的行（`[ti:...]`/`[ar:...]`/`[by:...]` 等 ID 标签、脏行、空行）整行丢弃；
 * - 有时间戳但正文为空的行保留（间奏），[LyricLine.text] 为空串；
 * - 一行多个时间戳展开成多行；
 * - 结果按 [LyricLine.timeMs] 升序（同值保持原有先后，稳定排序）；
 * - 空输入返回空列表，绝不抛异常。
 *
 * 无状态、无 IO、无平台依赖。
 */
object LrcParser {

    /** 时间戳：分 1~3 位、秒 1~2 位，小数分隔符兼容 `.` 与 `:`（后者给部分历史 LRC 用）。 */
    private val TIMESTAMP = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")

    /** 解析 LRC 文本，返回升序歌词行。 */
    fun parse(lrc: String): List<LyricLine> {
        if (lrc.isBlank()) return emptyList()

        val out = ArrayList<LyricLine>()
        for (rawLine in lrc.split('\n')) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            // 只收集行首连续的时间戳，正文中的方括号不再参与匹配。
            val stamps = ArrayList<MatchResult>(1)
            var cursor = 0
            while (true) {
                val m = TIMESTAMP.find(line, cursor) ?: break
                if (m.range.first != cursor) break
                stamps.add(m)
                cursor = m.range.last + 1
            }
            if (stamps.isEmpty()) continue

            val text = line.substring(cursor).trim()
            for (m in stamps) {
                out.add(LyricLine(timeMsOf(m), text))
            }
        }

        out.sortBy { it.timeMs }
        return out
    }

    private fun timeMsOf(m: MatchResult): Long {
        val minutes = m.groupValues[1].toLongOrNull() ?: 0L
        val seconds = m.groupValues[2].toLongOrNull() ?: 0L
        val fraction = m.groupValues[3]
        val millis = if (fraction.isEmpty()) 0L else fraction.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        return minutes * 60_000L + seconds * 1_000L + millis
    }
}
