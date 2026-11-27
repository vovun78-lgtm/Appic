package com.example.appic.activities

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.util.Log
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import android.widget.ViewFlipper
import androidx.appcompat.widget.Toolbar
import androidx.core.util.Pair
import com.example.appic.R
import com.example.appic.database.DatabaseClient
import com.example.appic.database.DatabaseHelper
import com.example.appic.database.models.FieldTemplate
import com.example.appic.database.models.Machine
import com.example.appic.database.models.MachineGroup
import com.example.appic.database.models.ReportDefinition
import com.example.appic.database.repository.MachineGroupRepository
import com.example.appic.database.repository.MachineRepository
import com.example.appic.utils.ThemeHelper
import com.example.appic.utils.statistics.BuiltInReports
import com.example.appic.utils.statistics.FilterCondition
import com.example.appic.utils.statistics.FilterOp
import com.example.appic.utils.statistics.GroupByType
import com.example.appic.utils.statistics.MetricDef
import com.example.appic.utils.statistics.MetricType
import com.example.appic.utils.statistics.ScopeType
import com.example.appic.utils.statistics.StatisticsConfig
import com.example.appic.utils.statistics.StatisticsEngine
import com.example.appic.utils.statistics.ViewType
import com.example.appic.views.SimpleChartView
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

// Даты, счётчики шагов и значения фильтров — динамические данные,
// ресурсные строки с placeholder здесь не применимы.
@SuppressLint("SetTextI18n")
class ReportBuilderActivity : BaseActivity() {

    private var currentStep = 0
    private var periodKind: Int = PERIOD_ALL
    private var isRestoring = false
    private var viewFlipper: ViewFlipper? = null
    private var stepProgress: ProgressBar? = null
    private var tvStepCount: TextView? = null
    private var btnBack: Button? = null
    private var btnNext: Button? = null
    private var config = StatisticsConfig()

    // Scope
    private var rgScope: RadioGroup? = null
    private var spinnerScopePick: MaterialAutoCompleteTextView? = null
    private var rgPeriod: RadioGroup? = null
    private var btnPickRange: Button? = null
    private var tvRangeLabel: TextView? = null

    // Filters
    private var filtersContainer: LinearLayout? = null
    private var btnAddFilter: Button? = null

    // Group + metrics
    private var spinnerGroupBy: MaterialAutoCompleteTextView? = null
    private var metricsContainer: LinearLayout? = null
    private var btnAddMetric: Button? = null

    // View
    private var rgView: RadioGroup? = null
    private var previewChart: SimpleChartView? = null
    private var tvPreviewInfo: TextView? = null

    private var allMachines: MutableList<Machine> = mutableListOf()
    private var allGroups: MutableList<MachineGroup> = mutableListOf()
    private var templates: MutableList<FieldTemplate> = mutableListOf()

