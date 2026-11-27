package com.example.appic.activities

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.text.TextUtils
import android.text.method.ScrollingMovementMethod
import android.util.Log
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.webkit.MimeTypeMap
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.Toolbar
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.appic.R
import com.example.appic.activities.addeditfield.DynamicFieldController
import com.example.appic.activities.addeditfield.DynamicFieldController.ValidationListener
import com.example.appic.adapters.DocumentsAdapter
import com.example.appic.adapters.DocumentsAdapter.OnDocumentClickListener
import com.example.appic.adapters.FieldMediaAdapter
import com.example.appic.adapters.FieldMediaAdapter.OnMediaClickListener
import com.example.appic.database.DatabaseClient
import com.example.appic.database.models.Field
import com.example.appic.database.models.Group
import com.example.appic.database.models.Machine
import com.example.appic.database.models.MachineGroup
import com.example.appic.database.models.Media
import com.example.appic.database.repository.FieldRepository
import com.example.appic.utils.FileUtils
import com.example.appic.utils.GetMixedMediaContract
import com.example.appic.utils.MaterialProgressDialog
import com.example.appic.utils.MediaHelper
import com.example.appic.utils.MediaHelper.OnMediaCapturedListener
import com.example.appic.utils.TermsHelper
import com.example.appic.utils.ThemeHelper
import com.example.appic.viewmodels.AddEditFieldViewModel
import com.google.android.material.floatingactionbutton.FloatingActionButton
import java.io.File
import java.util.Date
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max

class AddEditFieldActivity : BaseActivity(), OnMediaCapturedListener {

    @Volatile
    private var fieldId = -1
    private var machineId = 0
    private var groupId = 0

    private lateinit var systemFieldsContainer: LinearLayout
    private lateinit var dynamicFieldsContainer: LinearLayout
    private var recyclerMedia: RecyclerView? = null
    private var recyclerDocuments: RecyclerView? = null
    private var tvDocumentsLabel: TextView? = null
    private var btnAddMedia: FloatingActionButton? = null
    private var btnSave: Button? = null
    private var scrollContent: ScrollView? = null
    private var loadingProgress: ProgressBar? = null

    private var fieldRepository: FieldRepository? = null
    private var dbClient: DatabaseClient? = null

    private val mediaList = mutableListOf<Media>()
    private val photoVideoList = mutableListOf<Media>()
    private val documentsList = mutableListOf<Media>()
    private var mediaAdapter: FieldMediaAdapter? = null
    private var documentsAdapter: DocumentsAdapter? = null
    private var mediaHelper: MediaHelper? = null
    private var fieldController: DynamicFieldController? = null

    private var executor: ExecutorService? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var progressDialog: MaterialProgressDialog? = null

    private val isActivityValid = AtomicBoolean(true)
    private val pendingMediaCount = AtomicInteger(0)

    @Volatile
    private var saved = false

    @Volatile
    private var dataLoaded = false

    @Volatile
    private var isSaving = false

