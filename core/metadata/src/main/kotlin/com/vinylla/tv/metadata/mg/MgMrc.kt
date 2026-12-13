package com.vinylla.tv.metadata.mg

/**
 * 咪咕 MRC 歌词解密（lx `mg/utils/mrc.js` 的 Kotlin 版）。
 *
 * MRC 是自研 TEA 变体 + 64 位字，不是标准加密库能直接解的：
 * - 文件是 hex 文本，每 16 个 hex 字符解析成一个**有符号 64 位**字（BigInt 溢出语义 = Kotlin Long 溢出）；
 * - 用 9 个 64 位常量 key 做 TEA 轮解密（轮数 `6 + 52/n`，delta 2654435769）；
 * - 解密后每个 64 位字按小端拆成 4 个 UTF-16LE code unit 拼回文本。
 *
 * 全部用 Kotlin `Long` 的二进制补码运算实现，和 lx 的 `toLong` 回绕一致；
 * 纯 JVM 可跑，单测用固定 hex 样例，不打网络。
 */
internal object MgMrc {

    private const val DELTA: Long = 2654435769L

    private const val MIN_LENGTH = 32

    /** lx `mg/utils/mrc.js keyArr`，9 个 64 位常量。 */
    private val KEY: LongArray = longArrayOf(
        27303562373562475L,
        18014862372307051L,
        22799692160172081L,
        34058940340699235L,
        30962724186095721L,
        27303523720101991L,
        27303523720101998L,
        31244139033526382L,
        28992395054481524L,
    )

    /**
     * 解密 MRC 文本；长度不足 32 或格式不对时原样返回（让上层 parse 自然失败，不抛）。
     */
    fun decrypt(data: String?): String {
        if (data == null || data.length < MIN_LENGTH) return data.orEmpty()
        val count = data.length / 16
        if (count <= 0) return data
        val words = LongArray(count)
        for (index in 0 until count) {
            words[index] = try {
                java.lang.Long.parseUnsignedLong(data.substring(index * 16, index * 16 + 16), 16)
            } catch (e: NumberFormatException) {
                return data
            }
        }
        teaDecrypt(words)
        val builder = StringBuilder(count * 4)
        for (word in words) {
            for (unit in 0 until 4) {
                val code = ((word ushr (16 * unit)) and 0xFFFF).toInt()
                builder.append(code.toChar())
            }
        }
        return builder.toString()
    }

    /** lx `teaDecrypt`：64 位字、就地解密。 */
    private fun teaDecrypt(data: LongArray) {
        val length = data.size
        if (length < 1) return
        var j2 = data[0]
        var j3 = (6L + 52L / length) * DELTA
        while (true) {
            val j4 = j3
            if (j4 == 0L) break
            val j5 = 3L and (j4 shr 2)
            var j6 = length
            while (true) {
                j6--
                if (j6 <= 0) break
                val j7 = data[j6 - 1]
                val keyIndex = ((3L and j6.toLong()) xor j5).toInt()
                val a = (j2 xor j4) + (j7 xor KEY[keyIndex])
                val b = ((j7 shr 5) xor (j2 shl 2)) + ((j2 shr 3) xor (j7 shl 4))
                j2 = data[j6] - (a xor b)
                data[j6] = j2
            }
            val j8 = data[length - 1]
            val keyIndex = j5.toInt()
            val a = (KEY[keyIndex] xor j8) + (j2 xor j4)
            val b = ((j8 shr 5) xor (j2 shl 2)) + ((j2 shr 3) xor (j8 shl 4))
            j2 = data[0] - (a xor b)
            data[0] = j2
            j3 = j4 - DELTA
        }
    }

    /**
     * MRC 明文 → 行级 LRC：`[起始,时长]字(字起始,字时长)...` 转 `[mm:ss.mmm]整行`，
     * 去掉逐字标签；`[ti:]`/`[ar:]` 这类标签行原样保留（LRC 解析器会忽略标签）。
     */
    fun parseToLrc(text: String): String {
        if (text.isBlank()) return ""
        val builder = StringBuilder()
        for (rawLine in text.replace("\r", "").split("\n")) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val match = LINE_TIME.find(line)
            if (match == null) {
                // 标签行（[ti:]/[ar:]）保留，纯说明行丢弃。
                if (line.startsWith("[") && line.contains(":")) builder.append(line).append('\n')
                continue
            }
            val startMs = match.groupValues[1].toLong()
            val words = line.substring(match.range.last + 1).replace(WORD_TIME, "")
            builder.append(formatLrcTime(startMs)).append(words).append('\n')
        }
        return builder.toString().trimEnd('\n')
    }

    private fun formatLrcTime(ms: Long): String {
        val total = ms.coerceAtLeast(0L)
        val minutes = total / 60_000
        val seconds = (total / 1_000) % 60
        val millis = total % 1_000
        return "[%02d:%02d.%03d]".format(minutes, seconds, millis)
    }

    private val LINE_TIME = Regex("^\\s*\\[(\\d+),\\d+]")
    private val WORD_TIME = Regex("\\(\\d+,\\d+\\)")
}
