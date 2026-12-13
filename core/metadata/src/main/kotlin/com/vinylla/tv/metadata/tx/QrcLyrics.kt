package com.vinylla.tv.metadata.tx

/**
 * QRC 明文 → 行级 LRC + 逐字 LRC（lx `tx/lyric.js parseLyric` 的 Kotlin 版）。
 *
 * QRC 每行形如 `[起始ms,行时长]字(字起始ms,字时长)字(…)`。
 * - [Result.lyric] 只留行级时间轴，给现有播放页歌词用；
 * - [Result.lxlyric] 带 `<相对起始ms,时长>` 逐字标签，供后续逐字渲染，现阶段先原样带出。
 *
 * 标签行只保留 `[offset:]`（与 lx 一致），`[ti:]/[ar:]` 等不进入歌词正文。
 */
internal object QrcLyrics {

    data class Result(val lyric: String, val lxlyric: String)

    fun parse(plain: String): Result {
        val content = extractContent(plain)
        val lyric = StringBuilder()
        val lxlyric = StringBuilder()
        for (rawLine in content.replace("\r", "").split("\n")) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val match = LINE_TIME.find(line)
            if (match == null) {
                if (line.startsWith("[offset")) {
                    lyric.append(line).append('\n')
                    lxlyric.append(line).append('\n')
                }
                continue
            }
            val startMs = match.groupValues[1].toLong()
            val words = line.substring(match.range.last + 1)
            val timeTag = formatTime(startMs)
            lyric.append(timeTag).append(WORD_TIME.replace(words, "")).append('\n')

            val tags = WORD_TIME.findAll(words).toList()
            if (tags.isNotEmpty()) {
                val parts = words.split(WORD_TIME)
                lxlyric.append(timeTag)
                tags.forEachIndexed { index, tag ->
                    val numbers = TAG_NUMBERS.find(tag.value)
                    if (numbers != null) {
                        val wordStart = numbers.groupValues[1].toLong()
                        val duration = numbers.groupValues[2]
                        lxlyric.append('<')
                            .append((wordStart - startMs).coerceAtLeast(0L))
                            .append(',')
                            .append(duration)
                            .append('>')
                    }
                    lxlyric.append(parts.getOrElse(index) { "" })
                }
                lxlyric.append('\n')
            }
        }
        return Result(
            lyric = lyric.toString().trimEnd('\n'),
            lxlyric = lxlyric.toString().trimEnd('\n'),
        )
    }

    /** 取 `LyricContent="…"` 里的正文；没有该属性时原文当正文。 */
    private fun extractContent(plain: String): String {
        val marker = "LyricContent=\""
        val start = plain.indexOf(marker)
        if (start < 0) return plain
        val from = start + marker.length
        val end = plain.indexOf("\"/>", from).takeIf { it >= 0 }
            ?: plain.indexOf("\" />", from).takeIf { it >= 0 }
            ?: plain.length
        return plain.substring(from, end)
    }

    private fun formatTime(ms: Long): String {
        val total = ms.coerceAtLeast(0L)
        val minutes = total / 60_000
        val seconds = (total / 1_000) % 60
        val millis = total % 1_000
        return "[%02d:%02d.%03d]".format(minutes, seconds, millis)
    }

    private val LINE_TIME = Regex("^\\[(\\d+),\\d+]")
    private val WORD_TIME = Regex("\\(\\d+,\\d+\\)")
    private val TAG_NUMBERS = Regex("\\((\\d+),(\\d+)\\)")
}
