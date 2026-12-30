package com.aerolaunch.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.aerolaunch.LauncherViewModel
import com.aerolaunch.R
import com.aerolaunch.data.OptionsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Редактор options.txt: графика, дальность прорисовки, FPS и прочие настройки
 * игры — без её запуска.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OptionsEditorScreen(
    viewModel: LauncherViewModel,
    gameDir: String,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var options by remember { mutableStateOf(linkedMapOf<String, String>()) }
    var rawText by remember { mutableStateOf("") }
    var rawMode by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }

    LaunchedEffect(gameDir) {
        val loaded = withContext(Dispatchers.IO) { OptionsStore.read(gameDir) }
        options = loaded
        rawText = OptionsStore.rawText(loaded)
    }

    fun update(key: String, value: String) {
        options = LinkedHashMap(options).apply { put(key, value) }
        saved = false
    }

    fun intOf(key: String, default: Int): Int = options[key]?.toIntOrNull() ?: default

    fun floatOf(key: String, default: Float): Float = options[key]?.toFloatOrNull() ?: default

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.options_title)) },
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
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                if (rawMode) {
                                    OptionsStore.write(gameDir, OptionsStore.parseRaw(rawText))
                                } else {
                                    OptionsStore.write(gameDir, options)
                                }
                            }
                            saved = true
                        }
                    }) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = stringResource(R.string.options_save)
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 32.dp)
        ) {
            item {
                SectionCard(stringResource(R.string.options_file), stringResource(R.string.options_file_sub, gameDir)) {
                    Text(
                        stringResource(
                            if (saved) R.string.options_saved else R.string.options_unsaved
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (saved) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { rawMode = !rawMode }) {
                        Text(
                            stringResource(
                                if (rawMode) R.string.options_raw_back else R.string.options_raw_toggle
                            )
                        )
                    }
                }
            }

            if (rawMode) {
                item {
                    SectionCard(
                        "options.txt",
                        stringResource(R.string.options_raw_sub)
                    ) {
                        OutlinedTextField(
                            value = rawText,
                            onValueChange = {
                                rawText = it
                                saved = false
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(420.dp),
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace
                            )
                        )
                    }
                }
            } else {
                // ------------------------------------------------ графика
                item {
                    SectionCard(stringResource(R.string.options_graphics)) {
                        SliderRow(
                            stringResource(R.string.options_render_distance),
                            intOf("renderDistance", 8),
                            2..32
                        ) {
                            update("renderDistance", it.toString())
                        }
                        SliderRow(
                            stringResource(R.string.options_sim_distance),
                            intOf("simulationDistance", 8),
                            2..32
                        ) {
                            update("simulationDistance", it.toString())
                        }
                        SliderRow(
                            stringResource(R.string.options_fov),
                            intOf("fov", 70),
                            30..110
                        ) {
                            update("fov", it.toString())
                        }
                        SliderRow(
                            stringResource(R.string.options_mipmap),
                            intOf("mipmapLevels", 4),
                            0..4
                        ) {
                            update("mipmapLevels", it.toString())
                        }
                        DropdownRow(
                            label = stringResource(R.string.options_graphics_quality),
                            value = options["graphics"] ?: "fancy",
                            options = listOf("fast", "fancy", "fabulous"),
                            onSelect = { update("graphics", it) }
                        )
                        DropdownRow(
                            label = stringResource(R.string.options_particles),
                            value = options["particles"] ?: "all",
                            options = listOf("all", "decreased", "minimal"),
                            onSelect = { update("particles", it) }
                        )
                    }
                }

                // ------------------------------------------------ производительность
                item {
                    SectionCard(
                        stringResource(R.string.options_perf),
                        stringResource(R.string.options_perf_sub)
                    ) {
                        SliderRow(
                            stringResource(R.string.options_max_fps),
                            intOf("maxFps", 120),
                            30..260
                        ) { update("maxFps", it.toString()) }
                        SliderRow(
                            stringResource(R.string.options_gui_scale),
                            intOf("guiScale", 2),
                            0..4
                        ) { update("guiScale", it.toString()) }
                        SliderRow(
                            stringResource(R.string.options_entity_dist),
                            (floatOf("entityDistanceScaling", 1f) * 10).toInt(),
                            5..20
                        ) { update("entityDistanceScaling", (it / 10f).toString()) }
                        ToggleRow(stringResource(R.string.options_vsync), options["useVsync"] == "true") {
                            update("useVsync", it.toString())
                        }
                        ToggleRow(stringResource(R.string.options_ao), options["ao"] == "true") {
                            update("ao", it.toString())
                        }
                        Hint(stringResource(R.string.options_recommend_hint))
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = {
                            update("renderDistance", "5")
                            update("simulationDistance", "5")
                            update("mipmapLevels", "0")
                            update("particles", "minimal")
                            update("maxFps", "60")
                            update("entityDistanceScaling", "0.5")
                        }) { Text(stringResource(R.string.options_preset_aero)) }
                    }
                }

                item {
                    Button(
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    OptionsStore.write(gameDir, options)
                                }
                                saved = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.options_save)) }
                }
            }
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit
) {
    Column(Modifier.padding(vertical = 2.dp)) {
        Text("$label: $value", style = MaterialTheme.typography.bodyMedium)
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat()
        )
    }
}

@Composable
private fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange)
    }
}

@Composable
private fun DropdownRow(
    label: String,
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit
) {
    DropdownField(
        label = label,
        value = value,
        options = options,
        labelOf = { it },
        onSelect = onSelect
    )
}
