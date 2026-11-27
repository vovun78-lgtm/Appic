package com.example.appic.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class TextCapitalizerTest {

    @Test
    fun capitalizeFirstSimpleText() {
        val result = TextCapitalizer.capitalizeFirst("привет")
        assertEquals("Привет", result)
    }

    @Test
    fun capitalizeFirstEmptyText() {
        val result = TextCapitalizer.capitalizeFirst("")
        assertEquals("", result)
    }

    @Test
    fun capitalizeFirstAlreadyCapitalized() {
        val result = TextCapitalizer.capitalizeFirst("Привет")
        assertEquals("Привет", result)
    }

    @Test
    fun capitalizeSentencesAfterDot() {
        val result = TextCapitalizer.capitalizeSentences("привет. как дела?")
        assertEquals("Привет. Как дела?", result)
    }

    @Test
    fun capitalizeSentencesAfterExclamation() {
        val result = TextCapitalizer.capitalizeSentences("привет! как дела?")
        assertEquals("Привет! Как дела?", result)
    }

    @Test
    fun capitalizeSentencesAfterNewLine() {
        val result = TextCapitalizer.capitalizeSentences("первая строка\nвторая строка")
        assertEquals("Первая строка\nВторая строка", result)
    }

    @Test
    fun capitalizeSentencesNullText() {
        val result = TextCapitalizer.capitalizeSentences(null)
        assertEquals(null, result)
    }
}