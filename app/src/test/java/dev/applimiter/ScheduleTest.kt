package dev.applimiter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleTest {
    private fun t(h: Int, m: Int = 0) = h * 60 + m

    @Test
    fun overnightWindow() {
        // 22:00 以降、翌 5:00 まで
        assertFalse(Schedule.isInRestriction(t(22), t(5), t(21, 59)))
        assertTrue(Schedule.isInRestriction(t(22), t(5), t(22)))
        assertTrue(Schedule.isInRestriction(t(22), t(5), t(23, 59)))
        assertTrue(Schedule.isInRestriction(t(22), t(5), t(0)))
        assertTrue(Schedule.isInRestriction(t(22), t(5), t(4, 59)))
        assertFalse(Schedule.isInRestriction(t(22), t(5), t(5)))
        assertFalse(Schedule.isInRestriction(t(22), t(5), t(12)))
    }

    @Test
    fun sameDayWindow() {
        // 1:00 以降、5:00 まで
        assertFalse(Schedule.isInRestriction(t(1), t(5), t(0, 59)))
        assertTrue(Schedule.isInRestriction(t(1), t(5), t(1)))
        assertTrue(Schedule.isInRestriction(t(1), t(5), t(4, 59)))
        assertFalse(Schedule.isInRestriction(t(1), t(5), t(5)))
        assertFalse(Schedule.isInRestriction(t(1), t(5), t(23)))
    }

    @Test
    fun equalStartAndEndMeansAllDay() {
        assertTrue(Schedule.isInRestriction(t(5), t(5), t(5)))
        assertTrue(Schedule.isInRestriction(t(5), t(5), t(4, 59)))
        assertTrue(Schedule.isInRestriction(t(5), t(5), t(12)))
    }

    @Test
    fun format() {
        assertEquals("09:05", Schedule.format(t(9, 5)))
        assertEquals("22:00", Schedule.format(t(22)))
    }
}
