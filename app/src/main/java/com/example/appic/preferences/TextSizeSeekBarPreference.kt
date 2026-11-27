package com.example.appic.preferences

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.widget.SeekBar
import android.widget.SeekBar.OnSeekBarChangeListener
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.example.appic.R

class TextSizeSeekBarPreference : Preference, OnSeekBarChangeListener {
    private var minValue = 8
    private var maxValue = 30
    private var currentValue = 14
    private var previewTextView: TextView? = null
    private var seekBar: SeekBar? = null
    private var isUpdating = false
    private val handler = Handler(Looper.getMainLooper())

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs) {
        init(attrs)
    }

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(
        context,
        attrs,
        defStyleAttr
    ) {
        init(attrs)
    }

    private fun init(attrs: AttributeSet?) {
        setLayoutResource(R.layout.preference_textsize_seekbar)
        if (attrs != null) {
            val a = getContext().obtainStyledAttributes(attrs, R.styleable.SeekBarPreference)
            try {
                minValue = a.getInt(R.styleable.SeekBarPreference_minValue, 8)
                maxValue = a.getInt(R.styleable.SeekBarPreference_maxValue, 30)
            } finally {
                a.recycle()
            }
        }
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        seekBar = holder.findViewById(R.id.textsize_seekbar) as SeekBar?
        previewTextView = holder.findViewById(R.id.preview_text) as TextView?

        if (seekBar != null) {
            seekBar!!.setMax(maxValue - minValue)
            seekBar!!.setProgress(currentValue - minValue)
            seekBar!!.setOnSeekBarChangeListener(this)
        }
        updateDisplaySilent(currentValue)
        // ВАЖНО: не вызываем здесь setSummary() — onBindViewHolder выполняется
        // внутри layout-прохода RecyclerView, а setSummary → notifyChanged →
        // notifyItemChanged → IllegalStateException.
        // Summary обновляется в onSetInitialValue и onProgressChanged.
    }

    override fun onSetInitialValue(defaultValue: Any?) {
        var saved: String? = null
        try {
            saved = getPersistedString(null)
        } catch (e: ClassCastException) {
            try {
                val oldValue = getPersistedInt(minValue)
                saved = oldValue.toString()
                persistString(saved)
            } catch (ignored: Exception) {
                saved = null
            }
        }
        if (saved != null) {
            try {
                currentValue = saved.toInt()
            } catch (ignored: NumberFormatException) {
            }
        } else if (defaultValue != null) {
            try {
                currentValue = defaultValue.toString().toInt()
            } catch (ignored: NumberFormatException) {
            }
        } else {
            currentValue = minValue
        }
        // Отложенный setSummary через handler.post, чтобы гарантированно
        // не попасть в layout-проход RecyclerView.
        val summaryText = currentValue.toString() + " sp"
        handler.post(Runnable {
            if (summaryText != getSummary()) {
                setSummary(summaryText)
            }
        })
    }

    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
        if (isUpdating) return
        currentValue = minValue + progress
        updateDisplaySilent(currentValue)
        if (fromUser) {
            persistString(currentValue.toString())
            val summaryText = currentValue.toString() + " sp"
            handler.post(Runnable {
                isUpdating = true
                if (summaryText != getSummary()) {
                    setSummary(summaryText)
                }
                isUpdating = false
            })
            callChangeListener(currentValue)
        }
    }

    override fun onStartTrackingTouch(seekBar: SeekBar?) {}
    override fun onStopTrackingTouch(seekBar: SeekBar?) {}

    private fun updateDisplaySilent(value: Int) {
        if (previewTextView != null) {
            previewTextView!!.setTextSize(value.toFloat())
            previewTextView!!.setText("Aa")
        }
    }

    fun setCurrentValue(value: Int) {
        currentValue = value
        persistString(value.toString())
        val summaryText = value.toString() + " sp"
        handler.post(Runnable {
            if (summaryText != getSummary()) {
                setSummary(summaryText)
            }
        })
    }
}