package com.example.appic.fragments

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import androidx.fragment.app.Fragment
import com.davemorrissey.labs.subscaleview.ImageSource
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import com.example.appic.R
import com.google.android.material.button.MaterialButton
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import kotlin.math.abs

class MediaItemFragment : Fragment() {

    var mediaPath: String? = null
        private set

    private var photoView: SubsamplingScaleImageView? = null
    private var videoView: VideoView? = null

    @Volatile
    private var isCurrentPage = false
    private var isVideo = false

    private var controlsOverlay: View? = null
    private var btnPlayPause: ImageButton? = null
    private var seekVideo: SeekBar? = null
    private var tvCurrentTime: TextView? = null
    private var tvDuration: TextView? = null
    private var btnRewind10: MaterialButton? = null
    private var btnForward10: MaterialButton? = null
    private var btnVolume: ImageButton? = null
    private var btnSpeed: MaterialButton? = null
    private var volumePanel: LinearLayout? = null
    private var seekVolume: SeekBar? = null
    private var mediaPlayer: MediaPlayer? = null
    private var audioManager: AudioManager? = null
    private var currentSpeed = 1.0f
    private var controlsVisible = false
    private var customControlsAvailable = false

    private val progressHandler = Handler(Looper.getMainLooper())
    private val copyExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private val progressUpdater: Runnable = object : Runnable {
        override fun run() {
            if (videoView != null && videoView!!.isPlaying) {
                updateSeekBar()
                progressHandler.postDelayed(this, PROGRESS_UPDATE_INTERVAL_MS)
            }
        }
    }

    private val hideControlsRunnable = Runnable { hideControls() }

