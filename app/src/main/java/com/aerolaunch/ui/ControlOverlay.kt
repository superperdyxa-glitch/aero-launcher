package com.aerolaunch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.aerolaunch.R
import com.aerolaunch.bridge.GameBridgeHolder
import kotlin.math.roundToInt

/**
 * Сенсорное управление поверх игрового окна: джойстик (W/A/S/D), кнопки действий
 * и перетаскивание пальцем по экрану для камеры.
 *
 * [preset] — набор кнопок: "minimal", "minecraft", "full".
 * [lookSensitivity] — множитель скорости камеры.
 *
 * Все события уходят в [onKey] / [onLook] — в игровом режиме их получает мост
 * (GameBridge), который прокидывает их в рантайм игры.
 */
@Composable
fun ControlOverlay(
    opacity: Float,
    scale: Float,
    preset: String = "minecraft",
    lookSensitivity: Float = 1f,
    layout: ControlLayout = ControlLayout(),
    onKey: (Int, Boolean) -> Unit,
    onLook: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val keys = GameBridgeHolder.Keys

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // ---- камера: перетаскивание пальцем по свободному экрану
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(lookSensitivity) {
                    detectDragGestures(
                        onDrag = { change, dragAmount ->
                            onLook(dragAmount.x * lookSensitivity, dragAmount.y * lookSensitivity)
                            change.consume()
                        }
                    )
                }
        )

        // ---- джойстик
        Joystick(
            size = (132 * scale).dp,
            alpha = opacity,
            onKeysChanged = { pressed ->
                listOf(keys.FORWARD, keys.BACK, keys.LEFT, keys.RIGHT).forEach { code ->
                    onKey(code, pressed.contains(code))
                }
            },
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset {
                    IntOffset(
                        (maxWidth.toPx() * layout.joystickX).toInt(),
                        (maxHeight.toPx() * layout.joystickY).toInt()
                    )
                }
        )

        // ---- кнопки действий (зависят от раскладки)
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset {
                    IntOffset(
                        (maxWidth.toPx() * layout.actionX).toInt(),
                        (maxHeight.toPx() * layout.actionY).toInt()
                    )
                },
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (preset != "minimal") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RoundButton("E", keys.INVENTORY, onKey, (56 * scale).dp, opacity)
                    RoundButton("Q", keys.DROP, onKey, (56 * scale).dp, opacity)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RoundButton(
                        stringResource(R.string.controls_btn_sprint),
                        keys.SPRINT,
                        onKey,
                        (56 * scale).dp,
                        opacity
                    )
                    RoundButton(
                        stringResource(R.string.controls_btn_sneak),
                        keys.SNEAK,
                        onKey,
                        (56 * scale).dp,
                        opacity
                    )
                    RoundButton(
                        stringResource(R.string.controls_btn_jump),
                        keys.JUMP,
                        onKey,
                        (84 * scale).dp,
                        opacity
                    )
                }
            } else {
                RoundButton(
                    stringResource(R.string.controls_btn_jump),
                    keys.JUMP,
                    onKey,
                    (84 * scale).dp,
                    opacity
                )
            }
        }

        // ---- верхние кнопки
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset {
                    IntOffset(
                        (maxWidth.toPx() * layout.topX).toInt(),
                        (maxHeight.toPx() * layout.topY).toInt()
                    )
                },
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (preset == "full") {
                RoundButton("Tab", keys.TAB, onKey, (48 * scale).dp, opacity)
                RoundButton("F3", keys.F3, onKey, (48 * scale).dp, opacity)
            }
            RoundButton("F5", keys.F5, onKey, (48 * scale).dp, opacity)
            RoundButton("ESC", keys.ESCAPE, onKey, (48 * scale).dp, opacity)
        }
    }
}

@Composable
private fun RoundButton(
    label: String,
    code: Int,
    onKey: (Int, Boolean) -> Unit,
    diameter: androidx.compose.ui.unit.Dp,
    alpha: Float
) {
    Box(
        modifier = Modifier
            .size(diameter)
            .graphicsLayer(alpha = alpha)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.30f))
            .pointerInput(code) {
                detectTapGestures(
                    onPress = {
                        onKey(code, true)
                        tryAwaitRelease()
                        onKey(code, false)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun Joystick(
    size: androidx.compose.ui.unit.Dp,
    alpha: Float,
    onKeysChanged: (Set<Int>) -> Unit,
    modifier: Modifier = Modifier
) {
    val keys = GameBridgeHolder.Keys
    val sizePx = with(LocalDensity.current) { size.toPx() }
    val radius = sizePx / 2f

    var knob by remember { mutableStateOf(Offset.Zero) }
    var pressed by remember { mutableStateOf(setOf<Int>()) }

    fun applyOffset(offset: Offset) {
        val delta = offset - Offset(radius, radius)
        val distance = delta.getDistance()
        knob = if (distance > radius) delta * (radius / distance) else delta

        val nx = knob.x / radius
        val ny = knob.y / radius
        val newKeys = buildSet {
            if (ny < -0.35f) add(keys.FORWARD)
            if (ny > 0.35f) add(keys.BACK)
            if (nx < -0.35f) add(keys.LEFT)
            if (nx > 0.35f) add(keys.RIGHT)
        }
        if (newKeys != pressed) {
            pressed = newKeys
            onKeysChanged(newKeys)
        }
    }

    fun reset() {
        knob = Offset.Zero
        if (pressed.isNotEmpty()) {
            pressed = emptySet()
            onKeysChanged(emptySet())
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer(alpha = alpha)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .pointerInput(sizePx) {
                detectDragGestures(
                    onDragStart = { offset -> applyOffset(offset) },
                    onDragEnd = { reset() },
                    onDragCancel = { reset() },
                    onDrag = { change, _ ->
                        applyOffset(change.position)
                        change.consume()
                    }
                )
            }
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .offset { IntOffset(knob.x.roundToInt(), knob.y.roundToInt()) }
                .size(size / 3f)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.45f))
        )
    }
}

/** Небольшая подпись над управлением (пояснение для первого запуска). */
@Composable
fun ControlHint() {
    Column(Modifier.padding(12.dp)) {
        Text(
            stringResource(R.string.controls_hint_1),
            color = Color.White.copy(alpha = 0.7f),
            style = MaterialTheme.typography.labelSmall
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.controls_hint_2),
            color = Color.White.copy(alpha = 0.7f),
            style = MaterialTheme.typography.labelSmall
        )
    }
}
