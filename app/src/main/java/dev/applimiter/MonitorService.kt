package dev.applimiter

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * 常駐して前面アプリを監視するサービス（ユーザー補助は使わない）。
 * 「使用状況へのアクセス」のイベントを 1 秒ごとに読み、制限中のアプリが前面に来ていたら
 * ホームに戻してブロック画面を出す。画面オフ中は監視を止める。
 */
class MonitorService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var store: LimiterStore
    private lateinit var usageStats: UsageStatsManager

    private var lastQueryEnd = 0L
    private var foregroundPackage: String? = null
    private var foregroundSince = 0L
    private var lastBlockedPackage: String? = null
    private var lastBlockedAt = 0L
    private var polling = false

    private val tick = object : Runnable {
        override fun run() {
            runCatching { check() }.onFailure { Log.w(TAG, "check failed", it) }
            handler.postDelayed(this, INTERVAL_MS)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON -> startPolling()
                Intent.ACTION_SCREEN_OFF -> stopPolling()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        store = LimiterStore(this)
        usageStats = getSystemService(UsageStatsManager::class.java)
        startAsForeground()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        if (getSystemService(PowerManager::class.java)?.isInteractive != false) startPolling()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopPolling()
        runCatching { unregisterReceiver(screenReceiver) }
        super.onDestroy()
    }

    private fun startPolling() {
        if (polling) return
        polling = true
        handler.post(tick)
    }

    private fun stopPolling() {
        polling = false
        handler.removeCallbacks(tick)
    }

    private fun check() {
        val now = System.currentTimeMillis()
        // 初回は直近 1 時間、以降は前回の続きから（取りこぼし防止に少し重ねる）
        val from = if (lastQueryEnd == 0L) now - 60 * 60_000L else lastQueryEnd - 2_000L
        val events = usageStats.queryEvents(from, now)
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == EVENT_RESUMED && e.timeStamp >= foregroundSince) {
                foregroundPackage = e.packageName
                foregroundSince = e.timeStamp
            }
        }
        lastQueryEnd = now

        val pkg = foregroundPackage ?: return
        if (pkg == packageName) return
        if (!store.isBlockedNow(pkg)) return
        // ブロック直後はイベント反映の遅れで同じアプリが前面に見えることがあるので少し待つ。
        // その間に開き直された（新しい RESUMED がある）ならすぐブロックする。
        if (pkg == lastBlockedPackage && foregroundSince <= lastBlockedAt && now - lastBlockedAt < RETRY_MS) return

        lastBlockedPackage = pkg
        lastBlockedAt = now
        block(pkg)
    }

    private fun block(pkg: String) {
        startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        startActivity(BlockActivity.intent(this, pkg))
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "動作中の表示", NotificationManager.IMPORTANCE_MIN).apply {
                    description = "App Limiter が監視中であることを示す通知"
                    setShowBadge(false)
                },
            )
        }
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_limiter)
            .setContentTitle("App Limiter 動作中")
            .setContentIntent(open)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    companion object {
        private const val TAG = "MonitorService"
        private const val CHANNEL_ID = "monitor"
        private const val NOTIFICATION_ID = 1
        private const val INTERVAL_MS = 1_000L
        private const val RETRY_MS = 5_000L

        /** UsageEvents.Event.ACTIVITY_RESUMED（API 29 未満では MOVE_TO_FOREGROUND）。値はどちらも 1 */
        private const val EVENT_RESUMED = 1

        /** 許可がそろっていれば監視を開始する（既に動いていれば何もしない） */
        fun startIfPossible(context: Context) {
            if (!Permissions.allGranted(context)) return
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, MonitorService::class.java))
            }.onFailure { Log.w(TAG, "could not start", it) }
        }
    }
}
