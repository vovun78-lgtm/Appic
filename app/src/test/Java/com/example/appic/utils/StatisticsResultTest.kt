package com.example.appic.utils.statistics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatisticsResultTest {

    @Test
    fun newResultIsEmpty() {
        assertTrue(StatisticsResult().isEmpty)
    }

    @Test
    fun nullRowsMeansEmpty() {
        val r = StatisticsResult()
        r.rows = null
        assertTrue(r.isEmpty)
    }

    @Test
    fun resultWithRowIsNotEmpty() {
        val r = StatisticsResult()
        r.rows = mutableListOf<StatisticsRow?>(
            StatisticsRow("Станок А", mutableListOf<Double?>(5.0))
        )
        assertFalse(r.isEmpty)
    }

    @Test
    fun rowKeepsLabelAndMetrics() {
        val row = StatisticsRow("Январь", mutableListOf<Double?>(3.0, 12.5))
        assertEquals("Январь", row.label)
        assertEquals(2, row.metrics!!.size)
        assertEquals(12.5, row.metrics!![1]!!, 0.0001)
    }

    @Test
    fun emptyRowHasNoMetrics() {
        assertTrue(StatisticsRow().metrics!!.isEmpty())
    }
}