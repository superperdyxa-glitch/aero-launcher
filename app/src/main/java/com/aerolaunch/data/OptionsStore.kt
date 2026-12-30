package com.aerolaunch.data

import java.io.File

/**
 * Работа с options.txt (настройки игры Minecraft).
 * Формат: `ключ:значение` в каждой строке.
 */
object OptionsStore {

    /** Ключи, которые лаунчер редактирует удобными полями. */
    val TYPED_KEYS = listOf(
        "renderDistance",
        "simulationDistance",
        "fov",
        "maxFps",
        "mipmapLevels",
        "graphics",
        "particles",
        "guiScale",
        "entityDistanceScaling",
        "ao",
        "useVsync"
    )

    fun file(gameDir: String): File = File(File(gameDir), "options.txt")

    fun read(gameDir: String): LinkedHashMap<String, String> {
        val file = file(gameDir)
        if (!file.isFile) return linkedMapOf()
        return file.readLines()
            .mapNotNull { line ->
                val index = line.indexOf(':')
                if (index <= 0) null else line.substring(0, index) to line.substring(index + 1)
            }
            .toMap(LinkedHashMap())
    }

    fun write(gameDir: String, options: Map<String, String>) {
        val file = file(gameDir)
        file.parentFile?.mkdirs()
        file.writeText(
            options.entries.joinToString("\n") { "${it.key}:${it.value}" } + "\n"
        )
    }

    /** «Сырой» текст для ручного редактирования. */
    fun rawText(options: Map<String, String>): String =
        options.entries.joinToString("\n") { "${it.key}:${it.value}" }

    fun parseRaw(text: String): LinkedHashMap<String, String> =
        text.lines()
            .mapNotNull { line ->
                val trimmed = line.trim()
                val index = trimmed.indexOf(':')
                if (index <= 0) null else trimmed.substring(0, index) to trimmed.substring(index + 1)
            }
            .toMap(LinkedHashMap())
}
