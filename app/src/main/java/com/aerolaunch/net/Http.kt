package com.aerolaunch.net

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Тонкая обёртка над HttpURLConnection: JSON, формы, скачивание файлов
 * с прогрессом. Без сторонних библиотек.
 */
object Http {

    const val USER_AGENT = "AeroLauncher/0.2 (Android; minecraft-launcher)"

    // ------------------------------------------------------------- чтение

    fun string(url: String, headers: Map<String, String> = emptyMap()): String =
        String(bytes(url, headers), Charsets.UTF_8)

    fun bytes(url: String, headers: Map<String, String> = emptyMap()): ByteArray {
        val connection = open(url)
        headers.forEach { (key, value) -> connection.setRequestProperty(key, value) }
        return readAll(connection)
    }

    fun json(url: String, headers: Map<String, String> = emptyMap()): JSONObject =
        JSONObject(string(url, headers))

    fun array(url: String, headers: Map<String, String> = emptyMap()): JSONArray =
        JSONArray(string(url, headers))

    // ------------------------------------------------------------- запись

    fun postForm(
        url: String,
        form: Map<String, String>,
        headers: Map<String, String> = emptyMap()
    ): JSONObject = JSONObject(
        postRaw(
            url,
            form.entries.joinToString("&") { "${encode(it.key)}=${encode(it.value)}" },
            "application/x-www-form-urlencoded",
            headers
        ).second
    )

    fun postJson(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap()
    ): JSONObject = JSONObject(postRaw(url, body, "application/json", headers).second)

    /** POST, который не бросает исключение на 4xx — нужен для OAuth-polling. */
    fun postRaw(
        url: String,
        body: String,
        contentType: String,
        headers: Map<String, String>
    ): Pair<Int, String> {
        val connection = open(url)
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", contentType)
            headers.forEach { (key, value) -> connection.setRequestProperty(key, value) }
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream: InputStream? =
                if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { String(it.readBytes(), Charsets.UTF_8) } ?: ""
            return code to text
        } finally {
            connection.disconnect()
        }
    }

    // ------------------------------------------------------------- файлы

    /** Скачивание файла с прогрессом (done, total; total = -1 если размер неизвестен). */
    fun download(url: String, dest: File, onProgress: (Long, Long) -> Unit = { _, _ -> }) {
        dest.parentFile?.mkdirs()
        val temp = File(dest.parentFile, dest.name + ".part")
        val connection = open(url)
        try {
            val total = connection.contentLengthLong.let { if (it > 0) it else -1L }
            var done = 0L
            connection.inputStream.use { input ->
                FileOutputStream(temp).use { out ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        done += read
                        onProgress(done, total)
                    }
                }
            }
            if (dest.exists()) dest.delete()
            if (!temp.renameTo(dest)) temp.copyTo(dest, overwrite = true)
        } finally {
            connection.disconnect()
            temp.delete()
        }
    }

    // ------------------------------------------------------------- общее

    private fun open(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 20_000
        connection.readTimeout = 60_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", USER_AGENT)
        connection.setRequestProperty("Accept", "*/*")
        return connection
    }

    private fun readAll(connection: HttpURLConnection): ByteArray {
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { it.readBytes() } ?: ByteArray(0)
            if (code !in 200..299) {
                throw IOException("HTTP $code: ${String(body, Charsets.UTF_8).take(300)}")
            }
            return body
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
