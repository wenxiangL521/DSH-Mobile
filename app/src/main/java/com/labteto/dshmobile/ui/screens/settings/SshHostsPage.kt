package com.labteto.dshmobile.ui.screens.settings

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.connection.ConnectionPhase
import com.labteto.dshmobile.connection.SshHostConfig
import com.labteto.dshmobile.connection.SshSecret
import com.labteto.dshmobile.ui.screens.connect.ConnectFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** Settings card entry that opens the SSH remote-host manager. */
@Composable
internal fun SshHostsSection(onOpen: () -> Unit) {
    SettingsSectionCard(SettingsSection.SshHosts.titleRes) {
        SettingsActionRow(
            title = stringResource(R.string.ssh_connect_title),
            supporting = stringResource(R.string.ssh_connect_supporting),
            onClick = onOpen,
            testTag = "settings-ssh-open",
            position = SettingsCardPosition.Single,
        )
    }
}

@Composable
internal fun SshHostsPage(
    onBack: () -> Unit,
    onConnected: () -> Unit,
    viewModel: SshHostsViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val hosts by viewModel.hosts.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val savedLabel = stringResource(R.string.ssh_saved)
    val deletedLabel = stringResource(R.string.ssh_deleted)
    val connectingLabel = stringResource(R.string.ssh_connecting)
    val failedLabel = stringResource(R.string.ssh_connect_failed)
    val invalidLabel = stringResource(R.string.ssh_invalid_form)
    val resetKeyLabel = stringResource(R.string.ssh_reset_host_key)
    val resetKeyConfirm = stringResource(R.string.ssh_reset_host_key_confirm)
    val resetKeyDone = stringResource(R.string.ssh_reset_host_key_done)

    var showForm by rememberSaveable { mutableStateOf(false) }
    var connecting by remember { mutableStateOf(false) }
    var showFailure by remember { mutableStateOf(false) }
    var failedHost by remember { mutableStateOf<SshHostConfig?>(null) }
    var confirmResetKey by remember { mutableStateOf(false) }

    LaunchedEffect(connectionState.phase, connecting) {
        if (!connecting) return@LaunchedEffect
        when (connectionState.phase) {
            ConnectionPhase.CONNECTED -> {
                connecting = false
                failedHost = null
                onConnected()
            }
            ConnectionPhase.DISCONNECTED -> {
                if (connectionState.failure != null) {
                    connecting = false
                }
            }
            else -> Unit
        }
    }

    val form = remember { SshFormState() }
    val keyPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    }.getOrNull()
                }
                if (!loaded.isNullOrBlank()) {
                    form.keyText = loaded
                    form.keyName = displayName(context, uri)
                }
            }
        }
    }

    if (confirmResetKey) {
        AlertDialog(
            onDismissRequest = { confirmResetKey = false },
            title = { Text(resetKeyLabel) },
            text = { Text(resetKeyConfirm) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmResetKey = false
                        failedHost?.let { host ->
                            viewModel.forgetHostKey(host) {
                                scope.launch { snackbarHostState.showSnackbar(resetKeyDone) }
                            }
                        }
                    },
                ) { Text(resetKeyLabel) }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetKey = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }

    SettingsScaffold(
        title = stringResource(R.string.settings_section_ssh_hosts),
        onBack = {
            if (connecting) viewModel.cancelConnect()
            onBack()
        },
        snackbarHostState = snackbarHostState,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "ssh-intro") {
                SettingsNoteRow(stringResource(R.string.ssh_connect_supporting))
            }
            if (connecting) {
                item(key = "ssh-connecting") {
                    SettingsNoteRow(connectingLabel)
                }
            }
            if (showFailure && !connecting && connectionState.failure != null) {
                val detail = (connectionState.failure as? ConnectFailure.Other)?.detail
                item(key = "ssh-failure") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            if (detail.isNullOrBlank()) failedLabel else "$failedLabel: $detail",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        failedHost?.let { host ->
                            TextButton(onClick = { confirmResetKey = true }) {
                                Text(resetKeyLabel)
                            }
                        }
                    }
                }
            }
            if (!showForm) {
                item(key = "ssh-add") {
                    SettingsActionRow(
                        title = stringResource(R.string.ssh_add),
                        onClick = {
                            form.clear()
                            showForm = true
                        },
                        testTag = "ssh-add",
                        position = SettingsCardPosition.Single,
                    )
                }
            } else {
                item(key = "ssh-form") {
                    SshFormCard(
                        form = form,
                        keyName = form.keyName,
                        onChooseKey = { keyPicker.launch(arrayOf("*/*")) },
                        onCancel = { showForm = false },
                        onSave = {
                            val host = form.toHost()
                            val secret = form.toSecret()
                            if (host != null && secret != null) {
                                viewModel.saveHost(host, secret) {
                                    showForm = false
                                    form.clear()
                                    scope.launch { snackbarHostState.showSnackbar(savedLabel) }
                                }
                            } else {
                                form.showInvalid = true
                            }
                        },
                        invalidLabel = invalidLabel,
                    )
                }
            }
            if (hosts.isEmpty()) {
                item(key = "ssh-empty") { SettingsNoteRow(stringResource(R.string.ssh_empty)) }
            } else {
                items(hosts, key = { it.id }) { host ->
                    SshHostCard(
                        host = host,
                        connecting = connecting,
                        onConnect = {
                            showFailure = true
                            failedHost = host
                            connecting = true
                            viewModel.connect(host)
                        },
                        onDelete = {
                            viewModel.deleteHost(host) {
                                scope.launch { snackbarHostState.showSnackbar(deletedLabel) }
                            }
                        },
                    )
                }
            }
            item(key = "ssh-bottom-spacer") { Spacer(Modifier.height(16.dp)) }
        }
    }
}

