package com.aerolaunch.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.aerolaunch.InstallState
import com.aerolaunch.LauncherViewModel
import com.aerolaunch.R

private val AeroColors = darkColorScheme(
    primary = Color(0xFF6EE7A8),
    onPrimary = Color(0xFF04150C),
    primaryContainer = Color(0xFF123324),
    onPrimaryContainer = Color(0xFFB7F5D2),
    secondary = Color(0xFF8FD4FF),
    background = Color(0xFF0B1220),
    onBackground = Color(0xFFE6EDF7),
    surface = Color(0xFF101A2B),
    onSurface = Color(0xFFE6EDF7),
    surfaceVariant = Color(0xFF17233A),
    onSurfaceVariant = Color(0xFFB8C4DA),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

private val AeroLightColors = lightColorScheme(
    primary = Color(0xFF1B7A4B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB7F5D2),
    onPrimaryContainer = Color(0xFF04150C),
    secondary = Color(0xFF1D6FA5),
    background = Color(0xFFF3F6FA),
    onBackground = Color(0xFF16202E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF16202E),
    surfaceVariant = Color(0xFFE7EDF5),
    onSurfaceVariant = Color(0xFF465266),
    error = Color(0xFFB3261E),
    onError = Color.White
)

@Composable
fun AeroTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) AeroColors else AeroLightColors,
        typography = Typography(),
        content = content
    )
}

/** Карточка-раздел с заголовком и подсказкой. */
@Composable
fun SectionCard(
    title: String,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

/** Простой выпадающий список (без экспериментальных API). */
@Composable
fun <T> DropdownField(
    label: String,
    value: T,
    options: List<T>,
    labelOf: @Composable (T) -> String,
    onSelect: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = { expanded = true },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("$label: ${labelOf(value)}")
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(labelOf(option)) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

/** Мелкая подсказка-пояснение. */
@Composable
fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** Панель фоновых задач: установка версий, сборок, модлоадеров и модов. */
@Composable
fun TaskPanel(viewModel: LauncherViewModel) {
    SectionCard(
        stringResource(R.string.task_title),
        stringResource(R.string.task_subtitle)
    ) {
        when (val state = viewModel.taskState.value) {
            is InstallState.Working -> {
                val progress = if (state.total > 0) {
                    state.done.toFloat() / state.total.toFloat()
                } else {
                    0f
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Hint(
                    if (state.total > 0) {
                        stringResource(R.string.task_progress, state.done, state.total)
                    } else {
                        stringResource(R.string.task_progress_done, state.done)
                    }
                )
            }

            is InstallState.Done -> Hint(state.message)
            is InstallState.Error -> Text(
                state.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )

            InstallState.Idle -> Hint(stringResource(R.string.task_idle))
        }

        if (viewModel.taskLog.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            viewModel.taskLog.takeLast(25).forEach { line ->
                Text(
                    line,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
