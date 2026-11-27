package com.example.appic.utils.publish

import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Собирает настоящий .docx (OOXML) без сторонних библиотек.
 * Фотографии кладутся внутрь файла в word/media.
 */
object DocxBuilder {

    private const val EMU_PER_TWIP = 635L

    fun build(
        content: PublishContent,
        images: MutableList<PreparedImage>,
        format: PageFormat,
        out: File
    ) {
        val story = format == PageFormat.STORY
        val pageWtw = if (story) 8100 else 11906
        val pageHtw = if (story) 14400 else 16838
        val marginTw = if (story) 480 else 1134
        val usableTw = pageWtw - 2 * marginTw
        val cellGapTw = 120
        val colTw = if (story) usableTw else (usableTw - cellGapTw) / 2

        val jpeg = ArrayList<ByteArray>()
        val body = StringBuilder()

        body.append(paragraph(content.title, center = true, bold = true,
            sizeHalfPt = if (story) 34 else 40, afterTw = 240))

        if (content.body.isNotEmpty()) {
            for (p in content.body.split("\n")) {
                if (p.isBlank()) continue
                body.append(paragraph(p, sizeHalfPt = 22, afterTw = 120))
            }
        }

        for (b in content.blocks) {
            body.append("<w:p><w:pPr><w:spacing w:after=\"60\"/></w:pPr>")
            if (b.label != null) {
                body.append(run(b.label + ": ", bold = true, sizeHalfPt = 22))
            }
            body.append(run(b.text, bold = false, sizeHalfPt = 22))
            body.append("</w:p>")
        }

        if (images.isNotEmpty()) {
            body.append("<w:p><w:pPr><w:spacing w:after=\"120\"/></w:pPr></w:p>")
            if (story) {
                for (img in images) {
                    val bytes = PublishImages.toJpeg(img)
                    jpeg.add(bytes)
                    val id = jpeg.size
                    val wEmu = colTw * EMU_PER_TWIP
                    val hEmu = heightEmu(img, wEmu)
                    body.append("<w:p><w:pPr><w:spacing w:after=\"160\"/>")
                    body.append("<w:jc w:val=\"center\"/></w:pPr>")
                    body.append(drawing(id, wEmu, hEmu)).append("</w:p>")
                }
            } else {
                var i = 0
                while (i < images.size) {
                    body.append("<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/>")
                    body.append("<w:tblBorders>")
                    for (s in listOf("top", "left", "bottom", "right", "insideH", "insideV")) {
                        body.append("<w:").append(s).append(" w:val=\"none\" w:sz=\"0\"/>")
                    }
                    body.append("</w:tblBorders><w:tblCellMar>")
                    body.append("<w:top w:w=\"60\" w:type=\"dxa\"/>")
                    body.append("<w:left w:w=\"60\" w:type=\"dxa\"/>")
                    body.append("<w:bottom w:w=\"60\" w:type=\"dxa\"/>")
                    body.append("<w:right w:w=\"60\" w:type=\"dxa\"/>")
                    body.append("</w:tblCellMar></w:tblPr><w:tblGrid>")
                    body.append("<w:gridCol w:w=\"").append(colTw).append("\"/>")
                    body.append("<w:gridCol w:w=\"").append(colTw).append("\"/>")
                    body.append("</w:tblGrid><w:tr>")

                    for (k in 0..1) {
                        val idx = i + k
                        body.append("<w:tc><w:tcPr><w:tcW w:w=\"")
                            .append(colTw).append("\" w:type=\"dxa\"/></w:tcPr>")
                        if (idx < images.size) {
                            val img = images[idx]
                            jpeg.add(PublishImages.toJpeg(img))
                            val id = jpeg.size
                            val wEmu = (colTw - 120) * EMU_PER_TWIP
                            val hEmu = heightEmu(img, wEmu)
                            body.append("<w:p><w:pPr><w:spacing w:after=\"160\"/>")
                            body.append("<w:jc w:val=\"center\"/></w:pPr>")
                            body.append(drawing(id, wEmu, hEmu)).append("</w:p>")
                        } else {
                            body.append("<w:p/>")
                        }
                        body.append("</w:tc>")
                    }
                    body.append("</w:tr></w:tbl>")
                    body.append("<w:p><w:pPr><w:spacing w:after=\"0\"/></w:pPr></w:p>")
                    i += 2
                }
            }
        }

        body.append("<w:sectPr><w:pgSz w:w=\"").append(pageWtw)
            .append("\" w:h=\"").append(pageHtw).append("\"/>")
        body.append("<w:pgMar w:top=\"").append(marginTw)
            .append("\" w:right=\"").append(marginTw)
            .append("\" w:bottom=\"").append(marginTw)
            .append("\" w:left=\"").append(marginTw)
            .append("\" w:header=\"0\" w:footer=\"0\" w:gutter=\"0\"/></w:sectPr>")

        val documentXml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<w:document" +
            " xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"" +
            " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"" +
            " xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\"" +
            " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"" +
            " xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\">" +
            "<w:body>" + body + "</w:body></w:document>"

        ZipOutputStream(FileOutputStream(out)).use { zip ->
            put(zip, "[Content_Types].xml", contentTypes())
            put(zip, "_rels/.rels", rootRels())
            put(zip, "word/document.xml", documentXml)
            put(zip, "word/styles.xml", stylesXml())
            put(zip, "word/_rels/document.xml.rels", documentRels(jpeg.size))
            for (i in jpeg.indices) {
                zip.putNextEntry(ZipEntry("word/media/image${i + 1}.jpeg"))
                zip.write(jpeg[i])
                zip.closeEntry()
            }
        }
    }

