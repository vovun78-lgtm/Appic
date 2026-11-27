package com.example.appic.activities

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.MenuItem
import android.view.View
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.Toolbar
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProvider
import com.bumptech.glide.Glide
import com.example.appic.R
import com.example.appic.database.repository.FieldRepository
import com.example.appic.utils.FileUtils
import com.example.appic.utils.MaterialProgressDialog
import com.example.appic.utils.ThemeHelper
import com.example.appic.utils.publish.DocType
import com.example.appic.utils.publish.DocumentPublisher
import com.example.appic.utils.publish.PageFormat
import com.example.appic.utils.publish.PublishOptions
import com.example.appic.viewmodels.PublishViewModel
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class PublishActivity : BaseActivity() {

    private var fieldId = -1
    private var vm: PublishViewModel? = null

    private var rgDocType: RadioGroup? = null
    private var rgFormat: RadioGroup? = null
    private var rgPhotoMode: RadioGroup? = null
    private var swMedia: SwitchMaterial? = null
    private var llPhotos: LinearLayout? = null
    private var tvHint: TextView? = null
    private var btnDone: MaterialButton? = null

    private val checkBoxes = mutableListOf<CheckBox>()
    private var photos: MutableList<String> = mutableListOf()

    private var pendingPath: String? = null
    private var pendingMime: String? = null
    private var pendingName: String? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private var progressDialog: MaterialProgressDialog? = null

    private val saveLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data
        if (result.resultCode == RESULT_OK && uri != null) {
            copyToUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_publish_options)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        ThemeHelper.applyToToolbar(toolbar)
        supportActionBar?.let {
            it.title = "Публикация"
            it.setDisplayHomeAsUpEnabled(true)
        }

        fieldId = intent.getIntExtra(EXTRA_FIELD_ID, -1)
        if (fieldId <= 0) {
            Toast.makeText(this, "Сначала сохраните запись", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        if (savedInstanceState != null) {
            pendingPath = savedInstanceState.getString(KEY_PENDING_PATH)
            pendingMime = savedInstanceState.getString(KEY_PENDING_MIME)
            pendingName = savedInstanceState.getString(KEY_PENDING_NAME)
        }

        rgDocType = findViewById(R.id.rg_doc_type)
        rgFormat = findViewById(R.id.rg_format)
        rgPhotoMode = findViewById(R.id.rg_photo_mode)
        swMedia = findViewById(R.id.sw_media)
        llPhotos = findViewById(R.id.ll_photos)
        tvHint = findViewById(R.id.tv_media_hint)
        btnDone = findViewById(R.id.btn_done)

        loadRecordTitle()

        vm = ViewModelProvider(this)[PublishViewModel::class.java]
        observeViewModel()
        vm?.loadPhotos(fieldId)

        swMedia?.setOnCheckedChangeListener { _, checked -> updateMediaVisibility(checked) }
        rgPhotoMode?.setOnCheckedChangeListener { _, _ -> updateMediaVisibility(swMedia?.isChecked == true) }
        updateMediaVisibility(swMedia?.isChecked == true)

        btnDone?.setOnClickListener { startPublish() }
    }

    private fun loadRecordTitle() {
        try {
            ioExecutor.execute {
                val title = FieldRepository(this).getById(fieldId)?.title ?: "Запись"
                mainHandler.post {
                    if (isFinishing || isDestroyed) return@post
                    findViewById<TextView>(R.id.tv_record_title)?.text = title
                }
            }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "loadRecordTitle rejected", e)
        }
    }

    private fun observeViewModel() {
        vm?.getPhotoList()?.observe(this) { list ->
            photos = list ?: mutableListOf()
            buildPhotoCheckboxes()
            updateMediaVisibility(swMedia?.isChecked == true)
        }
        vm?.getState()?.observe(this) { s ->
            if (s == null) return@observe
            btnDone?.isEnabled = !s.inProgress
            if (s.inProgress) showProgress(s.message, s.progress) else dismissProgress()
        }
        vm?.getResultEvent()?.observe(this) { event ->
            if (event == null) return@observe
            val r = event.contentIfNotHandled ?: return@observe
            dismissProgress()
            if (r.file == null) {
                AlertDialog.Builder(this)
                    .setTitle("Не удалось создать документ")
                    .setMessage(r.error ?: "Неизвестная ошибка")
                    .setPositiveButton("Понятно", null)
                    .show()
                return@observe
            }
            pendingPath = r.file.absolutePath
            pendingName = r.file.name
            pendingMime = currentDocType().mime
            askWhatToDo(r.file)
        }
    }

    private fun buildPhotoCheckboxes() {
        val container = llPhotos ?: return
        container.removeAllViews()
        checkBoxes.clear()
        val density = resources.displayMetrics.density
        val size = (56 * density).toInt()
        val pad = (6 * density).toInt()

        for (path in photos) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                setPadding(0, pad, 0, pad)
            }
            val thumb = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(size, size)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            val box = CheckBox(this).apply {
                text = File(path).name
                textSize = 13f
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                )
                setPadding(pad, 0, 0, 0)
                tag = path
            }
            row.addView(thumb)
            row.addView(box)
            container.addView(row)
            checkBoxes.add(box)
            try {
                Glide.with(this).load(File(path)).centerCrop().into(thumb)
            } catch (e: Exception) {
                Log.w(TAG, "thumb load failed", e)
            }
        }
    }

    private fun updateMediaVisibility(mediaOn: Boolean) {
        val hasPhotos = photos.isNotEmpty()
        swMedia?.isEnabled = hasPhotos
        if (!hasPhotos) {
            swMedia?.isChecked = false
            tvHint?.text = "В этой записи нет фотографий. Можно выбрать только фото — видео и документы не публикуются."
        } else {
            tvHint?.text = "Фотографий в записи: ${photos.size}. Можно выбрать только фотографии — видео и документы не публикуются."
        }
        val effectiveOn = mediaOn && hasPhotos
        rgPhotoMode?.visibility = if (effectiveOn) View.VISIBLE else View.GONE
        val pick = effectiveOn && rgPhotoMode?.checkedRadioButtonId == R.id.rb_pick_photos
        llPhotos?.visibility = if (pick) View.VISIBLE else View.GONE
    }

    private fun currentDocType(): DocType = when (rgDocType?.checkedRadioButtonId) {
        R.id.rb_html -> DocType.HTML
        R.id.rb_docx -> DocType.DOCX
        else -> DocType.PDF
    }

    private fun currentFormat(): PageFormat =
        if (rgFormat?.checkedRadioButtonId == R.id.rb_story) PageFormat.STORY else PageFormat.A4

    private fun startPublish() {
        if (vm?.isBusy == true) return
        val mediaOn = swMedia?.isChecked == true && photos.isNotEmpty()
        val all = rgPhotoMode?.checkedRadioButtonId != R.id.rb_pick_photos
        val selected = mutableListOf<String>()
        if (mediaOn && !all) {
            for (b in checkBoxes) {
                if (b.isChecked) (b.tag as? String)?.let { selected.add(it) }
            }
            if (selected.isEmpty()) {
                Toast.makeText(this, "Выберите хотя бы одно фото", Toast.LENGTH_LONG).show()
                return
            }
        }
        val options = PublishOptions(currentDocType(), currentFormat(), mediaOn, all, selected)
        vm?.publish(fieldId, options)
    }

    private fun askWhatToDo(file: File) {
        val sizeKb = (file.length() / 1024).coerceAtLeast(1)
        AlertDialog.Builder(this)
            .setTitle("Документ готов")
            .setMessage("${file.name}\nРазмер: $sizeKb КБ\n\nЧто сделать с документом?")
            .setPositiveButton("Сохранить на устройство") { _, _ -> saveToDevice() }
            .setNeutralButton("Отправить") { _, _ -> sendDocument() }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    private fun saveToDevice() {
        val name = pendingName ?: "Документ"
        val mime = pendingMime ?: "*/*"
        try {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = mime
                putExtra(Intent.EXTRA_TITLE, name)
            }
            saveLauncher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Не удалось открыть выбор папки", Toast.LENGTH_LONG).show()
        }
    }

    private fun copyToUri(uri: Uri) {
        val path = pendingPath
        if (path == null) {
            Toast.makeText(this, "Файл уже недоступен", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            ioExecutor.execute {
                var ok = false
                try {
                    contentResolver.openOutputStream(uri)?.use { out ->
                        File(path).inputStream().use { input -> input.copyTo(out) }
                    }
                    ok = true
                } catch (e: Exception) {
                    Log.e(TAG, "copyToUri failed", e)
                }
                mainHandler.post {
                    if (isFinishing || isDestroyed) return@post
                    Toast.makeText(
                        this,
                        if (ok) "Документ сохранён" else "Не удалось сохранить документ",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "copy rejected", e)
        }
    }

    private fun sendDocument() {
        val path = pendingPath ?: return
        val file = File(path)
        if (!file.exists()) {
            Toast.makeText(this, "Файл уже недоступен", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val uri = FileProvider.getUriForFile(
                this, packageName + ".fileprovider", file
            )
            val send = Intent(Intent.ACTION_SEND).apply {
                type = pendingMime ?: "*/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, pendingName ?: "Документ")
                clipData = android.content.ClipData.newRawUri("Документ", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(send, "Отправить документ"))
            mainHandler.postDelayed({ FileUtils.deleteFile(path) }, SHARE_LIFETIME_MS)
        } catch (e: Exception) {
            Log.e(TAG, "sendDocument failed", e)
            Toast.makeText(this, "Не удалось отправить документ", Toast.LENGTH_LONG).show()
        }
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

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_PENDING_PATH, pendingPath)
        outState.putString(KEY_PENDING_MIME, pendingMime)
        outState.putString(KEY_PENDING_NAME, pendingName)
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
        mainHandler.removeCallbacksAndMessages(null)
        dismissProgress()
        ioExecutor.shutdownNow()
    }

    companion object {
        private const val TAG = "PublishActivity"
        private const val EXTRA_FIELD_ID = "publish_field_id"
        private const val KEY_PENDING_PATH = "pending_path"
        private const val KEY_PENDING_MIME = "pending_mime"
        private const val KEY_PENDING_NAME = "pending_name"
        private const val SHARE_LIFETIME_MS = 5L * 60 * 1000

        fun newIntent(context: Context?, fieldId: Int): Intent {
            val i = Intent(context, PublishActivity::class.java)
            i.putExtra(EXTRA_FIELD_ID, fieldId)
            return i
        }
    }
}