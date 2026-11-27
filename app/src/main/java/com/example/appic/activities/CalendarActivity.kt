package com.example.appic.activities

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.MenuItem
import android.view.View
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.appic.R
import com.example.appic.adapters.CalendarDayAdapter
import com.example.appic.adapters.CalendarRecordAdapter
import com.example.appic.utils.ThemeHelper
import com.example.appic.utils.calendar.CalendarDay
import com.example.appic.utils.calendar.CalendarEntry
import com.example.appic.viewmodels.CalendarViewModel
import com.google.android.material.button.MaterialButton

class CalendarActivity : BaseActivity() {

    private var vm: CalendarViewModel? = null
    private var dayAdapter: CalendarDayAdapter? = null
    private var recordAdapter: CalendarRecordAdapter? = null

    private var tvMonth: TextView? = null
    private var tvDayTitle: TextView? = null
    private var tvEmpty: TextView? = null
    private var btnField: MaterialButton? = null

    private var selectedKey = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_calendar)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        ThemeHelper.applyToToolbar(toolbar)
        supportActionBar?.let {
            it.title = "Календарь"
            it.setDisplayHomeAsUpEnabled(true)
        }

        tvMonth = findViewById(R.id.tv_month)
        tvDayTitle = findViewById(R.id.tv_day_title)
        tvEmpty = findViewById(R.id.tv_empty)
        btnField = findViewById(R.id.btn_field)

        buildWeekHeader()

        dayAdapter = CalendarDayAdapter(mutableListOf(), object : CalendarDayAdapter.OnDayClick {
            override fun onDayClick(day: CalendarDay) {
                selectedKey = day.dayKey
                vm?.selectDay(day.dayKey)
            }
        })
        findViewById<RecyclerView>(R.id.recycler_days)?.apply {
            layoutManager = GridLayoutManager(this@CalendarActivity, 7)
            adapter = dayAdapter
            isNestedScrollingEnabled = false
        }

        recordAdapter = CalendarRecordAdapter(
            mutableListOf(),
            object : CalendarRecordAdapter.OnEntryClick {
                override fun onEntryClick(entry: CalendarEntry) {
                    startActivity(
                        AddEditFieldActivity.newIntent(
                            this@CalendarActivity,
                            entry.fieldId, entry.machineId, entry.groupId
                        )
                    )
                }
            })
        findViewById<RecyclerView>(R.id.recycler_records)?.apply {
            layoutManager = LinearLayoutManager(this@CalendarActivity)
            adapter = recordAdapter
        }

        findViewById<MaterialButton>(R.id.btn_prev)?.setOnClickListener { vm?.shiftMonth(-1) }
        findViewById<MaterialButton>(R.id.btn_next)?.setOnClickListener { vm?.shiftMonth(1) }
        findViewById<MaterialButton>(R.id.btn_today)?.setOnClickListener { vm?.goToday() }
        btnField?.setOnClickListener { showFieldMenu() }

        vm = ViewModelProvider(this)[CalendarViewModel::class.java]
        vm?.getState()?.observe(this) { s ->
            if (s == null) return@observe
            tvMonth?.text = s.monthTitle
            btnField?.text = "Показывать по полю: ${s.optionTitle}"
            tvDayTitle?.text = s.dayTitle
            dayAdapter?.update(s.days, selectedKey)
            recordAdapter?.update(s.entries)
            tvEmpty?.visibility =
                if (!s.loading && s.entries.isEmpty()) View.VISIBLE else View.GONE
        }
        vm?.start()
    }

    private fun buildWeekHeader() {
        val container = findViewById<LinearLayout>(R.id.week_header) ?: return
        container.removeAllViews()
        val names = arrayOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
        for (n in names) {
            val tv = TextView(this).apply {
                text = n
                gravity = Gravity.CENTER
                textSize = 12f
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                )
            }
            val tv2 = android.util.TypedValue()
            if (theme.resolveAttribute(R.attr.textSecondaryColor, tv2, true)) {
                try {
                    tv.setTextColor(
                        if (tv2.resourceId != 0)
                            androidx.core.content.ContextCompat.getColor(this, tv2.resourceId)
                        else tv2.data
                    )
                } catch (e: Exception) { }
            }
            container.addView(tv)
        }
    }

    private fun showFieldMenu() {
        val anchor = btnField ?: return
        val opts = vm?.options() ?: return
        val popup = PopupMenu(this, anchor)
        for (i in opts.indices) {
            popup.menu.add(0, i, i, opts[i].title)
        }
        popup.setOnMenuItemClickListener { item ->
            vm?.setOption(item.itemId)
            true
        }
        popup.show()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    companion object {
        fun newIntent(context: Context?): Intent =
            Intent(context, CalendarActivity::class.java)
    }
}