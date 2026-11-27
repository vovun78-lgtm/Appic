package com.example.appic.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MediaFileTypeTest {

    @Test
    fun mp4IsVideo() {
        assertTrue(MediaHelper.isVideoFile(File("clip.mp4")))
    }

    @Test
    fun uppercaseExtensionIsRecognized() {
        assertTrue(MediaHelper.isVideoFile(File("CLIP.MP4")))
    }

    @Test
    fun allVideoExtensionsAreRecognized() {
        assertTrue(MediaHelper.isVideoFile(File("a.3gp")))
        assertTrue(MediaHelper.isVideoFile(File("a.mov")))
        assertTrue(MediaHelper.isVideoFile(File("a.avi")))
    }

    @Test
    fun photoIsNotVideo() {
        assertFalse(MediaHelper.isVideoFile(File("photo.jpg")))
    }

    @Test
    fun pdfIsDocument() {
        assertTrue(MediaHelper.isDocumentFile(File("report.pdf")))
    }

    @Test
    fun wordAndTextAreDocuments() {
        assertTrue(MediaHelper.isDocumentFile(File("a.doc")))
        assertTrue(MediaHelper.isDocumentFile(File("a.docx")))
        assertTrue(MediaHelper.isDocumentFile(File("a.txt")))
    }

    @Test
    fun photosAreNotDocuments() {
        assertFalse(MediaHelper.isDocumentFile(File("a.jpg")))
        assertFalse(MediaHelper.isDocumentFile(File("a.jpeg")))
        assertFalse(MediaHelper.isDocumentFile(File("a.png")))
        assertFalse(MediaHelper.isDocumentFile(File("a.gif")))
        assertFalse(MediaHelper.isDocumentFile(File("a.webp")))
    }

    @Test
    fun videosAreNotDocuments() {
        assertFalse(MediaHelper.isDocumentFile(File("a.mp4")))
    }

    @Test
    fun nullIsNotDocument() {
        assertFalse(MediaHelper.isDocumentFile(null))
    }

    /**
     * ВНИМАНИЕ: это фиксация ТЕКУЩЕГО поведения, а не желаемого.
     * .mkv не входит в список видео → попадает в «Документы».
     * Если добавите поддержку mkv — тест напомнит обновить список.
     */
    @Test
    fun mkvCurrentlyTreatedAsDocument() {
        assertFalse(MediaHelper.isVideoFile(File("movie.mkv")))
        assertTrue(MediaHelper.isDocumentFile(File("movie.mkv")))
    }
}