private fun displayName(context: Context, uri: Uri): String {
    val queried = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
    return queried?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "key"
}

private class SshFormState {
    var name by mutableStateOf("")
    var sshHost by mutableStateOf("")
    var sshPort by mutableStateOf("22")
    var sshUser by mutableStateOf("")
    var authMode by mutableStateOf("password")
    var password by mutableStateOf("")
    var keyName by mutableStateOf<String?>(null)
    var keyText by mutableStateOf("")
    var passphrase by mutableStateOf("")
    var remoteHost by mutableStateOf("127.0.0.1")
    var remotePort by mutableStateOf("3080")
    var showInvalid by mutableStateOf(false)

    fun clear() {
        name = ""
        sshHost = ""
        sshPort = "22"
        sshUser = ""
        authMode = "password"
        password = ""
        keyName = null
        keyText = ""
        passphrase = ""
        remoteHost = "127.0.0.1"
        remotePort = "3080"
        showInvalid = false
    }

    fun toHost(): SshHostConfig? {
        val sshPortNumber = sshPort.trim().toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        val remotePortNumber = remotePort.trim().toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        val host = sshHost.trim()
        val user = sshUser.trim()
        val remote = remoteHost.trim()
        if (host.isEmpty() || user.isEmpty() || remote.isEmpty()) return null
        if (authMode == "key" && keyText.isBlank()) return null
        if (authMode == "password" && password.isEmpty()) return null
        return SshHostConfig(
            id = "ssh-" + UUID.randomUUID(),
            name = name.trim().ifBlank { "$user@$host" },
            sshHost = host,
            sshPort = sshPortNumber,
            sshUser = user,
            remoteHost = remote,
            remotePort = remotePortNumber,
            authMode = authMode,
            keyName = if (authMode == "key") keyName else null,
        )
    }

    fun toSecret(): SshSecret? {
        if (toHost() == null) return null
        return SshSecret(
            password = if (authMode == "password") password else null,
            privateKey = if (authMode == "key") keyText else null,
            passphrase = passphrase.takeIf { it.isNotEmpty() },
        )
    }
}

@Composable
private fun SshFormCard(
    form: SshFormState,
    keyName: String?,
    onChooseKey: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    invalidLabel: String,
) {
    SettingsCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SshField(form.name, { form.name = it }, stringResource(R.string.ssh_name))
            SshField(form.sshHost, { form.sshHost = it }, stringResource(R.string.ssh_host))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SshField(
                    value = form.sshPort,
                    onValueChange = { form.sshPort = it.filter(Char::isDigit).take(5) },
                    label = stringResource(R.string.ssh_port),
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f),
                )
                SshField(
                    value = form.sshUser,
                    onValueChange = { form.sshUser = it },
                    label = stringResource(R.string.ssh_user),
                    modifier = Modifier.weight(1.6f),
                )
            }
            Text(stringResource(R.string.ssh_auth), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = form.authMode == "password",
                    onClick = {
                        form.authMode = "password"
                        form.showInvalid = false
                    },
                    label = { Text(stringResource(R.string.ssh_auth_password)) },
                )
                FilterChip(
                    selected = form.authMode == "key",
                    onClick = {
                        form.authMode = "key"
                        form.showInvalid = false
                    },
                    label = { Text(stringResource(R.string.ssh_auth_key)) },
                )
            }
            if (form.authMode == "key") {
                Text(stringResource(R.string.ssh_key_file), style = MaterialTheme.typography.labelMedium)
                OutlinedButton(
                    onClick = onChooseKey,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(keyName ?: stringResource(R.string.ssh_choose_key))
                }
                SshField(
                    value = form.passphrase,
                    onValueChange = { form.passphrase = it },
                    label = stringResource(R.string.ssh_passphrase),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardType = KeyboardType.Password,
                )
            } else {
                SshField(
                    value = form.password,
                    onValueChange = { form.password = it },
                    label = stringResource(R.string.ssh_password),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardType = KeyboardType.Password,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SshField(
                    value = form.remoteHost,
                    onValueChange = { form.remoteHost = it },
                    label = stringResource(R.string.ssh_remote_host),
                    modifier = Modifier.weight(1.6f),
                )
                SshField(
                    value = form.remotePort,
                    onValueChange = { form.remotePort = it.filter(Char::isDigit).take(5) },
                    label = stringResource(R.string.ssh_remote_port),
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f),
                )
            }
            if (form.showInvalid) {
                Text(invalidLabel, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onCancel) { Text(stringResource(R.string.common_cancel)) }
                Spacer(Modifier.fillMaxWidth(0.04f))
                Button(onClick = onSave, shape = RoundedCornerShape(22.dp)) {
                    Text(stringResource(R.string.ssh_save))
                }
            }
        }
    }
}

@Composable
private fun SshField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it) },
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label) },
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = visualTransformation,
    )
}

@Composable
private fun SshHostCard(
    host: SshHostConfig,
    connecting: Boolean,
    onConnect: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    SettingsCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(host.name, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(
                    "${host.sshUser}@${host.sshHost}:${host.sshPort} -> ${host.remoteHost}:${host.remotePort}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onDelete, enabled = !connecting) {
                Text(stringResource(R.string.ssh_delete), color = scheme.error)
            }
            Button(
                onClick = onConnect,
                enabled = !connecting,
                shape = RoundedCornerShape(22.dp),
            ) {
                Text(stringResource(R.string.ssh_connect))
            }
        }
    }
}
