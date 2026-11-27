package com.example.appic.utils

import android.util.Log
import java.io.File

object FileUtils {
    private const val TAG = "FileUtils"

    fun deleteFile(path: String?): Boolean {
        if (path == null) return false
        val file = File(path)
        if (file.exists()) {
            val deleted = file.delete()
            if (!deleted) {
                Log.e(TAG, "Failed to delete file: " + path)
            }
            return deleted
        }
        return false
    }
}