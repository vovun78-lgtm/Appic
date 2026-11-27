package com.example.appic.activities

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.util.Log
import android.view.MenuItem
import android.view.View
import android.widget.AdapterView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.appic.R
import com.example.appic.adapters.StatisticsCardAdapter
import com.example.appic.database.DatabaseClient
import com.example.appic.database.models.Machine
import com.example.appic.database.models.MachineGroup
import com.example.appic.database.repository.GroupRepository
import com.example.appic.database.repository.MachineGroupRepository
import com.example.appic.database.repository.MachineRepository
import com.example.appic.utils.ThemeHelper
import com.example.appic.utils.statistics.BuiltInReports
import com.example.appic.utils.statistics.BuiltInReports.BuiltIn
import com.example.appic.utils.statistics.ScopeType
import com.example.appic.utils.statistics.StatisticsConfig
import com.example.appic.utils.statistics.StatisticsEngine
import com.google.android.material.card.MaterialCardView
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class StatisticsActivity : BaseActivity() {
    private var spinnerScope: MaterialAutoCompleteTextView? = null
    private var spinnerPeriod: MaterialAutoCompleteTextView? = null
    private var kpiContainer: LinearLayout? = null
    private var recyclerBuiltIn: RecyclerView? = null
    private var tvEmptyBuiltIn: TextView? = null
    private var machineRepository: MachineRepository? = null
    private var machineGroupRepository: MachineGroupRepository? = null
    private var groupRepository: GroupRepository? = null
    private var dbClient: DatabaseClient? = null
    private var allMachines: MutableList<Machine?> = mutableListOf()
    private var allGroups: MutableList<MachineGroup?> = mutableListOf()
    private var scopeType = ScopeType.ALL
    private var scopeIds: MutableList<Int?> = mutableListOf()
    private var startDate: Long? = null
    private var endDate: Long? = null
    private var periodPosition = 0
    private val periodLabels = arrayOf(
        "За всё время", "Этот месяц", "Прошлый месяц",
        "Последние 30 дней", "Этот год", "Свой диапазон…"
    )
    private val executor: ExecutorService? = Executors.newSingleThreadExecutor()
    private var builtInAdapter: StatisticsCardAdapter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_statistics)
        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        ThemeHelper.applyToToolbar(toolbar)
        supportActionBar?.let {
            it.title = getString(R.string.stats_title)
            it.setDisplayHomeAsUpEnabled(true)
        }
        machineRepository = MachineRepository(this)
        machineGroupRepository = MachineGroupRepository(this)
        groupRepository = GroupRepository(this)
        dbClient = DatabaseClient.getInstance(this)
        spinnerScope = findViewById(R.id.spinner_scope)
        spinnerPeriod = findViewById(R.id.spinner_period)
        kpiContainer = findViewById(R.id.kpi_container)
        recyclerBuiltIn = findViewById(R.id.recycler_builtin)
        tvEmptyBuiltIn = findViewById(R.id.tv_empty_builtin)
        recyclerBuiltIn?.layoutManager = LinearLayoutManager(this)
        setupSpinners()
        if (savedInstanceState != null) {
            scopeType = ScopeType.entries[savedInstanceState.getInt(KEY_SCOPE_TYPE, 0)]
            val ids = savedInstanceState.getIntegerArrayList(KEY_SCOPE_IDS)
            if (ids != null) scopeIds = ids
            if (savedInstanceState.containsKey(KEY_START)) startDate = savedInstanceState.getLong(KEY_START)
            if (savedInstanceState.containsKey(KEY_END)) endDate = savedInstanceState.getLong(KEY_END)
            periodPosition = savedInstanceState.getInt(KEY_PERIOD_POS, 0)
            val scopeLabel = savedInstanceState.getString(KEY_SCOPE_LABEL)
            if (scopeLabel != null) spinnerScope?.setText(scopeLabel, false)
            val periodLabel = savedInstanceState.getString(KEY_PERIOD_LABEL)
            if (periodLabel != null) spinnerPeriod?.setText(periodLabel, false)
        }
        loadData()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_SCOPE_TYPE, scopeType.ordinal)
        outState.putIntegerArrayList(KEY_SCOPE_IDS, ArrayList(scopeIds))
        if (startDate != null) outState.putLong(KEY_START, startDate!!)
        if (endDate != null) outState.putLong(KEY_END, endDate!!)
        outState.putInt(KEY_PERIOD_POS, periodPosition)
        outState.putString(KEY_SCOPE_LABEL, spinnerScope?.text?.toString() ?: "")
        outState.putString(KEY_PERIOD_LABEL, spinnerPeriod?.text?.toString() ?: "")
    }

    override fun onResume() {
        super.onResume()
        loadData()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun setupSpinners() {
        spinnerScope?.setSimpleItems(arrayOf("Все объекты", "Группа объектов", "Один объект"))
        spinnerScope?.setText("Все объекты", false)
        spinnerScope?.setOnItemClickListener { _, _, position, _ ->
            when (position) {
                0 -> {
                    scopeType = ScopeType.ALL
                    scopeIds.clear()
                }
                1 -> {
                    scopeType = ScopeType.MACHINE_GROUP
                    pickMachineGroup()
                }
                2 -> {
                    scopeType = ScopeType.MACHINE
                    pickMachine()
                }
            }
            refreshAll()
        }
        spinnerPeriod?.setSimpleItems(periodLabels)
        spinnerPeriod?.setText(periodLabels[0], false)
        spinnerPeriod?.setOnItemClickListener { _, _, position, _ ->
            periodPosition = position
            applyPeriod()
        }
    }

    private fun pickMachineGroup() {
        if (allGroups.isEmpty()) {
            Toast.makeText(this, R.string.stats_no_groups, Toast.LENGTH_SHORT).show()
            return
        }
        val names = arrayOfNulls<String>(allGroups.size)
        for (i in allGroups.indices) names[i] = allGroups[i]?.name
        AlertDialog.Builder(this)
            .setTitle(R.string.stats_pick_group)
            .setItems(names) { _, which ->
                scopeIds.clear()
                scopeIds.add(allGroups[which]?.id)
                spinnerScope?.setText("Группа: " + allGroups[which]?.name, false)
                refreshAll()
            }
            .show()
    }

    private fun pickMachine() {
        if (allMachines.isEmpty()) {
            Toast.makeText(this, R.string.stats_no_machines, Toast.LENGTH_SHORT).show()
            return
        }
        val names = arrayOfNulls<String>(allMachines.size)
        for (i in allMachines.indices) names[i] = allMachines[i]?.name
        AlertDialog.Builder(this)
            .setTitle(R.string.stats_pick_machine)
            .setItems(names) { _, which ->
                scopeIds.clear()
                scopeIds.add(allMachines[which]?.id)
                spinnerScope?.setText(allMachines[which]?.name, false)
                refreshAll()
            }
            .show()
    }

    private fun applyPeriod() {
        when (periodPosition) {
            0 -> {
                val p = BuiltInReports.periodAllTime()
                startDate = p[0]
                endDate = p[1]
            }
            1 -> {
                val p = BuiltInReports.periodThisMonth()
                startDate = p[0]
                endDate = p[1]
            }
            2 -> {
                val p = BuiltInReports.periodLastMonth()
                startDate = p[0]
                endDate = p[1]
            }
            3 -> {
                val p = BuiltInReports.periodLast30Days()
                startDate = p[0]
                endDate = p[1]
            }
            4 -> {
                val p = BuiltInReports.periodThisYear()
                startDate = p[0]
                endDate = p[1]
            }
            5 -> {
                pickCustomRange()
                return
            }
        }
        refreshAll()
    }

    private fun utcDayStartToLocalMillis(utcMidnight: Long): Long {
        val d = LocalDate.ofEpochDay(utcMidnight / MS_PER_DAY)
        return d.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    private fun utcDayEndToLocalMillis(utcMidnight: Long): Long {
        val d = LocalDate.ofEpochDay(utcMidnight / MS_PER_DAY)
        return d.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1L
    }

    private fun pickCustomRange() {
        val picker = MaterialDatePicker.Builder.dateRangePicker()
            .setTitleText(R.string.stats_pick_range)
            .build()
        picker.addOnPositiveButtonClickListener { selection ->
            if (selection?.first != null && selection.second != null) {
                startDate = utcDayStartToLocalMillis(selection.first!!)
                endDate = utcDayEndToLocalMillis(selection.second!!)
                val fmt = SimpleDateFormat("dd.MM.yy", Locale.getDefault())
                spinnerPeriod?.setText(
                    fmt.format(Date(startDate!!)) + " – " + fmt.format(Date(endDate!!)),
                    false
                )
                refreshAll()
            }
        }
        picker.show(supportFragmentManager, "range")
    }

    private fun baseConfig(): StatisticsConfig {
        val c = StatisticsConfig()
        c.scopeType = scopeType
        c.scopeIds = ArrayList(scopeIds)
        c.startDate = startDate
        c.endDate = endDate
        return c
    }

    private fun loadData() {
        executor?.execute {
            try {
                allMachines = machineRepository?.all ?: mutableListOf()
                allGroups = machineGroupRepository?.all ?: mutableListOf()
                val builtIn = BuiltInReports.build(this)
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    setupBuiltIn(builtIn.filterNotNull().toMutableList())
                    refreshAll()
                }
            } catch (e: Exception) {
                Log.e(TAG, "loadData failed", e)
            }
        }
    }

    private fun setupBuiltIn(list: MutableList<BuiltIn>) {
        builtInAdapter = StatisticsCardAdapter(
            list,
            object : StatisticsCardAdapter.OnCardClick {
                override fun onClick(builtIn: BuiltIn?) {
                    builtIn?.let { openBuiltIn(it) }
                }
            }
        )
        recyclerBuiltIn?.adapter = builtInAdapter
        tvEmptyBuiltIn?.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        recyclerBuiltIn?.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun refreshAll() {
        refreshKpi()
    }

    private fun refreshKpi() {
        executor?.execute {
            try {
                val c = baseConfig()
                val count = StatisticsEngine.countFields(this, c)

                val machinesCount: Int
                val groupsCount: Int

                when (scopeType) {
                    ScopeType.MACHINE -> {
                        machinesCount = 1
                        groupsCount = if (scopeIds.isNotEmpty()) {
                            val machineId = scopeIds[0] ?: 0
                            groupRepository?.getByMachineId(machineId)?.size ?: 0
                        } else 0
                    }
                    ScopeType.MACHINE_GROUP -> {
                        val machineIds = mutableListOf<Int>()
                        for (gid in scopeIds) {
                            if (gid != null) {
                                machineRepository?.getByGroupId(gid)?.forEach { m ->
                                    if (m != null) machineIds.add(m.id)
                                }
                            }
                        }
                        machinesCount = machineIds.size
                        val groupIds = mutableSetOf<Int>()
                        for (mid in machineIds) {
                            groupRepository?.getByMachineId(mid)?.forEach { g ->
                                if (g != null) groupIds.add(g.id)
                            }
                        }
                        groupsCount = groupIds.size
                    }
                    ScopeType.ALL -> {
                        machinesCount = allMachines.size
                        groupsCount = allGroups.size
                    }
                }

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    kpiContainer?.removeAllViews()
                    addKpiCard(machinesCount.toLong(), "Объектов")
                    addKpiCard(groupsCount.toLong(), "Групп")
                    addKpiCard(count.toLong(), "Записей")
                }
            } catch (e: Exception) {
                Log.e(TAG, "refreshKpi failed", e)
            }
        }
    }

    private fun addKpiCard(value: Long, label: String?) {
        val card = MaterialCardView(this)
        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        val d = resources.displayMetrics.density
        lp.setMargins((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
        card.layoutParams = lp
        card.radius = (8 * d).toInt().toFloat()
        card.cardElevation = (2 * d).toInt().toFloat()
        val inner = LinearLayout(this)
        inner.orientation = LinearLayout.VERTICAL
        val pad = (16 * d).toInt()
        inner.setPadding(pad, pad, pad, pad)
        val tvValue = TextView(this)
        tvValue.text = value.toString()
        tvValue.textSize = 22f
        tvValue.setTextColor(ThemeHelper.getThemeColor(this, R.attr.textPrimaryColor))
        tvValue.setTypeface(null, Typeface.BOLD)
        val tvLabel = TextView(this)
        tvLabel.text = label
        tvLabel.textSize = 12f
        tvLabel.setTextColor(ThemeHelper.getThemeColor(this, R.attr.textSecondaryColor))
        inner.addView(tvValue)
        inner.addView(tvLabel)
        card.addView(inner)
        kpiContainer?.addView(card)
    }

    private fun openBuiltIn(b: BuiltIn) {
        val c = b.config?.copy() ?: StatisticsConfig()
        c.scopeType = scopeType
        c.scopeIds = ArrayList(scopeIds)
        c.startDate = startDate
        c.endDate = endDate
        c.name = b.title
        startActivity(ReportViewActivity.newIntent(this, c.toJson(), b.title, false, -1))
    }

    override fun onDestroy() {
        super.onDestroy()
        executor?.shutdownNow()
    }

    companion object {
        private const val TAG = "StatisticsActivity"
        private const val KEY_SCOPE_TYPE = "scope_type"
        private const val KEY_SCOPE_IDS = "scope_ids"
        private const val KEY_START = "start_date"
        private const val KEY_END = "end_date"
        private const val KEY_PERIOD_POS = "period_position"
        private const val KEY_SCOPE_LABEL = "scope_label"
        private const val KEY_PERIOD_LABEL = "period_label"
        private const val MS_PER_DAY = 86400000L
    }
}