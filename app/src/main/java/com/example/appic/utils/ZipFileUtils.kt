package com.example.appic.utils

import android.content.Context
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ZipFileUtils {
    private const val TAG = "ZipFileUtils"

    @Throws(IOException::class)
    fun copyFile(src: File?, dst: File?) {
        FileInputStream(src).use { `in` ->
            FileOutputStream(dst).use { out ->
                val buf = ByteArray(8192)
                var len: Int
                while ((`in`.read(buf).also { len = it }) > 0) out.write(buf, 0, len)
            }
        }
    }

    @Throws(IOException::class)
    fun copyFolder(src: File, dst: File) {
        if (!dst.exists()) dst.mkdirs()
        val files = src.listFiles()
        if (files == null) return
        for (f in files) {
            if (f.isDirectory()) copyFolder(f, File(dst, f.getName()))
            else copyFile(f, File(dst, f.getName()))
        }
    }

    fun deleteFolder(folder: File?) {
        if (folder == null) return
        if (folder.isDirectory()) {
            val files = folder.listFiles()
            if (files != null) for (f in files) deleteFolder(f)
        }
        folder.delete()
    }

    @Throws(IOException::class)
    fun zipFolder(folder: File, parentPath: String?, zos: ZipOutputStream) {
        val files = folder.listFiles()
        if (files == null) return
        for (file in files) {
            val entryName = parentPath + file.getName()
            if (file.isDirectory()) {
                zos.putNextEntry(ZipEntry(entryName + "/"))
                zos.closeEntry()
                zipFolder(file, entryName + "/", zos)
            } else {
                zos.putNextEntry(ZipEntry(entryName))
                FileInputStream(file).use { fis ->
                    val buf = ByteArray(8192)
                    var len: Int
                    while ((fis.read(buf).also { len = it }) > 0) zos.write(buf, 0, len)
                }
                zos.closeEntry()
            }
        }
    }

    fun findFileByName(dir: File?, fileName: String?): File? {
        if (dir == null || !dir.exists()) return null
        val files = dir.listFiles()
        if (files == null) return null
        for (f in files) {
            if (f.isDirectory()) {
                val found = findFileByName(f, fileName)
                if (found != null) return found
            } else if (f.getName() == fileName) return f
        }
        return null
    }

    fun generateUniqueFileName(dir: File?, originalName: String): String {
        var name = originalName
        var base: String? = originalName
        var ext = ""
        val dot = originalName.lastIndexOf('.')
        if (dot > 0) {
            base = originalName.substring(0, dot)
            ext = originalName.substring(dot)
        }
        var counter = 1
        while (File(dir, name).exists()) {
            name = base + "_" + counter + ext
            counter++
        }
        return name
    }

    fun sanitizeFileName(name: String?): String {
        if (name == null) return "unknown"
        return name.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
    }

    fun getRelativePathFromMediaDir(context: Context, mediaFile: File): String {
        var mediaDir = context.getExternalFilesDir("media")
        if (mediaDir == null) mediaDir = File(context.getFilesDir(), "media")
        val absolutePath = mediaFile.getAbsolutePath()
        val mediaDirPath = mediaDir.getAbsolutePath()
        val prefix = if (mediaDirPath.endsWith(File.separator))
            mediaDirPath
        else
            mediaDirPath + File.separator
        if (absolutePath.startsWith(prefix)) return absolutePath.substring(prefix.length)
        return mediaFile.getName()
    }
}