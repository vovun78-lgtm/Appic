package com.example.appic.activities

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.view.Surface
import android.widget.ImageButton
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.example.appic.R
import com.google.android.material.floatingactionbutton.FloatingActionButton
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class CameraCaptureActivity : AppCompatActivity() {

    private var previewView: PreviewView? = null
    private var shutter: FloatingActionButton? = null
    private var imageCapture: ImageCapture? = null
    private var provider: ProcessCameraProvider? = null
    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var captureExecutor: ExecutorService? = null
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_camera_capture)

        captureExecutor = Executors.newSingleThreadExecutor()
        previewView = findViewById(R.id.preview_view)
        shutter = findViewById(R.id.btn_shutter)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(this, "Нет доступа к камере", Toast.LENGTH_LONG).show()
            setResult(RESULT_CANCELED)
            finish()
            return
        }

        findViewById<ImageButton>(R.id.btn_close)?.setOnClickListener {
            setResult(RESULT_CANCELED)
            finish()
        }

        findViewById<ImageButton>(R.id.btn_flip)?.setOnClickListener {
            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
            bindCamera()
        }

        shutter?.setOnClickListener { takePhoto() }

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

            val rotation = view.display?.rotation ?: Surface.ROTATION_0
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setTargetRotation(rotation)
                .build()
            imageCapture = capture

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

    private fun takePhoto() {
        if (busy) return
        val capture = imageCapture ?: return
        busy = true
        shutter?.isEnabled = false

        var dir = getExternalFilesDir("media")
        if (dir == null) dir = File(filesDir, "media")
        if (!dir.exists()) dir.mkdirs()

        val ts = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.getDefault()).format(Date())
        val file = File(dir, "FIELD_CAM_$ts.jpg")

        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        val executor = captureExecutor ?: return

        capture.takePicture(options, executor, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                Log.d(TAG, "onImageSaved: ${file.absolutePath}, size=${file.length()}")
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (file.exists() && file.length() > 0) {
                        val data = Intent().putExtra(EXTRA_PATH, file.absolutePath)
                        setResult(RESULT_OK, data)
                        finish()
                    } else {
                        busy = false
                        shutter?.isEnabled = true
                        Toast.makeText(
                            this@CameraCaptureActivity,
                            "Снимок не сохранился",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }

            override fun onError(exception: ImageCaptureException) {
                Log.e(TAG, "takePicture failed", exception)
                if (file.exists()) file.delete()
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    busy = false
                    shutter?.isEnabled = true
                    Toast.makeText(
                        this@CameraCaptureActivity,
                        "Ошибка съёмки: " + (exception.message ?: "неизвестно"),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        })
    }

    override fun onDestroy() {
        super.onDestroy()
        try { provider?.unbindAll() } catch (ignored: Exception) {}
        captureExecutor?.shutdown()
    }

    companion object {
        private const val TAG = "CameraCapture"
        const val EXTRA_PATH = "captured_path"

        fun newIntent(context: Context?): Intent =
            Intent(context, CameraCaptureActivity::class.java)
    }
}