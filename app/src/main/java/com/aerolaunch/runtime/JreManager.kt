package com.aerolaunch.runtime

import android.content.Context
import java.io.File

/**
 * Работа с Java-рантаймом, лежащим в <filesDir>/jre.
 *
 * На Android нельзя исполнить файл, доступный приложению на запись (ограничение
 * W^X, Android 10+), поэтому после установки с файлов снимаются права на запись.
 */
class JreManager(private val context: Context) {

    /** Каталог с Java-рантаймом. */
    val jreRoot: File
        get() = File(context.filesDir, "jre")

    /** Исполняемый файл java. */
    val javaBin: File
        get() = File(jreRoot, "bin/java")

    /**
     * Сюда пользователь кладёт библиотеки слоя OpenGL (libGL, libgallium, zink, turnip).
     * Каталог попадает в LD_LIBRARY_PATH и LIBGL_DRIVERS_PATH.
     */
    val glLibDir: File
        get() = File(context.filesDir, "gl")

    /** Нативные библиотеки LWJGL и т.п. */
    val nativesDir: File
        get() = File(context.filesDir, "natives")

    fun isInstalled(): Boolean = javaBin.isFile

    /** Снимает права на запись (правило Android 10+) и выставляет exec. */
    fun lockPermissions() {
        if (!jreRoot.isDirectory) return
        jreRoot.walkBottomUp().forEach { file ->
            file.setExecutable(true, false)
            if (file.isFile) file.setWritable(false, false)
        }
    }

    /** Возвращает права на запись — нужно перед удалением/переустановкой. */
    fun unlockPermissions() {
        if (!jreRoot.isDirectory) return
        jreRoot.walkBottomUp().forEach { file ->
            file.setWritable(true, false)
            file.setExecutable(true, false)
        }
    }

    /** Одна строка вывода `java -version`. Вызывать из фонового потока. */
    fun javaVersionLine(): String? = runCatching {
        val process = ProcessBuilder(javaBin.absolutePath, "-version")
            .redirectErrorStream(true)
            .start()
        val line = process.inputStream.bufferedReader().readLines().firstOrNull()
        process.waitFor()
        line
    }.getOrNull()
}
