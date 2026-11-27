package com.example.appic.activities

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.MenuItem
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.Toolbar
import androidx.lifecycle.ViewModelProvider
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.appic.R
import com.example.appic.utils.MaterialProgressDialog
import com.example.appic.utils.ThemeHelper
import com.example.appic.utils.cloud.CloudCredentials
import com.example.appic.utils.cloud.CloudProvider
import com.example.appic.viewmodels.CloudSyncViewModel
import com.example.appic.workers.CloudSyncWorker
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class CloudSettingsActivity : BaseActivity() {

    private var spinnerProvider: MaterialAutoCompleteTextView? = null
    private var tilUrl: TextInputLayout? = null
    private var tilLogin: TextInputLayout? = null
    private var etUrl: TextInputEditText? = null
    private var etLogin: TextInputEditText? = null
    private var etPassword: TextInputEditText? = null
    private var etFolder: TextInputEditText? = null
    private var tvHint: TextView? = null
    private var tvStatus: TextView? = null
    private var btnHelp: MaterialButton? = null
    private var btnTest: MaterialButton? = null
    private var btnSync: MaterialButton? = null
    private var btnRestore: MaterialButton? = null
    private var btnDisconnect: MaterialButton? = null
    private var swAuto: SwitchMaterial? = null

    private var vm: CloudSyncViewModel? = null
    private var progressDialog: MaterialProgressDialog? = null
    private var providerIndex = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_cloud_settings)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        ThemeHelper.applyToToolbar(toolbar)
        supportActionBar?.let {
            it.title = "Облако"
            it.setDisplayHomeAsUpEnabled(true)
        }

        spinnerProvider = findViewById(R.id.spinner_provider)
        tilUrl = findViewById(R.id.til_url)
        tilLogin = findViewById(R.id.til_login)
        etUrl = findViewById(R.id.et_url)
        etLogin = findViewById(R.id.et_login)
        etPassword = findViewById(R.id.et_password)
        etFolder = findViewById(R.id.et_folder)
        tvHint = findViewById(R.id.tv_hint)
        tvStatus = findViewById(R.id.tv_status)
        btnHelp = findViewById(R.id.btn_help)
        btnTest = findViewById(R.id.btn_test)
        btnSync = findViewById(R.id.btn_sync)
        btnRestore = findViewById(R.id.btn_restore)
        btnDisconnect = findViewById(R.id.btn_disconnect)
        swAuto = findViewById(R.id.sw_auto)

        spinnerProvider?.setSimpleItems(CloudProvider.titles())
        spinnerProvider?.setOnItemClickListener { _, _, position, _ ->
            providerIndex = position
            applyProvider()
        }

        if (CloudCredentials.isConfigured(this)) {
            providerIndex = CloudProvider.indexById(CloudCredentials.providerId(this))
            swAuto?.isChecked = CloudCredentials.isAutoSync(this)
        }
        spinnerProvider?.setText(CloudProvider.ALL[providerIndex].title, false)
        applyProvider()

        if (CloudCredentials.isConfigured(this)) {
            etUrl?.setText(CloudCredentials.baseUrl(this))
            etLogin?.setText(CloudCredentials.login(this))
            etPassword?.setText(CloudCredentials.password(this))
            etFolder?.setText(CloudCredentials.folder(this))
        } else {
            etFolder?.setText(CloudCredentials.DEFAULT_FOLDER)
        }

        vm = ViewModelProvider(this)[CloudSyncViewModel::class.java]
        observeViewModel()

        btnHelp?.setOnClickListener {
            val url = CloudProvider.ALL[providerIndex].helpUrl
            if (url.isEmpty()) return@setOnClickListener
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (e: Exception) {
                Toast.makeText(this, "Откройте вручную: $url", Toast.LENGTH_LONG).show()
            }
        }

        btnTest?.setOnClickListener {
            if (collectAndSave()) vm?.test()
        }

        btnSync?.setOnClickListener {
            if (collectAndSave()) vm?.sync()
        }

        btnRestore?.setOnClickListener {
            if (!collectAndSave()) return@setOnClickListener
            AlertDialog.Builder(this)
                .setTitle("Восстановить из облака?")
                .setMessage(
                    "Данные из облака будут объединены с данными на этом устройстве. " +
                            "Ничего не удалится: совпадающие записи обновятся, новые добавятся."
                )
                .setPositiveButton("Восстановить") { _, _ -> vm?.restore() }
                .setNegativeButton("Отмена", null)
                .show()
        }

        btnDisconnect?.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Отключить облако?")
                .setMessage("Логин и пароль будут удалены с устройства. Данные в облаке останутся.")
                .setPositiveButton("Отключить") { _, _ ->
                    CloudCredentials.clear(this)
                    scheduleAuto(false)
                    etLogin?.setText("")
                    etPassword?.setText("")
                    swAuto?.isChecked = false
                    updateStatus()
                    Toast.makeText(this, "Облако отключено", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Отмена", null)
                .show()
        }

        swAuto?.setOnCheckedChangeListener { _, checked ->
            if (checked && !collectAndSave()) {
                swAuto?.isChecked = false
                return@setOnCheckedChangeListener
            }
            CloudCredentials.setAutoSync(this, checked)
            scheduleAuto(checked)
            updateStatus()
        }

        updateStatus()
    }

    private fun applyProvider() {
        val p = CloudProvider.ALL[providerIndex]
        tilUrl?.visibility = if (p.id == CloudProvider.CUSTOM) View.VISIBLE else View.GONE
        if (p.baseUrl.isNotEmpty()) etUrl?.setText(p.baseUrl)
        tilLogin?.hint = p.loginHint
        tvHint?.text = p.passwordHint
        btnHelp?.visibility = if (p.helpUrl.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun collectAndSave(): Boolean {
        val p = CloudProvider.ALL[providerIndex]
        val url = if (p.id == CloudProvider.CUSTOM) {
            etUrl?.text?.toString()?.trim() ?: ""
        } else {
            p.baseUrl
        }
        val login = etLogin?.text?.toString()?.trim() ?: ""
        val pass = etPassword?.text?.toString()?.trim() ?: ""
        var folder = etFolder?.text?.toString()?.trim() ?: ""
        if (folder.isEmpty()) folder = CloudCredentials.DEFAULT_FOLDER

        if (!url.startsWith("https://")) {
            Toast.makeText(this, "Адрес должен начинаться с https://", Toast.LENGTH_LONG).show()
            return false
        }
        if (login.isEmpty() || pass.isEmpty()) {
            Toast.makeText(this, "Введите логин и пароль приложения", Toast.LENGTH_LONG).show()
            return false
        }
        CloudCredentials.save(this, p.id, url, login, pass, folder)
        return true
    }

    private fun observeViewModel() {
        vm?.getState()?.observe(this) { s ->
            if (s == null) return@observe
            setButtonsEnabled(!s.inProgress)
            if (s.inProgress) showProgress(s.message, s.progress) else dismissProgress()
        }
        vm?.getResultEvent()?.observe(this) { event ->
            if (event == null) return@observe
            val r = event.contentIfNotHandled ?: return@observe
            dismissProgress()
            if (r.success) {
                val msg = when (r.op) {
                    CloudSyncViewModel.Op.TEST -> "Подключение работает"
                    CloudSyncViewModel.Op.SYNC -> "Синхронизация завершена"
                    CloudSyncViewModel.Op.RESTORE -> "Данные восстановлены"
                    else -> "Готово"
                }
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(
                    this,
                    "Ошибка: ${r.error ?: "неизвестно"}",
                    Toast.LENGTH_LONG
                ).show()
            }
            updateStatus()
        }
    }

    private fun setButtonsEnabled(enabled: Boolean) {
        btnTest?.isEnabled = enabled
        btnSync?.isEnabled = enabled
        btnRestore?.isEnabled = enabled
        btnDisconnect?.isEnabled = enabled
    }

    private fun updateStatus() {
        val ts = CloudCredentials.lastSync(this)
        val auto = CloudCredentials.isAutoSync(this)
        val text = StringBuilder()
        if (!CloudCredentials.isConfigured(this)) {
            text.append("Облако не подключено.")
        } else {
            text.append("Сервис: ").append(CloudProvider.ALL[providerIndex].title).append("\n")
            text.append("Папка: ").append(CloudCredentials.folder(this)).append("\n")
            if (ts > 0) {
                val fmt = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
                text.append("Последняя синхронизация: ").append(fmt.format(Date(ts)))
            } else {
                text.append("Синхронизаций ещё не было")
            }
            text.append("\nАвтосинхронизация: ").append(if (auto) "включена" else "выключена")
        }
        tvStatus?.text = text.toString()
    }

    private fun scheduleAuto(enabled: Boolean) {
        val wm = WorkManager.getInstance(applicationContext)
        if (!enabled) {
            wm.cancelUniqueWork(CloudSyncWorker.WORK_NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<CloudSyncWorker>(1, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        wm.enqueueUniquePeriodicWork(
            CloudSyncWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    private fun showProgress(message: String?, percent: Int) {
        if (isFinishing || isDestroyed) return
        if (progressDialog?.isShowing != true) {
            progressDialog = MaterialProgressDialog(this).apply {
                setProgressStyle(MaterialProgressDialog.STYLE_HORIZONTAL)
                setMax(100)
                setCancelable(false)
                try { show() } catch (e: Exception) { Log.w(TAG, "show failed", e) }
            }
        }
        progressDialog?.setMessage(message ?: "Работа…")
        progressDialog?.setProgress(percent)
    }

    private fun dismissProgress() {
        if (progressDialog?.isShowing == true) {
            try { progressDialog?.dismiss() } catch (e: Exception) { Log.w(TAG, "dismiss failed", e) }
        }
        progressDialog = null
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
        dismissProgress()
    }

    companion object {
        private const val TAG = "CloudSettingsActivity"
    }
}