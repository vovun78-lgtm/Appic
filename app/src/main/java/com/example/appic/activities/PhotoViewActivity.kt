package com.example.appic.activities

import android.app.AlertDialog
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.View.OnLongClickListener
import android.widget.Toast
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultCallback
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.davemorrissey.labs.subscaleview.ImageSource
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import com.example.appic.R
import com.example.appic.utils.ThemeHelper
import java.io.File
import java.io.FileInputStream
import java.io.IOException

class PhotoViewActivity : AppCompatActivity() {
    private var currentPath: String? = null
    private var imageView: SubsamplingScaleImageView? = null

    private val saveImageLauncher = registerForActivityResult<Intent?, ActivityResult?>(
        StartActivityForResult(),
        ActivityResultCallback { result: ActivityResult? ->
            if (result!!.getResultCode() == RESULT_OK && result.getData() != null) {
                val targetUri = result.getData()!!.getData()
                if (targetUri != null) copyFileToUri(targetUri)
            }
        })

    override fun onCreate(savedInstanceState: Bundle?) {
        // Применяем тему
        setTheme(ThemeHelper.getThemeResId(this))

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_photo_view)

        currentPath = getIntent().getStringExtra("path")
        if (currentPath == null) {
            finish()
            return
        }

        val imgFile = File(currentPath)
        if (!imgFile.exists()) {
            finish()
            return
        }

        imageView = findViewById<SubsamplingScaleImageView>(R.id.image_view)
        val uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", imgFile)
        imageView!!.setImage(ImageSource.uri(uri))
        imageView!!.setMaxScale(10.0f)
        imageView!!.setDoubleTapZoomScale(5.0f)

        val orientation = getExifOrientation(imgFile)
        imageView!!.setOrientation(orientation)

        imageView!!.setOnLongClickListener(OnLongClickListener { v: View? ->
            showCopyDialog()
            true
        })
    }

    private fun getExifOrientation(file: File?): Int {
        try {
            FileInputStream(file).use { `in` ->
                val exif = ExifInterface(`in`)
                val orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                )
                when (orientation) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> return 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> return 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> return 270
                    else -> return 0
                }
            }
        } catch (e: IOException) {
            return 0
        }
    }

    private fun showCopyDialog() {
        AlertDialog.Builder(this)
            .setTitle("Копировать фото")
            .setMessage("Сохранить изображение в выбранную папку?")
            .setPositiveButton(
                "Да",
                DialogInterface.OnClickListener { d: DialogInterface?, w: Int ->
                    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
                    intent.addCategory(Intent.CATEGORY_OPENABLE)
                    intent.setType("image/*")
                    val srcFile = File(currentPath)
                    intent.putExtra(Intent.EXTRA_TITLE, srcFile.getName())
                    saveImageLauncher.launch(intent)
                })
            .setNegativeButton("Нет", null)
            .show()
    }

    private fun copyFileToUri(targetUri: Uri) {
        val srcFile = File(currentPath)
        if (!srcFile.exists()) {
            Toast.makeText(this, "Исходный файл не найден", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            FileInputStream(srcFile).use { `in` ->
                getContentResolver().openOutputStream(targetUri).use { out ->
                    if (out == null) throw IOException("OutputStream is null")
                    val buf = ByteArray(8192)
                    var len: Int
                    while ((`in`.read(buf).also { len = it }) > 0) out.write(buf, 0, len)
                    Toast.makeText(this, "Фото сохранено", Toast.LENGTH_SHORT).show()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Ошибка копирования", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        fun newIntent(context: Context?, path: String?): Intent {
            val i = Intent(context, PhotoViewActivity::class.java)
            i.putExtra("path", path)
            return i
        }
    }
}