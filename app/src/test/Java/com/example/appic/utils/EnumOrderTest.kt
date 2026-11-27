package com.example.appic.utils.statistics

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Порядок констант ЗАФИКСИРОВАН: приложение сохраняет ordinal
 * в savedInstanceState и JSON отчётов. Перестановка сломает
 * ранее сохранённые данные. Менять порядок нельзя — только
 * дописывать новые значения В КОНЕЦ.
 */
class EnumOrderTest {

    @Test
    fun scopeTypeOrderIsLocked() {
        assertEquals(0, ScopeType.ALL.ordinal)
        assertEquals(1, ScopeType.MACHINE_GROUP.ordinal)
        assertEquals(2, ScopeType.MACHINE.ordinal)
        assertEquals(3, ScopeType.entries.size)
    }

    @Test
    fun groupByTypeOrderIsLocked() {
        assertEquals(0, GroupByType.NONE.ordinal)
        assertEquals(1, GroupByType.MACHINE.ordinal)
        assertEquals(2, GroupByType.GROUP.ordinal)
        assertEquals(3, GroupByType.MONTH.ordinal)
        assertEquals(4, GroupByType.YEAR.ordinal)
        assertEquals(5, GroupByType.FIELD.ordinal)
        assertEquals(6, GroupByType.entries.size)
    }

    @Test
    fun metricTypeOrderIsLocked() {
        assertEquals(0, MetricType.COUNT.ordinal)
        assertEquals(1, MetricType.SUM.ordinal)
        assertEquals(2, MetricType.AVG.ordinal)
        assertEquals(3, MetricType.MIN.ordinal)
        assertEquals(4, MetricType.MAX.ordinal)
        assertEquals(5, MetricType.entries.size)
    }

    @Test
    fun viewTypeOrderIsLocked() {
        assertEquals(0, ViewType.TABLE.ordinal)
        assertEquals(1, ViewType.BAR.ordinal)
        assertEquals(2, ViewType.PIE.ordinal)
        assertEquals(3, ViewType.LINE.ordinal)
        assertEquals(4, ViewType.KPI.ordinal)
        assertEquals(5, ViewType.entries.size)
    }

    @Test
    fun filterOpOrderIsLocked() {
        val expected = listOf(
            "EQUALS", "NOT_EQUALS", "CONTAINS", "NOT_EMPTY", "EMPTY",
            "GREATER", "GREATER_EQ", "LESS", "LESS_EQ", "BETWEEN",
            "CHECKED", "UNCHECKED", "IN"
        )
        assertEquals(expected, FilterOp.entries.map { it.name })
    }

    @Test
    fun logicOpOrderIsLocked() {
        assertEquals(0, LogicOp.AND.ordinal)
        assertEquals(1, LogicOp.OR.ordinal)
    }
}