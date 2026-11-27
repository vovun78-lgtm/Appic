package com.example.appic.utils

import android.Manifest
import android.app.Activity
import android.content.ContentResolver
import android.content.DialogInterface
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import androidx.activity.result.ActivityResultLauncher
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.appic.R
import com.example.appic.activities.CameraCaptureActivity
import com.example.appic.activities.VideoCaptureActivity
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.function.Supplier

class MediaHelper(
    activity: Activity?, mediaDir: File, prefix: String?,
    listener: OnMediaCapturedListener?
) {

    private enum class PendingAction {
        NONE, PHOTO, VIDEO
    }

    private val activityRef: WeakReference<Activity?>
    private val mediaDir: File?
    private val prefix: String?
    private val listener: OnMediaCapturedListener?

    private var tempPhotoFile: File? = null
    private var tempVideoFile: File? = null
    private var pendingAction = PendingAction.NONE

    private var cameraPhotoLauncher: ActivityResultLauncher<Uri?>? = null
    private var cameraVideoLauncher: ActivityResultLauncher<Intent?>? = null
    private var galleryLauncher: ActivityResultLauncher<Void?>? = null
    private var documentsLauncher: ActivityResultLauncher<Array<String?>?>? = null
    private var cameraPermissionLauncher: ActivityResultLauncher<String?>? = null

    // Свои экраны съёмки — сторонние приложения не вызываются
    private var internalCameraLauncher: ActivityResultLauncher<Intent?>? = null
    private var internalVideoLauncher: ActivityResultLauncher<Intent?>? = null

    interface OnMediaCapturedListener {
        fun onMediaCaptured(file: File?, isVideo: Boolean)
        fun onMediaSelected(uri: Uri?, mimeType: String?)
        fun onError(message: String?)
    }

    init {
        this.activityRef = WeakReference(activity)
        this.mediaDir = mediaDir
        this.prefix = prefix
        this.listener = listener
        if (!mediaDir.exists()) mediaDir.mkdirs()
    }

    fun setLaunchers(
        photo: ActivityResultLauncher<Uri?>?,
        video: ActivityResultLauncher<Intent?>?,
        gallery: ActivityResultLauncher<Void?>?,
        documents: ActivityResultLauncher<Array<String?>?>?,
        cameraPermission: ActivityResultLauncher<String?>?
    ) {
        this.cameraPhotoLauncher = photo
        this.cameraVideoLauncher = video
        this.galleryLauncher = gallery
        this.documentsLauncher = documents
        this.cameraPermissionLauncher = cameraPermission
    }

    /** Включает свою камеру для фото. */
    fun setInternalCameraLauncher(launcher: ActivityResultLauncher<Intent?>?) {
        this.internalCameraLauncher = launcher
    }

    /** Включает свою камеру для видео. */
    fun setInternalVideoLauncher(launcher: ActivityResultLauncher<Intent?>?) {
        this.internalVideoLauncher = launcher
    }

    fun saveState(outState: Bundle?) {
        if (outState == null) return
        if (tempPhotoFile != null) outState.putString(KEY_PHOTO_PATH, tempPhotoFile!!.absolutePath)
        if (tempVideoFile != null) outState.putString(KEY_VIDEO_PATH, tempVideoFile!!.absolutePath)
        outState.putString(KEY_PENDING_ACTION, pendingAction.name)
    }

    fun restoreState(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) return
        val photoPath = savedInstanceState.getString(KEY_PHOTO_PATH)
        if (photoPath != null) tempPhotoFile = File(photoPath)
        val videoPath = savedInstanceState.getString(KEY_VIDEO_PATH)
        if (videoPath != null) tempVideoFile = File(videoPath)
        val pending = savedInstanceState.getString(KEY_PENDING_ACTION)
        if (pending != null) {
            try {
                pendingAction = PendingAction.valueOf(pending)
            } catch (ignored: IllegalArgumentException) {
            }
        }
    }

    fun cleanupOrphanedTempFiles() {
        if (tempPhotoFile != null && tempPhotoFile!!.exists()) tempPhotoFile!!.delete()
        if (tempVideoFile != null && tempVideoFile!!.exists()) tempVideoFile!!.delete()
        tempPhotoFile = null
        tempVideoFile = null
    }

    fun showMediaSourceDialog() {
        val activity = activityRef.get()
        if (activity == null || activity.isFinishing) return
        val options = arrayOf<String?>(
            activity.getString(R.string.take_photo),
            activity.getString(R.string.record_video),
            activity.getString(R.string.pick_photo_video),
            activity.getString(R.string.choose_document),
            activity.getString(android.R.string.cancel)
        )
        AlertDialog.Builder(activity)
            .setTitle(R.string.media_source_dialog_title)
            .setItems(
                options,
                DialogInterface.OnClickListener { _, which ->
                    if (which == 0) takePhotoFromCamera()
                    else if (which == 1) takeVideoFromCamera()
                    else if (which == 2) chooseMixedFromGallery()
                    else if (which == 3) chooseDocument()
                })
            .show()
    }

    // ==================== РЕЗУЛЬТАТЫ СВОИХ ЭКРАНОВ ====================

    fun onInternalCameraResult(path: String?) {
        Log.d(TAG, "onInternalCameraResult: path=$path")
        if (path.isNullOrBlank()) {
            listener?.onError("Съёмка отменена")
            return
        }
        val f = File(path)
        if (f.exists() && f.length() > 0) {
            listener?.onMediaCaptured(f, false)
        } else {
            if (f.exists()) f.delete()
            listener?.onError("Фото не получено")
        }
    }

    fun onInternalVideoResult(path: String?) {
        Log.d(TAG, "onInternalVideoResult: path=$path")
        if (path.isNullOrBlank()) {
            listener?.onError("Запись видео отменена")
            return
        }
        val f = File(path)
        if (f.exists() && f.length() > 0) {
            listener?.onMediaCaptured(f, true)
        } else {
            if (f.exists()) f.delete()
            listener?.onError("Видео не получено")
        }
    }

    // ==================== ЗАПАСНОЙ ПУТЬ: СТОРОННЯЯ КАМЕРА ====================
    // Некоторые камеры возвращают RESULT_CANCELED, даже когда файл записан.
    // Поэтому решаем по факту наличия файла, а не по флагу success.

    fun onCameraPhotoResult(success: Boolean) {
        val activity = activityRef.get()
        val f = tempPhotoFile
        val size = f?.takeIf { it.exists() }?.length() ?: 0L
        Log.d(TAG, "onCameraPhotoResult: success=$success, size=$size")

        if (f != null && size > 0) {
            tempPhotoFile = null
            listener?.onMediaCaptured(f, false)
            return
        }
        if (f != null && f.exists()) f.delete()
        tempPhotoFile = null
        listener?.onError(
            if (success) (activity?.getString(R.string.error_photo_not_received)
                ?: "Фото не получено") else "Съёмка отменена"
        )
    }

    fun onCameraVideoResult(success: Boolean) {
        val activity = activityRef.get()
        val f = tempVideoFile
        val size = f?.takeIf { it.exists() }?.length() ?: 0L
        Log.d(TAG, "onCameraVideoResult: success=$success, size=$size")

        if (f != null && size > 0) {
            tempVideoFile = null
            listener?.onMediaCaptured(f, true)
            return
        }
        if (f != null && f.exists()) f.delete()
        tempVideoFile = null
        listener?.onError(
            if (success) (activity?.getString(R.string.error_video_not_received)
                ?: "Видео не получено") else "Запись видео отменена"
        )
    }

    // ==================== ГАЛЕРЕЯ И ДОКУМЕНТЫ ====================

    fun onGalleryResult(uris: MutableList<Uri?>?) {
        if (listener == null || uris == null) return
        val resolver = this.contentResolver ?: return
        for (uri in uris) {
            if (uri == null) continue
            try {
                val mime = resolver.getType(uri)
                listener.onMediaSelected(uri, mime)
            } catch (e: Exception) {
                Log.e(TAG, "onGalleryResult: failed for uri=$uri", e)
            }
        }
    }

    fun onDocumentsResult(uris: MutableList<Uri?>?) {
        onGalleryResult(uris)
    }

    fun onCameraPermissionResult(granted: Boolean) {
        val activity = activityRef.get()
        val action = pendingAction
        pendingAction = PendingAction.NONE
        if (!granted) {
            if (listener != null && activity != null) {
                listener.onError(activity.getString(R.string.error_camera_permission))
            }
            return
        }
        if (action == PendingAction.PHOTO) doTakePhoto()
        else if (action == PendingAction.VIDEO) doTakeVideo()
    }

    private fun hasCameraPermission(): Boolean {
        val activity = activityRef.get() ?: return false
        return (ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED)
    }

    private fun requestCameraPermissionFor(action: PendingAction) {
        val activity = activityRef.get()
        pendingAction = action
        if (cameraPermissionLauncher == null) {
            if (listener != null && activity != null) {
                listener.onError(activity.getString(R.string.error_camera_unavailable))
            }
            return
        }
        cameraPermissionLauncher!!.launch(Manifest.permission.CAMERA)
    }

    // ==================== ЗАПУСК СЪЁМКИ ====================

    private fun takePhotoFromCamera() {
        if (!hasCameraPermission()) {
            requestCameraPermissionFor(PendingAction.PHOTO)
            return
        }
        doTakePhoto()
    }

    private fun doTakePhoto() {
        val activity = activityRef.get() ?: return

        // Основной путь — своя камера
        val internal = internalCameraLauncher
        if (internal != null) {
            try {
                Log.d(TAG, "doTakePhoto: запускаем встроенную камеру")
                internal.launch(CameraCaptureActivity.newIntent(activity))
            } catch (e: Exception) {
                Log.e(TAG, "internal camera launch failed", e)
                listener?.onError("Не удалось открыть камеру")
            }
            return
        }

        // Запасной путь — сторонняя камера через FileProvider
        if (cameraPhotoLauncher == null) return
        try {
            val ts: String = timestampSdf.get()!!.format(Date())
            val f = File(mediaDir, prefix + "CAM_" + ts + ".jpg")
            val dir = f.parentFile
            if (dir != null && !dir.exists()) dir.mkdirs()
            if (!f.exists()) {
                try { f.createNewFile() } catch (ignored: Exception) {}
            }
            tempPhotoFile = f
            val uri = FileProvider.getUriForFile(
                activity, activity.packageName + ".fileprovider", f
            )
            Log.d(TAG, "doTakePhoto: FileProvider uri=$uri")
            cameraPhotoLauncher!!.launch(uri)
        } catch (e: Exception) {
            Log.e(TAG, "doTakePhoto error", e)
            listener?.onError(activity.getString(R.string.error_camera))
        }
    }

    private fun takeVideoFromCamera() {
        if (!hasCameraPermission()) {
            requestCameraPermissionFor(PendingAction.VIDEO)
            return
        }
        doTakeVideo()
    }

    private fun doTakeVideo() {
        val activity = activityRef.get() ?: return

        // Основной путь — своя видеокамера
        val internal = internalVideoLauncher
        if (internal != null) {
            try {
                Log.d(TAG, "doTakeVideo: запускаем встроенную видеокамеру")
                internal.launch(VideoCaptureActivity.newIntent(activity))
            } catch (e: Exception) {
                Log.e(TAG, "internal video launch failed", e)
                listener?.onError("Не удалось открыть видеокамеру")
            }
            return
        }

        // Запасной путь — сторонняя видеокамера
        if (cameraVideoLauncher == null) return
        try {
            val ts: String = timestampSdf.get()!!.format(Date())
            tempVideoFile = File(mediaDir, prefix + "VIDEO_" + ts + ".mp4")
            val dir = tempVideoFile!!.parentFile
            if (dir != null && !dir.exists()) dir.mkdirs()
            val uri = FileProvider.getUriForFile(
                activity, activity.packageName + ".fileprovider", tempVideoFile!!
            )
            val intent = Intent(MediaStore.ACTION_VIDEO_CAPTURE)
            intent.putExtra(MediaStore.EXTRA_OUTPUT, uri)
            intent.addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION
                        or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            Log.d(TAG, "doTakeVideo: FileProvider uri=$uri")
            cameraVideoLauncher!!.launch(intent)
        } catch (e: Exception) {
            Log.e(TAG, "doTakeVideo error", e)
            listener?.onError(activity.getString(R.string.error_camera))
        }
    }

    private fun chooseMixedFromGallery() {
        if (galleryLauncher == null) return
        galleryLauncher!!.launch(null)
    }

    private fun chooseDocument() {
        if (documentsLauncher == null) return
        documentsLauncher!!.launch(
            arrayOf<String?>(
                "application/pdf", "text/plain",
                "application/msword",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            )
        )
    }

    private val contentResolver: ContentResolver?
        get() {
            val activity = activityRef.get() ?: return null
            return activity.contentResolver
        }

    companion object {
        private const val TAG = "MediaHelper"
        private const val KEY_PHOTO_PATH = "media_helper_photo_path"
        private const val KEY_VIDEO_PATH = "media_helper_video_path"
        private const val KEY_PENDING_ACTION = "media_helper_pending_action"

        private val timestampSdf: ThreadLocal<SimpleDateFormat?> =
            ThreadLocal.withInitial<SimpleDateFormat?>(
                Supplier { SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.getDefault()) }
            )

        @Throws(IOException::class)
        fun copyUriToFile(resolver: ContentResolver, uri: Uri, dest: File?) {
            resolver.openInputStream(uri).use { `in` ->
                FileOutputStream(dest).use { out ->
                    if (`in` == null) throw IOException("InputStream is null")
                    val buf = ByteArray(8192)
                    var len: Int
                    while ((`in`.read(buf).also { len = it }) > 0) out.write(buf, 0, len)
                }
            }
        }

        fun isVideoFile(file: File): Boolean {
            val n = file.name.lowercase()
            return n.endsWith(".mp4") || n.endsWith(".3gp") || n.endsWith(".mov") || n.endsWith(".avi")
        }

        fun isDocumentFile(file: File?): Boolean {
            if (file == null) return false
            val n = file.name.lowercase()
            return !n.endsWith(".jpg") && !n.endsWith(".jpeg") && !n.endsWith(".png") && !n.endsWith(
                ".gif"
            ) && !n.endsWith(".webp") && !isVideoFile(file)
        }

        fun getTimestampSdf(): SimpleDateFormat? {
            return timestampSdf.get()
        }
    }
}