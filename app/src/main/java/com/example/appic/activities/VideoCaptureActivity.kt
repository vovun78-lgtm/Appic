package com.example.appic.activities

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.example.appic.R
import com.google.android.material.floatingactionbutton.FloatingActionButton
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class VideoCaptureActivity : AppCompatActivity() {

    private var previewView: PreviewView? = null
    private var btnRecord: FloatingActionButton? = null
    private var btnFlip: ImageButton? = null
    private var tvStatus: TextView? = null

    private var provider: ProcessCameraProvider? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private var lensFacing = CameraSelector.LENS_FACING_BACK

    private var isRecording = false
    private var cancelled = false
    private var delivered = false
    private var outputFile: File? = null

    private val handler = Handler(Looper.getMainLooper())
    private var seconds = 0
    private var ticker: Runnable? = null

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(this, "Видео будет без звука", Toast.LENGTH_SHORT).show()
        }
        startRecording()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_video_capture)

        previewView = findViewById(R.id.preview_view)
        btnRecord = findViewById(R.id.btn_record)
        btnFlip = findViewById(R.id.btn_flip)
        tvStatus = findViewById(R.id.tv_status)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(this, "Нет доступа к камере", Toast.LENGTH_LONG).show()
            setResult(RESULT_CANCELED)
            finish()
            return
        }

        findViewById<ImageButton>(R.id.btn_close)?.setOnClickListener {
            if (isRecording) {
                cancelled = true
                tvStatus?.text = "Отмена…"
                try { recording?.stop() } catch (e: Exception) { Log.w(TAG, "stop failed", e) }
            } else {
                setResult(RESULT_CANCELED)
                finish()
            }
        }

        btnFlip?.setOnClickListener {
            if (isRecording) return@setOnClickListener
            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
            bindCamera()
        }

        btnRecord?.setOnClickListener {
            if (isRecording) stopRecording() else requestAudioAndStart()
        }

        startCamera()
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                provider = future.get()
                bindCamera()
            } catch (e: Exception) {
                Log.e(TAG, "startCamera failed", e)
                Toast.makeText(this, "Камера недоступна", Toast.LENGTH_LONG).show()
                setResult(RESULT_CANCELED)
                finish()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun bindCamera() {
        val p = provider ?: return
        val view = previewView ?: return
        try {
            val preview = Preview.Builder().build()
            preview.setSurfaceProvider(view.surfaceProvider)

            val recorder = Recorder.Builder()
                .setQualitySelector(
                    QualitySelector.from(
                        Quality.HD,
                        FallbackStrategy.higherQualityOrLowerThan(Quality.HD)
                    )
                )
                .build()
            val capture = VideoCapture.withOutput(recorder)
            capture.targetRotation = view.display?.rotation ?: Surface.ROTATION_0
            videoCapture = capture

            val selector = CameraSelector.Builder()
                .requireLensFacing(lensFacing)
                .build()

            p.unbindAll()
            p.bindToLifecycle(this, selector, preview, capture)
        } catch (e: Exception) {
            Log.e(TAG, "bindCamera failed", e)
            Toast.makeText(this, "Не удалось запустить камеру", Toast.LENGTH_LONG).show()
        }
    }

    private fun requestAudioAndStart() {
        if (isRecording) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startRecording()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startRecording() {
        if (isRecording) return
        val capture = videoCapture ?: return

        var dir = getExternalFilesDir("media")
        if (dir == null) dir = File(filesDir, "media")
        if (!dir.exists()) dir.mkdirs()

        val ts = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.getDefault()).format(Date())
        val file = File(dir, "FIELD_VIDEO_$ts.mp4")
        outputFile = file
        cancelled = false
        delivered = false

        try {
            val options = FileOutputOptions.Builder(file).build()
            var pending = capture.output.prepareRecording(this, options)
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED
            ) {
                pending = pending.withAudioEnabled()
            }

            recording = pending.start(ContextCompat.getMainExecutor(this)) { event ->
                when (event) {
                    is VideoRecordEvent.Start -> {
                        isRecording = true
                        btnFlip?.isEnabled = false
                        btnRecord?.setImageResource(android.R.drawable.ic_media_pause)
                        startTicker()
                        Log.d(TAG, "recording started: ${file.absolutePath}")
                    }
                    is VideoRecordEvent.Finalize -> {
                        stopTicker()
                        isRecording = false
                        recording = null
                        btnFlip?.isEnabled = true
                        btnRecord?.setImageResource(android.R.drawable.ic_media_play)

                        if (event.hasError()) {
                            Log.e(TAG, "finalize error=${event.error}", event.cause)
                            if (file.exists()) file.delete()
                            if (cancelled || isFinishing || isDestroyed) {
                                setResult(RESULT_CANCELED)
                                finish()
                            } else {
                                tvStatus?.text = "Ошибка записи, попробуйте снова"
                                Toast.makeText(
                                    this,
                                    "Не удалось записать видео",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                            return@start
                        }

                        Log.d(TAG, "recording saved: size=${file.length()}")
                        if (cancelled) {
                            if (file.exists()) file.delete()
                            setResult(RESULT_CANCELED)
                            finish()
                        } else if (file.exists() && file.length() > 0) {
                            delivered = true
                            setResult(RESULT_OK, Intent().putExtra(EXTRA_PATH, file.absolutePath))
                            finish()
                        } else {
                            tvStatus?.text = "Видео не сохранилось"
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "startRecording failed", e)
            if (file.exists()) file.delete()
            Toast.makeText(this, "Не удалось начать запись", Toast.LENGTH_LONG).show()
        }
    }

    private fun stopRecording() {
        if (!isRecording) return
        tvStatus?.text = "Сохранение…"
        try {
            recording?.stop()
        } catch (e: Exception) {
            Log.e(TAG, "stopRecording failed", e)
            isRecording = false
            stopTicker()
        }
    }

    private fun startTicker() {
        seconds = 0
        tvStatus?.text = "● 00:00"
        val r = object : Runnable {
            override fun run() {
                seconds++
                val m = seconds / 60
                val s = seconds % 60
                tvStatus?.text = String.format(Locale.getDefault(), "● %02d:%02d", m, s)
                handler.postDelayed(this, 1000L)
            }
        }
        ticker = r
        handler.postDelayed(r, 1000L)
    }

    private fun stopTicker() {
        ticker?.let { handler.removeCallbacks(it) }
        ticker = null
    }

    override fun onDestroy() {
        super.onDestroy()
        stopTicker()
        handler.removeCallbacksAndMessages(null)
        if (isRecording) {
            try { recording?.stop() } catch (ignored: Exception) {}
        }
        try { provider?.unbindAll() } catch (ignored: Exception) {}
        val f = outputFile
        if (!delivered && f != null && f.exists()) f.delete()
    }

    companion object {
        private const val TAG = "VideoCapture"
        const val EXTRA_PATH = "captured_video_path"

        fun newIntent(context: Context?): Intent =
            Intent(context, VideoCaptureActivity::class.java)
    }
}