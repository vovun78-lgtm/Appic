package com.example.appic.utils

class Event<T>(private val content: T?) {
    private var handled = false

    val contentIfNotHandled: T?
        get() {
            if (handled) return null
            handled = true
            return content
        }

    fun peekContent(): T? {
        return content
    }
}