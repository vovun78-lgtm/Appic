package com.example.appic.utils

import android.text.Editable
import android.text.InputType
import android.text.Selection
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import com.example.appic.R
import java.lang.Boolean
import kotlin.CharSequence
import kotlin.Int
import kotlin.String
import kotlin.math.min

object TextCapitalizer {
    fun apply(editText: EditText?) {
        if (editText == null) return
        if (Boolean.TRUE == editText.getTag(R.id.tag_text_capitalizer_applied)) return

        val inputType = editText.getInputType()
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val klass = inputType and InputType.TYPE_MASK_CLASS

        val isText = (klass == InputType.TYPE_CLASS_TEXT)
        val skip = (variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
                || (variation == InputType.TYPE_TEXT_VARIATION_URI)
                || (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD)
                || (variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)
                || (variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)
                || (variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)

        if (isText && !skip) {
            var newType = inputType
            if ((newType and InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) == 0 && (newType and InputType.TYPE_TEXT_FLAG_CAP_WORDS) == 0 && (newType and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS) == 0) {
                newType = newType or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            }
            if (newType != inputType) editText.setInputType(newType)
        }

        editText.addTextChangedListener(object : TextWatcher {
            private var selfChange = false

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

            override fun afterTextChanged(s: Editable?) {
                if (selfChange) return
                if (s == null || s.length == 0) return

                val positions: MutableList<Int?> = ArrayList<Int?>()
                var capitalizeNext = true
                for (i in 0..<s.length) {
                    val c = s.get(i)
                    if (capitalizeNext && Character.isLowerCase(c)) {
                        positions.add(i)
                        capitalizeNext = false
                    } else if (!Character.isWhitespace(c)) {
                        capitalizeNext = false
                    }
                    if (c == '.' || c == '!' || c == '?' || c == '\n') {
                        capitalizeNext = true
                    }
                }
                if (positions.isEmpty()) return

                selfChange = true
                try {
                    val selStart = Selection.getSelectionStart(s)
                    val selEnd = Selection.getSelectionEnd(s)
                    for (i in positions.indices.reversed()) {
                        val pos: Int = positions.get(i)!!
                        s.replace(
                            pos, pos + 1,
                            s.get(pos).uppercaseChar().toString()
                        )
                    }
                    if (selStart >= 0 && selEnd >= 0) {
                        Selection.setSelection(
                            s,
                            min(selStart, s.length),
                            min(selEnd, s.length)
                        )
                    }
                } finally {
                    selfChange = false
                }
            }
        })

        editText.setTag(R.id.tag_text_capitalizer_applied, Boolean.TRUE)
    }

    fun applyToAll(view: View?) {
        if (view == null) return
        if (view is EditText) {
            apply(view)
            return
        }
        if (view is ViewGroup) {
            val group = view
            for (i in 0..<group.getChildCount()) applyToAll(group.getChildAt(i))
        }
    }

    /** Капитализирует первую букву текста.  */
    fun capitalizeFirst(text: String?): String? {
        if (text == null || text.isEmpty()) return text
        val first = text.get(0)
        return if (Character.isLowerCase(first))
            first.uppercaseChar().toString() + text.substring(1)
        else
            text
    }

    /** Капитализирует первую букву текста и после . ! ? \n (fallback при сохранении).  */
    fun capitalizeSentences(text: String?): String? {
        if (text == null || text.isEmpty()) return text
        val sb = StringBuilder(text)
        var capitalizeNext = true
        for (i in 0..<sb.length) {
            val c = sb.get(i)
            if (capitalizeNext && Character.isLowerCase(c)) {
                sb.setCharAt(i, c.uppercaseChar())
                capitalizeNext = false
            } else if (!Character.isWhitespace(c)) {
                capitalizeNext = false
            }
            if (c == '.' || c == '!' || c == '?' || c == '\n') {
                capitalizeNext = true
            }
        }
        return sb.toString()
    }
}