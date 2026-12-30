package com.aerolaunch.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.aerolaunch.InstallState
import com.aerolaunch.LauncherViewModel
import com.aerolaunch.R
import java.io.File

/**
 * Мастер первого запуска: Java → игровой рантайм → сборка → аккаунт.
 * Каждый шаг можно пропустить и вернуться к нему позже из Настроек.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupWizardScreen(
    viewModel: LauncherViewModel,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    var step by remember { mutableStateOf(0) }
    val stepTitles = listOf(
        stringResource(R.string.wizard_step_welcome),
        "Java",
        stringResource(R.string.wizard_step_runtime),
        stringResource(R.string.wizard_step_pack),
        stringResource(R.string.wizard_step_account),
        stringResource(R.string.wizard_step_done)
    )

    var jreUrl by remember { mutableStateOf(viewModel.settings.value.jreUrl) }
    var gameVersion by remember { mutableStateOf(viewModel.settings.value.defaultGameVersion) }
    var loader by remember { mutableStateOf("forge") }
    var offlineName by remember { mutableStateOf("") }
    var packUrl by remember { mutableStateOf("") }

    val gameDir = File(context.filesDir, "games/minecraft")

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.wizard_title)) })
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            LinearProgressIndicator(
                progress = { (step + 1f) / stepTitles.size },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(
                    R.string.wizard_step,
                    step + 1,
                    stepTitles.size,
                    stepTitles[step]
                ),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(12.dp))

            when (step) {
                // ------------------------------------------------ приветствие
                0 -> SectionCard(
                    stringResource(R.string.wizard_welcome_title),
                    stringResource(R.string.wizard_welcome_sub)
                ) {
                    Hint(stringResource(R.string.wizard_welcome_1))
                    Hint(stringResource(R.string.wizard_welcome_2))
                    Hint(stringResource(R.string.wizard_welcome_3))
                    Hint(stringResource(R.string.wizard_welcome_4))
                    Spacer(Modifier.height(10.dp))
                    Hint(stringResource(R.string.wizard_welcome_note))
                }

                // ------------------------------------------------ Java
                1 -> SectionCard(
                    stringResource(R.string.wizard_java_title),
                    stringResource(R.string.wizard_java_sub)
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
                    viewModel.jreVersion.value?.let { Hint(it) }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = jreUrl,
                        onValueChange = { jreUrl = it },
                        label = { Text(stringResource(R.string.settings_jre_url_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace
                        )
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { viewModel.installJre(jreUrl.trim()) },
                        enabled = jreUrl.isNotBlank() &&
                            viewModel.installState.value !is InstallState.Working
                    ) { Text(stringResource(R.string.settings_jre_install)) }

                    Spacer(Modifier.height(8.dp))
                    when (val state = viewModel.installState.value) {
                        is InstallState.Working -> Hint(
                            stringResource(
                                R.string.wizard_downloading,
                                state.done / 1024 / 1024
                            )
                        )

                        is InstallState.Done -> Hint(state.message)
                        is InstallState.Error -> Text(
                            state.message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )

                        InstallState.Idle -> Hint(stringResource(R.string.wizard_jre_idle_hint))
                    }
                }

                // ------------------------------------------------ игровой рантайм
                2 -> SectionCard(
                    stringResource(R.string.settings_runtime_title),
                    stringResource(R.string.wizard_runtime_sub)
                ) {
                    viewModel.runtimeReadiness().forEach { component ->
                        Hint(
                            stringResource(
                                if (component.present) R.string.wizard_status_ok
                                else R.string.wizard_status_missing,
                                stringResource(component.nameRes)
                            )
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Hint(stringResource(R.string.wizard_runtime_hint))
                    Hint(stringResource(R.string.wizard_runtime_skip))
                }

                // ------------------------------------------------ сборка
                3 -> SectionCard(
                    stringResource(R.string.wizard_pack_title),
                    stringResource(R.string.wizard_pack_sub)
                ) {
                    OutlinedTextField(
                        value = gameVersion,
                        onValueChange = { gameVersion = it },
                        label = { Text(stringResource(R.string.versions_game_version_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(10.dp))
                    DropdownField(
                        label = stringResource(R.string.wizard_loader_label),
                        value = loader,
                        options = listOf("forge", "fabric"),
                        labelOf = {
                            if (it == "forge") stringResource(R.string.wizard_loader_forge)
                            else stringResource(R.string.wizard_loader_fabric)
                        },
                        onSelect = { loader = it }
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.wizard_dir_label, gameDir.absolutePath),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            viewModel.updateSettings(
                                viewModel.settings.value.copy(defaultGameVersion = gameVersion.trim())
                            )
                            viewModel.quickSetup(gameVersion.trim(), loader, gameDir)
                        },
                        enabled = gameVersion.isNotBlank()
                    ) { Text(stringResource(R.string.wizard_install_all)) }
                    Hint(stringResource(R.string.wizard_install_all_hint))

                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = packUrl,
                        onValueChange = { packUrl = it },
                        label = { Text(stringResource(R.string.wizard_pack_url_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace
                        )
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.installPackFromUrl(packUrl.trim()) },
                        enabled = packUrl.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.wizard_pack_url_button)) }
                    Hint(stringResource(R.string.wizard_pack_url_hint))

                    Spacer(Modifier.height(10.dp))
                    TaskPanel(viewModel)
                }

                // ------------------------------------------------ аккаунт
                4 -> SectionCard(
                    stringResource(R.string.wizard_account_title),
                    stringResource(R.string.wizard_account_sub)
                ) {
                    OutlinedTextField(
                        value = offlineName,
                        onValueChange = { offlineName = it },
                        label = { Text(stringResource(R.string.wizard_account_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            viewModel.addOfflineAccount(offlineName)
                            offlineName = ""
                        },
                        enabled = offlineName.isNotBlank()
                    ) { Text(stringResource(R.string.wizard_account_add)) }
                    Spacer(Modifier.height(8.dp))
                    Hint(stringResource(R.string.wizard_account_ms_hint))
                }

                // ------------------------------------------------ готово
                else -> SectionCard(
                    stringResource(R.string.wizard_done_title),
                    stringResource(R.string.wizard_done_sub)
                ) {
                    Hint(stringResource(R.string.wizard_done_1))
                    Hint(stringResource(R.string.wizard_done_2))
                    Hint(stringResource(R.string.wizard_done_3))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.wizard_done_profiles, viewModel.profiles.size),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (step > 0) {
                    OutlinedButton(onClick = { step-- }) {
                        Text(stringResource(R.string.nav_back))
                    }
                }
                Spacer(Modifier.weight(1f))
                if (step < stepTitles.lastIndex) {
                    OutlinedButton(onClick = { step++ }) {
                        Text(stringResource(R.string.wizard_skip))
                    }
                    Button(onClick = { step++ }) {
                        Text(stringResource(R.string.wizard_next))
                    }
                } else {
                    Button(onClick = onDone) {
                        Text(stringResource(R.string.wizard_finish))
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
