package com.aerolaunch.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aerolaunch.LauncherViewModel
import com.aerolaunch.R
import com.aerolaunch.data.Account
import com.aerolaunch.net.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    viewModel: LauncherViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var offlineName by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.accounts_title)) },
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
            // ------------------------------------------------ активный аккаунт
            item {
                SectionCard(stringResource(R.string.accounts_active)) {
                    val active = viewModel.account(viewModel.activeAccountId.value)
                    if (active == null) {
                        Hint(stringResource(R.string.accounts_none_hint))
                    } else {
                        Text(
                            stringResource(
                                R.string.accounts_active_entry,
                                active.name,
                                stringResource(active.type.titleRes)
                            ),
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (active.skinUrl.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            SkinPreview(active.skinUrl)
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(onClick = {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(active.skinUrl))
                                )
                            }) { Text(stringResource(R.string.accounts_open_skin)) }
                        }
                        if (active.capeUrl.isNotBlank()) {
                            Hint(stringResource(R.string.accounts_cape, active.capeUrl))
                        }
                    }
                }
            }

            // ------------------------------------------------ Microsoft
            item {
                SectionCard(
                    stringResource(R.string.accounts_ms_title),
                    stringResource(R.string.accounts_ms_sub)
                ) {
                    val code = viewModel.deviceCode.value
                    if (code == null) {
                        Button(
                            onClick = { viewModel.beginMicrosoftLogin() },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.accounts_ms_login)) }
                        Hint(stringResource(R.string.accounts_ms_client_hint))
                    } else {
                        Text(
                            stringResource(R.string.accounts_ms_code, code.userCode),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(4.dp))
                        Hint(
                            stringResource(
                                R.string.accounts_ms_code_hint,
                                code.verificationUri
                            )
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(code.verificationUri))
                                )
                            }) { Text(stringResource(R.string.accounts_ms_open)) }
                            Button(onClick = { viewModel.pollMicrosoftLogin() }) {
                                Text(stringResource(R.string.accounts_ms_check))
                            }
                            OutlinedButton(onClick = { viewModel.cancelMicrosoftLogin() }) {
                                Text(stringResource(R.string.accounts_cancel))
                            }
                        }

                        // автоматический опрос, пока пользователь не подтвердит вход
                        LaunchedEffect(code) {
                            while (viewModel.deviceCode.value != null) {
                                delay(code.intervalSeconds * 1000L)
                                viewModel.pollMicrosoftLogin()
                            }
                        }
                    }

                    viewModel.authError.value?.let { error ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // ------------------------------------------------ оффлайн
            item {
                SectionCard(
                    stringResource(R.string.accounts_offline_title),
                    stringResource(R.string.accounts_offline_sub)
                ) {
                    OutlinedTextField(
                        value = offlineName,
                        onValueChange = { offlineName = it },
                        label = { Text(stringResource(R.string.accounts_name_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            viewModel.addOfflineAccount(offlineName)
                            offlineName = ""
                        },
                        enabled = offlineName.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.accounts_add)) }
                }
            }

            item {
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.accounts_all),
                    style = MaterialTheme.typography.titleMedium
                )
            }

            items(viewModel.accounts, key = { it.id }) { account ->
                AccountRow(
                    account = account,
                    active = account.id == viewModel.activeAccountId.value,
                    onActivate = { viewModel.setActiveAccount(account.id) },
                    onDelete = { viewModel.deleteAccount(account.id) }
                )
            }
        }
    }
}

@Composable
private fun AccountRow(
    account: Account,
    active: Boolean,
    onActivate: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    account.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (active) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    stringResource(
                        if (active) R.string.accounts_entry_active
                        else R.string.accounts_entry,
                        stringResource(account.type.titleRes)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onActivate, enabled = !active) {
                Text(stringResource(R.string.accounts_select))
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = stringResource(R.string.accounts_delete),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

/** Превью скина: грузим картинку по URL и показываем как есть (полный скин). */
@Composable
private fun SkinPreview(url: String) {
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(url) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = Http.bytes(url)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
    }

    bitmap?.let { image ->
        Image(
            bitmap = image,
            contentDescription = stringResource(R.string.accounts_skin_cd),
            modifier = Modifier.size(128.dp)
        )
    } ?: Hint(stringResource(R.string.accounts_skin_loading))
}
