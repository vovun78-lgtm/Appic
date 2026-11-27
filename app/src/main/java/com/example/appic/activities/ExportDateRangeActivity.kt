package com.example.appic.activities

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MenuItem
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.Toolbar
import androidx.core.util.Pair
import androidx.lifecycle.ViewModelProvider
import com.example.appic.R
import com.example.appic.utils.ExportImportHelper
import com.example.appic.utils.MaterialProgressDialog
import com.example.appic.utils.ThemeHelper
import com.example.appic.viewmodels.ExportViewModel
import com.example.appic.viewmodels.ExportViewModel.ExportResult
import com.example.appic.viewmodels.ExportViewModel.OperationType
import com.google.android.material.button.MaterialButton
import com.google.android.material.datepicker.MaterialDatePicker
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

class ExportDateRangeActivity : BaseActivity() {

    private var tvSelectedRange: TextView? = null
    private var btnExportSave: Button? = null
    private var btnExportShare: Button? = null
    private var btnSelectDates: MaterialButton? = null
    private var startDate: Long? = null
    private var endDate: Long? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var progressDialog: MaterialProgressDialog? = null
    private var exportViewModel: ExportViewModel? = null

    private val saveLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val uri = result.data?.data
            val s = startDate
            val e = endDate
            if (uri != null && s != null && e != null) {
                exportViewModel?.exportFiltered(uri, s, e)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_export_date_range)
        if (savedInstanceState != null) {
            val s = savedInstanceState.getLong(KEY_START, NO_DATE)
            val e = savedInstanceState.getLong(KEY_END, NO_DATE)
            if (s != NO_DATE) startDate = s
            if (e != NO_DATE) endDate = e
        }

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        ThemeHelper.applyToToolbar(toolbar)

        supportActionBar?.let { ab ->
            ab.setDisplayHomeAsUpEnabled(true)
            ab.setTitle(R.string.export_date_title)
        }

        tvSelectedRange = findViewById(R.id.tv_selected_range)
        btnSelectDates = findViewById(R.id.btn_select_dates)
        btnExportSave = findViewById(R.id.btn_export_save)
        btnExportShare = findViewById(R.id.btn_export_share)

        exportViewModel = ViewModelProvider(this)[ExportViewModel::class.java]

        observeExportState()
        updateDateDisplay()

        btnSelectDates?.setOnClickListener {
            showDateRangePicker()
        }

        btnExportSave?.setOnClickListener label@{
            if (exportViewModel?.isOperationInProgress == true) {
                Toast.makeText(
                    this,
                    R.string.status_operation_in_progress_short,
                    Toast.LENGTH_SHORT
                ).show()
                return@label
            }
            if (validateDates()) showSaveFileNameDialog()
        }

        btnExportShare?.setOnClickListener label@{
            if (exportViewModel?.isOperationInProgress == true) {
                Toast.makeText(
                    this,
                    R.string.status_operation_in_progress_short,
                    Toast.LENGTH_SHORT
                ).show()
                return@label
            }
            if (validateDates()) showShareFileNameDialog()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(KEY_START, startDate ?: NO_DATE)
        outState.putLong(KEY_END, endDate ?: NO_DATE)
    }