    private fun heightEmu(img: PreparedImage, wEmu: Long): Long {
        if (img.width <= 0) return wEmu
        return wEmu * img.height.toLong() / img.width.toLong()
    }

    private fun put(zip: ZipOutputStream, name: String, text: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(text.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun paragraph(
        text: String,
        center: Boolean = false,
        bold: Boolean = false,
        sizeHalfPt: Int = 22,
        afterTw: Int = 120
    ): String {
        val sb = StringBuilder("<w:p><w:pPr><w:spacing w:after=\"").append(afterTw).append("\"/>")
        if (center) sb.append("<w:jc w:val=\"center\"/>")
        sb.append("</w:pPr>").append(run(text, bold, sizeHalfPt)).append("</w:p>")
        return sb.toString()
    }

    private fun run(text: String, bold: Boolean, sizeHalfPt: Int): String {
        val sb = StringBuilder("<w:r><w:rPr>")
        if (bold) sb.append("<w:b/>")
        sb.append("<w:sz w:val=\"").append(sizeHalfPt).append("\"/>")
        sb.append("<w:szCs w:val=\"").append(sizeHalfPt).append("\"/></w:rPr>")
        sb.append("<w:t xml:space=\"preserve\">").append(esc(text)).append("</w:t></w:r>")
        return sb.toString()
    }

    private fun drawing(id: Int, cx: Long, cy: Long): String =
        "<w:r><w:drawing><wp:inline distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\">" +
        "<wp:extent cx=\"$cx\" cy=\"$cy\"/><wp:effectExtent l=\"0\" t=\"0\" r=\"0\" b=\"0\"/>" +
        "<wp:docPr id=\"$id\" name=\"Фото $id\"/>" +
        "<wp:cNvGraphicFramePr><a:graphicFrameLocks noChangeAspect=\"1\"/></wp:cNvGraphicFramePr>" +
        "<a:graphic><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/picture\">" +
        "<pic:pic><pic:nvPicPr><pic:cNvPr id=\"$id\" name=\"image$id.jpeg\"/><pic:cNvPicPr/></pic:nvPicPr>" +
        "<pic:blipFill><a:blip r:embed=\"rIdImg$id\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>" +
        "<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"$cx\" cy=\"$cy\"/></a:xfrm>" +
        "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr></pic:pic>" +
        "</a:graphicData></a:graphic></wp:inline></w:drawing></w:r>"

    private fun contentTypes(): String =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
        "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
        "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
        "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
        "<Default Extension=\"jpeg\" ContentType=\"image/jpeg\"/>" +
        "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
        "<Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/>" +
        "</Types>"

    private fun rootRels(): String =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>" +
        "</Relationships>"

    private fun documentRels(imageCount: Int): String {
        val sb = StringBuilder(
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rIdStyles\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>"
        )
        for (i in 1..imageCount) {
            sb.append("<Relationship Id=\"rIdImg$i\" ")
            sb.append("Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" ")
            sb.append("Target=\"media/image$i.jpeg\"/>")
        }
        sb.append("</Relationships>")
        return sb.toString()
    }

    private fun stylesXml(): String =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
        "<w:styles xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">" +
        "<w:docDefaults><w:rPrDefault><w:rPr>" +
        "<w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\" w:cs=\"Calibri\"/>" +
        "<w:sz w:val=\"22\"/><w:szCs w:val=\"22\"/>" +
        "<w:lang w:val=\"ru-RU\"/></w:rPr></w:rPrDefault>" +
        "<w:pPrDefault><w:pPr><w:spacing w:after=\"120\" w:line=\"276\" w:lineRule=\"auto\"/></w:pPr></w:pPrDefault>" +
        "</w:docDefaults>" +
        "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\">" +
        "<w:name w:val=\"Normal\"/></w:style></w:styles>"

    private fun esc(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}