package com.aerolaunch.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aerolaunch.LauncherViewModel
import com.aerolaunch.R
import com.aerolaunch.net.ModrinthApi
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModpacksScreen(
    viewModel: LauncherViewModel,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("create aeronautics") }
    var type by remember {
        mutableStateOf(
            "modpack" to stringResource(R.string.packs_type_pack)
        )
    }
    var results by remember { mutableStateOf<List<ModrinthApi.Hit>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<ModrinthApi.Hit?>(null) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var curseUrl by remember { mutableStateOf("") }

    val pickPack = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.installMrpackFile(uri)
    }
    val pickCurse =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) viewModel.installCurseForgeFile(uri)
        }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.packs_title)) },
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
            // ------------------------------------------------ поиск
            item {
                SectionCard(
                    stringResource(R.string.packs_search),
                    stringResource(R.string.packs_search_sub)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text(stringResource(R.string.packs_query_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DropdownField(
                            label = stringResource(R.string.packs_type_label),
                            value = type,
                            options = listOf(
                                "modpack" to stringResource(R.string.packs_type_pack),
                                "mod" to stringResource(R.string.packs_type_mod)
                            ),
                            labelOf = { it.second },
                            onSelect = { type = it }
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    searching = true
                                    searchError = null
                                    results = runCatching {
                                        viewModel.searchModrinth(query.trim(), type.first)
                                    }.getOrElse {
                                        searchError = it.message
                                        emptyList()
                                    }
                                    searching = false
                                }
                            },
                            enabled = !searching
                        ) {
                            Text(
                                stringResource(
                                    if (searching) R.string.packs_searching
                                    else R.string.packs_search_button
                                )
                            )
                        }
                    }

                    searchError?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { pickPack.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.packs_mrpack_button)) }
                    Hint(stringResource(R.string.packs_mrpack_hint))

                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { pickCurse.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.packs_cf_button)) }
                    Hint(stringResource(R.string.packs_cf_hint))

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = curseUrl,
                        onValueChange = { curseUrl = it },
                        label = { Text(stringResource(R.string.packs_url_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { viewModel.installPackFromUrl(curseUrl.trim()) },
                        enabled = curseUrl.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.packs_url_button)) }
                    Hint(stringResource(R.string.packs_url_hint))
                }
            }

            if (results.isEmpty() && !searching) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                    ) {
                        Hint(stringResource(R.string.packs_empty))
                    }
                }
            }

            items(results, key = { it.projectId }) { hit ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(hit.title, style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            hit.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.packs_downloads, hit.downloads),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.weight(1f))
                            Button(onClick = { selected = hit }) {
                                Text(stringResource(R.string.packs_install_button))
                            }
                        }
                    }
                }
            }

            item { TaskPanel(viewModel) }
        }
    }

    selected?.let { hit ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(hit.title) },
            text = {
                Text(stringResource(R.string.packs_dialog_text, hit.description))
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.installModpack(hit)
                    selected = null
                }) { Text(stringResource(R.string.packs_install_button)) }
            },
            dismissButton = {
                TextButton(onClick = { selected = null }) {
                    Text(stringResource(R.string.packs_dialog_cancel))
                }
            }
        )
    }
}
