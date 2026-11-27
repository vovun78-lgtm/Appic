package com.example.appic.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import androidx.appcompat.app.AppCompatActivity
import java.io.IOException

object ExportImportHelper {
    const val IMPORT_MODE_MERGE: Int = 0
    const val IMPORT_MODE_REPLACE: Int = 1

    fun exportData(activity: AppCompatActivity?, launcher: ActivityResultLauncher<Intent?>) {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.type = "application/zip"
        intent.putExtra(Intent.EXTRA_TITLE, "App_Backup.zip")
        launcher.launch(intent)
    }

    fun exportMachineToUri(activity: AppCompatActivity?, launcher: ActivityResultLauncher<Intent?>, machineId: Int, machineName: String?) {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.type = "application/zip"
        val safeName = "Machine_${ZipFileUtils.sanitizeFileName(machineName)}_${System.currentTimeMillis()}.zip"
        intent.putExtra(Intent.EXTRA_TITLE, safeName)
        launcher.launch(intent)
    }

    fun exportMachineGroupToUri(activity: AppCompatActivity?, launcher: ActivityResultLauncher<Intent?>, machineGroupId: Int, groupName: String?) {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.type = "application/zip"
        val safeName = "MachineGroup_${ZipFileUtils.sanitizeFileName(groupName)}_${System.currentTimeMillis()}.zip"
        intent.putExtra(Intent.EXTRA_TITLE, safeName)
        launcher.launch(intent)
    }

    fun exportGroupToUri(activity: AppCompatActivity?, launcher: ActivityResultLauncher<Intent?>, groupId: Int, groupName: String?) {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.type = "application/zip"
        val safeName = "Group_${ZipFileUtils.sanitizeFileName(groupName)}_${System.currentTimeMillis()}.zip"
        intent.putExtra(Intent.EXTRA_TITLE, safeName)
        launcher.launch(intent)
    }

    fun exportFieldToUri(activity: AppCompatActivity?, launcher: ActivityResultLauncher<Intent?>, fieldId: Int, fieldTitle: String?) {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.type = "application/zip"
        val safeName = "Field_${ZipFileUtils.sanitizeFileName(fieldTitle)}_${System.currentTimeMillis()}.zip"
        intent.putExtra(Intent.EXTRA_TITLE, safeName)
        launcher.launch(intent)
    }

    fun importData(activity: AppCompatActivity?, launcher: ActivityResultLauncher<Intent?>) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.type = "application/zip"
        launcher.launch(intent)
    }

    fun performExport(c: Context?, uri: Uri?): Boolean {
        return ExportManager.performExport(c!!, uri!!)
    }

    fun performExportFiltered(c: Context?, uri: Uri?, s: Long?, e: Long?): Boolean {
        return ExportManager.performExportFiltered(c!!, uri!!, s, e)
    }

    fun performExportMachineToUri(c: Context?, uri: Uri?, id: Int): Boolean {
        return ExportManager.performExportMachineToUri(c!!, uri!!, id)
    }

    fun performExportMachineGroupToUri(c: Context?, uri: Uri?, id: Int): Boolean {
        return ExportManager.performExportMachineGroupToUri(c!!, uri!!, id)
    }

    fun performExportGroupToUri(c: Context?, uri: Uri?, id: Int): Boolean {
        return ExportManager.performExportGroupToUri(c!!, uri!!, id)
    }

    fun performExportFieldToUri(c: Context?, uri: Uri?, id: Int): Boolean {
        return ExportManager.performExportFieldToUri(c!!, uri!!, id)
    }

    @Throws(IOException::class)
    fun exportToTempFileWithName(c: Context?, s: Long?, e: Long?, n: String): Uri {
        return ExportManager.exportToTempFileWithName(c!!, s, e, n)
    }

    @Throws(IOException::class)
    fun exportMachineToTempFile(c: Context?, id: Int, n: String?): Uri {
        return ExportManager.exportMachineToTempFile(c!!, id, n)
    }

    @Throws(IOException::class)
    fun exportMachineGroupToTempFile(c: Context?, id: Int, n: String?): Uri {
        return ExportManager.exportMachineGroupToTempFile(c!!, id, n)
    }

    @Throws(IOException::class)
    fun exportGroupToTempFile(c: Context?, id: Int, n: String?): Uri {
        return ExportManager.exportGroupToTempFile(c!!, id, n)
    }

    @Throws(IOException::class)
    fun exportFieldToTempFile(c: Context?, id: Int, n: String?): Uri {
        return ExportManager.exportFieldToTempFile(c!!, id, n)
    }

    fun cleanupTempShareFile(uri: Uri?) {
        ExportManager.cleanupTempShareFile(uri)
    }

    fun performImport(c: Context?, uri: Uri?, l: ImportProgressListener?, mode: Int): Boolean {
        return ImportManager.performImport(c!!, uri!!, l, mode)
    }

    interface ImportProgressListener : ImportManager.ImportProgressListener
}