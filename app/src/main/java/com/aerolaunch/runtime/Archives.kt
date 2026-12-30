package com.aerolaunch.runtime

import com.aerolaunch.L10n
import com.aerolaunch.R
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipFile

/** Распаковка архивов (zip / tar / tar.gz / tgz / tar.xz) с защитой от path traversal. */
object Archives {

    fun extract(archive: File, dest: File) {
        val magic = ByteArray(4)
        archive.inputStream().use { it.read(magic) }

        val isZip = magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte()
        if (isZip) {
            extractZip(archive, dest)
            return
        }

        val isXz = magic[0] == 0xFD.toByte() && magic[1] == 0x37.toByte()
        val isGz = magic[0] == 0x1F.toByte() && magic[1] == 0x8B.toByte()

        val raw = BufferedInputStream(archive.inputStream())
        val decompressor = when {
            isXz -> XZCompressorInputStream(raw)
            isGz -> GzipCompressorInputStream(raw)
            else -> raw
        }

        TarArchiveInputStream(decompressor).use { tar ->
            while (true) {
                val entry = tar.nextEntry ?: break
                val out = safeFile(dest, entry.name)
                if (entry.isDirectory) {
                    out.mkdirs()
                    continue
                }
                out.parentFile?.mkdirs()
                FileOutputStream(out).use { tar.copyTo(it) }
                if ((entry.mode and 0b001_001_001) != 0) out.setExecutable(true, false)
            }
        }
    }

    fun extractZip(archive: File, dest: File) {
        ZipFile(archive).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                val out = safeFile(dest, entry.name)
                if (entry.isDirectory) {
                    out.mkdirs()
                    continue
                }
                out.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input ->
                    FileOutputStream(out).use { input.copyTo(it) }
                }
                out.setExecutable(true, false)
            }
        }
    }

    /** Защита от записи «вне коробки» (path traversal). */
    fun safeFile(dest: File, name: String): File {
        val file = File(dest, name)
        val destPath = dest.canonicalPath
        if (file.canonicalPath != destPath && !file.canonicalPath.startsWith(destPath + File.separator)) {
            throw IOException(L10n.t(R.string.diag_unsafe_entry, name))
        }
        return file
    }

    /** Ищет каталог, в котором лежит bin/java. */
    fun findJavaRoot(dir: File): File? {
        if (File(dir, "bin/java").isFile) return dir
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) findJavaRoot(child)?.let { return it }
        }
        return null
    }
}