    // ОСНОВНОЙ ПУТЬ: своя камера для фото (CameraX)
    private val internalCameraLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val path = if (result.resultCode == RESULT_OK)
            result.data?.getStringExtra(KEY_CAPTURED_PHOTO_PATH) else null
        Log.d(TAG, "своя камера вернула path=$path")
        mediaHelper?.onInternalCameraResult(path)
    }

    // ОСНОВНОЙ ПУТЬ: своя видеокамера (CameraX)
    private val internalVideoLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val path = if (result.resultCode == RESULT_OK)
            result.data?.getStringExtra(KEY_CAPTURED_VIDEO_PATH) else null
        Log.d(TAG, "своя видеокамера вернула path=$path")
        mediaHelper?.onInternalVideoResult(path)
    }

    // Запасной путь: сторонняя камера
    private val cameraPhotoLauncher = registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        Log.d(TAG, "сторонняя камера вернула success=$success")
        mediaHelper?.onCameraPhotoResult(success)
    }

    private val cameraVideoLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        mediaHelper?.onCameraVideoResult(result.resultCode == RESULT_OK)
    }

    private val galleryLauncher = registerForActivityResult(GetMixedMediaContract()) { uris ->
        mediaHelper?.onGalleryResult(uris)
    }

    private val documentsLauncher = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        mediaHelper?.onDocumentsResult(uris?.toMutableList<Uri?>())
    }

    private val cameraPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        mediaHelper?.onCameraPermissionResult(granted)
    }

    private var saveViewModel: AddEditFieldViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_edit_field)

        isActivityValid.set(true)
        executor = Executors.newSingleThreadExecutor()
        dbClient = DatabaseClient.getInstance(this)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)

        btnSave = findViewById(R.id.btn_save)
        btnAddMedia = findViewById(R.id.btn_add_media)
        systemFieldsContainer = findViewById(R.id.system_fields_container)
        dynamicFieldsContainer = findViewById(R.id.dynamic_fields_container)
        scrollContent = findViewById(R.id.scroll_content)
        loadingProgress = findViewById(R.id.loading_progress)

        scrollContent?.visibility = View.GONE
        loadingProgress?.visibility = View.VISIBLE

        fieldId = savedInstanceState?.getInt(KEY_FIELD_ID, -1) ?: intent.getIntExtra("field_id", -1)
        machineId = intent.getIntExtra("machine_id", -1)
        groupId = intent.getIntExtra("group_id", 0)

        if (machineId == -1) {
            Toast.makeText(this, R.string.error_machine_not_specified, Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        supportActionBar?.let { ab ->
            ab.setTitle(if (fieldId == -1) R.string.title_add_field else R.string.title_edit_field)
            ab.setDisplayHomeAsUpEnabled(true)
        }
        configureToolbarTitleForScrolling(toolbar)
        ThemeHelper.applyToToolbar(toolbar)

        fieldRepository = FieldRepository(this)

        if (fieldId != -1) {
            val idToMark = fieldId
            try {
                executor?.execute { fieldRepository?.markAsRead(idToMark) }
            } catch (e: RejectedExecutionException) {
                Log.w(TAG, "markAsRead rejected", e)
            }
        }

        fieldController = DynamicFieldController(
            this,
            systemFieldsContainer, dynamicFieldsContainer,
            TermsHelper.getTitleType(this), TermsHelper.getContentType(this)
        )

        recyclerMedia = findViewById(R.id.recycler_media)
        recyclerDocuments = findViewById(R.id.recycler_documents)
        tvDocumentsLabel = findViewById(R.id.tv_documents_label)

        recyclerMedia?.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        recyclerDocuments?.layoutManager = LinearLayoutManager(this)

        mediaAdapter = FieldMediaAdapter(photoVideoList, object : OnMediaClickListener {
            override fun onMediaClick(media: Media?, position: Int) {
                if (isSaving) return
                openGallery(position)
            }

            override fun onDeleteClick(media: Media?, position: Int) {
                if (isSaving) return
                media?.let { confirmDeleteMedia(it, true) }
            }
        })
        recyclerMedia?.adapter = mediaAdapter

        documentsAdapter = DocumentsAdapter(documentsList, object : OnDocumentClickListener {
            override fun onDocumentClick(document: Media?) {
                if (isSaving) return
                document?.path?.let { openDocument(it) }
            }

            override fun onDeleteClick(document: Media?) {
                if (isSaving) return
                document?.let { confirmDeleteMedia(it, false) }
            }
        })
        recyclerDocuments?.adapter = documentsAdapter

        loadTemplatesAndData(savedInstanceState)

        var mediaDir = getExternalFilesDir("media")
        if (mediaDir == null) mediaDir = File(filesDir, "media")
        mediaHelper = MediaHelper(this, mediaDir, "FIELD_", this)

        @Suppress("UNCHECKED_CAST")
        mediaHelper?.setLaunchers(
            cameraPhotoLauncher,
            cameraVideoLauncher,
            galleryLauncher,
            documentsLauncher as ActivityResultLauncher<Array<String?>?>,
            cameraPermissionLauncher
        )
        // Включаем свои экраны съёмки
        mediaHelper?.setInternalCameraLauncher(internalCameraLauncher)
        mediaHelper?.setInternalVideoLauncher(internalVideoLauncher)
        mediaHelper?.restoreState(savedInstanceState)

        btnAddMedia?.setOnClickListener {
            if (isSaving) return@setOnClickListener
            mediaHelper?.showMediaSourceDialog()
        }

        btnSave?.setOnClickListener {
            if (isSaving) return@setOnClickListener
            if (pendingMediaCount.get() > 0) {
                Toast.makeText(this, R.string.status_wait_media_processing, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            saveField()
        }

        saveViewModel = ViewModelProvider(this)[AddEditFieldViewModel::class.java]
        saveViewModel?.getState()?.observe(this) { s ->
            if (s == null) return@observe
            if (s.inProgress) {
                isSaving = true
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
                showProgress(getString(R.string.progress_saving))
                btnSave?.isEnabled = false
                btnAddMedia?.isEnabled = false
                invalidateOptionsMenu()
            } else if (s.finished) {
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                dismissProgress()
                btnSave?.isEnabled = true
                btnAddMedia?.isEnabled = true
                isSaving = false
                invalidateOptionsMenu()
                if (s.success) {
                    fieldId = s.fieldId
                    s.newMediaIdsByIndex?.forEach { (key, value) ->
                        val idx = key ?: return@forEach
                        val newId = value ?: return@forEach
                        if (idx in mediaList.indices) {
                            mediaList[idx].id = newId
                            mediaList[idx].fieldId = s.fieldId
                        }
                    }
                    saved = true
                    setResult(RESULT_OK)
                    finish()
                }
            }
        }

        saveViewModel?.getErrorEvent()?.observe(this) { event ->
            if (event == null) return@observe
            val msg = event.peekContent()
            if (msg != null) Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        }
    }

    private fun configureToolbarTitleForScrolling(toolbar: Toolbar?) {
        if (toolbar == null) return
        for (i in 0 until toolbar.childCount) {
            val child = toolbar.getChildAt(i)
            if (child is TextView) {
                child.isSingleLine = true
                child.setHorizontallyScrolling(true)
                child.ellipsize = null
                child.movementMethod = ScrollingMovementMethod.getInstance()
                child.isFocusable = true
                child.isFocusableInTouchMode = true
                return
            }
        }
    }

    private fun setPathTitleAndScrollToEnd(path: String?) {
        val ab = supportActionBar ?: return
        ab.title = path
        val toolbar = findViewById<Toolbar>(R.id.toolbar) ?: return
        for (i in 0 until toolbar.childCount) {
            val child = toolbar.getChildAt(i)
            if (child is TextView) {
                child.post {
                    val layout = child.layout ?: return@post
                    val lineWidth = layout.getLineWidth(0)
                    val availableWidth = child.width - child.compoundPaddingLeft - child.compoundPaddingRight
                    val scrollX = max(0f, lineWidth - availableWidth).toInt()
                    child.scrollTo(scrollX, 0)
                }
                return
            }
        }
    }

    private fun loadTemplatesAndData(savedInstanceState: Bundle?) {
        try {
            executor?.execute {
                try {
                    val loadedTemplates = dbClient?.fieldTemplateDao()?.all
                    val field = if (fieldId != -1) fieldRepository?.getById(fieldId) else null
                    val loadedMedia = if (fieldId != -1)
                        fieldRepository?.getMediaByFieldId(fieldId) ?: listOf()
                    else
                        listOf<Media>()

                    var machine: Machine? = null
                    var machineGroup: MachineGroup? = null
                    var group: Group? = null
                    if (fieldId != -1) {
                        try {
                            machine = dbClient?.machineDao()?.getById(machineId)
                            if (machine != null && machine.groupId != 0) {
                                machineGroup = dbClient?.machineGroupDao()?.getById(machine.groupId)
                            }
                            if (groupId != 0) {
                                group = dbClient?.groupDao()?.getById(groupId)
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed to load context for toolbar title", e)
                        }
                    }
                    val fMachine = machine
                    val fMachineGroup = machineGroup
                    val fGroup = group

                    mainHandler.post {
                        if (isFinishing || isDestroyed || !isActivityValid.get()) return@post
                        try {
                            loadedTemplates?.let { fieldController?.setTemplates(it) }
                            val isNewField = fieldId == -1
                            val titleHint = TermsHelper.getFieldSingle(this)
                            fieldController?.build(
                                titleHint, "Содержимое",
                                TermsHelper.getTitleOptions(this),
                                TermsHelper.getContentOptions(this),
                                TermsHelper.isTitleAutoFill(this),
                                TermsHelper.isContentAutoFill(this),
                                isNewField
                            )

                            if (savedInstanceState != null &&
                                savedInstanceState.getBoolean(KEY_DATA_LOADED, false)
                            ) {
                                val ids = savedInstanceState.getIntegerArrayList(KEY_MEDIA_IDS)
                                val paths = savedInstanceState.getStringArrayList(KEY_MEDIA_PATHS)
                                val types = savedInstanceState.getStringArrayList(KEY_MEDIA_TYPES)
                                if (ids != null && paths != null && types != null) {
                                    for (i in ids.indices) {
                                        val m = Media(ids[i] ?: 0, fieldId, types[i], paths[i])
                                        mediaList.add(m)
                                        addToSeparateList(m)
                                    }
                                    updateAdapters()
                                }
                                val savedCustom = savedInstanceState.getString(KEY_CUSTOM_VALUES)
                                if (savedCustom != null) fieldController?.populateDynamicValues(savedCustom)
                                fieldController?.populateSystemValues(
                                    savedInstanceState.getString(KEY_TITLE_VAL),
                                    savedInstanceState.getString(KEY_CONTENT_VAL)
                                )
                            } else if (field != null) {
                                fieldController?.populateSystemValues(field.title, field.text)
                                fieldController?.populateDynamicValues(field.customValues)
                                loadedMedia.filterNotNull().forEach { m ->
                                    mediaList.add(m)
                                    addToSeparateList(m)
                                }
                                updateAdapters()
                            }

                            if (fieldId != -1 && supportActionBar != null) {
                                val path = buildFieldPath(fMachineGroup, fMachine, fGroup, field)
                                setPathTitleAndScrollToEnd(path)
                            }

                            dataLoaded = true
                            loadingProgress?.visibility = View.GONE
                            scrollContent?.visibility = View.VISIBLE
                            invalidateOptionsMenu()
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to build UI from loaded data", e)
                            loadingProgress?.visibility = View.GONE
                            Toast.makeText(this, "Ошибка отображения данных", Toast.LENGTH_LONG).show()
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Initial load failed", e)
                    mainHandler.post {
                        if (isFinishing || isDestroyed || !isActivityValid.get()) return@post
                        loadingProgress?.visibility = View.GONE
                        Toast.makeText(
                            this, "Не удалось загрузить данные: " + (e.message ?: "неизвестно"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "loadTemplatesAndData rejected", e)
            loadingProgress?.visibility = View.GONE
        }
    }

    private fun buildFieldPath(
        machineGroup: MachineGroup?, machine: Machine?,
        group: Group?, field: Field?
    ): String {
        val parts = mutableListOf<String>()
        machineGroup?.name?.takeIf { it.isNotBlank() }?.let { parts.add(it.trim()) }
        machine?.name?.takeIf { it.isNotBlank() }?.let { parts.add(it.trim()) }
        group?.name?.takeIf { it.isNotBlank() }?.let { parts.add(it.trim()) }
        field?.title?.takeIf { it.isNotBlank() }?.let { parts.add(it.trim()) }
        if (parts.isEmpty()) return getString(R.string.title_edit_field)
        return TextUtils.join(" · ", parts)
    }

    override fun onResume() {
        super.onResume()
        findViewById<Toolbar>(R.id.toolbar)?.let { ThemeHelper.applyToToolbar(it) }
        fieldController?.refreshInputSizes()
    }

    // ==================== МЕНЮ «ОПУБЛИКОВАТЬ» ====================

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        val result = super.onCreateOptionsMenu(menu)
        menu.add(Menu.NONE, MENU_PUBLISH_ID, MENU_PUBLISH_ORDER, "Опубликовать")
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        return result
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        val item = menu.findItem(MENU_PUBLISH_ID)
        if (item != null) {
            item.isVisible = fieldId > 0
            item.isEnabled = fieldId > 0 && !isSaving
        }
        return super.onPrepareOptionsMenu(menu)
    }

    private fun openPublishScreen() {
        if (isSaving) {
            Toast.makeText(this, "Дождитесь окончания сохранения", Toast.LENGTH_SHORT).show()
            return
        }
        if (fieldId <= 0) {
            Toast.makeText(this, "Сначала сохраните запись", Toast.LENGTH_LONG).show()
            return
        }
        if (pendingMediaCount.get() > 0) {
            Toast.makeText(this, R.string.status_wait_media_processing, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            startActivity(PublishActivity.newIntent(this, fieldId))
        } catch (e: Exception) {
            Log.e(TAG, "openPublishScreen failed", e)
            Toast.makeText(this, "Не удалось открыть публикацию", Toast.LENGTH_LONG).show()
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        if (item.itemId == MENU_PUBLISH_ID) {
            openPublishScreen()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    // ==================== конец блока меню ====================

    private fun addToSeparateList(media: Media) {
        if (media.type == "document") documentsList.add(media)
        else photoVideoList.add(media)
    }

    private fun updateAdapters() {
        mediaAdapter?.updateData(photoVideoList)
        documentsAdapter?.updateData(documentsList)
        tvDocumentsLabel?.visibility = if (documentsList.isEmpty()) View.GONE else View.VISIBLE
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_FIELD_ID, fieldId)
        outState.putBoolean(KEY_DATA_LOADED, dataLoaded)
        if (dataLoaded) {
            outState.putString(KEY_CUSTOM_VALUES, fieldController?.gatherCustomValues())
            outState.putString(KEY_TITLE_VAL, fieldController?.titleValue)
            outState.putString(KEY_CONTENT_VAL, fieldController?.contentValue)
            val ids = ArrayList<Int?>()
            val paths = ArrayList<String?>()
            val types = ArrayList<String?>()
            for (m in mediaList) {
                ids.add(m.id)
                paths.add(m.path)
                types.add(m.type)
            }
            outState.putIntegerArrayList(KEY_MEDIA_IDS, ids)
            outState.putStringArrayList(KEY_MEDIA_PATHS, paths)
            outState.putStringArrayList(KEY_MEDIA_TYPES, types)
        }
        mediaHelper?.saveState(outState)
    }

    override fun onDestroy() {
        val saveInProgress = saveViewModel?.getState()?.value?.inProgress == true
        val shouldCleanup = isFinishing && !saved && !saveInProgress
        if (shouldCleanup) {
            for (m in mediaList) {
                if (m.id == 0) FileUtils.deleteFile(m.path)
            }
            mediaHelper?.cleanupOrphanedTempFiles()
        }
        isSaving = false
        isActivityValid.set(false)
        super.onDestroy()
        if (executor?.isShutdown == false) executor?.shutdownNow()
        dismissProgress()
    }

    private fun saveField() {
        if (isSaving) return
        val controller = fieldController ?: return
        if (!controller.validate(object : ValidationListener {
                override fun onValidationError(message: String?) {
                    Toast.makeText(this@AddEditFieldActivity, message, Toast.LENGTH_LONG).show()
                }
            })) return

        val titleVal = controller.titleValue
        val contentVal = controller.contentValue
        val customValuesJson = controller.gatherCustomValues()

        isSaving = true
        btnAddMedia?.isEnabled = false
        val snapshot = ArrayList<Media?>(mediaList)
        saveViewModel?.save(fieldId, machineId, groupId, titleVal, contentVal, customValuesJson, snapshot)
    }

    private fun showProgress(msg: String?) {
        if (isFinishing || isDestroyed) return
        if (progressDialog?.isShowing == true) progressDialog?.dismiss()
        progressDialog = MaterialProgressDialog(this).apply {
            setMessage(msg)
            setCancelable(false)
            try {
                show()
            } catch (e: Exception) {
                Log.w(TAG, "showProgress failed", e)
            }
        }
    }

    private fun dismissProgress() {
        if (progressDialog?.isShowing == true) {
            try {
                progressDialog?.dismiss()
            } catch (e: Exception) {
                Log.w(TAG, "dismissProgress failed", e)
            }
        }
    }

    override fun onMediaCaptured(file: File?, isVideo: Boolean) {
        Log.d(
            TAG,
            "onMediaCaptured: file=${file?.absolutePath}, size=${file?.length()}, " +
                    "isVideo=$isVideo, valid=${isActivityValid.get()}, isSaving=$isSaving"
        )
        if (file == null || !isActivityValid.get()) return
        if (isSaving) {
            FileUtils.deleteFile(file.absolutePath)
            return
        }
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            if (isSaving) {
                FileUtils.deleteFile(file.absolutePath)
                return@runOnUiThread
            }
            addMediaToList(if (isVideo) "video" else "image", file.absolutePath)
            Toast.makeText(
                this@AddEditFieldActivity,
                if (isVideo) R.string.media_video_added else R.string.media_photo_added,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onMediaSelected(uri: Uri?, mimeType: String?) {
        if (uri == null || !isActivityValid.get()) return
        if (isSaving) return
        pendingMediaCount.incrementAndGet()
        if (!isProgressShowing) showProgress(getString(R.string.progress_processing_media))
        try {
            executor?.execute {
                try {
                    var resolvedMime = mimeType
                    if (resolvedMime == null) {
                        val name = getOriginalFileName(uri)
                        if (name != null) {
                            val dot = name.lastIndexOf('.')
                            if (dot > 0 && dot < name.length - 1) {
                                resolvedMime = MimeTypeMap.getSingleton()
                                    .getMimeTypeFromExtension(name.substring(dot + 1))
                            }
                        }
                    }
                    val isVideo = resolvedMime?.startsWith("video/") == true
                    val isImage = resolvedMime?.startsWith("image/") == true

                    var destDir = getExternalFilesDir("media")
                    if (destDir == null) destDir = File(filesDir, "media")
                    if (!destDir.exists()) destDir.mkdirs()

                    val destFile: File
                    val type: String
                    if (isVideo || isImage) {
                        val ts = MediaHelper.getTimestampSdf()?.format(Date()) ?: ""
                        val ext = getFileExtensionFromUri(uri, resolvedMime, isVideo)
                        destFile = File(destDir, "FIELD_${ts}_${System.currentTimeMillis()}$ext")
                        MediaHelper.copyUriToFile(contentResolver, uri, destFile)
                        type = if (isVideo) "video" else "image"
                    } else {
                        var name = getOriginalFileName(uri)
                        if (name.isNullOrEmpty()) name = "document_${System.currentTimeMillis()}"
                        destFile = getUniqueFile(destDir, sanitizeFileName(name))
                        MediaHelper.copyUriToFile(contentResolver, uri, destFile)
                        type = "document"
                    }

                    mainHandler.post {
                        if (isActivityValid.get() && !isFinishing && !isDestroyed) {
                            if (isSaving) {
                                FileUtils.deleteFile(destFile.absolutePath)
                                return@post
                            }
                            addMediaToList(type, destFile.absolutePath)
                        } else {
                            FileUtils.deleteFile(destFile.absolutePath)
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error saving media", e)
                    mainHandler.post {
                        if (isActivityValid.get() && !isFinishing && !isDestroyed) {
                            Toast.makeText(this@AddEditFieldActivity, R.string.error_copy_photo, Toast.LENGTH_SHORT).show()
                        }
                    }
                } finally {
                    if (pendingMediaCount.decrementAndGet() <= 0) {
                        mainHandler.post {
                            if (isActivityValid.get() && !isFinishing && !isDestroyed) dismissProgress()
                        }
                    }
                }
            }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "onMediaSelected rejected", e)
            pendingMediaCount.decrementAndGet()
            dismissProgress()
        }
    }

    private val isProgressShowing: Boolean
        get() = progressDialog?.isShowing == true

    override fun onError(message: String?) {
        if (isActivityValid.get() && !isFinishing && !isDestroyed) {
            runOnUiThread { Toast.makeText(this, message, Toast.LENGTH_SHORT).show() }
        }
    }

    private fun getOriginalFileName(uri: Uri): String? {
        var fileName: String? = null
        var cursor: Cursor? = null
        try {
            cursor = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx != -1) fileName = cursor.getString(idx)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting file name", e)
        } finally {
            cursor?.close()
        }
        return fileName
    }

    private fun sanitizeFileName(name: String?): String =
        name?.replace("[\\\\/:*?\"<>|]".toRegex(), "_") ?: "document"

    private fun getUniqueFile(dir: File?, originalName: String): File {
        var file = File(dir, originalName)
        if (!file.exists()) return file
        var base = originalName
        var ext = ""
        val dot = originalName.lastIndexOf('.')
        if (dot > 0) {
            base = originalName.substring(0, dot)
            ext = originalName.substring(dot)
        }
        var counter = 1
        while (file.exists()) {
            file = File(dir, "$base ($counter)$ext")
            counter++
        }
        return file
    }

    private fun getFileExtensionFromUri(uri: Uri, mimeType: String?, isVideo: Boolean): String {
        val name = getOriginalFileName(uri)
        if (name != null) {
            val dot = name.lastIndexOf('.')
            if (dot > 0 && dot < name.length - 1) {
                val ext = name.substring(dot)
                if (ext.length <= 6) return ext
            }
        }
        if (mimeType != null) {
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            if (!ext.isNullOrEmpty()) return ".$ext"
        }
        return if (isVideo) ".mp4" else ".jpg"
    }

    private fun addMediaToList(type: String?, path: String?) {
        val media = Media(0, fieldId, type, path)
        mediaList.add(media)
        if (type == "document") {
            documentsList.add(media)
            documentsAdapter?.notifyItemInserted(documentsList.size - 1)
            tvDocumentsLabel?.visibility = View.VISIBLE
        } else {
            photoVideoList.add(media)
            mediaAdapter?.notifyItemInserted(photoVideoList.size - 1)
        }
    }

    private fun confirmDeleteMedia(media: Media, isPhotoVideo: Boolean) {
        if (isSaving) return
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_confirm)
            .setMessage(R.string.media_delete_confirm)
            .setPositiveButton(R.string.yes) { _, _ ->
                try {
                    executor?.execute {
                        fieldRepository?.deleteMedia(media)
                        mainHandler.post {
                            if (!isActivityValid.get() || isFinishing || isDestroyed) return@post
                            mediaList.remove(media)
                            if (isPhotoVideo) {
                                val index = photoVideoList.indexOf(media)
                                if (index >= 0) {
                                    photoVideoList.removeAt(index)
                                    mediaAdapter?.notifyItemRemoved(index)
                                }
                            } else {
                                val index = documentsList.indexOf(media)
                                if (index >= 0) {
                                    documentsList.removeAt(index)
                                    documentsAdapter?.notifyItemRemoved(index)
                                    if (documentsList.isEmpty()) tvDocumentsLabel?.visibility = View.GONE
                                }
                            }
                        }
                    }
                } catch (e: RejectedExecutionException) {
                    Log.w(TAG, "deleteMedia rejected", e)
                }
            }
            .setNegativeButton(R.string.no, null)
            .show()
    }

    private fun openGallery(startPos: Int) {
        val paths = ArrayList<String?>()
        val types = ArrayList<String?>()
        for (m in photoVideoList) {
            paths.add(m.path)
            types.add(m.type)
        }
        if (paths.isEmpty()) return
        val intent = Intent(this, MediaGalleryActivity::class.java).apply {
            putStringArrayListExtra(MediaGalleryActivity.EXTRA_MEDIA_PATHS, paths)
            putStringArrayListExtra(MediaGalleryActivity.EXTRA_MEDIA_TYPES, types)
            putExtra(MediaGalleryActivity.EXTRA_START_POSITION, startPos)
        }
        startActivity(intent)
    }

    private fun openDocument(path: String) {
        val file = File(path)
        if (!file.exists()) {
            Toast.makeText(this, R.string.media_file_not_found, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, getMimeType(file.name))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Открыть документ"))
        } catch (e: Exception) {
            Log.e(TAG, "openDocument failed", e)
            Toast.makeText(this, R.string.media_open_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun getMimeType(fileName: String): String {
        val dot = fileName.lastIndexOf('.')
        if (dot > 0) {
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(fileName.substring(dot + 1))
            if (mime != null) return mime
        }
        return "*/*"
    }

    companion object {
        private const val TAG = "AddEditField"
        private const val KEY_FIELD_ID = "field_id"
        private const val KEY_MEDIA_IDS = "media_ids"
        private const val KEY_MEDIA_PATHS = "media_paths"
        private const val KEY_MEDIA_TYPES = "media_types"
        private const val KEY_CUSTOM_VALUES = "custom_values_state"
        private const val KEY_TITLE_VAL = "title_val_state"
        private const val KEY_CONTENT_VAL = "content_val_state"
        private const val KEY_DATA_LOADED = "data_loaded_state"

        // Ключи, которыми свои экраны съёмки возвращают путь к файлу
        private const val KEY_CAPTURED_PHOTO_PATH = "captured_path"
        private const val KEY_CAPTURED_VIDEO_PATH = "captured_video_path"

        // Пункт меню «Опубликовать»
        private const val MENU_PUBLISH_ID = 9001
        private const val MENU_PUBLISH_ORDER = 10

        @JvmOverloads
        fun newIntent(context: Context?, fieldId: Int, machineId: Int, groupId: Int = 0): Intent =
            Intent(context, AddEditFieldActivity::class.java).apply {
                putExtra("field_id", fieldId)
                putExtra("machine_id", machineId)
                putExtra("group_id", groupId)
            }
    }
}