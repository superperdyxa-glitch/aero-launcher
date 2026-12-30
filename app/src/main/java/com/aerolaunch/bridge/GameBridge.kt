package com.aerolaunch.bridge

import android.view.Surface

/**
 * Контракт графического моста — единственное место, где лаунчер «общается»
 * с игровым рантаймом по графике.
 *
 * Зачем это нужно: Android не имеет ни X11, ни десктопного OpenGL. Чтобы игра
 * (LWJGL/GLFW) вывела картинку, её рантайм должен рисовать в [Surface] нашего
 * SurfaceView, а тач-кнопки оверлея — превращаться в клавиши GLFW.
 *
 * Реализация приходит вместе с игровым рантаймом (пропатченный AWT/LWJGL, как в
 * PojavLauncher / Fold Craft Launcher). Подробности, план переноса и требования —
 * в docs/BRIDGE.md.
 */
interface GameBridge {

    /** SurfaceView готова: можно начинать рендер. */
    fun onSurfaceCreated(surface: Surface)

    /** Размеры поверхности изменились (поворот экрана, ресайз). */
    fun onSurfaceChanged(width: Int, height: Int)

    /** Поверхность уничтожена: рендер надо остановить. */
    fun onSurfaceDestroyed()

    /** Клавиша (коды GLFW/Android KeyCode). true — обработано рантаймом. */
    fun sendKey(keyCode: Int, down: Boolean): Boolean

    /** Касание: координаты в пикселях поверхности. */
    fun sendTouch(pointerId: Int, x: Float, y: Float, down: Boolean): Boolean

    /** Движение мыши (камера): дельта в пикселях. */
    fun sendMouseMove(dx: Float, dy: Float): Boolean

    /** Завершение работы рантайма. */
    fun stop()
}

/**
 * Точка доступа к активному мосту: её заполняет игровой рантайм при запуске
 * и читает оверлей с сенсорными кнопками.
 */
object GameBridgeHolder {

    @Volatile
    var bridge: GameBridge? = null

    /** Коды клавиш, которые шлёт оверлей (совместимы с GLFW). */
    object Keys {
        const val FORWARD = 87   // W
        const val BACK = 83      // S
        const val LEFT = 65      // A
        const val RIGHT = 68     // D
        const val JUMP = 32      // Space
        const val SNEAK = 340    // Left Shift
        const val SPRINT = 341   // Left Control
        const val INVENTORY = 69 // E
        const val DROP = 81      // Q
        const val ESCAPE = 256
        const val F5 = 294
        const val F3 = 292
        const val F1 = 290
        const val TAB = 258
    }
}
