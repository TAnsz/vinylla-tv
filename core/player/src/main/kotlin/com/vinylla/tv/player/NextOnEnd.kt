package com.vinylla.tv.player

/**
 * 「播完自动下一首」的纯决策（可 JVM 单测，PlayerController 不可实例化——ExoPlayer）。
 */
sealed interface NextOnEnd {
    /** 同一首从头再播（SINGLE_LOOP / SHUFFLE 单曲队列退化）。 */
    data object ReplayCurrent : NextOnEnd

    /** 切到队列第 [index] 首。 */
    data class PlayAt(val index: Int) : NextOnEnd

    /** 停住（SEQUENTIAL 到末首 → stop() 语义：state=Stopped，队列与 currentIndex 保留）。 */
    data object Stop : NextOnEnd
}

/**
 * 播完时的下一个动作。
 * - LIST_LOOP：下一首，末首回绕首首；空队列停。
 * - SINGLE_LOOP：同一首。
 * - SEQUENTIAL：下一首，到末首停。
 * - SHUFFLE：随机下一首（调用方保证不重复当前曲——本函数只给「可随机」信号）。
 */
fun nextOnEnd(mode: PlaybackMode, queueSize: Int, currentIndex: Int): NextOnEnd = when (mode) {
    PlaybackMode.SINGLE_LOOP -> NextOnEnd.ReplayCurrent
    PlaybackMode.LIST_LOOP ->
        if (queueSize <= 0) NextOnEnd.Stop
        else NextOnEnd.PlayAt((currentIndex + 1).mod(queueSize))
    PlaybackMode.SEQUENTIAL ->
        if (currentIndex + 1 < queueSize) NextOnEnd.PlayAt(currentIndex + 1) else NextOnEnd.Stop
    PlaybackMode.SHUFFLE ->
        if (queueSize <= 1) NextOnEnd.ReplayCurrent else NextOnEnd.PlayAt(-1) // -1 = 调用方随机选
}

/**
 * SHUFFLE 模式的随机下一首：避免立刻重复当前曲；单曲队列退化为重播。
 * 独立纯函数便于单测（多次采样验证不重复）。
 */
fun shuffleNext(
    queueSize: Int,
    currentIndex: Int,
    random: (Int) -> Int = { bound -> (0 until bound).random() },
): Int {
    if (queueSize <= 1) return currentIndex
    var next = currentIndex
    var attempts = 0
    while (next == currentIndex && attempts < 16) {
        next = random(queueSize)
        attempts++
    }
    return next
}
