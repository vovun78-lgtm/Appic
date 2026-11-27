package com.example.appic.activities

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.appic.R
import com.example.appic.adapters.ReportTableAdapter
import com.example.appic.utils.ThemeHelper
import com.example.appic.utils.statistics.StatisticsConfig
import com.example.appic.utils.statistics.StatisticsEngine
import com.example.appic.utils.statistics.ViewType
import com.example.appic.views.SimpleChartView
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class ReportViewActivity : BaseActivity() {

    private var config: StatisticsConfig? = null
    private var isSaved = false
    private var editId = -1
    private var chartView: SimpleChartView? = null
    private var recyclerTable: RecyclerView? = null
    private var tvEmpty: TextView? = null
    private var tableAdapter: ReportTableAdapter? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_report_view)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        ThemeHelper.applyToToolbar(toolbar)

        val title = intent.getStringExtra("title")
        val json = intent.getStringExtra("config_json")
        isSaved = intent.getBooleanExtra("is_saved", false)
        editId = intent.getIntExtra("edit_id", -1)
        config = StatisticsConfig.fromJson(json)

        supportActionBar?.let { ab ->
            ab.title = title ?: "Отчёт"
            ab.setDisplayHomeAsUpEnabled(true)
        }

        chartView = findViewById(R.id.chart_view)
        recyclerTable = findViewById(R.id.recycler_table)
        tvEmpty = findViewById(R.id.tv_empty)

        chartView?.setPrimaryColor(ThemeHelper.getThemeColor(this, android.R.attr.colorPrimary))
        chartView?.setTextColor(ThemeHelper.getThemeColor(this, R.attr.textPrimaryColor))
        chartView?.setDividerColor(ThemeHelper.getThemeColor(this, R.attr.dividerColor))

        tableAdapter = ReportTableAdapter()
        recyclerTable?.layoutManager = LinearLayoutManager(this)
        recyclerTable?.adapter = tableAdapter

        runQuery()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_report_view, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        val id = item.itemId
        if (id == android.R.id.home) {
            finish()
            return true
        }
        if (id == R.id.action_edit_report && isSaved && editId != -1) {
            val i = Intent(this, ReportBuilderActivity::class.java)
            i.putExtra("edit_id", editId)
            i.putExtra("config_json", config?.toJson())
            startActivity(i)
            finish()
            return true
        }
        if (id == R.id.action_refresh) {
            runQuery()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun runQuery() {
        tvEmpty?.visibility = View.GONE

        executor.execute {
            val c = config ?: return@execute
            val r = StatisticsEngine.execute(this, c)

            mainHandler.post {
                if (isFinishing || isDestroyed) return@post

                if (r.errorMessage != null) {
                    tvEmpty?.text = r.errorMessage
                    tvEmpty?.visibility = View.VISIBLE
                    chartView?.visibility = View.GONE
                    recyclerTable?.visibility = View.GONE
                    return@post
                }

                if (r.isEmpty) {
                    tvEmpty?.setText(R.string.stats_empty_result)
                    tvEmpty?.visibility = View.VISIBLE
                    chartView?.visibility = View.GONE
                    recyclerTable?.visibility = View.GONE
                    return@post
                }

                val vt = c.viewType
                if (vt == ViewType.BAR || vt == ViewType.PIE || vt == ViewType.LINE) {
                    chartView?.setViewType(vt)
                    chartView?.setResult(r)
                    chartView?.visibility = View.VISIBLE
                } else {
                    chartView?.visibility = View.GONE
                }

                if (vt == ViewType.TABLE || vt == ViewType.BAR || vt == ViewType.PIE || vt == ViewType.LINE) {
                    tableAdapter?.setResult(r)
                    recyclerTable?.visibility = View.VISIBLE
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdownNow()
    }

    companion object {
        fun newIntent(
            context: Context?, configJson: String?, title: String?,
            isSaved: Boolean, editId: Int
        ): Intent {
            val i = Intent(context, ReportViewActivity::class.java)
            i.putExtra("config_json", configJson)
            i.putExtra("title", title)
            i.putExtra("is_saved", isSaved)
            i.putExtra("edit_id", editId)
            return i
        }
    }
}