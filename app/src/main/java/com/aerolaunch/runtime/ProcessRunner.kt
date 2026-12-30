package com.aerolaunch.runtime

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * Запуск дочернего java-процесса: перехват stdout/stderr, дублирование вывода
 * в лог-файл, мягкая (SIGTERM) и принудительная остановка.
 */
class ProcessRunner {

    @Volatile
    private var process: Process? = null

    val isRunning: Boolean
        get() = process?.isAlive == true

    fun start(
        command: List<String>,
        workDir: File,
        env: Map<String, String>,
        logFile: File,
        onLine: (String) -> Unit,
        onExit: (Int) -> Unit
    ) {
        stop()
        workDir.mkdirs()
        logFile.parentFile?.mkdirs()

        val builder = ProcessBuilder(command)
        builder.directory(workDir)
        builder.redirectErrorStream(true)
        builder.environment().putAll(env)

        val started = builder.start()
        process = started

        Thread {
            var exitCode = -1
            try {
                BufferedReader(InputStreamReader(started.inputStream)).use { reader ->
                    BufferedWriter(FileWriter(logFile)).use { writer ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            writer.write(line)
                            writer.newLine()
                            writer.flush()
                            onLine(line)
                        }
                    }
                }
            } catch (_: Exception) {
                // Поток закрывается при остановке процесса — это нормально.
            }
            try {
                exitCode = started.waitFor()
            } catch (_: InterruptedException) {
            }
            onExit(exitCode)
        }.apply {
            isDaemon = true
            name = "aerolaunch-stream"
            start()
        }
    }

    /** Мягкая остановка; если процесс не завершился за 3 секунды — принудительная. */
    fun stop() {
        val current = process ?: return
        try {
            current.destroy()
            if (!current.waitFor(3, TimeUnit.SECONDS)) {
                current.destroyForcibly()
                current.waitFor(2, TimeUnit.SECONDS)
            }
        } catch (_: Exception) {
            runCatching { current.destroyForcibly() }
        }
        process = null
    }
}
