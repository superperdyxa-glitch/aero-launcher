package com.aerolaunch.ui

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.aerolaunch.InstallState
import com.aerolaunch.LauncherViewModel
import com.aerolaunch.R
import com.aerolaunch.data.Renderer
import com.aerolaunch.widget.QuickLaunchWidget
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: LauncherViewModel,
    onBack: () -> Unit,
    onWizard: () -> Unit,
    onControls: () -> Unit
) {
    val context = LocalContext.current
    var url by remember { mutableStateOf(viewModel.settings.value.jreUrl) }
    val installState = viewModel.installState.value
    val pickRuntime =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) viewModel.installRuntimeFile(uri)
        }
    val pickProfile =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) viewModel.importProfile(uri)
        }
    val pickBackup =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) viewModel.restoreAll(uri)
        }
    val backupTitle = stringResource(R.string.settings_backup_chooser)
    val diagTitle = stringResource(R.string.settings_diag_chooser)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.Default.ArrowBack,
                            contentDescription = stringResource(R.string.nav_back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
        ) {
            // ------------------------------------------------ Мастер настройки
            SectionCard(
                stringResource(R.string.settings_wizard_title),
                stringResource(R.string.settings_wizard_sub)
            ) {
                Button(onClick = onWizard, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.settings_wizard_button))
                }
            }

            // ------------------------------------------------ Java-рантайм
            SectionCard(
                stringResource(R.string.settings_java_title),
                stringResource(R.string.settings_java_sub)
            ) {
                Text(
                    stringResource(
                        R.string.settings_java_status,
                        stringResource(
                            if (viewModel.jreInstalled.value) R.string.settings_java_installed
                            else R.string.settings_java_not_installed
                        )
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                viewModel.jreVersion.value?.let { version ->
                    Hint(version)
                }
                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.settings_jre_url_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )
                Spacer(Modifier.height(6.dp))
                Hint(stringResource(R.string.settings_jre_hint))
                Spacer(Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.installJre(url.trim()) },
                        enabled = url.isNotBlank() && installState !is InstallState.Working
                    ) { Text(stringResource(R.string.settings_jre_install)) }

                    OutlinedButton(onClick = { viewModel.recheckJre() }) {
                        Text(stringResource(R.string.settings_jre_refresh))
                    }
                }

                Spacer(Modifier.height(8.dp))
                when (val state = installState) {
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
                        Hint(
                            if (state.total > 0) {
                                stringResource(
                                    R.string.settings_downloaded_of,
                                    state.done / 1024 / 1024,
                                    state.total / 1024 / 1024
                                )
                            } else {
                                stringResource(
                                    R.string.settings_downloaded,
                                    state.done / 1024 / 1024
                                )
                            }
                        )
                    }

                    is InstallState.Done -> Hint(state.message)
                    is InstallState.Error -> Text(
                        state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )

                    InstallState.Idle -> Unit
                }
            }

            // ------------------------------------------------ Microsoft-вход
            SectionCard(
                stringResource(R.string.settings_ms_title),
                stringResource(R.string.settings_ms_sub)
            ) {
                var clientId by remember { mutableStateOf(viewModel.settings.value.clientId) }
                OutlinedTextField(
                    value = clientId,
                    onValueChange = {
                        clientId = it
                        viewModel.updateSettings(viewModel.settings.value.copy(clientId = it))
                    },
                    label = { Text(stringResource(R.string.settings_ms_client_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )
                Spacer(Modifier.height(8.dp))
                Hint(stringResource(R.string.settings_ms_hint))
                Spacer(Modifier.height(12.dp))

                var gameVersion by remember {
                    mutableStateOf(viewModel.settings.value.defaultGameVersion)
                }
                OutlinedTextField(
                    value = gameVersion,
                    onValueChange = {
                        gameVersion = it
                        viewModel.updateSettings(
                            viewModel.settings.value.copy(defaultGameVersion = it)
                        )
                    },
                    label = { Text(stringResource(R.string.settings_default_version_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }

            // ------------------------------------------------ CurseForge
            SectionCard(
                stringResource(R.string.settings_cf_title),
                stringResource(R.string.settings_cf_sub)
            ) {
                var curseKey by remember { mutableStateOf(viewModel.settings.value.curseforgeKey) }
                OutlinedTextField(
                    value = curseKey,
                    onValueChange = {
                        curseKey = it
                        viewModel.updateSettings(viewModel.settings.value.copy(curseforgeKey = it))
                    },
                    label = { Text(stringResource(R.string.settings_cf_key_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )
                Spacer(Modifier.height(8.dp))
                Hint(stringResource(R.string.settings_cf_hint))
            }

            // ------------------------------------------------ Рендерер по умолчанию
            SectionCard(
                stringResource(R.string.settings_renderer_title),
                stringResource(R.string.settings_renderer_sub)
            ) {
                DropdownField(
                    label = stringResource(R.string.settings_renderer_label),
                    value = viewModel.settings.value.defaultRenderer,
                    options = Renderer.entries.toList(),
                    labelOf = { stringResource(it.titleRes) },
                    onSelect = {
                        viewModel.updateSettings(viewModel.settings.value.copy(defaultRenderer = it))
                    }
                )
                Hint(stringResource(viewModel.settings.value.defaultRenderer.hintRes))
            }

            // ------------------------------------------------ Устройство
            SectionCard(
                stringResource(R.string.settings_device_title),
                stringResource(R.string.settings_device_sub)
            ) {
                val activityManager =
                    context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                val memoryInfo = ActivityManager.MemoryInfo().also { activityManager.getMemoryInfo(it) }
                val totalGb = memoryInfo.totalMem / 1073741824.0
                @Suppress("DEPRECATION")
                val glEs = activityManager.deviceConfigurationInfo.glEsVersion.toInt()
                val glEsText = "${glEs / 65536}.${glEs % 65536}"
                val abis = Build.SUPPORTED_ABIS.joinToString(", ")
                val arm64 = Build.SUPPORTED_ABIS.contains("arm64-v8a")

                CheckRow(
                    stringResource(R.string.settings_device_ram),
                    String.format(Locale.US, stringResource(R.string.settings_gb_format), totalGb),
                    totalGb >= 8
                )
                CheckRow(stringResource(R.string.settings_device_platform), abis, arm64)
                CheckRow("OpenGL ES", glEsText, glEs >= 0x00030002)
                CheckRow(
                    "Android",
                    "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                    Build.VERSION.SDK_INT >= 26
                )

                Spacer(Modifier.height(10.dp))
                val verdict = when {
                    totalGb >= 10 && arm64 && glEs >= 0x00030002 ->
                        stringResource(R.string.settings_device_verdict_good)

                    totalGb >= 6 && arm64 ->
                        stringResource(R.string.settings_device_verdict_mid)

                    else ->
                        stringResource(R.string.settings_device_verdict_bad)
                }
                Text(verdict, style = MaterialTheme.typography.bodyMedium)
            }

            // ------------------------------------------------ Графика
            SectionCard(stringResource(R.string.settings_graphics_title)) {
                Hint(stringResource(R.string.settings_graphics_1))
                Spacer(Modifier.height(6.dp))
                Hint(stringResource(R.string.settings_graphics_2))
                Hint(stringResource(R.string.settings_graphics_3))
                Hint(stringResource(R.string.settings_graphics_4))
                Hint(stringResource(R.string.settings_graphics_5))
                Spacer(Modifier.height(6.dp))
                Hint(stringResource(R.string.settings_graphics_6))

                val packageManager = context.packageManager
                val launchers = listOf(
                    "net.kdt.pojavlaunch" to R.string.settings_open_pojav,
                    "com.tungsten.fcl" to R.string.settings_open_fcl
                )
                launchers.forEach { (packageName, titleRes) ->
                    if (packageManager.getLaunchIntentForPackage(packageName) != null) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = {
                            packageManager.getLaunchIntentForPackage(packageName)
                                ?.let { context.startActivity(it) }
                        }) { Text(stringResource(titleRes)) }
                    }
                }
            }

            // ------------------------------------------------ Игровой рантайм
            SectionCard(
                stringResource(R.string.settings_runtime_title),
                stringResource(R.string.settings_runtime_sub)
            ) {
                viewModel.runtimeReadiness().forEach { component ->
                    CheckRow(
                        stringResource(component.nameRes),
                        stringResource(
                            if (component.present) R.string.settings_runtime_present
                            else R.string.settings_runtime_absent
                        ),
                        component.present
                    )
                    if (!component.present) {
                        Hint(
                            stringResource(
                                R.string.settings_runtime_need,
                                stringResource(component.hintRes)
                            )
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                var runtimeUrl by remember { mutableStateOf(viewModel.settings.value.jreUrl) }
                OutlinedTextField(
                    value = runtimeUrl,
                    onValueChange = { runtimeUrl = it },
                    label = { Text(stringResource(R.string.settings_runtime_url_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.installRuntimeUrl(runtimeUrl.trim()) },
                        enabled = runtimeUrl.isNotBlank()
                    ) { Text(stringResource(R.string.settings_runtime_download)) }
                    OutlinedButton(onClick = {
                        pickRuntime.launch(arrayOf("*/*"))
                    }) { Text(stringResource(R.string.settings_runtime_from_file)) }
                }
                Hint(stringResource(R.string.settings_runtime_hint))
            }

            // ------------------------------------------------ Виджет
            SectionCard(
                stringResource(R.string.settings_widget_title),
                stringResource(R.string.settings_widget_sub)
            ) {
                DropdownField(
                    label = stringResource(R.string.settings_widget_profile_label),
                    value = viewModel.settings.value.defaultProfileId,
                    options = listOf("") + viewModel.profiles.map { it.id },
                    labelOf = { id ->
                        viewModel.profile(id)?.name
                            ?: stringResource(R.string.settings_not_selected)
                    },
                    onSelect = {
                        viewModel.updateSettings(viewModel.settings.value.copy(defaultProfileId = it))
                        QuickLaunchWidget.requestUpdate(context)
                    }
                )
                Hint(stringResource(R.string.settings_widget_hint))
            }

            // ------------------------------------------------ Резервная копия
            SectionCard(
                stringResource(R.string.settings_backup_title),
                stringResource(R.string.settings_backup_sub)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "application/json"
                            putExtra(Intent.EXTRA_TEXT, viewModel.backupAll())
                        }
                        context.startActivity(
                            Intent.createChooser(send, backupTitle)
                        )
                    }) { Text(stringResource(R.string.settings_backup_save)) }

                    OutlinedButton(onClick = { pickBackup.launch(arrayOf("*/*")) }) {
                        Text(stringResource(R.string.settings_backup_restore))
                    }
                }
                Hint(stringResource(R.string.settings_backup_hint))
            }

            // ------------------------------------------------ Диагностика
            SectionCard(
                stringResource(R.string.settings_diag_title),
                stringResource(R.string.settings_diag_sub)
            ) {
                OutlinedButton(
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, viewModel.diagnostics())
                        }
                        context.startActivity(
                            Intent.createChooser(send, diagTitle)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.settings_diag_share)) }
            }

            // ------------------------------------------------ Сенсорное управление
            SectionCard(
                stringResource(R.string.settings_touch_title),
                stringResource(R.string.settings_touch_sub)
            ) {
                Text(
                    stringResource(
                        R.string.settings_opacity,
                        String.format(Locale.US, "%.2f", viewModel.settings.value.overlayOpacity)
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = viewModel.settings.value.overlayOpacity,
                    onValueChange = {
                        viewModel.updateSettings(
                            viewModel.settings.value.copy(overlayOpacity = it)
                        )
                    },
                    valueRange = 0.15f..1f
                )
                Text(
                    stringResource(
                        R.string.settings_scale,
                        String.format(Locale.US, "%.2f", viewModel.settings.value.overlayScale)
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = viewModel.settings.value.overlayScale,
                    onValueChange = {
                        viewModel.updateSettings(
                            viewModel.settings.value.copy(overlayScale = it)
                        )
                    },
                    valueRange = 0.7f..1.5f
                )
                Text(
                    stringResource(
                        R.string.settings_sensitivity,
                        String.format(
                            Locale.US,
                            "%.2f",
                            viewModel.settings.value.lookSensitivity
                        )
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = viewModel.settings.value.lookSensitivity,
                    onValueChange = {
                        viewModel.updateSettings(
                            viewModel.settings.value.copy(lookSensitivity = it)
                        )
                    },
                    valueRange = 0.3f..3f
                )
                DropdownField(
                    label = stringResource(R.string.settings_layout_label),
                    value = viewModel.settings.value.overlayPreset,
                    options = listOf("minimal", "minecraft", "full"),
                    labelOf = {
                        when (it) {
                            "minimal" -> stringResource(R.string.settings_layout_minimal)
                            "full" -> stringResource(R.string.settings_layout_full)
                            else -> stringResource(R.string.settings_layout_minecraft)
                        }
                    },
                    onSelect = {
                        viewModel.updateSettings(viewModel.settings.value.copy(overlayPreset = it))
                    }
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onControls, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.settings_layout_editor))
                }
                Hint(stringResource(R.string.settings_layout_editor_hint))
                Spacer(Modifier.height(6.dp))
                Hint(stringResource(R.string.settings_touch_hint))
            }

            // ------------------------------------------------ Вид
            SectionCard(
                stringResource(R.string.settings_appearance_title),
                stringResource(R.string.settings_appearance_sub)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.settings_dark_theme),
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = viewModel.settings.value.darkTheme,
                        onCheckedChange = {
                            viewModel.updateSettings(viewModel.settings.value.copy(darkTheme = it))
                        }
                    )
                }
            }

            // ------------------------------------------------ Профили
            SectionCard(
                stringResource(R.string.settings_profiles_title),
                stringResource(R.string.settings_profiles_sub)
            ) {
                OutlinedButton(
                    onClick = { pickProfile.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.settings_import_profile)) }
                Hint(stringResource(R.string.settings_export_hint))
            }

            // ------------------------------------------------ Папки
            SectionCard(
                stringResource(R.string.settings_folders_title),
                stringResource(R.string.settings_folders_sub)
            ) {
                PathRow(
                    stringResource(R.string.settings_folder_java),
                    viewModel.jreManager.jreRoot.absolutePath
                )
                PathRow(
                    stringResource(R.string.settings_folder_gl),
                    viewModel.jreManager.glLibDir.absolutePath
                )
                PathRow(
                    stringResource(R.string.settings_folder_natives),
                    viewModel.jreManager.nativesDir.absolutePath
                )
                PathRow(
                    stringResource(R.string.settings_folder_games),
                    File(context.filesDir, "games").absolutePath
                )
                PathRow(
                    stringResource(R.string.settings_folder_logs),
                    File(context.filesDir, "logs").absolutePath
                )
                PathRow(
                    stringResource(R.string.settings_folder_inbox),
                    File(context.filesDir, "inbox").absolutePath
                )
            }

            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun CheckRow(label: String, value: String, ok: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.weight(1f))
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
    }
}

@Composable
private fun PathRow(label: String, path: String) {
    Column(Modifier.padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(
            path,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
