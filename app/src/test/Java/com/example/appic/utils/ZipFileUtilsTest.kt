package com.example.appic.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class ZipFileUtilsTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    // ---------- Имена файлов ----------

    @Test
    fun nullNameBecomesUnknown() {
        assertEquals("unknown", ZipFileUtils.sanitizeFileName(null))
    }

    @Test
    fun normalNameIsNotChanged() {
        assertEquals("Мой отчёт", ZipFileUtils.sanitizeFileName("Мой отчёт"))
    }

    @Test
    fun forbiddenCharactersAreReplaced() {
        assertEquals(
            "a_b_c_d_e_f_g_h_i_j",
            ZipFileUtils.sanitizeFileName("a/b\\c:d*e?f\"g<h>i|j")
        )
    }

    // ---------- Уникальные имена ----------

    @Test
    fun freeNameIsReturnedAsIs() {
        val dir = tempFolder.root
        assertEquals("photo.jpg", ZipFileUtils.generateUniqueFileName(dir, "photo.jpg"))
    }

    @Test
    fun takenNameGetsSuffix() {
        val dir = tempFolder.root
        File(dir, "photo.jpg").writeText("x")
        assertEquals("photo_1.jpg", ZipFileUtils.generateUniqueFileName(dir, "photo.jpg"))
    }

    @Test
    fun suffixIncrementsUntilFree() {
        val dir = tempFolder.root
        File(dir, "photo.jpg").writeText("x")
        File(dir, "photo_1.jpg").writeText("x")
        assertEquals("photo_2.jpg", ZipFileUtils.generateUniqueFileName(dir, "photo.jpg"))
    }

    @Test
    fun nameWithoutExtensionGetsSuffix() {
        val dir = tempFolder.root
        File(dir, "readme").writeText("x")
        assertEquals("readme_1", ZipFileUtils.generateUniqueFileName(dir, "readme"))
    }

    // ---------- Копирование / удаление ----------

    @Test
    fun copyFilePreservesContent() {
        val src = tempFolder.newFile("src.txt")
        src.writeText("Привет, Аппик!")
        val dst = File(tempFolder.root, "dst.txt")

        ZipFileUtils.copyFile(src, dst)

        assertTrue(dst.exists())
        assertEquals("Привет, Аппик!", dst.readText())
    }

    @Test
    fun deleteFolderRemovesNestedFiles() {
        val root = tempFolder.newFolder("backup")
        val media = File(root, "media").apply { mkdirs() }
        File(media, "a.jpg").writeText("x")
        File(root, "database.db").writeText("x")

        ZipFileUtils.deleteFolder(root)

        assertFalse(root.exists())
    }

    @Test
    fun findFileByNameSearchesNestedFolders() {
        val root = tempFolder.newFolder("media")
        val nested = File(root, "2024").apply { mkdirs() }
        val target = File(nested, "video.mp4").apply { writeText("x") }

        val found = ZipFileUtils.findFileByName(root, "video.mp4")

        assertNotNull(found)
        assertEquals(target.absolutePath, found!!.absolutePath)
    }

    @Test
    fun missingFileReturnsNull() {
        val root = tempFolder.newFolder("empty")
        assertNull(ZipFileUtils.findFileByName(root, "нет такого.txt"))
    }

    // ---------- Архив ----------

    @Test
    fun zipFolderCreatesAllEntries() {
        val backup = tempFolder.newFolder("backup")
        File(backup, "database.db").writeText("db")
        val media = File(backup, "media").apply { mkdirs() }
        File(media, "photo.jpg").writeText("img")

        val zip = File(tempFolder.root, "backup.zip")
        ZipOutputStream(zip.outputStream()).use { zos ->
            ZipFileUtils.zipFolder(backup, "", zos)
        }

        val names = mutableSetOf<String>()
        ZipFile(zip).use { zf ->
            val entries = zf.entries()
            while (entries.hasMoreElements()) names.add(entries.nextElement().name)
        }

        assertTrue(names.contains("database.db"))
        assertTrue(names.contains("media/"))
        assertTrue(names.contains("media/photo.jpg"))
    }

    @Test
    fun zippedFileContentIsReadable() {
        val backup = tempFolder.newFolder("backup2")
        File(backup, "database.db").writeText("содержимое базы")

        val zip = File(tempFolder.root, "backup2.zip")
        ZipOutputStream(zip.outputStream()).use { zos ->
            ZipFileUtils.zipFolder(backup, "", zos)
        }

        ZipFile(zip).use { zf ->
            val entry = zf.getEntry("database.db")
            assertNotNull(entry)
            val text = zf.getInputStream(entry).bufferedReader().readText()
            assertEquals("содержимое базы", text)
        }
    }
}