package com.example.appic.utils.statistics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatisticsConfigTest {

    @Test
    fun defaultValuesAreCorrect() {
        val c = StatisticsConfig()
        assertEquals(1, c.version)
        assertEquals(ScopeType.ALL, c.scopeType)
        assertEquals(GroupByType.MACHINE, c.groupBy)
        assertEquals(ViewType.TABLE, c.viewType)
        assertEquals(LogicOp.AND, c.logic)
        assertTrue(c.sortDesc)
        assertEquals(100, c.limit)
        assertTrue(c.filters.isEmpty())
        assertTrue(c.metrics.isEmpty())
    }

    @Test
    fun nullJsonReturnsDefaultConfig() {
        assertEquals(ScopeType.ALL, StatisticsConfig.fromJson(null).scopeType)
    }

    @Test
    fun emptyJsonReturnsDefaultConfig() {
        assertEquals(ScopeType.ALL, StatisticsConfig.fromJson("").scopeType)
    }

    @Test
    fun brokenJsonDoesNotCrash() {
        val c = StatisticsConfig.fromJson("{ это не json")
        assertEquals(ScopeType.ALL, c.scopeType)
        assertEquals(100, c.limit)
    }

    @Test
    fun scopeAndDatesSurviveRoundTrip() {
        val c = StatisticsConfig()
        c.scopeType = ScopeType.MACHINE
        c.scopeIds = mutableListOf<Int?>(7, 12)
        c.startDate = 1000L
        c.endDate = 2000L
        c.name = "Мой отчёт"

        val restored = StatisticsConfig.fromJson(c.toJson())

        assertEquals(ScopeType.MACHINE, restored.scopeType)
        assertEquals(mutableListOf<Int?>(7, 12), restored.scopeIds)
        assertEquals(1000L, restored.startDate)
        assertEquals(2000L, restored.endDate)
        assertEquals("Мой отчёт", restored.name)
    }

    @Test
    fun filtersSurviveRoundTrip() {
        val c = StatisticsConfig()
        c.filters.add(FilterCondition("createdAt", FilterOp.BETWEEN).apply {
            dateStart = 100L
            dateEnd = 200L
        })
        c.filters.add(FilterCondition("template:5", FilterOp.GREATER).apply {
            numberValue = 42.5
        })
        c.filters.add(FilterCondition("isRead", FilterOp.EQUALS).apply {
            boolValue = true
        })

        val restored = StatisticsConfig.fromJson(c.toJson())

        assertEquals(3, restored.filters.size)
        assertEquals(FilterOp.BETWEEN, restored.filters[0]!!.op)
        assertEquals(100L, restored.filters[0]!!.dateStart)
        assertEquals(42.5, restored.filters[1]!!.numberValue!!, 0.0001)
        assertEquals(true, restored.filters[2]!!.boolValue)
    }

    @Test
    fun metricsSurviveRoundTrip() {
        val c = StatisticsConfig()
        c.metrics.add(MetricDef(MetricType.COUNT))
        c.metrics.add(MetricDef(MetricType.SUM, "template:9"))
        c.groupBy = GroupByType.FIELD
        c.groupByTemplateId = 9
        c.viewType = ViewType.PIE

        val restored = StatisticsConfig.fromJson(c.toJson())

        assertEquals(2, restored.metrics.size)
        assertEquals(MetricType.COUNT, restored.metrics[0]!!.type)
        assertEquals(MetricType.SUM, restored.metrics[1]!!.type)
        assertEquals("template:9", restored.metrics[1]!!.fieldKey)
        assertEquals(GroupByType.FIELD, restored.groupBy)
        assertEquals(9, restored.groupByTemplateId)
        assertEquals(ViewType.PIE, restored.viewType)
    }

    @Test
    fun copyIsIndependentFromOriginal() {
        val original = StatisticsConfig()
        original.scopeIds = mutableListOf<Int?>(1)

        val copy = original.copy()!!
        copy.scopeIds.add(2)
        copy.limit = 5

        assertEquals(1, original.scopeIds.size)
        assertEquals(100, original.limit)
        assertNotEquals(original.limit, copy.limit)
    }

    @Test
    fun jsonIsNotEmptyString() {
        assertTrue(StatisticsConfig().toJson()!!.isNotEmpty())
    }
}