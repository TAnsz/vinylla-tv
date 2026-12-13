package com.vinylla.tv

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.platform.MusicProviders
import com.vinylla.tv.metadata.platform.PlatformPrefs
import com.vinylla.tv.metadata.model.PlaybackResolver
import com.vinylla.tv.metadata.model.toTrack
import com.vinylla.tv.player.PlayerController
import com.vinylla.tv.player.model.withMedia
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 语音点歌调试入口（P2）：与 onPlayFromSearch 走完全相同的代码路径。
 *
 * adb shell am broadcast -a com.vinylla.tv.PLAY_FROM_SEARCH --es query "周杰伦"
 * adb shell am broadcast -a com.vinylla.tv.PLAY_MEDIA_ID --es mediaId "kw|12345"
 *
 * 真正的小爱联动走 MEDIA_PLAY_FROM_SEARCH intent（MainActivity 里接，见 MainActivity.onNewIntent）。
 */
class VoiceSearchReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        when (intent.action) {
            ACTION_PLAY_FROM_SEARCH -> {
                val query = intent.getStringExtra(EXTRA_QUERY)?.trim().orEmpty()
                if (query.isNotEmpty()) playFromSearch(appContext, query)
            }
            ACTION_PLAY_MEDIA_ID -> {
                val mediaId = intent.getStringExtra(EXTRA_MEDIA_ID)?.trim().orEmpty()
                if (mediaId.isNotEmpty()) playFromMediaId(appContext, mediaId)
            }
        }
    }

    companion object {
        const val ACTION_PLAY_FROM_SEARCH = "com.vinylla.tv.PLAY_FROM_SEARCH"
        const val ACTION_PLAY_MEDIA_ID = "com.vinylla.tv.PLAY_MEDIA_ID"
        const val EXTRA_QUERY = "query"
        const val EXTRA_MEDIA_ID = "mediaId"

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /**
         * P2 语音点歌：按当前平台搜索，取第一个结果走既有 playMetadata 链路。
         * 后台协程执行，回调不阻塞系统；失败写日志不崩。
         */
        fun playFromSearch(context: Context, query: String) {
            val platform = PlatformPrefs.get(context).selected()
            val provider = MusicProviders.of(platform) ?: return
            scope.launch {
                val res = provider.search(query, 1)
                val first = res.data?.list?.firstOrNull()
                if (first == null) {
                    android.util.Log.w("VoiceSearch", "语音搜索无结果: query=$query err=${res.error}")
                    return@launch
                }
                android.util.Log.i("VoiceSearch", "语音搜索命中: ${first.name} - ${first.singer}")
                resolveAndPlay(context, first)
            }
        }

        /**
         * P2 语音点播：mediaId = "<source>|<songmid>"。
         * 先搜当前平台结果里的 source+songmid 匹配；搜不到直接用解析值构造元数据试一次取址。
         */
        fun playFromMediaId(context: Context, mediaId: String) {
            val parts = com.vinylla.tv.player.voice.VoiceMediaLogic.decodeMediaId(mediaId)
            if (parts == null) {
                android.util.Log.w("VoiceSearch", "mediaId 解析失败: $mediaId")
                return
            }
            val (source, songmid) = parts
            val platform = PlatformPrefs.get(context).selected()
            val provider = MusicProviders.of(platform)
            scope.launch {
                // 队列里有就 playAt（不经搜索）。
                val controller = PlayerController.get(context)
                val idx = controller.queue.indexOfFirst { it.songmid == songmid && it.source == source }
                if (idx >= 0) {
                    controller.playAt(idx)
                    return@launch
                }
                // 队列没有：搜一次拿完整元数据再走取址。
                val meta = provider?.let { p ->
                    p.search(songmid, 1).data?.list?.firstOrNull {
                        it.source == source && it.songmid == songmid
                    }
                }
                if (meta != null) {
                    resolveAndPlay(context, meta)
                } else {
                    android.util.Log.w("VoiceSearch", "mediaId 搜不到完整元数据，跳过: $mediaId")
                }
            }
        }

        /** 与 playMetadata 相同链路：resolvePlayback → PlayerController.play。 */
        private fun resolveAndPlay(context: Context, meta: MusicMetadata) {
            scope.launch {
                val quality = com.vinylla.tv.settings.QualityPrefs.get(context).selected()
                val resolved = PlaybackResolver.get(context).resolvePlayback(meta, quality)
                val media = resolved.data
                if (media != null) {
                    PlayerController.get(context).play(
                        meta.toTrack().withMedia(url = media.url, headers = media.headers, quality = media.quality),
                    )
                } else {
                    android.util.Log.w("VoiceSearch", "语音点歌取址失败: ${resolved.error}")
                }
            }
        }
    }
}
