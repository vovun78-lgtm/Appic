package com.example.appic.utils.publish

import android.content.Context
import android.util.Log
import com.example.appic.database.DatabaseClient
import com.example.appic.database.models.FieldTemplate
import com.example.appic.database.repository.FieldRepository
import com.example.appic.utils.FileUtils
import com.example.appic.utils.ZipFileUtils
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.Volatile

object DocumentPublisher {

    private const val TAG = "DocumentPublisher"
    const val OUTPUT_DIR = "publish"

    @Volatile
    var lastError: String? = null
        private set

    interface Listener {
        fun onStage(message: String)
        fun onProgress(percent: Int)
    }

    fun outputDir(context: Context): File {
        val dir = File(context.cacheDir, OUTPUT_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /** Все фото записи — для показа списка выбора. */
    fun photoPaths(context: Context, fieldId: Int): MutableList<String> {
        val repo = FieldRepository(context)
        val media = repo.getMediaByFieldId(fieldId)?.filterNotNull() ?: mutableListOf()
        val out = mutableListOf<String>()
        for (m in media) {
            val p = m.path ?: continue
            if (PublishImages.isPhoto(p)) out.add(p)
        }
        return out
    }

    fun publish(
        context: Context,
        fieldId: Int,
        options: PublishOptions,
        listener: Listener?
    ): File? {
        lastError = null
        val images = mutableListOf<PreparedImage>()
        try {
            listener?.onStage("Чтение записи…")
            listener?.onProgress(5)

            val repo = FieldRepository(context)
            val field = repo.getById(fieldId)
            if (field == null) {
                lastError = "Запись не найдена"
                return null
            }

            val templates: List<FieldTemplate> =
                DatabaseClient.getInstance(context).fieldTemplateDao()?.all
                    ?.filterNotNull() ?: emptyList()

            val content = PublishContentBuilder.build(field, templates)

            if (options.includeMedia) {
                listener?.onStage("Подготовка фотографий…")
                val all = photoPaths(context, fieldId)
                val chosen = if (options.allPhotos) all
                else all.filter { options.selectedPaths.contains(it) }
                val limited = chosen.take(PublishImages.MAX_PHOTOS)
                val maxW = PublishImages.targetWidth(options.format)
                var done = 0
                for (path in limited) {
                    val img = PublishImages.load(path, maxW)
                    if (img != null) images.add(img)
                    done++
                    listener?.onProgress(10 + (done * 45 / limited.size.coerceAtLeast(1)))
                }
                if (images.isEmpty()) {
                    lastError = "Не удалось прочитать выбранные фото"
                    return null
                }
            }

            listener?.onStage("Формирование документа…")
            listener?.onProgress(60)

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val base = ZipFileUtils.sanitizeFileName(content.title).take(40).ifEmpty { "Документ" }
            val name = base + "_" + stamp + "." + options.docType.ext
            val out = File(outputDir(context), name)
            if (out.exists()) out.delete()

            when (options.docType) {
                DocType.HTML -> HtmlBuilder.build(content, images, options.format, out)
                DocType.PDF -> PdfBuilder(options.format).build(content, images, out)
                DocType.DOCX -> DocxBuilder.build(content, images, options.format, out)
            }

            listener?.onProgress(100)
            listener?.onStage("Готово")
            return if (out.exists() && out.length() > 0) out else null
        } catch (e: Throwable) {
            Log.e(TAG, "publish failed", e)
            lastError = e.message ?: "Неизвестная ошибка"
            return null
        } finally {
            for (img in images) {
                try { img.bitmap.recycle() } catch (ignored: Exception) {}
            }
        }
    }

    fun clearOldFiles(context: Context) {
        try {
            outputDir(context).listFiles()?.forEach { FileUtils.deleteFile(it.absolutePath) }
        } catch (e: Exception) {
            Log.w(TAG, "clearOldFiles failed", e)
        }
    }
}