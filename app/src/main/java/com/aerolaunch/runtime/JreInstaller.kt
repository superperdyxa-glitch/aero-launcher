package com.aerolaunch.runtime

import android.content.Context
import com.aerolaunch.L10n
import com.aerolaunch.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Загрузка и установка Java-рантайма из архива (tar.xz / tar.gz / tgz / zip / tar).
 * В архиве ищется каталог с bin/java — так устроены сборки OpenJDK для Android.
 */
class JreInstaller(private val context: Context) {

    suspend fun install(url: String, onProgress: (Long, Long) -> Unit) = withContext(Dispatchers.IO) {
        val archive = File(context.cacheDir, "jre-download.bin")
        try {
            download(url, archive, onProgress)

            val manager = JreManager(context)
            manager.unlockPermissions()
            if (manager.jreRoot.exists()) manager.jreRoot.deleteRecursively()

            val staging = File(context.cacheDir, "jre-extract")
            staging.deleteRecursively()
            staging.mkdirs()

            Archives.extract(archive, staging)

            val root = Archives.findJavaRoot(staging)
                ?: throw IllegalStateException(L10n.t(R.string.diag_not_java))

            manager.jreRoot.parentFile?.mkdirs()
            if (!root.renameTo(manager.jreRoot)) {
                root.copyRecursively(manager.jreRoot, overwrite = true)
            }
            staging.deleteRecursively()
            manager.lockPermissions()
        } finally {
            archive.delete()
        }
    }

    private fun download(urlStr: String, dest: File, onProgress: (Long, Long) -> Unit) {
        val connection = URL(urlStr).openConnection() as HttpURLConnection
        connection.connectTimeout = 20_000
        connection.readTimeout = 60_000
        connection.instanceFollowRedirects = true
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) {
                throw IOException(L10n.t(R.string.diag_http_error, connection.responseCode))
            }
            val total = connection.contentLengthLong.let { if (it > 0) it else -1L }
            var done = 0L
            connection.inputStream.use { input ->
                FileOutputStream(dest).use { out ->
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
        } finally {
            connection.disconnect()
        }
    }
}

