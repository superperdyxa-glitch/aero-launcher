package com.aerolaunch.ui

import org.json.JSONObject

/**
 * Позиции блоков сенсорного управления (доля ширины/высоты экрана, 0..1).
 * Хранится в настройках как JSON.
 */
data class ControlLayout(
    val joystickX: Float = 0.10f,
    val joystickY: Float = 0.62f,
    val actionX: Float = 0.72f,
    val actionY: Float = 0.58f,
    val topX: Float = 0.80f,
    val topY: Float = 0.04f
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("joystickX", joystickX.toDouble())
        put("joystickY", joystickY.toDouble())
        put("actionX", actionX.toDouble())
        put("actionY", actionY.toDouble())
        put("topX", topX.toDouble())
        put("topY", topY.toDouble())
    }

    fun serialize(): String = toJson().toString()

    companion object {

        val DEFAULT = ControlLayout()

        fun fromJson(raw: String): ControlLayout {
            if (raw.isBlank()) return DEFAULT
            return runCatching {
                val json = JSONObject(raw)
                ControlLayout(
                    joystickX = json.optDouble("joystickX", 0.10).toFloat(),
                    joystickY = json.optDouble("joystickY", 0.62).toFloat(),
                    actionX = json.optDouble("actionX", 0.72).toFloat(),
                    actionY = json.optDouble("actionY", 0.58).toFloat(),
                    topX = json.optDouble("topX", 0.80).toFloat(),
                    topY = json.optDouble("topY", 0.04).toFloat()
                )
            }.getOrDefault(DEFAULT)
        }
    }
}
