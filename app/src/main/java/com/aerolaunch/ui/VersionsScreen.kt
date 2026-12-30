package com.aerolaunch.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.aerolaunch.net.MojangApi
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VersionsScreen(
    viewModel: LauncherViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var gameDir by remember {
        mutableStateOf(File(context.filesDir, "games/minecraft").absolutePath)
    }
    var versions by remember { mutableStateOf<List<MojangApi.VersionEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var showSnapshots by remember { mutableStateOf(false) }

    var gameVersion by remember {
        mutableStateOf(viewModel.settings.value.defaultGameVersion)
    }
    var forgeVersion by remember { mutableStateOf("") }
    var neoforgeVersion by remember { mutableStateOf("") }
    var optLoader by remember { mutableStateOf("forge") }

    LaunchedEffect(Unit) {
        loading = true
        versions = runCatching { viewModel.minecraftVersions() }.getOrElse { emptyList() }
        loading = false
    }

    val visibleVersions = versions
        .filter { showSnapshots || it.type == "release" }
        .take(150)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.versions_title)) },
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 32.dp)
        ) {
            // ------------------------------------------------ каталог игры
            item {
                SectionCard(
                    stringResource(R.string.versions_dir_card),
                    stringResource(R.string.versions_dir_card_sub)
                ) {
                    OutlinedTextField(
                        value = gameDir,
                        onValueChange = { gameDir = it },
                        label = { Text(stringResource(R.string.versions_dir_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    )
                    Hint(stringResource(R.string.versions_dir_hint))
                }
            }

            // ------------------------------------------------ ванильные версии
            item {
                SectionCard(
                    stringResource(R.string.versions_vanilla),
                    stringResource(R.string.versions_vanilla_sub)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showSnapshots = !showSnapshots }) {
                            Text(
                                stringResource(
                                    if (showSnapshots) R.string.versions_filter_all
                                    else R.string.versions_filter_release
                                )
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    when {
                        loading -> Hint(stringResource(R.string.versions_loading))
                        versions.isEmpty() -> Hint(stringResource(R.string.versions_empty))
                        else -> Hint(
                            stringResource(
                                R.string.versions_count,
                                versions.size,
                                visibleVersions.size
                            )
                        )
                    }
                }
            }

            items(visibleVersions, key = { it.id }) { entry ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.id, style = MaterialTheme.typography.titleSmall)
                            Text(
                                entry.type,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(onClick = {
                            viewModel.installMinecraftVersion(entry, File(gameDir))
                        }) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.versions_install))
                        }
                    }
                }
            }

            // ------------------------------------------------ модлоадеры
            item {
                SectionCard(
                    stringResource(R.string.versions_loaders),
                    stringResource(R.string.versions_loaders_sub)
                ) {
                    OutlinedTextField(
                        value = gameVersion,
                        onValueChange = { gameVersion = it },
                        label = { Text(stringResource(R.string.versions_game_version_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))

                    Button(
                        onClick = { viewModel.installFabric(gameVersion.trim(), File(gameDir)) },
                        enabled = gameVersion.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.versions_install_fabric)) }

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = forgeVersion,
                        onValueChange = { forgeVersion = it },
                        label = { Text(stringResource(R.string.versions_forge_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            viewModel.installForgeFamily("forge", forgeVersion.trim(), File(gameDir))
                        },
                        enabled = forgeVersion.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.versions_install_forge)) }

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = neoforgeVersion,
                        onValueChange = { neoforgeVersion = it },
                        label = { Text(stringResource(R.string.versions_neoforge_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            viewModel.installForgeFamily(
                                "neoforge",
                                neoforgeVersion.trim(),
                                File(gameDir)
                            )
                        },
                        enabled = neoforgeVersion.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.versions_install_neoforge)) }

                    Spacer(Modifier.height(10.dp))
                    Hint(stringResource(R.string.versions_installer_hint))
                }
            }

            // ------------------------------------------------ оптимизации
            item {
                SectionCard(
                    stringResource(R.string.versions_opt),
                    stringResource(R.string.versions_opt_sub)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DropdownField(
                            label = stringResource(R.string.versions_opt_loader),
                            value = optLoader,
                            options = listOf("forge", "neoforge", "fabric"),
                            labelOf = { it },
                            onSelect = { optLoader = it }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            viewModel.installOptimizations(
                                gameVersion.trim(),
                                optLoader,
                                File(gameDir)
                            )
                        },
                        enabled = gameVersion.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.versions_opt_button)) }
                    Hint(stringResource(R.string.versions_opt_hint, gameVersion))

                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            viewModel.installCreateAeronautics(
                                gameVersion.trim(),
                                optLoader,
                                File(gameDir)
                            )
                        },
                        enabled = gameVersion.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.versions_aero_button)) }
                    Hint(stringResource(R.string.versions_aero_hint))
                }
            }

            item { TaskPanel(viewModel) }
        }
    }
}
