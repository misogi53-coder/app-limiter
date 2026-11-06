package dev.applimiter

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

/**
 * 前面アプリを検知してブロックするサービス。
 * ユーザー補助で有効化しておけば、端末再起動後もシステムが自動で再起動する。
 */
class LimiterAccessibilityService : AccessibilityService() {

    private lateinit var store: LimiterStore
    private val handler = Handler(Looper.getMainLooper())
    private var lastPackage: String? = null

    /** アプリを開いたまま制限時刻を迎えた場合に備え、定期的に前面アプリを確認する */
    private val ticker = object : Runnable {
        override fun run() {
            checkForeground()
            handler.postDelayed(this, CHECK_INTERVAL_MS)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        store = LimiterStore(this)
        handler.removeCallbacks(ticker)
        handler.postDelayed(ticker, CHECK_INTERVAL_MS)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (!::store.isInitialized) return
        val pkg = event.packageName?.toString() ?: return
        lastPackage = pkg
        if (pkg == packageName) return
        evaluate(pkg)
    }

    private fun checkForeground() {
        val pkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
            ?: lastPackage
            ?: return
        if (pkg == packageName) return
        evaluate(pkg)
    }

    private fun evaluate(pkg: String) {
        if (!store.isBlockedNow(pkg)) return
        // ホームに戻してから、その上にブロック画面を出す
        performGlobalAction(GLOBAL_ACTION_HOME)
        handler.postDelayed({
            startActivity(BlockActivity.intent(this, pkg))
        }, 300)
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        private const val CHECK_INTERVAL_MS = 15_000L

        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            val me = ComponentName(context, LimiterAccessibilityService::class.java)
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
        }
    }
}
