package com.example.appic.utils.publish

import android.util.Base64
import java.io.File
import java.io.FileOutputStream

object HtmlBuilder {

    fun build(
        content: PublishContent,
        images: MutableList<PreparedImage>,
        format: PageFormat,
        out: File
    ) {
        val story = format == PageFormat.STORY
        val sb = StringBuilder()

        sb.append("<!DOCTYPE html>\n<html lang=\"ru\">\n<head>\n")
        sb.append("<meta charset=\"utf-8\">\n")
        sb.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
        sb.append("<title>").append(esc(content.title)).append("</title>\n<style>\n")

        if (story) {
            sb.append("@page { size: 405pt 720pt; margin: 14pt; }\n")
            sb.append("body{font-family:-apple-system,Roboto,Arial,sans-serif;")
            sb.append("line-height:1.6;color:#1a1a1a;background:#fff;")
            sb.append("max-width:420px;margin:0 auto;padding:16px 14px 40px;}\n")
            sb.append("h1{font-size:22px;font-weight:700;text-align:center;margin:0 0 16px;}\n")
            sb.append(".photos{display:grid;grid-template-columns:1fr;gap:10px;margin-top:18px;}\n")
        } else {
            sb.append("@page { size: A4; margin: 18mm; }\n")
            sb.append("body{font-family:-apple-system,Roboto,Arial,sans-serif;")
            sb.append("line-height:1.65;color:#1a1a1a;background:#fff;")
            sb.append("max-width:800px;margin:0 auto;padding:24px 20px 56px;}\n")
            sb.append("h1{font-size:28px;font-weight:700;text-align:center;margin:0 0 22px;}\n")
            sb.append(".photos{display:grid;grid-template-columns:1fr 1fr;gap:14px;margin-top:22px;}\n")
        }
        sb.append("p{margin:0 0 12px;white-space:pre-wrap;}\n")
        sb.append(".fields{margin-top:18px;}\n")
        sb.append(".field{margin:0 0 7px;}\n")
        sb.append(".label{font-weight:700;}\n")
        sb.append(".photos img{width:100%;height:auto;display:block;border-radius:6px;}\n")
        sb.append(".photo{break-inside:avoid;page-break-inside:avoid;}\n")
        sb.append("</style>\n</head>\n<body>\n")

        sb.append("<h1>").append(esc(content.title)).append("</h1>\n")
        if (content.body.isNotEmpty()) {
            sb.append("<p>").append(esc(content.body)).append("</p>\n")
        }
        if (content.blocks.isNotEmpty()) {
            sb.append("<div class=\"fields\">\n")
            for (b in content.blocks) {
                sb.append("<div class=\"field\">")
                if (b.label != null) {
                    sb.append("<span class=\"label\">").append(esc(b.label)).append(": </span>")
                }
                sb.append(esc(b.text)).append("</div>\n")
            }
            sb.append("</div>\n")
        }
        if (images.isNotEmpty()) {
            sb.append("<div class=\"photos\">\n")
            for (img in images) {
                val b64 = Base64.encodeToString(PublishImages.toJpeg(img), Base64.NO_WRAP)
                sb.append("<div class=\"photo\"><img alt=\"Фото\" src=\"data:image/jpeg;base64,")
                    .append(b64).append("\"></div>\n")
            }
            sb.append("</div>\n")
        }
        sb.append("</body>\n</html>\n")

        FileOutputStream(out).use { it.write(sb.toString().toByteArray(Charsets.UTF_8)) }
    }

    private fun esc(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}