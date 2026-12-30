package com.aerolaunch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.aerolaunch.LauncherViewModel
import com.aerolaunch.R

/**
 * Редактор раскладки сенсорного управления: блоки джойстика и кнопок
 * перетаскиваются по экрану, позиции сохраняются в настройках.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlEditorScreen(
    viewModel: LauncherViewModel,
    onBack: () -> Unit
) {
    var layout by remember {
        mutableStateOf(ControlLayout.fromJson(viewModel.settings.value.controlLayout))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.controls_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.Default.ArrowBack,
                            contentDescription = stringResource(R.string.nav_back)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        viewModel.updateSettings(
                            viewModel.settings.value.copy(controlLayout = layout.serialize())
                        )
                        onBack()
                    }) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = stringResource(R.string.controls_save)
                        )
                    }
                }
            )
        }
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color(0xFF0B1220))
        ) {
            Text(
                stringResource(R.string.controls_hint),
                color = Color.White.copy(alpha = 0.75f),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(12.dp)
            )

            DraggableChip(
                label = stringResource(R.string.controls_joystick),
                x = layout.joystickX,
                y = layout.joystickY,
                onMove = { nx, ny -> layout = layout.copy(joystickX = nx, joystickY = ny) }
            )
            DraggableChip(
                label = stringResource(R.string.controls_buttons),
                x = layout.actionX,
                y = layout.actionY,
                onMove = { nx, ny -> layout = layout.copy(actionX = nx, actionY = ny) }
            )
            DraggableChip(
                label = stringResource(R.string.controls_top),
                x = layout.topX,
                y = layout.topY,
                onMove = { nx, ny -> layout = layout.copy(topX = nx, topY = ny) }
            )

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = { layout = ControlLayout.DEFAULT }) {
                    Text(stringResource(R.string.controls_reset))
                }
                Spacer(Modifier.width(12.dp))
                Button(onClick = {
                    viewModel.updateSettings(
                        viewModel.settings.value.copy(controlLayout = layout.serialize())
                    )
                    onBack()
                }) { Text(stringResource(R.string.controls_save)) }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxWithConstraintsScope.DraggableChip(
    label: String,
    x: Float,
    y: Float,
    onMove: (Float, Float) -> Unit
) {
    Box(
        modifier = Modifier
            .offset { IntOffset((maxWidth.toPx() * x).toInt(), (maxHeight.toPx() * y).toInt()) }
            .size(width = 128.dp, height = 76.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF6EE7A8).copy(alpha = 0.35f))
            .pointerInput(label) {
                detectDragGestures { change, drag ->
                    val nx = (x + drag.x / maxWidth.toPx()).coerceIn(0f, 0.85f)
                    val ny = (y + drag.y / maxHeight.toPx()).coerceIn(0f, 0.88f)
                    onMove(nx, ny)
                    change.consume()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}
