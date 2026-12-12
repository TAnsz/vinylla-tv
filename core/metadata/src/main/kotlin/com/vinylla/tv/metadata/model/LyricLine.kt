package com.vinylla.tv.metadata.model

/**
 * 一行歌词。[timeMs] 是相对歌曲开头的毫秒时间轴，[text] 已去掉首尾空白。
 * 空 [text] 但有时轴的行表示间奏，保留（界面据此清空高亮）。
 *
 * 纯数据类，不依赖 core:player 的 Track / LyricInfo，也不带任何平台类型。
 */
data class LyricLine(val timeMs: Long, val text: String)
