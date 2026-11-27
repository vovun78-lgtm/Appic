package com.example.appic.utils.cloud

import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

class WebDavClient(
    baseUrl: String,
    private val login: String,
    private val password: String
) {

    class RemoteFile(val name: String, val size: Long, val modified: String?)

    private val root: String = baseUrl.trim().trimEnd('/')

    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(300, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private fun url(path: String): String {
        val p = path.trim('/')
        return if (p.isEmpty()) "$root/" else "$root/$p"
    }

    private fun auth(): String = Credentials.basic(login, password, Charsets.UTF_8)

    @Throws(IOException::class)
    fun testConnection(): Boolean {
        val req = Request.Builder()
            .url("$root/")
            .header("Authorization", auth())
            .header("Depth", "0")
            .method("PROPFIND", null)
            .build()
        http.newCall(req).execute().use { resp ->
            if (resp.code == 401 || resp.code == 403) {
                throw IOException("Неверный логин или пароль приложения")
            }
            if (!resp.isSuccessful) throw IOException("Сервер ответил: ${resp.code}")
            return true
        }
    }

    @Throws(IOException::class)
    fun ensureFolder(path: String) {
        val parts = path.trim('/').split('/').filter { it.isNotEmpty() }
        var current = ""
        for (part in parts) {
            current = if (current.isEmpty()) part else "$current/$part"
            val req = Request.Builder()
                .url(url(current) + "/")
                .header("Authorization", auth())
                .method("MKCOL", null)
                .build()
            http.newCall(req).execute().use { resp ->
                // 405 = папка уже существует, это нормально
                if (!resp.isSuccessful && resp.code != 405) {
                    throw IOException("Не удалось создать папку «$current» (${resp.code})")
                }
            }
        }
    }

    @Throws(IOException::class)
    fun upload(remotePath: String, file: File) {
        val body = file.asRequestBody("application/zip".toMediaType())
        val req = Request.Builder()
            .url(url(remotePath))
            .header("Authorization", auth())
            .put(body)
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Загрузка не удалась (${resp.code})")
        }
    }

    @Throws(IOException::class)
    fun uploadText(remotePath: String, text: String) {
        val body = text.toRequestBody("text/plain; charset=utf-8".toMediaType())
        val req = Request.Builder()
            .url(url(remotePath))
            .header("Authorization", auth())
            .put(body)
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Запись метки не удалась (${resp.code})")
        }
    }

    @Throws(IOException::class)
    fun downloadText(remotePath: String): String? {
        val req = Request.Builder()
            .url(url(remotePath))
            .header("Authorization", auth())
            .get()
            .build()
        http.newCall(req).execute().use { resp ->
            if (resp.code == 404) return null
            if (!resp.isSuccessful) throw IOException("Чтение метки не удалось (${resp.code})")
            return resp.body?.string()
        }
    }

    @Throws(IOException::class)
    fun download(remotePath: String, dest: File, onProgress: ((Int) -> Unit)?) {
        val req = Request.Builder()
            .url(url(remotePath))
            .header("Authorization", auth())
            .get()
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Скачивание не удалось (${resp.code})")
            val body = resp.body ?: throw IOException("Пустой ответ сервера")
            val total = body.contentLength()
            body.byteStream().use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(8192)
                    var sum = 0L
                    var last = -1
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        sum += read
                        if (total > 0 && onProgress != null) {
                            val p = ((sum * 100) / total).toInt().coerceIn(0, 100)
                            if (p != last) {
                                last = p
                                onProgress(p)
                            }
                        }
                    }
                }
            }
        }
    }

    @Throws(IOException::class)
    fun list(folder: String): List<RemoteFile> {
        val req = Request.Builder()
            .url(url(folder) + "/")
            .header("Authorization", auth())
            .header("Depth", "1")
            .method("PROPFIND", null)
            .build()
        http.newCall(req).execute().use { resp ->
            if (resp.code == 404) return emptyList()
            if (!resp.isSuccessful) throw IOException("Список файлов недоступен (${resp.code})")
            val xml = resp.body?.string() ?: return emptyList()
            return parse(xml)
        }
    }

    @Throws(IOException::class)
    fun delete(remotePath: String) {
        val req = Request.Builder()
            .url(url(remotePath))
            .header("Authorization", auth())
            .delete()
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 404) {
                throw IOException("Удаление не удалось (${resp.code})")
            }
        }
    }

    private fun parse(xml: String): List<RemoteFile> {
        val out = mutableListOf<RemoteFile>()
        for (m in RESPONSE_RE.findAll(xml)) {
            val block = m.groupValues[1]
            val href = HREF_RE.find(block)?.groupValues?.get(1)?.trim() ?: continue
            if (href.endsWith("/")) continue
            val raw = href.substringAfterLast('/')
            val name = try {
                URLDecoder.decode(raw, "UTF-8")
            } catch (e: Exception) {
                raw
            }
            if (name.isEmpty()) continue
            val size = LEN_RE.find(block)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            val mod = MOD_RE.find(block)?.groupValues?.get(1)?.trim()
            out.add(RemoteFile(name, size, mod))
        }
        return out
    }

    companion object {
        private val RESPONSE_RE =
            Regex("<(?:\\w+:)?response[^>]*>([\\s\\S]*?)</(?:\\w+:)?response>")
        private val HREF_RE =
            Regex("<(?:\\w+:)?href[^>]*>([\\s\\S]*?)</(?:\\w+:)?href>")
        private val LEN_RE =
            Regex("<(?:\\w+:)?getcontentlength[^>]*>(\\d+)</(?:\\w+:)?getcontentlength>")
        private val MOD_RE =
            Regex("<(?:\\w+:)?getlastmodified[^>]*>([\\s\\S]*?)</(?:\\w+:)?getlastmodified>")
    }
}