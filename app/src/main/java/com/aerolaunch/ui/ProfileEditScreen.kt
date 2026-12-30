package com.aerolaunch.ui

import android.content.Intent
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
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
import com.aerolaunch.LauncherViewModel
import com.aerolaunch.R
import com.aerolaunch.data.GameKind
import com.aerolaunch.data.Preset
import com.aerolaunch.data.Profile
import com.aerolaunch.data.Renderer
import com.aerolaunch.data.splitArgs

private enum class PickTarget { NONE, JAR, VERSION_JSON }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditScreen(
    viewModel: LauncherViewModel,
    profileId: String?,
    onBack: () -> Unit,
    onOptions: (String) -> Unit
) {
    val original = remember(profileId) { viewModel.profile(profileId) }
    val context = LocalContext.current
    val newProfileName = stringResource(R.string.edit_new_profile)
    val exportTitle = stringResource(R.string.edit_export)
    var draft by remember {
        mutableStateOf(
            original ?: Profile(
                name = newProfileName,
                kind = GameKind.JAR,
                renderer = viewModel.settings.value.defaultRenderer
            )
        )
    }

    // Текстовые поля, которые разбираются при сохранении.
    var jvmArgsText by remember { mutableStateOf(draft.jvmArgs.joinToString(" ")) }
    var programArgsText by remember { mutableStateOf(draft.programArgs.joinToString(" ")) }
    var envText by remember {
        mutableStateOf(draft.env.entries.joinToString("\n") { "${it.key}=${it.value}" })
    }

    var pickTarget by remember { mutableStateOf(PickTarget.NONE) }
    var checkResult by remember { mutableStateOf<List<String>?>(null) }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val path = runCatching { viewModel.importUri(uri) }.getOrNull()
            if (path != null) {
                draft = when (pickTarget) {
                    PickTarget.JAR -> draft.copy(jarPath = path)
                    PickTarget.VERSION_JSON -> draft.copy(versionJson = path)
                    PickTarget.NONE -> draft
                }
            }
        }
        pickTarget = PickTarget.NONE
    }

    fun save() {
        viewModel.updateProfile(
            draft.copy(
                jvmArgs = splitArgs(jvmArgsText),
                programArgs = splitArgs(programArgsText),
                env = parseEnv(envText)
            )
        )
        onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (original == null) R.string.edit_new_profile
                            else R.string.edit_profile_title
                        )
                    )
                },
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
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "application/json"
                            putExtra(Intent.EXTRA_TEXT, viewModel.exportProfile(draft))
                        }
                        context.startActivity(
                            Intent.createChooser(send, exportTitle)
                        )
                    }) {
                        Icon(
                            Icons.Default.Share,
                            contentDescription = stringResource(R.string.edit_export)
                        )
                    }
                    IconButton(onClick = { save() }) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = stringResource(R.string.edit_save)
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
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 12.dp, end = 12.dp, top = 4.dp, bottom = 48.dp
            ),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // ------------------------------------------------ Основное
            item {
                SectionCard(stringResource(R.string.edit_section_main)) {
                    OutlinedTextField(
                        value = draft.name,
                        onValueChange = { draft = draft.copy(name = it) },
                        label = { Text(stringResource(R.string.edit_name_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(10.dp))

                    DropdownField(
                        label = stringResource(R.string.edit_kind_label),
                        value = draft.kind,
                        options = GameKind.entries.toList(),
                        labelOf = { stringResource(it.titleRes) },
                        onSelect = { draft = draft.copy(kind = it) }
                    )
                    Spacer(Modifier.height(10.dp))

                    Text(stringResource(R.string.edit_ram, draft.maxRamMb))
                    Slider(
                        value = draft.maxRamMb.toFloat(),
                        onValueChange = { draft = draft.copy(maxRamMb = it.toInt()) },
                        valueRange = 512f..16384f,
                        steps = 31
                    )
                    Hint(stringResource(R.string.edit_ram_hint))
                    Spacer(Modifier.height(10.dp))

                    DropdownField(
                        label = stringResource(R.string.edit_preset_label),
                        value = draft.preset,
                        options = Preset.entries.toList(),
                        labelOf = { stringResource(it.titleRes) },
                        onSelect = { draft = draft.copy(preset = it) }
                    )
                    Hint(stringResource(draft.preset.hintRes))
                    Spacer(Modifier.height(10.dp))

                    DropdownField(
                        label = stringResource(R.string.edit_renderer_label),
                        value = draft.renderer,
                        options = Renderer.entries.toList(),
                        labelOf = { stringResource(it.titleRes) },
                        onSelect = { draft = draft.copy(renderer = it) }
                    )
                    Hint(stringResource(draft.renderer.hintRes))
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.edit_game_mode),
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = draft.gameMode,
                            onCheckedChange = { draft = draft.copy(gameMode = it) }
                        )
                    }
                    Hint(stringResource(R.string.edit_game_mode_hint))
                }
            }

            // ------------------------------------------------ Java-программа
            if (draft.kind == GameKind.JAR) {
                item {
                    SectionCard(
                        stringResource(R.string.edit_section_java),
                        stringResource(R.string.edit_section_java_sub)
                    ) {
                        OutlinedTextField(
                            value = draft.jarPath,
                            onValueChange = { draft = draft.copy(jarPath = it) },
                            label = { Text(stringResource(R.string.edit_jar_label)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                pickTarget = PickTarget.JAR
                                pickFile.launch(arrayOf("*/*"))
                            }) { Text(stringResource(R.string.edit_choose_file)) }
                        }
                        Spacer(Modifier.height(10.dp))

                        OutlinedTextField(
                            value = draft.mainClass,
                            onValueChange = { draft = draft.copy(mainClass = it) },
                            label = { Text(stringResource(R.string.edit_main_class_label)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                        )
                        Spacer(Modifier.height(10.dp))

                        OutlinedTextField(
                            value = draft.extraClasspath,
                            onValueChange = { draft = draft.copy(extraClasspath = it) },
                            label = { Text(stringResource(R.string.edit_extra_cp_label)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                        )
                    }
                }
            }

            // ------------------------------------------------ Minecraft
            if (draft.kind == GameKind.MINECRAFT) {
                item {
                    SectionCard(
                        stringResource(R.string.edit_section_mc),
                        stringResource(R.string.edit_section_mc_sub)
                    ) {
                        OutlinedTextField(
                            value = draft.versionJson,
                            onValueChange = { draft = draft.copy(versionJson = it) },
                            label = { Text(stringResource(R.string.edit_version_json_label)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = {
                            pickTarget = PickTarget.VERSION_JSON
                            pickFile.launch(arrayOf("*/*"))
                        }) { Text(stringResource(R.string.edit_choose_version_json)) }
                        Spacer(Modifier.height(10.dp))

                        OutlinedTextField(
                            value = draft.gameDir,
                            onValueChange = { draft = draft.copy(gameDir = it) },
                            label = { Text(stringResource(R.string.edit_game_dir_label)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                        )
                        Spacer(Modifier.height(10.dp))

                        OutlinedTextField(
                            value = draft.librariesDir,
                            onValueChange = { draft = draft.copy(librariesDir = it) },
                            label = { Text(stringResource(R.string.edit_libraries_label)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                        )
                        Spacer(Modifier.height(10.dp))

                        OutlinedTextField(
                            value = draft.assetsDir,
                            onValueChange = { draft = draft.copy(assetsDir = it) },
                            label = { Text(stringResource(R.string.edit_assets_label)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                        )
                        Spacer(Modifier.height(10.dp))

                        OutlinedTextField(
                            value = draft.nativesDir,
                            onValueChange = { draft = draft.copy(nativesDir = it) },
                            label = { Text(stringResource(R.string.edit_natives_label)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                        )
                        Hint(stringResource(R.string.edit_natives_hint))
                        Spacer(Modifier.height(10.dp))

                        OutlinedTextField(
                            value = draft.nativesClassifier,
                            onValueChange = { draft = draft.copy(nativesClassifier = it) },
                            label = { Text(stringResource(R.string.edit_natives_classifier_label)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                        )
                        Spacer(Modifier.height(10.dp))

                        DropdownField(
                            label = stringResource(R.string.edit_account_label),
                            value = draft.accountId,
                            options = listOf("") + viewModel.accounts.map { it.id },
                            labelOf = { id ->
                                viewModel.account(id)?.let {
                                    stringResource(
                                        R.string.edit_account_entry,
                                        it.name,
                                        stringResource(it.type.titleRes)
                                    )
                                } ?: stringResource(R.string.edit_account_offline)
                            },
                            onSelect = { draft = draft.copy(accountId = it) }
                        )
                        Hint(stringResource(R.string.edit_account_hint))
                        Spacer(Modifier.height(10.dp))

                        OutlinedTextField(
                            value = draft.username,
                            onValueChange = { draft = draft.copy(username = it) },
                            label = { Text(stringResource(R.string.edit_username_label)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { onOptions(draft.gameDir) },
                            enabled = draft.gameDir.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.edit_options_button)) }
                        Hint(stringResource(R.string.edit_options_hint))
                    }
                }
            }

            // ------------------------------------------------ Параметры
            item {
                SectionCard(
                    stringResource(R.string.edit_section_args),
                    stringResource(R.string.edit_section_args_sub)
                ) {
                    OutlinedTextField(
                        value = jvmArgsText,
                        onValueChange = { jvmArgsText = it },
                        label = { Text(stringResource(R.string.edit_jvm_args_label)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(90.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    )
                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = programArgsText,
                        onValueChange = { programArgsText = it },
                        label = { Text(stringResource(R.string.edit_program_args_label)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(90.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    )
                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = envText,
                        onValueChange = { envText = it },
                        label = { Text(stringResource(R.string.edit_env_label)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    )
                    Spacer(Modifier.height(14.dp))

                    Button(
                        onClick = { save() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.edit_save_button)) }

                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            checkResult = viewModel.checkProfile(
                                draft.copy(
                                    jvmArgs = splitArgs(jvmArgsText),
                                    programArgs = splitArgs(programArgsText),
                                    env = parseEnv(envText)
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.edit_check_button)) }
                    Hint(stringResource(R.string.edit_check_hint))

                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            viewModel.updateManagedMods(
                                draft.copy(
                                    jvmArgs = splitArgs(jvmArgsText),
                                    programArgs = splitArgs(programArgsText),
                                    env = parseEnv(envText)
                                )
                            )
                        },
                        enabled = draft.kind == GameKind.MINECRAFT && draft.gameDir.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.edit_update_mods)) }
                    Hint(stringResource(R.string.edit_update_mods_hint))
                }
            }
        }

        checkResult?.let { results ->
            AlertDialog(
                onDismissRequest = { checkResult = null },
                title = { Text(stringResource(R.string.edit_check_title)) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        results.forEach { line ->
                            Text(line, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { checkResult = null }) {
                        Text(stringResource(R.string.edit_close))
                    }
                }
            )
        }
    }
}

private fun parseEnv(text: String): Map<String, String> =
    text.lines().mapNotNull { line ->
        val trimmed = line.trim()
        if (trimmed.isEmpty() || !trimmed.contains('=')) {
            null
        } else {
            trimmed.substringBefore('=') to trimmed.substringAfter('=')
        }
    }.toMap()
