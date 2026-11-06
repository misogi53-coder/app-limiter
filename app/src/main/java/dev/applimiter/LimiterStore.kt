package dev.applimiter

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalTime
import java.util.Base64

/** 制限対象アプリ 1 件分の設定 */
data class Rule(
    val packageName: String,
    val label: String,
    /** この時刻以降は使用不可（0:00 からの分） */
    val startMinutes: Int,
)

/** 制限中に自分で解除できるか */
enum class UnlockMode {
    /** 解除なし。制限時間中は設定の変更もできない */
    NONE,

    /** パスコード入力で一時解除・設定変更ができる */
    PASSCODE,
}

/**
 * 設定の保存先。SharedPreferences（端末内）に保存するので再起動後も残る。
 * AccessibilityService と画面は同じプロセスで動くため、同一インスタンスを共有する。
 */
class LimiterStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("limiter", Context.MODE_PRIVATE)

    // ---- 制限対象 ----

    fun rules(): List<Rule> {
        val raw = prefs.getString(KEY_RULES, null) ?: return emptyList()
        synchronized(cacheLock) {
            if (raw == cachedRaw) return cachedRules
            val parsed = runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    Rule(o.getString("pkg"), o.optString("label", o.getString("pkg")), o.getInt("start"))
                }
            }.getOrDefault(emptyList())
            cachedRaw = raw
            cachedRules = parsed
            return parsed
        }
    }

    private fun saveRules(rules: List<Rule>) {
        val arr = JSONArray()
        rules.forEach {
            arr.put(JSONObject().put("pkg", it.packageName).put("label", it.label).put("start", it.startMinutes))
        }
        prefs.edit().putString(KEY_RULES, arr.toString()).apply()
    }

    fun ruleFor(packageName: String): Rule? = rules().firstOrNull { it.packageName == packageName }

    fun upsertRule(rule: Rule) {
        val list = rules().toMutableList()
        val idx = list.indexOfFirst { it.packageName == rule.packageName }
        if (idx >= 0) list[idx] = rule else list.add(rule)
        saveRules(list.sortedBy { it.label.lowercase() })
    }

    fun removeRule(packageName: String) {
        saveRules(rules().filterNot { it.packageName == packageName })
        prefs.edit().remove(tempKey(packageName)).apply()
    }

    // ---- 全体設定 ----

    /** 制限が終わる時刻（翌朝）。0:00 からの分 */
    var dayEndMinutes: Int
        get() = prefs.getInt(KEY_DAY_END, 5 * 60)
        set(value) = prefs.edit().putInt(KEY_DAY_END, value).apply()

    var unlockMode: UnlockMode
        get() = runCatching { UnlockMode.valueOf(prefs.getString(KEY_MODE, null)!!) }
            .getOrDefault(UnlockMode.NONE)
        set(value) = prefs.edit().putString(KEY_MODE, value.name).apply()

    /** パスコードで一時解除したときの解除時間（分） */
    var unlockDurationMinutes: Int
        get() = prefs.getInt(KEY_UNLOCK_DURATION, 15)
        set(value) = prefs.edit().putInt(KEY_UNLOCK_DURATION, value).apply()

    // ---- パスコード ----

    fun hasPasscode(): Boolean = prefs.getString(KEY_PASS_HASH, null) != null

    fun setPasscode(code: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val saltB64 = Base64.getEncoder().encodeToString(salt)
        prefs.edit()
            .putString(KEY_PASS_SALT, saltB64)
            .putString(KEY_PASS_HASH, hash(salt, code))
            .apply()
    }

    fun checkPasscode(code: String): Boolean {
        val saltB64 = prefs.getString(KEY_PASS_SALT, null) ?: return false
        val expected = prefs.getString(KEY_PASS_HASH, null) ?: return false
        val salt = Base64.getDecoder().decode(saltB64)
        return MessageDigest.isEqual(hash(salt, code).toByteArray(), expected.toByteArray())
    }

    private fun hash(salt: ByteArray, code: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        md.update(code.toByteArray(Charsets.UTF_8))
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    // ---- 一時解除 ----

    fun tempUnlockUntil(packageName: String): Long = prefs.getLong(tempKey(packageName), 0L)

    fun grantTempUnlock(packageName: String, minutes: Int = unlockDurationMinutes) {
        prefs.edit()
            .putLong(tempKey(packageName), System.currentTimeMillis() + minutes * 60_000L)
            .apply()
    }

    private fun tempKey(pkg: String) = "temp_$pkg"

    // ---- 判定 ----

    private fun nowMinutes(): Int = LocalTime.now().let { it.hour * 60 + it.minute }

    /** 制限時間帯に入っているか（一時解除は考慮しない） */
    fun isInRestriction(rule: Rule, nowMinutes: Int = nowMinutes()): Boolean =
        Schedule.isInRestriction(rule.startMinutes, dayEndMinutes, nowMinutes)

    fun isTempUnlocked(packageName: String): Boolean =
        unlockMode == UnlockMode.PASSCODE && tempUnlockUntil(packageName) > System.currentTimeMillis()

    /** 今このアプリをブロックすべきか */
    fun isBlockedNow(packageName: String): Boolean {
        val rule = ruleFor(packageName) ?: return false
        return isInRestriction(rule) && !isTempUnlocked(packageName)
    }

    /** どれか 1 つでも制限時間帯に入っているか（設定変更ロックの判定用） */
    fun anyRestrictionActive(): Boolean {
        val now = nowMinutes()
        return rules().any { isInRestriction(it, now) }
    }

    companion object {
        private const val KEY_RULES = "rules"
        private const val KEY_DAY_END = "day_end"
        private const val KEY_MODE = "unlock_mode"
        private const val KEY_UNLOCK_DURATION = "unlock_duration"
        private const val KEY_PASS_HASH = "pass_hash"
        private const val KEY_PASS_SALT = "pass_salt"

        private val cacheLock = Any()
        private var cachedRaw: String? = null
        private var cachedRules: List<Rule> = emptyList()
    }
}
