package com.example.appic.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EventTest {

    @Test
    fun firstReadReturnsValue() {
        val event = Event("Экспорт завершён")
        assertEquals("Экспорт завершён", event.contentIfNotHandled)
    }

    @Test
    fun secondReadReturnsNull() {
        val event = Event("Экспорт завершён")
        event.contentIfNotHandled
        assertNull(event.contentIfNotHandled)
    }

    @Test
    fun peekDoesNotConsumeEvent() {
        val event = Event("Ошибка")
        assertEquals("Ошибка", event.peekContent())
        assertEquals("Ошибка", event.peekContent())
        assertEquals("Ошибка", event.contentIfNotHandled)
        assertNull(event.contentIfNotHandled)
    }

    @Test
    fun nullContentIsHandledSafely() {
        val event = Event<String>(null)
        assertNull(event.peekContent())
        assertNull(event.contentIfNotHandled)
    }
}