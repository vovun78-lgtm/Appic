package com.example.appic.utils.statistics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class PeriodsTest {

    private fun cal(millis: Long): Calendar =
        Calendar.getInstance().apply { timeInMillis = millis }

    @Test
    fun allTimeHasNoBounds() {
        val p = BuiltInReports.periodAllTime()
        assertEquals(2, p.size)
        assertNull(p[0])
        assertNull(p[1])
    }

    @Test
    fun thisMonthContainsNow() {
        val p = BuiltInReports.periodThisMonth()
        val now = System.currentTimeMillis()
        assertNotNull(p[0])
        assertNotNull(p[1])
        assertTrue(p[0]!! <= now)
        assertTrue(now <= p[1]!!)
    }

    @Test
    fun thisMonthStartsAtMidnightOfFirstDay() {
        val start = cal(BuiltInReports.periodThisMonth()[0]!!)
        assertEquals(1, start.get(Calendar.DAY_OF_MONTH))
        assertEquals(0, start.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, start.get(Calendar.MINUTE))
        assertEquals(0, start.get(Calendar.SECOND))
        assertEquals(0, start.get(Calendar.MILLISECOND))
    }

    @Test
    fun thisMonthEndsAtLastMillisecondOfMonth() {
        val end = cal(BuiltInReports.periodThisMonth()[1]!!)
        assertEquals(23, end.get(Calendar.HOUR_OF_DAY))
        assertEquals(59, end.get(Calendar.MINUTE))
        assertEquals(59, end.get(Calendar.SECOND))
        assertEquals(999, end.get(Calendar.MILLISECOND))
    }

    @Test
    fun lastMonthIsBeforeThisMonth() {
        val last = BuiltInReports.periodLastMonth()
        val current = BuiltInReports.periodThisMonth()
        assertTrue(last[1]!! < current[0]!!)
    }

    @Test
    fun lastMonthIsPreviousCalendarMonth() {
        val expected = Calendar.getInstance().apply { add(Calendar.MONTH, -1) }
            .get(Calendar.MONTH)
        val actual = cal(BuiltInReports.periodLastMonth()[0]!!).get(Calendar.MONTH)
        assertEquals(expected, actual)
    }

    @Test
    fun thisYearStartsOnJanuaryFirst() {
        val start = cal(BuiltInReports.periodThisYear()[0]!!)
        assertEquals(Calendar.JANUARY, start.get(Calendar.MONTH))
        assertEquals(1, start.get(Calendar.DAY_OF_MONTH))
        assertEquals(0, start.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun thisYearContainsNow() {
        val p = BuiltInReports.periodThisYear()
        val now = System.currentTimeMillis()
        assertTrue(p[0]!! <= now && now <= p[1]!!)
    }

    @Test
    fun last30DaysIsExactly30Days() {
        val p = BuiltInReports.periodLast30Days()
        assertEquals(30L * 24 * 60 * 60 * 1000, p[1]!! - p[0]!!)
    }
}