    private var editId = -1
    private var editConfigJson: String? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_report_builder)

        editId = intent.getIntExtra("edit_id", -1)
        editConfigJson = intent.getStringExtra("config_json")
        if (editConfigJson != null) config = StatisticsConfig.fromJson(editConfigJson)

        if (savedInstanceState != null) {
            val savedConfig = savedInstanceState.getString(KEY_CONFIG)
            if (savedConfig != null) config = StatisticsConfig.fromJson(savedConfig)
            currentStep = savedInstanceState.getInt(KEY_STEP, 0)
            periodKind = savedInstanceState.getInt(KEY_PERIOD_KIND, PERIOD_ALL)
        }

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        ThemeHelper.applyToToolbar(toolbar)

        supportActionBar?.let { ab ->
            ab.setTitle(R.string.builder_title)
            ab.setDisplayHomeAsUpEnabled(true)
        }

        viewFlipper = findViewById(R.id.view_flipper)
        stepProgress = findViewById(R.id.step_progress)
        tvStepCount = findViewById(R.id.tv_step_count)
        btnBack = findViewById(R.id.btn_back)
        btnNext = findViewById(R.id.btn_next)
        rgScope = findViewById(R.id.rg_scope)
        spinnerScopePick = findViewById(R.id.spinner_scope_pick)
        rgPeriod = findViewById(R.id.rg_period)
        btnPickRange = findViewById(R.id.btn_pick_range)
        tvRangeLabel = findViewById(R.id.tv_range_label)
        filtersContainer = findViewById(R.id.filters_container)
        btnAddFilter = findViewById(R.id.btn_add_filter)
        spinnerGroupBy = findViewById(R.id.spinner_group_by)
        metricsContainer = findViewById(R.id.metrics_container)
        btnAddMetric = findViewById(R.id.btn_add_metric)
        rgView = findViewById(R.id.rg_view)
        previewChart = findViewById(R.id.preview_chart)
        tvPreviewInfo = findViewById(R.id.tv_preview_info)

        executor.execute {
            try {
                // ✅ filterNotNull() возвращает List — нужен toMutableList()
                // ✅ all — non-null, лишний ?: убран
                allMachines = MachineRepository(this).all.filterNotNull().toMutableList()
                allGroups = MachineGroupRepository(this).all?.filterNotNull()?.toMutableList() ?: mutableListOf()
                templates = loadTemplates()
                mainHandler.post { initUi() }
            } catch (e: Exception) {
                Log.e(TAG, "load failed", e)
            }
        }

        btnBack?.setOnClickListener { goBack() }
        btnNext?.setOnClickListener { goNext() }
        btnAddFilter?.setOnClickListener { addFilterDialog() }
        btnAddMetric?.setOnClickListener { addMetricDialog() }
        btnPickRange?.setOnClickListener { pickRange() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_CONFIG, config.toJson())
        outState.putInt(KEY_STEP, currentStep)
        outState.putInt(KEY_PERIOD_KIND, periodKind)
    }

    private fun loadTemplates(): MutableList<FieldTemplate> {
        val list: MutableList<FieldTemplate> = mutableListOf()
        try {
            val db = DatabaseHelper.getSupportDatabase(this)
            db.query("SELECT * FROM field_templates").use { c ->
                val idIdx = c.getColumnIndexOrThrow("id")
                val nameIdx = c.getColumnIndexOrThrow("name")
                val typeIdx = c.getColumnIndexOrThrow("type")
                val optIdx = c.getColumnIndexOrThrow("options")
                val reqIdx = c.getColumnIndexOrThrow("is_required")
                val sortIdx = c.getColumnIndexOrThrow("sort_order")
                val autoIdx = c.getColumnIndex("is_auto_fill")
                while (c.moveToNext()) {
                    list.add(
                        FieldTemplate(
                            c.getInt(idIdx), c.getString(nameIdx),
                            c.getString(typeIdx), c.getString(optIdx),
                            c.getInt(reqIdx) == 1, c.getInt(sortIdx),
                            autoIdx != -1 && c.getInt(autoIdx) == 1
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "loadTemplates failed", e)
        }
        return list
    }

    private fun initUi() {
        setupScopeStep()
        setupFilterStep()
        setupGroupMetricStep()
        setupViewStep()
        // ✅ repeat вместо неиспользуемого счётчика цикла
        repeat(currentStep) { viewFlipper?.showNext() }
        updateStepUi()
    }

    private fun setupScopeStep() {
        isRestoring = true
        try {
            // ✅ Cascade 'if' заменён на 'when'
            rgScope?.setOnCheckedChangeListener { _, id ->
                if (isRestoring) return@setOnCheckedChangeListener
                when (id) {
                    R.id.rb_scope_group -> {
                        config.scopeType = ScopeType.MACHINE_GROUP
                        spinnerScopePick?.visibility = View.VISIBLE
                        showGroupPicker()
                    }
                    R.id.rb_scope_machine -> {
                        config.scopeType = ScopeType.MACHINE
                        spinnerScopePick?.visibility = View.VISIBLE
                        showMachinePicker()
                    }
                    else -> {
                        config.scopeType = ScopeType.ALL
                        config.scopeIds.clear()
                        spinnerScopePick?.visibility = View.GONE
                    }
                }
            }

            // ✅ Cascade 'if' заменён на 'when'
            rgPeriod?.setOnCheckedChangeListener { _, id ->
                if (isRestoring) return@setOnCheckedChangeListener
                if (id == R.id.rb_period_range) {
                    periodKind = PERIOD_RANGE
                    btnPickRange?.visibility = View.VISIBLE
                    if (config.startDate != null && config.endDate != null) updateRangeLabel()
                    return@setOnCheckedChangeListener
                }

                btnPickRange?.visibility = View.GONE
                tvRangeLabel?.text = ""
                when (id) {
                    R.id.rb_period_this_month -> {
                        periodKind = PERIOD_THIS_MONTH
                        val p = BuiltInReports.periodThisMonth()
                        config.startDate = p[0]
                        config.endDate = p[1]
                    }
                    R.id.rb_period_this_year -> {
                        periodKind = PERIOD_THIS_YEAR
                        val p = BuiltInReports.periodThisYear()
                        config.startDate = p[0]
                        config.endDate = p[1]
                    }
                    R.id.rb_period_last_30 -> {
                        periodKind = PERIOD_LAST_30
                        val p = BuiltInReports.periodLast30Days()
                        config.startDate = p[0]
                        config.endDate = p[1]
                    }
                    else -> {
                        periodKind = PERIOD_ALL
                        config.startDate = null
                        config.endDate = null
                    }
                }
            }

            when (config.scopeType) {
                ScopeType.MACHINE_GROUP -> {
                    rgScope?.check(R.id.rb_scope_group)
                    spinnerScopePick?.visibility = View.VISIBLE
                    if (config.scopeIds.isNotEmpty()) {
                        val targetId = config.scopeIds[0]
                        allGroups.firstOrNull { it.id == targetId }
                            ?.let { spinnerScopePick?.setText(it.name, false) }
                    }
                }
                ScopeType.MACHINE -> {
                    rgScope?.check(R.id.rb_scope_machine)
                    spinnerScopePick?.visibility = View.VISIBLE
                    if (config.scopeIds.isNotEmpty()) {
                        val targetId = config.scopeIds[0]
                        allMachines.firstOrNull { it.id == targetId }
                            ?.let { spinnerScopePick?.setText(it.name, false) }
                    }
                }
                else -> rgScope?.check(R.id.rb_scope_all)
            }

            restorePeriod()
        } finally {
            isRestoring = false
        }
    }

    private fun restorePeriod() {
        when (periodKind) {
            PERIOD_THIS_MONTH -> rgPeriod?.check(R.id.rb_period_this_month)
            PERIOD_LAST_30 -> rgPeriod?.check(R.id.rb_period_last_30)
            PERIOD_THIS_YEAR -> rgPeriod?.check(R.id.rb_period_this_year)
            PERIOD_RANGE -> {
                rgPeriod?.check(R.id.rb_period_range)
                btnPickRange?.visibility = View.VISIBLE
                if (config.startDate != null && config.endDate != null) updateRangeLabel()
            }
            else -> rgPeriod?.check(R.id.rb_period_all)
        }
    }

    private fun showGroupPicker() {
        if (allGroups.isEmpty()) return
        val names = arrayOfNulls<String>(allGroups.size)
        for (i in allGroups.indices) names[i] = allGroups[i].name
        AlertDialog.Builder(this)
            .setTitle(R.string.stats_pick_group)
            .setItems(names) { _, which ->
                config.scopeIds.clear()
                config.scopeIds.add(allGroups[which].id)
                spinnerScopePick?.setText(allGroups[which].name, false)
            }
            .show()
    }

    private fun showMachinePicker() {
        if (allMachines.isEmpty()) return
        val names = arrayOfNulls<String>(allMachines.size)
        for (i in allMachines.indices) names[i] = allMachines[i].name
        AlertDialog.Builder(this)
            .setTitle(R.string.stats_pick_machine)
            .setItems(names) { _, which ->
                config.scopeIds.clear()
                config.scopeIds.add(allMachines[which].id)
                spinnerScopePick?.setText(allMachines[which].name, false)
            }
            .show()
    }

    private fun updateRangeLabel() {
        val start = config.startDate
        val end = config.endDate
        if (start == null || end == null) {
            tvRangeLabel?.text = ""
            return
        }
        val fmt = SimpleDateFormat("dd.MM.yy", Locale.getDefault())
        tvRangeLabel?.text = getString(
            R.string.builder_range_format,
            fmt.format(Date(start)),
            fmt.format(Date(end))
        )
    }

    private fun utcDayStartToLocalMillis(utcMidnight: Long): Long {
        val d = LocalDate.ofEpochDay(utcMidnight / MS_PER_DAY)
        return d.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    private fun utcDayEndToLocalMillis(utcMidnight: Long): Long {
        val d = LocalDate.ofEpochDay(utcMidnight / MS_PER_DAY)
        return d.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1L
    }

    // ✅ LocalDate.ofInstant требует API 34 — заменено на Instant.atZone (API 26)
    private fun localDayStartToUtcMillis(localMillis: Long): Long {
        val d = Instant.ofEpochMilli(localMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        return d.toEpochDay() * MS_PER_DAY
    }

    private fun pickRange() {
        val builder = MaterialDatePicker.Builder.dateRangePicker()
            .setTitleText(R.string.stats_pick_range)

        val start = config.startDate
        val end = config.endDate
        if (start != null && end != null) {
            builder.setSelection(
                Pair(localDayStartToUtcMillis(start), localDayStartToUtcMillis(end))
            )
        }

        val p = builder.build()
        p.addOnPositiveButtonClickListener { selection ->
            val s = selection?.first
            val e = selection?.second
            if (s != null && e != null) {
                config.startDate = utcDayStartToLocalMillis(s)
                config.endDate = utcDayEndToLocalMillis(e)
                periodKind = PERIOD_RANGE
                updateRangeLabel()
            }
        }
        p.show(supportFragmentManager, "range")
    }

    private fun setupFilterStep() {
        rebuildFilters()
    }

    private fun rebuildFilters() {
        filtersContainer?.removeAllViews()
        for (i in config.filters.indices) {
            val idx = i
            val fc = config.filters[i] ?: continue
            val v = LayoutInflater.from(this).inflate(R.layout.item_filter, filtersContainer, false)
            val tv = v.findViewById<TextView>(R.id.tv_filter_text)
            val btnDelete = v.findViewById<ImageButton>(R.id.btn_delete_filter)
            tv.text = describeFilter(fc)
            btnDelete.setOnClickListener {
                config.filters.removeAt(idx)
                rebuildFilters()
            }
            filtersContainer?.addView(v)
        }
    }

    private fun describeFilter(fc: FilterCondition): String {
        val fieldName = fieldDisplayName(fc.fieldKey)
        val opName = opDisplayName(fc.op)
        val dateStart = fc.dateStart
        val dateEnd = fc.dateEnd
        val boolValue = fc.boolValue

        val value = when {
            fc.stringValue != null -> " " + fc.stringValue
            fc.numberValue != null -> " " + fc.numberValue
            dateStart != null && dateEnd != null -> {
                val fmt = SimpleDateFormat("dd.MM.yy", Locale.getDefault())
                " " + fmt.format(Date(dateStart)) + " – " + fmt.format(Date(dateEnd))
            }
            boolValue == true -> " Да"
            boolValue == false -> " Нет"
            // ✅ listValues — non-null, лишняя проверка != null убрана
            fc.listValues.isNotEmpty() -> " " + fc.listValues
            else -> ""
        }
        return "$fieldName $opName$value"
    }

    private fun fieldDisplayName(key: String?): String? {
        if (key == null) return "—"
        if ("createdAt" == key) return "Дата создания"
        if ("updatedAt" == key) return "Дата изменения"
        if ("isRead" == key) return "Прочитано"
        if ("hasMedia" == key) return "Есть медиа"
        if (key.startsWith("template:")) {
            try {
                val id = key.substring("template:".length).toInt()
                for (t in templates) if (t.id == id) return t.name
            } catch (e: Exception) {
                Log.w(TAG, "fieldDisplayName: bad template key=$key", e)
            }
        }
        return key
    }

    private fun opDisplayName(op: FilterOp?): String {
        if (op == null) return ""
        return when (op) {
            FilterOp.EQUALS -> "="
            FilterOp.NOT_EQUALS -> "≠"
            FilterOp.CONTAINS -> "содержит"
            FilterOp.NOT_EMPTY -> "не пусто"
            FilterOp.EMPTY -> "пусто"
            FilterOp.GREATER -> ">"
            FilterOp.GREATER_EQ -> "≥"
            FilterOp.LESS -> "<"
            FilterOp.LESS_EQ -> "≤"
            FilterOp.BETWEEN -> "между"
            FilterOp.CHECKED -> "установлен"
            FilterOp.UNCHECKED -> "не установлен"
            FilterOp.IN -> "в списке"
        }
    }

    private fun addFilterDialog() {
        val keys: MutableList<String?> = mutableListOf()
        val labels: MutableList<String?> = mutableListOf()
        keys.add("createdAt"); labels.add("Дата создания")
        keys.add("updatedAt"); labels.add("Дата изменения")
        keys.add("isRead"); labels.add("Прочитано")
        keys.add("hasMedia"); labels.add("Есть медиа")
        for (t in templates) {
            keys.add("template:" + t.id)
            labels.add(t.name + " (" + t.type + ")")
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.builder_pick_field)
            .setItems(labels.toTypedArray()) { _, which ->
                pickOperatorAndValue(keys[which])
            }
            .show()
    }

    private fun pickOperatorAndValue(key: String?) {
        val ops: MutableList<FilterOp?> = mutableListOf()
        val labels: MutableList<String?> = mutableListOf()
        if ("createdAt" == key || "updatedAt" == key) {
            ops.add(FilterOp.BETWEEN); labels.add("между")
        } else if ("isRead" == key || "hasMedia" == key) {
            ops.add(FilterOp.EQUALS); labels.add("равно")
        } else {
            val type = findTemplate(key)?.type ?: "TEXT"
            when (type) {
                "NUMBER", "RATING", "PROGRESS" -> {
                    ops.add(FilterOp.GREATER_EQ); labels.add("≥")
                    ops.add(FilterOp.GREATER); labels.add(">")
                    ops.add(FilterOp.LESS_EQ); labels.add("≤")
                    ops.add(FilterOp.LESS); labels.add("<")
                    ops.add(FilterOp.EQUALS); labels.add("=")
                }
                "CHECKBOX" -> {
                    ops.add(FilterOp.CHECKED); labels.add("установлен")
                    ops.add(FilterOp.UNCHECKED); labels.add("не установлен")
                }
                "DROPDOWN", "MULTISELECT" -> {
                    ops.add(FilterOp.EQUALS); labels.add("=")
                    ops.add(FilterOp.NOT_EQUALS); labels.add("≠")
                }
                "DATE", "DATETIME" -> {
                    ops.add(FilterOp.BETWEEN); labels.add("между")
                }
                else -> {
                    ops.add(FilterOp.CONTAINS); labels.add("содержит")
                    ops.add(FilterOp.EQUALS); labels.add("=")
                    ops.add(FilterOp.NOT_EMPTY); labels.add("не пусто")
                    ops.add(FilterOp.EMPTY); labels.add("пусто")
                }
            }
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.builder_pick_op)
            .setItems(labels.toTypedArray()) { _, which ->
                askFilterValue(key, ops[which])
            }
            .show()
    }

    private fun findTemplate(key: String?): FieldTemplate? {
        if (key == null || !key.startsWith("template:")) return null
        try {
            val id = key.substring("template:".length).toInt()
            for (t in templates) if (t.id == id) return t
        } catch (e: Exception) {
            Log.w(TAG, "findTemplate: bad key=$key", e)
        }
        return null
    }

    private fun askFilterValue(key: String?, op: FilterOp?) {
        if (op == FilterOp.CHECKED || op == FilterOp.UNCHECKED) {
            val fc = FilterCondition(key, op)
            fc.boolValue = (op == FilterOp.CHECKED)
            config.filters.add(fc)
            rebuildFilters()
            return
        }
        if (op == FilterOp.NOT_EMPTY || op == FilterOp.EMPTY) {
            config.filters.add(FilterCondition(key, op))
            rebuildFilters()
            return
        }
        val type = findTemplate(key)?.type
            ?: if ("createdAt" == key || "updatedAt" == key) "DATE" else "TEXT"

        if ("isRead" == key || "hasMedia" == key) {
            val fc = FilterCondition(key, op)
            fc.boolValue = true
            config.filters.add(fc)
            rebuildFilters()
            return
        }
        if ("DATE" == type || "DATETIME" == type) {
            val p = MaterialDatePicker.Builder.datePicker()
                .setTitleText("Начало").build()
            p.addOnPositiveButtonClickListener { start ->
                val p2 = MaterialDatePicker.Builder.datePicker()
                    .setTitleText("Конец").build()
                p2.addOnPositiveButtonClickListener { end ->
                    if (start == null || end == null) return@addOnPositiveButtonClickListener
                    val fc = FilterCondition(key, op)
                    fc.dateStart = utcDayStartToLocalMillis(start)
                    fc.dateEnd = utcDayEndToLocalMillis(end)
                    config.filters.add(fc)
                    rebuildFilters()
                }
                p2.show(supportFragmentManager, "end")
            }
            p.show(supportFragmentManager, "start")
            return
        }

        val et = EditText(this)
        et.setHint("Значение")
        if ("NUMBER" == type || "RATING" == type || "PROGRESS" == type) {
            et.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        }
        AlertDialog.Builder(this)
            .setTitle("Значение")
            .setView(et)
            .setPositiveButton(R.string.ok) { _, _ ->
                val s = et.text.toString().trim()
                val fc = FilterCondition(key, op)
                if ("NUMBER" == type || "RATING" == type || "PROGRESS" == type) {
                    val num = s.toDoubleOrNull()
                    if (num == null) {
                        Toast.makeText(this, R.string.builder_invalid_number, Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }
                    fc.numberValue = num
                } else {
                    fc.stringValue = s
                }
                config.filters.add(fc)
                rebuildFilters()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun setupGroupMetricStep() {
        val opts = arrayOf("Без группировки", "Объект", "Группа", "Месяц", "Год")
        spinnerGroupBy?.setSimpleItems(opts)
        restoreGroupBySpinner()
        spinnerGroupBy?.setOnItemClickListener { _, _, pos, _ ->
            config.groupBy = when (pos) {
                0 -> GroupByType.NONE
                1 -> GroupByType.MACHINE
                2 -> GroupByType.GROUP
                3 -> GroupByType.MONTH
                4 -> GroupByType.YEAR
                else -> GroupByType.MACHINE
            }
        }
        if (config.metrics.isEmpty()) config.metrics.add(MetricDef(MetricType.COUNT))
        rebuildMetrics()
    }

    private fun restoreGroupBySpinner() {
        // ✅ groupBy — non-null, лишний ?: убран
        val label = when (config.groupBy) {
            GroupByType.NONE -> "Без группировки"
            GroupByType.MACHINE -> "Объект"
            GroupByType.GROUP -> "Группа"
            GroupByType.MONTH -> "Месяц"
            GroupByType.YEAR -> "Год"
            else -> "Объект"
        }
        spinnerGroupBy?.setText(label, false)
    }

    private fun rebuildMetrics() {
        metricsContainer?.removeAllViews()
        for (i in config.metrics.indices) {
            val idx = i
            val m = config.metrics[i] ?: continue
            val v = LayoutInflater.from(this).inflate(R.layout.item_metric, metricsContainer, false)
            val tv = v.findViewById<TextView>(R.id.tv_metric_text)
            val btnDelete = v.findViewById<ImageButton>(R.id.btn_delete_metric)
            tv.text = describeMetric(m)
            btnDelete.setOnClickListener {
                if (config.metrics.size <= 1) return@setOnClickListener
                config.metrics.removeAt(idx)
                rebuildMetrics()
            }
            metricsContainer?.addView(v)
        }
    }

    private fun describeMetric(m: MetricDef): String {
        val t = when (m.type) {
            MetricType.COUNT -> return "Количество записей"
            MetricType.SUM -> "Сумма"
            MetricType.AVG -> "Среднее"
            MetricType.MIN -> "Минимум"
            MetricType.MAX -> "Максимум"
            else -> "—"
        }
        return "$t · ${fieldDisplayName(m.fieldKey)}"
    }

    private fun addMetricDialog() {
        val types = arrayOf("Количество", "Сумма", "Среднее", "Минимум", "Максимум")
        val mt = arrayOf(MetricType.COUNT, MetricType.SUM, MetricType.AVG, MetricType.MIN, MetricType.MAX)
        AlertDialog.Builder(this)
            .setTitle(R.string.builder_pick_metric)
            .setItems(types) { _, which ->
                val type = mt[which]
                if (type == MetricType.COUNT) {
                    config.metrics.add(MetricDef(MetricType.COUNT))
                    rebuildMetrics()
                    return@setItems
                }
                pickNumericField(type)
            }
            .show()
    }

    private fun pickNumericField(type: MetricType?) {
        val keys: MutableList<String?> = mutableListOf()
        val labels: MutableList<String?> = mutableListOf()
        for (t in templates) {
            if ("NUMBER" == t.type || "RATING" == t.type || "PROGRESS" == t.type) {
                keys.add("template:" + t.id)
                labels.add(t.name + " (" + t.type + ")")
            }
        }
        if (keys.isEmpty()) {
            Toast.makeText(this, R.string.builder_no_numeric_fields, Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.builder_pick_field)
            .setItems(labels.toTypedArray()) { _, which ->
                config.metrics.add(MetricDef(type, keys[which]))
                rebuildMetrics()
            }
            .show()
    }

    private fun setupViewStep() {
        isRestoring = true
        try {
            rgView?.setOnCheckedChangeListener { _, id ->
                if (isRestoring) return@setOnCheckedChangeListener
                config.viewType = when (id) {
                    R.id.rb_view_bar -> ViewType.BAR
                    R.id.rb_view_pie -> ViewType.PIE
                    R.id.rb_view_line -> ViewType.LINE
                    else -> ViewType.TABLE
                }
                buildPreview()
            }
            when (config.viewType) {
                ViewType.BAR -> rgView?.check(R.id.rb_view_bar)
                ViewType.PIE -> rgView?.check(R.id.rb_view_pie)
                ViewType.LINE -> rgView?.check(R.id.rb_view_line)
                else -> rgView?.check(R.id.rb_view_table)
            }
        } finally {
            isRestoring = false
        }
    }

    private fun goNext() {
        if (currentStep == TOTAL_STEPS - 1) {
            doSave()
            return
        }
        currentStep++
        viewFlipper?.showNext()
        updateStepUi()
        if (currentStep == TOTAL_STEPS - 1) buildPreview()
    }

    private fun goBack() {
        if (currentStep == 0) {
            finish()
            return
        }
        currentStep--
        viewFlipper?.showPrevious()
        updateStepUi()
    }

    private fun updateStepUi() {
        tvStepCount?.text = getString(R.string.builder_step_format, currentStep + 1, TOTAL_STEPS)
        stepProgress?.progress = currentStep + 1
        btnBack?.setText(if (currentStep == 0) R.string.cancel else R.string.builder_back)
        btnNext?.setText(
            if (currentStep == TOTAL_STEPS - 1) R.string.builder_save else R.string.builder_next
        )
    }

    private fun buildPreview() {
        previewChart?.setPrimaryColor(ThemeHelper.getThemeColor(this, android.R.attr.colorPrimary))
        previewChart?.setTextColor(ThemeHelper.getThemeColor(this, R.attr.textPrimaryColor))
        previewChart?.setDividerColor(ThemeHelper.getThemeColor(this, R.attr.dividerColor))
        previewChart?.setViewType(config.viewType)

        executor.execute {
            val r = StatisticsEngine.execute(this, config)
            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                if (r.errorMessage != null) {
                    tvPreviewInfo?.text = r.errorMessage
                    previewChart?.setResult(null)
                } else {
                    val rowsCount = r.rows?.size ?: 0
                    val metricLabel = r.metricLabels.firstOrNull() ?: ""
                    tvPreviewInfo?.text = getString(
                        R.string.builder_preview_format, rowsCount, metricLabel
                    )
                    previewChart?.setResult(r)
                }
            }
        }
    }

    private fun doSave() {
        val et = EditText(this)
        // ✅ setHint(Int) вместо присваивания Int свойству hint (CharSequence)
        et.setHint(R.string.builder_report_name)
        if (editId != -1 && editConfigJson != null) {
            val old = StatisticsConfig.fromJson(editConfigJson)
            if (old.name != null) et.setText(old.name)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.builder_save_title)
            .setView(et)
            .setPositiveButton(R.string.save) { _, _ ->
                var name = et.text.toString().trim()
                if (TextUtils.isEmpty(name)) {
                    name = "Отчёт от " + SimpleDateFormat("dd.MM.yy", Locale.getDefault()).format(Date())
                }
                config.name = name
                persist(name)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun persist(name: String?) {
        executor.execute {
            try {
                val now = System.currentTimeMillis()
                val json = config.toJson()
                // ✅ DatabaseClient non-null — лишний ?. убран
                val dao = DatabaseClient.getInstance(this).reportDefinitionDao()
                if (dao != null) {
                    if (editId != -1) {
                        val existing = dao.getById(editId)
                        if (existing != null) {
                            existing.name = name
                            existing.configJson = json
                            existing.updatedAt = now
                            dao.update(existing)
                        }
                    } else {
                        dao.insert(ReportDefinition(0, name, json, now, now))
                    }
                }
                mainHandler.post {
                    Toast.makeText(this, R.string.builder_saved, Toast.LENGTH_SHORT).show()
                    finish()
                }
            } catch (e: Exception) {
                Log.e(TAG, "persist failed", e)
                mainHandler.post {
                    Toast.makeText(this, R.string.builder_save_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdownNow()
    }

    companion object {
        private const val TAG = "ReportBuilderActivity"
        private const val TOTAL_STEPS = 4
        private const val KEY_CONFIG = "config_state"
        private const val KEY_STEP = "step_state"
        private const val KEY_PERIOD_KIND = "period_kind_state"
        private const val MS_PER_DAY = 86400000L
        private const val PERIOD_ALL = 0
        private const val PERIOD_THIS_MONTH = 1
        private const val PERIOD_LAST_30 = 2
        private const val PERIOD_THIS_YEAR = 3
        private const val PERIOD_RANGE = 4
    }
}