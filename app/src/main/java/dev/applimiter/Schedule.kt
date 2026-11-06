package dev.applimiter

/**
 * 時刻は「0:00 からの経過分」(0..1439) で扱う。
 */
object Schedule {
    /**
     * [startMinutes] 以降、翌朝 [endMinutes] までを制限時間とみなす。
     * - start < end : 同じ日の [start, end) が制限時間（例: 1:00〜5:00）
     * - start >= end: 日付をまたぐ [start, 24:00) + [0:00, end)（例: 22:00〜翌5:00）
     *   start == end の場合は終日制限。
     */
    fun isInRestriction(startMinutes: Int, endMinutes: Int, nowMinutes: Int): Boolean =
        if (startMinutes < endMinutes) {
            nowMinutes in startMinutes until endMinutes
        } else {
            nowMinutes >= startMinutes || nowMinutes < endMinutes
        }

    fun format(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)
}
