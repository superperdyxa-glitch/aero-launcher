package com.aerolaunch.data

/**
 * Готовые наборы параметров: память/сборщик мусора и переменные окружения
 * для трансляции OpenGL.
 */
object Presets {

    /** Базовые аргументы JVM: размер кучи + сборщик мусора. */
    fun jvmArgs(preset: Preset, maxRamMb: Int): List<String> {
        val heap = when (preset) {
            // Для тяжёлой сборки Xms = Xmx: меньше пауз на расширение кучи.
            Preset.AERONAUTICS -> listOf("-Xms${maxRamMb}M", "-Xmx${maxRamMb}M")
            else -> listOf("-Xms512M", "-Xmx${maxRamMb}M")
        }
        return heap + gcArgs(preset)
    }

    private fun gcArgs(preset: Preset): List<String> = when (preset) {

        Preset.BALANCED -> listOf(
            "-XX:+UseG1GC",
            "-XX:+ParallelRefProcEnabled",
            "-XX:MaxGCPauseMillis=200",
            "-XX:G1ReservePercent=20",
            "-XX:SurvivorRatio=32",
            "-XX:MaxTenuringThreshold=1",
            "-XX:+DisableExplicitGC"
        )

        // Флаги Aikar — де-факто стандарт для тяжёлых сборок Minecraft.
        Preset.AERONAUTICS -> listOf(
            "-XX:+UseG1GC",
            "-XX:+ParallelRefProcEnabled",
            "-XX:MaxGCPauseMillis=200",
            "-XX:+UnlockExperimentalVMOptions",
            "-XX:+DisableExplicitGC",
            "-XX:+AlwaysPreTouch",
            "-XX:G1NewSizePercent=30",
            "-XX:G1MaxNewSizePercent=40",
            "-XX:G1HeapRegionSize=8M",
            "-XX:G1ReservePercent=20",
            "-XX:G1HeapWastePercent=5",
            "-XX:G1MixedGCCountTarget=4",
            "-XX:InitiatingHeapOccupancyPercent=15",
            "-XX:G1MixedGCLiveThresholdPercent=90",
            "-XX:G1RSetUpdatingPauseTimePercent=5",
            "-XX:SurvivorRatio=32",
            "-XX:MaxTenuringThreshold=1",
            "-Dusing.aikars.flags=https://mcflags.emc.gs",
            "-Daikars.new.flags=true",
            "-Dfml.earlyprogresswindow=false"
        )

        Preset.LOWEND -> listOf(
            "-XX:+UseSerialGC",
            "-XX:MaxGCPauseMillis=100",
            "-XX:+DisableExplicitGC"
        )
    }

    /** Переменные окружения для слоя OpenGL. */
    fun rendererEnv(renderer: Renderer): Map<String, String> = when (renderer) {

        Renderer.GL4ES -> mapOf(
            "LIBGL_ES" to "2",
            "LIBGL_NOINTRO" to "1",
            "LIBGL_NOERROR" to "1"
        )

        Renderer.ZINK -> mapOf(
            "GALLIUM_DRIVER" to "zink",
            "MESA_GL_VERSION_OVERRIDE" to "4.6",
            "MESA_GLSL_VERSION_OVERRIDE" to "460",
            "ZINK_DESCRIPTORS" to "lazy",
            "TU_DEBUG" to "noconform"
        )

        Renderer.VIRGL -> mapOf(
            "GALLIUM_DRIVER" to "virgl"
        )
    }
}
