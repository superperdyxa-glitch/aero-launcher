package com.aerolaunch.bridge

import android.view.Surface

/**
 * Kotlin-обёртка над нативным мостом (libaerobridge.so).
 *
 * Пока рантайм с пропатченным AWT не подключён, [isAvailable] будет true
 * (библиотека собирается из исходников), но [startVm] не нарисует картинку:
 * нужен рантайм, который рисует в ANativeWindow из aero_bridge_window().
 * Подробности — docs/BRIDGE.md.
 */
object NativeBridge {

    @Volatile
    private var loaded = false

    val isAvailable: Boolean
        get() = try {
            ensureLoaded()
            true
        } catch (_: Throwable) {
            false
        }

    private fun ensureLoaded() {
        if (!loaded) {
            System.loadLibrary("aerobridge")
            loaded = true
        }
    }

    /** Грузит libjvm.so игрового рантайма (путь к файлу). */
    fun loadJvm(libPath: String): Boolean = try {
        ensureLoaded()
        nativeLoadJvm(libPath)
    } catch (_: Throwable) {
        false
    }

    /**
     * Создаёт JVM внутри процесса и вызывает main().
     * @return 0 — main() завершился; отрицательное — ошибка (см. логи, тег AeroBridge).
     */
    fun startVm(javaArgs: List<String>, mainClass: String, mainArgs: List<String>): Int = try {
        ensureLoaded()
        nativeStartVM(javaArgs.toTypedArray(), mainClass, mainArgs.toTypedArray())
    } catch (_: Throwable) {
        -100
    }

    /** Передаёт Surface из SurfaceView в рантайм. */
    fun setSurface(surface: Surface?) {
        runCatching {
            ensureLoaded()
            nativeSetSurface(surface)
        }
    }

    /** Устанавливает переменную окружения процесса (нужно для рантайма). */
    fun setEnv(key: String, value: String) {
        runCatching {
            ensureLoaded()
            nativeSetEnv(key, value)
        }
    }

    fun sendKey(keyCode: Int, down: Boolean) {
        runCatching {
            ensureLoaded()
            nativeSendKey(keyCode, down)
        }
    }

    fun sendTouch(pointerId: Int, x: Float, y: Float, down: Boolean) {
        runCatching {
            ensureLoaded()
            nativeSendTouch(pointerId, x, y, down)
        }
    }

    /** Дельта мыши — для камеры (перетаскивание пальцем по экрану). */
    fun sendMouseDelta(dx: Float, dy: Float) {
        runCatching {
            ensureLoaded()
            nativeSendMouseDelta(dx, dy)
        }
    }

    fun stop() {
        runCatching {
            ensureLoaded()
            nativeStop()
        }
    }

    // ------------------------------------------------------------- JNI

    private external fun nativeLoadJvm(libPath: String): Boolean

    private external fun nativeStartVM(
        javaArgs: Array<String>,
        mainClass: String,
        mainArgs: Array<String>
    ): Int

    private external fun nativeSetSurface(surface: Surface?)

    private external fun nativeSetEnv(key: String, value: String)

    private external fun nativeSendKey(keyCode: Int, down: Boolean)

    private external fun nativeSendTouch(pointerId: Int, x: Float, y: Float, down: Boolean)

    private external fun nativeSendMouseDelta(dx: Float, dy: Float)

    private external fun nativeStop()
}
