package com.vinylla.tv.player

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * 前台 MediaSession 服务：通知栏、锁屏信息（标题/艺人/封面）、蓝牙/耳机按键
 * （播放/暂停/上下曲/seek 由 MediaSession 默认媒体按键分发到 Player）。
 * 所有操作最终落在 [PlayerController]；feature 层不接触本类与 Media3 类型。
 *
 * app 层接入（manifest 注册与前台服务权限由联调负责）：
 *   在 Application.onCreate 或首页 onCreate 里 startForegroundService / bindService，
 *   然后经 PlayerController.get(context).state 消费播放状态。
 */
@OptIn(UnstableApi::class)
class VinyllaMediaSessionService : MediaSessionService() {

    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val controller = PlayerController.get(this)
        session = MediaSession.Builder(this, controller.playerForSession())
            .setSessionActivity(mainActivityPendingIntent())
            .build()
        // 会话与控制器同生命周期：Activity 全部销毁时由系统回调 onDestroy
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // 用户从最近任务划掉：停止播放并退出服务（音乐 App 常规行为）
        session?.player?.stop()
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        session?.release()
        session = null
        super.onDestroy()
    }

    private fun mainActivityPendingIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        packageManager.getLaunchIntentForPackage(packageName) ?: Intent(),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