    override fun onDestroy() {
        super.onDestroy()
        mainHandler.removeCallbacksAndMessages(null)
        dismissProgressDialog()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun observeExportState() {
        exportViewModel?.getState()?.observe(this) { s ->
            if (s == null) return@observe
            if (s.inProgress) showProgressDialog(s.message)
            else dismissProgressDialog()
        }

        // ✅ ИСПРАВЛЕНИЕ: contentIfNotHandled — property из Event.kt
        exportViewModel?.getResultEvent()?.observe(this) { event ->
            if (event == null) return@observe
            val result: ExportResult? = event.contentIfNotHandled
            if (result == null) return@observe
            dismissProgressDialog()

            when (result.operation) {
                OperationType.EXPORT_FILTERED -> {
                    Toast.makeText(
                        this,
                        if (result.success) R.string.archive_export_completed
                        else R.string.archive_export_error,
                        Toast.LENGTH_SHORT
                    ).show()
                    if (result.success) finish()
                }
                OperationType.SHARE_FILTERED -> {
                    if (result.success && result.sharedUri != null) {
                        shareArchive(result.sharedUri)
                    } else {
                        Toast.makeText(this, R.string.status_archive_error, Toast.LENGTH_SHORT).show()
                    }
                }
                else -> {}
            }
        }
    }

    private fun showDateRangePicker() {
        val builder = MaterialDatePicker.Builder.dateRangePicker()
            .setTitleText(R.string.export_date_range_title)

        val s = startDate
        val e = endDate
        if (s != null && e != null) {
            // ✅ ИСПРАВЛЕНИЕ: используем androidx.core.util.Pair вместо kotlin.Pair
            builder.setSelection(Pair(localDayStartToUtcMillis(s), localDayStartToUtcMillis(e)))
        }

        val picker = builder.build()

        picker.addOnPositiveButtonClickListener { selection ->
            val sMs = selection.first
            val eMs = selection.second
            startDate = utcDayStartToLocalMillis(sMs)
            endDate = utcDayEndToLocalMillis(eMs)
            updateDateDisplay()
        }

        picker.show(supportFragmentManager, "dateRangePicker")
    }

    private fun utcDayStartToLocalMillis(utcMidnightMillis: Long): Long {
        val day = LocalDate.ofEpochDay(utcMidnightMillis / MS_PER_DAY)
        return day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    private fun utcDayEndToLocalMillis(utcMidnightMillis: Long): Long {
        val day = LocalDate.ofEpochDay(utcMidnightMillis / MS_PER_DAY)
        return day.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1L
    }

    private fun localDayStartToUtcMillis(localMillis: Long): Long {
        val day = LocalDate.ofInstant(Date(localMillis).toInstant(), ZoneId.systemDefault())
        return day.toEpochDay() * MS_PER_DAY
    }

    private fun updateDateDisplay() {
        val s = startDate
        val e = endDate
        if (s != null && e != null) {
            val fmt = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.getDefault())
            val startStr = LocalDate.ofInstant(Date(s).toInstant(), ZoneId.systemDefault()).format(fmt)
            val endStr = LocalDate.ofInstant(Date(e).toInstant(), ZoneId.systemDefault()).format(fmt)
            if (startStr == endStr) {
                tvSelectedRange?.setText(getString(R.string.export_date_single, startStr))
            } else {
                tvSelectedRange?.setText(getString(R.string.export_date_period, startStr, endStr))
            }
        } else {
            tvSelectedRange?.setText(R.string.export_date_not_selected)
        }
    }

    private fun validateDates(): Boolean {
        if (startDate == null || endDate == null) {
            Toast.makeText(this, R.string.export_date_not_chosen_toast, Toast.LENGTH_SHORT).show()
            return false
        }
        return true
    }

    private fun showSaveFileNameDialog() {
        val builder = AlertDialog.Builder(this)
        builder.setTitle(R.string.archive_name_for_save_title)
        val input = EditText(this)
        ThemeHelper.applyToEditText(input)
        input.setText(getString(R.string.archive_default_name_date, System.currentTimeMillis()))
        builder.setView(input)

        builder.setPositiveButton(R.string.archive_save_btn) { _, _ ->
            var fileName = input.text.toString().trim()
            if (fileName.isEmpty()) fileName = getString(R.string.archive_default_name_date, System.currentTimeMillis())
            if (!fileName.endsWith(".zip")) fileName += ".zip"

            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/zip"
                putExtra(Intent.EXTRA_TITLE, fileName)
            }
            saveLauncher.launch(intent)
        }

        builder.setNegativeButton(R.string.cancel, null)
        builder.show()
    }

    private fun showShareFileNameDialog() {
        val builder = AlertDialog.Builder(this)
        builder.setTitle(R.string.archive_name_for_share_title)
        val input = EditText(this)
        ThemeHelper.applyToEditText(input)
        input.setText(getString(R.string.archive_default_name_date, System.currentTimeMillis()))
        builder.setView(input)

        builder.setPositiveButton(R.string.archive_share_btn) { _, _ ->
            var fileName = input.text.toString().trim()
            if (fileName.isEmpty()) fileName = getString(R.string.archive_default_name_date, System.currentTimeMillis())
            if (!fileName.endsWith(".zip")) fileName += ".zip"

            val s = startDate
            val e = endDate
            if (s != null && e != null) {
                exportViewModel?.shareFiltered(s, e, fileName)
            }
        }

        builder.setNegativeButton(R.string.cancel, null)
        builder.show()
    }

    private fun shareArchive(uri: Uri?) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, getString(R.string.archive_send_chooser_title)))
        mainHandler.postDelayed({
            ExportImportHelper.cleanupTempShareFile(uri)
        }, SHARE_FILE_LIFETIME_MS)
    }

    private fun showProgressDialog(message: String?) {
        if (isFinishing || isDestroyed) return
        if (progressDialog?.isShowing == true) progressDialog?.dismiss()
        progressDialog = MaterialProgressDialog(this).apply {
            setMessage(message)
            setCancelable(false)
            try {
                show()
            } catch (ignored: Exception) {
            }
        }
    }

    private fun dismissProgressDialog() {
        if (progressDialog?.isShowing == true) {
            try {
                progressDialog?.dismiss()
            } catch (ignored: Exception) {
            }
        }
        progressDialog = null
    }

    companion object {
        private const val KEY_START = "start_date"
        private const val KEY_END = "end_date"
        private const val NO_DATE = -1L
        private const val MS_PER_DAY = 86400000L
        private const val SHARE_FILE_LIFETIME_MS = 5L * 60 * 1000
    }
}