    private val saveImageLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val targetUri = result.data?.data
            if (targetUri != null) copyFileToUri(targetUri)
        }
    }

    fun setCurrentPage(current: Boolean) {
        isCurrentPage = current
        if (current) {
            startVideo()
            if (isVideo && customControlsAvailable) showControls()
        } else {
            pauseVideo()
            if (customControlsAvailable) hideControls()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_media_item, container, false)
        val path = arguments?.getString(ARG_MEDIA_PATH)
        val type = arguments?.getString(ARG_MEDIA_TYPE)
        this.mediaPath = path

        if (path == null) return view

        val lower = path.lowercase()
        isVideo = "video" == type || lower.endsWith(".mp4") || lower.endsWith(".3gp")
                || lower.endsWith(".mov") || lower.endsWith(".avi")

        photoView = view.findViewById(R.id.photo_view)
        videoView = view.findViewById(R.id.video_view)

        if (isVideo) {
            photoView?.visibility = View.GONE
            videoView?.visibility = View.VISIBLE
            setupVideoView()
            setupVideoControls(view)
        } else {
            videoView?.visibility = View.GONE
            photoView?.visibility = View.VISIBLE
            setupPhoto()
        }

        return view
    }

    private fun setupPhoto() {
        if (photoView == null) return
        val imgFile = File(mediaPath)
        if (!imgFile.exists()) return

        try {
            val orientation = getExifOrientation(imgFile)
            photoView?.orientation = orientation

            val uri = FileProvider.getUriForFile(
                requireContext(),
                requireContext().packageName + ".fileprovider", imgFile
            )
            photoView?.setImage(ImageSource.uri(uri))
            photoView?.maxScale = 10.0f

            // ✅ ИСПРАВЛЕНИЕ: используем метод setDoubleTapZoomScale вместо прямого доступа к полю
            photoView?.setDoubleTapZoomScale(5.0f)

            photoView?.setOnLongClickListener {
                showCopyDialog()
                true
            }
        } catch (e: Exception) {
            Log.e(TAG, "setupPhoto failed", e)
        }
    }

    private fun getExifOrientation(file: File): Int {
        try {
            FileInputStream(file).use { `in` ->
                val exif = ExifInterface(`in`)
                val orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                )
                return when (orientation) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            }
        } catch (e: IOException) {
            Log.w(TAG, "getExifOrientation failed for ${file.name}", e)
            return 0
        }
    }

    private fun showCopyDialog() {
        if (!isAdded) return

        AlertDialog.Builder(requireContext())
            .setTitle("Копировать фото")
            .setMessage("Сохранить изображение в выбранную папку?")
            .setPositiveButton("Да") { _, _ ->
                val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                    val srcFile = File(mediaPath)
                    putExtra(Intent.EXTRA_TITLE, srcFile.name)
                }
                saveImageLauncher.launch(intent)
            }
            .setNegativeButton("Нет", null)
            .show()
    }

    private fun copyFileToUri(targetUri: Uri) {
        if (!isAdded) return
        val srcFile = File(mediaPath)
        if (!srcFile.exists()) {
            Toast.makeText(context, "Исходный файл не найден", Toast.LENGTH_SHORT).show()
            return
        }

        val appCtx = requireContext().applicationContext
        try {
            copyExecutor.execute {
                var ok = false
                var error: Exception? = null

                try {
                    FileInputStream(srcFile).use { `in` ->
                        appCtx.contentResolver.openOutputStream(targetUri).use { out ->
                            if (out == null) throw IOException("OutputStream is null")
                            val buf = ByteArray(8192)
                            var len: Int
                            while ((`in`.read(buf).also { len = it }) > 0) out.write(buf, 0, len)
                            ok = true
                        }
                    }
                } catch (e: Exception) {
                    error = e
                }

                if (!ok && error != null) {
                    Log.w(TAG, "copyFileToUri failed for ${srcFile.name}", error)
                }

                val finalOk = ok
                progressHandler.post {
                    if (!isAdded || context == null) return@post
                    Toast.makeText(
                        context,
                        if (finalOk) "Фото сохранено" else "Ошибка копирования",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "copyFileToUri rejected: executor shutdown", e)
            Toast.makeText(
                context, "Не удалось сохранить: экран закрыт",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun setupVideoView() {
        if (videoView == null) return
        val videoFile = File(mediaPath)
        if (!videoFile.exists()) return

        try {
            val uri = FileProvider.getUriForFile(
                requireContext(),
                requireContext().packageName + ".fileprovider", videoFile
            )
            videoView?.setVideoURI(uri)

            videoView?.setOnPreparedListener { mp ->
                mediaPlayer = mp
                mp?.isLooping = false
                applySpeed()
                updateSeekBar()
                if (isCurrentPage) {
                    try {
                        videoView?.start()
                    } catch (ignored: Exception) {
                    }
                    if (customControlsAvailable) showControls()
                }
            }

            videoView?.setOnCompletionListener {
                stopProgressUpdates()
                updatePlayPauseIcon()
                if (customControlsAvailable) showControls()
            }

            videoView?.setOnErrorListener { _, what, extra ->
                Log.w(TAG, "VideoView error: what=$what extra=$extra")
                false
            }

            videoView?.setOnClickListener {
                if (customControlsAvailable) toggleControls()
            }
        } catch (e: Exception) {
            Log.e(TAG, "setupVideoView failed", e)
        }
    }

    private fun setupVideoControls(root: View) {
        controlsOverlay = root.findViewById(R.id.video_controls_overlay)
        if (controlsOverlay == null) {
            Log.w(TAG, "video_controls_overlay not found — работаем как обычный VideoView.")
            customControlsAvailable = false
            return
        }

        btnPlayPause = root.findViewById(R.id.btn_play_pause)
        seekVideo = root.findViewById(R.id.seek_video)
        tvCurrentTime = root.findViewById(R.id.tv_current_time)
        tvDuration = root.findViewById(R.id.tv_duration)
        btnRewind10 = root.findViewById(R.id.btn_rewind_10)
        btnForward10 = root.findViewById(R.id.btn_forward_10)
        btnVolume = root.findViewById(R.id.btn_volume)
        btnSpeed = root.findViewById(R.id.btn_speed)
        volumePanel = root.findViewById(R.id.volume_panel)
        seekVolume = root.findViewById(R.id.seek_volume)

        if (btnPlayPause == null || seekVideo == null || tvCurrentTime == null || tvDuration == null ||
            btnRewind10 == null || btnForward10 == null || btnVolume == null || btnSpeed == null ||
            volumePanel == null || seekVolume == null) {
            Log.w(TAG, "Не все Video View найдены — кастомные контролы отключены.")
            customControlsAvailable = false
            return
        }

        customControlsAvailable = true

        controlsOverlay?.setOnClickListener { hideControls() }

        btnPlayPause?.setOnClickListener {
            togglePlayPause()
            resetAutoHide()
        }

        btnRewind10?.setOnClickListener {
            seekBy(-10000)
            resetAutoHide()
        }

        btnForward10?.setOnClickListener {
            seekBy(10000)
            resetAutoHide()
        }

        btnSpeed?.setOnClickListener {
            showSpeedMenu()
            resetAutoHide()
        }

        seekVideo?.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) tvCurrentTime?.text = formatTime(progress)
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {
                progressHandler.removeCallbacks(hideControlsRunnable)
            }

            override fun onStopTrackingTouch(sb: SeekBar) {
                if (videoView != null) {
                    videoView?.seekTo(sb.progress)
                    updateSeekBar()
                }
                resetAutoHide()
            }
        })

        setupVolumeControl()
    }

    private fun setupVolumeControl() {
        if (context == null) return

        audioManager = requireContext().getSystemService(Context.AUDIO_SERVICE) as AudioManager?
        if (audioManager == null || seekVolume == null || btnVolume == null) return

        val maxVolume = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 0
        seekVolume?.max = maxVolume
        seekVolume?.progress = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0

        seekVolume?.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser && audioManager != null) {
                    audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0)
                }
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {
                progressHandler.removeCallbacks(hideControlsRunnable)
            }

            override fun onStopTrackingTouch(sb: SeekBar?) {
                resetAutoHide()
            }
        })

        btnVolume?.setOnClickListener {
            if (volumePanel == null) return@setOnClickListener
            if (volumePanel?.visibility == View.VISIBLE) {
                volumePanel?.visibility = View.GONE
            } else {
                if (audioManager != null) {
                    seekVolume?.progress = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                }
                volumePanel?.visibility = View.VISIBLE
            }
            resetAutoHide()
        }
    }

    private fun togglePlayPause() {
        if (videoView == null) return
        if (videoView?.isPlaying == true) {
            videoView?.pause()
            stopProgressUpdates()
        } else {
            videoView?.start()
            startProgressUpdates()
        }
        updatePlayPauseIcon()
    }

    private fun updatePlayPauseIcon() {
        if (btnPlayPause == null) return
        val playing = videoView != null && videoView?.isPlaying == true
        btnPlayPause?.setImageResource(
            if (playing) android.R.drawable.ic_media_pause
            else android.R.drawable.ic_media_play
        )
    }

    private fun seekBy(deltaMs: Int) {
        if (videoView == null) return
        val duration = videoView?.duration ?: 0
        if (duration <= 0) return

        var newPos = (videoView?.currentPosition ?: 0) + deltaMs
        if (newPos < 0) newPos = 0
        if (newPos > duration) newPos = duration

        videoView?.seekTo(newPos)
        updateSeekBar()
    }

    private fun applySpeed() {
        if (mediaPlayer == null) return
        try {
            val params = PlaybackParams()
            params.speed = currentSpeed
            params.pitch = 1.0f
            mediaPlayer?.playbackParams = params
        } catch (e: Exception) {
            Log.w(TAG, "applySpeed failed", e)
        }
    }

    private fun showSpeedMenu() {
        if (!isAdded) return

        val speeds = floatArrayOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val labels = arrayOf("0.5x", "0.75x", "1x", "1.25x", "1.5x", "2x")
        var selected = 2

        for (i in speeds.indices) {
            if (abs(speeds[i] - currentSpeed) < 0.01f) {
                selected = i
                break
            }
        }

        AlertDialog.Builder(requireContext())
            .setTitle("Скорость воспроизведения")
            .setSingleChoiceItems(labels, selected) { dialog, which ->
                currentSpeed = speeds[which]
                btnSpeed?.text = labels[which]
                applySpeed()
                dialog.dismiss()
            }
            .show()
    }

    private fun updateSeekBar() {
        if (videoView == null || seekVideo == null || tvCurrentTime == null || tvDuration == null) return

        val pos = videoView?.currentPosition ?: 0
        val dur = videoView?.duration ?: 0

        if (dur > 0) {
            seekVideo?.max = dur
            seekVideo?.progress = pos
            tvCurrentTime?.text = formatTime(pos)
            tvDuration?.text = formatTime(dur)
        }
    }

    private fun formatTime(ms: Int): String {
        val totalSec = ms / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60

        return if (h > 0) {
            String.format(Locale.getDefault(), "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.getDefault(), "%d:%02d", m, s)
        }
    }

    private fun startProgressUpdates() {
        progressHandler.removeCallbacks(progressUpdater)
        progressHandler.post(progressUpdater)
    }

    private fun stopProgressUpdates() {
        progressHandler.removeCallbacks(progressUpdater)
    }

    private fun showControls() {
        if (controlsOverlay == null || !customControlsAvailable) return
        controlsOverlay?.visibility = View.VISIBLE
        controlsVisible = true
        updatePlayPauseIcon()
        resetAutoHide()
    }

    private fun hideControls() {
        if (controlsOverlay == null) return
        controlsOverlay?.visibility = View.GONE
        controlsVisible = false
        volumePanel?.visibility = View.GONE
        progressHandler.removeCallbacks(hideControlsRunnable)
    }

    private fun toggleControls() {
        if (!customControlsAvailable) return
        if (controlsVisible) hideControls()
        else showControls()
    }

    private fun resetAutoHide() {
        if (!controlsVisible) return
        progressHandler.removeCallbacks(hideControlsRunnable)
        progressHandler.postDelayed(hideControlsRunnable, CONTROLS_AUTO_HIDE_MS)
    }

    fun startVideo() {
        if (videoView == null) return
        if (mediaPlayer != null && videoView?.isPlaying == false) {
            try {
                videoView?.start()
            } catch (ignored: Exception) {
            }
            updatePlayPauseIcon()
            startProgressUpdates()
        }
    }

    fun pauseVideo() {
        if (videoView != null) {
            try {
                videoView?.pause()
            } catch (ignored: Exception) {
            }
            updatePlayPauseIcon()
            stopProgressUpdates()
        }
    }

    override fun onPause() {
        super.onPause()
        pauseVideo()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        isCurrentPage = false
        stopProgressUpdates()
        progressHandler.removeCallbacksAndMessages(null)

        if (videoView != null) {
            try {
                videoView?.stopPlayback()
            } catch (ignored: Exception) {
            }
            try {
                videoView?.setVideoURI(null)
            } catch (ignored: Exception) {
            }
            videoView = null
        }

        mediaPlayer = null
        photoView = null
        controlsOverlay = null
        btnPlayPause = null
        seekVideo = null
        tvCurrentTime = null
        tvDuration = null
        btnRewind10 = null
        btnForward10 = null
        btnVolume = null
        btnSpeed = null
        volumePanel = null
        seekVolume = null
        customControlsAvailable = false
    }

    override fun onDestroy() {
        super.onDestroy()
        copyExecutor.shutdown()
    }

    companion object {
        private const val TAG = "MediaItemFragment"
        private const val ARG_MEDIA_PATH = "media_path"
        private const val ARG_MEDIA_TYPE = "media_type"
        private const val CONTROLS_AUTO_HIDE_MS = 3000L
        private const val PROGRESS_UPDATE_INTERVAL_MS = 500L

        fun newInstance(path: String?, type: String?): MediaItemFragment {
            val f = MediaItemFragment()
            val args = Bundle()
            args.putString(ARG_MEDIA_PATH, path)
            args.putString(ARG_MEDIA_TYPE, type)
            f.arguments = args
            return f
        }
    }
}