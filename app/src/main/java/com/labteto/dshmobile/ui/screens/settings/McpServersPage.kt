package com.labteto.dshmobile.ui.screens.settings

import android.content.Context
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
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.labteto.dshmobile.core.wire.CustomMcpServer
import com.labteto.dshmobile.core.wire.CustomMcpServerList
import com.labteto.dshmobile.core.wire.DshApiClient
import com.labteto.dshmobile.core.wire.McpDraftRow
import com.labteto.dshmobile.core.wire.McpManagedServer
import com.labteto.dshmobile.core.wire.McpProbeResult
import com.labteto.dshmobile.core.wire.McpServerDraft
import com.labteto.dshmobile.core.wire.McpServerStatus
import com.labteto.dshmobile.core.wire.RemoteStreamException
import com.labteto.dshmobile.core.wire.RpcResult
import com.labteto.dshmobile.core.wire.WireJson
import com.labteto.dshmobile.core.wire.probeMcpServer
import com.labteto.dshmobile.core.wire.removeCustomMcpServer
import com.labteto.dshmobile.core.wire.restartMcpServer
import com.labteto.dshmobile.core.wire.saveCustomMcpServer
import com.labteto.dshmobile.core.wire.setCustomMcpServerEnabled
import com.labteto.dshmobile.ui.LocalSessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlin.math.roundToInt

private sealed interface McpLoad<out T> {
    data object Loading : McpLoad<Nothing>
    data class Ready<T>(val value: T) : McpLoad<T>
    data object Unsupported : McpLoad<Nothing>
    data class Failed(val message: String) : McpLoad<Nothing>
}

@Composable
internal fun McpServersSection(onOpen: () -> Unit) {
    SettingsSectionCard(SettingsSection.McpServers.titleRes) {
        SettingsActionRow(
            title = stringResource(R.string.settings_section_mcp_servers),
            supporting = stringResource(R.string.mcp_intro),
            onClick = onOpen,
            testTag = "settings-mcp-open",
            position = SettingsCardPosition.Single,
        )
    }
}

private fun RemoteStreamException.isUnavailable(): Boolean {
    val text = (error.code + " " + error.message).lowercase()
    return text.contains("unavailable") || text.contains("not-found") || text.contains("not found") ||
        text.contains("unknown") || text.contains("unsupported") || text.contains("not-implemented") ||
        text.contains("not supported")
}

@Composable
internal fun McpServersPage(onBack: () -> Unit) {
    val store = LocalSessionStore.current
    val context = LocalContext.current
    val connection by store.connectionState.collectAsStateWithLifecycle()
    val host = store.activeHostKey
    val generation = connection.connectedGeneration
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val offline = stringResource(R.string.common_offline)
    val loadingLabel = stringResource(R.string.common_loading)
    val retryLabel = stringResource(R.string.common_retry)

    var managerRetry by remember { mutableIntStateOf(0) }
    var customRetry by remember { mutableIntStateOf(0) }
    var manager by remember(host) { mutableStateOf<McpLoad<List<McpManagedServer>>>(McpLoad.Loading) }
    var custom by remember(host) { mutableStateOf<McpLoad<CustomMcpServerList>>(McpLoad.Loading) }
    var busy by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var probes by remember { mutableStateOf<Map<String, McpProbeResult>>(emptyMap()) }
    var probeErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    LaunchedEffect(host, generation, managerRetry) {
        manager = McpLoad.Loading
        val mux = store.muxForHost(host)
        if (mux == null) {
            manager = McpLoad.Failed(offline)
            return@LaunchedEffect
        }
        try {
            mux.openStream("mcpManager/watch").collect { raw ->
                val parsed = runCatching {
                    WireJson.decodeFromString(ListSerializer(McpManagedServer.serializer()), raw.toString())
                }.getOrNull()
                manager = if (parsed != null) McpLoad.Ready(parsed) else McpLoad.Failed(offline)
            }
            if (manager is McpLoad.Loading) manager = McpLoad.Unsupported
        } catch (e: RemoteStreamException) {
            manager = if (e.isUnavailable()) McpLoad.Unsupported else McpLoad.Failed(e.error.message.ifBlank { offline })
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            manager = McpLoad.Failed(e.message ?: offline)
        }
    }

    LaunchedEffect(host, generation, customRetry) {
        custom = McpLoad.Loading
        val mux = store.muxForHost(host)
        if (mux == null) {
            custom = McpLoad.Failed(offline)
            return@LaunchedEffect
        }
        try {
            mux.openStream("connectors/watchServers").collect { raw ->
                val parsed = runCatching {
                    WireJson.decodeFromString(CustomMcpServerList.serializer(), raw.toString())
                }.getOrNull()
                custom = when {
                    parsed == null -> McpLoad.Failed(offline)
                    !parsed.available -> McpLoad.Unsupported
                    else -> McpLoad.Ready(parsed)
                }
            }
            if (custom is McpLoad.Loading) custom = McpLoad.Unsupported
        } catch (e: RemoteStreamException) {
            custom = if (e.isUnavailable()) McpLoad.Unsupported else McpLoad.Failed(e.error.message.ifBlank { offline })
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            custom = McpLoad.Failed(e.message ?: offline)
        }
    }

    fun actionError(message: String) {
        notice = context.getString(R.string.mcp_action_failed, message.ifBlank { offline })
    }

    fun probeServer(name: String) {
        val api = store.apiForHost(host) ?: return actionError(offline)
        notice = null
        busy = "probe:" + name
        scope.launch {
            when (val result = api.probeMcpServer(name)) {
                is RpcResult.Ok -> {
                    probes = probes + (name to result.value)
                    probeErrors = probeErrors - name
                }
                is RpcResult.Err -> {
                    probeErrors = probeErrors + (name to result.error.message.ifBlank { offline })
                    probes = probes - name
                }
            }
            busy = null
        }
    }

    fun restartServer(name: String) {
        val api = store.apiForHost(host) ?: return actionError(offline)
        notice = null
        busy = "restart:" + name
        scope.launch {
            when (val result = api.restartMcpServer(name)) {
                is RpcResult.Ok -> notice = context.getString(R.string.mcp_restart_requested)
                is RpcResult.Err -> actionError(result.error.message)
            }
            busy = null
        }
    }

    SettingsScaffold(
        title = stringResource(R.string.settings_section_mcp_servers),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "mcp-intro") { SettingsNoteRow(stringResource(R.string.mcp_intro)) }
            notice?.let { message ->
                item(key = "mcp-notice") {
                    Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            item(key = "mcp-manager-title") {
                Text(stringResource(R.string.mcp_manager_title), style = MaterialTheme.typography.titleMedium)
            }
            when (val state = manager) {
                is McpLoad.Loading -> item(key = "mcp-manager-loading") { SettingsNoteRow(loadingLabel) }
                is McpLoad.Unsupported -> item(key = "mcp-manager-unsupported") { SettingsNoteRow(stringResource(R.string.mcp_unsupported)) }
                is McpLoad.Failed -> item(key = "mcp-manager-failed") {
                    LoadFailure(message = state.message, retryLabel = retryLabel, onRetry = { managerRetry++ })
                }
                is McpLoad.Ready -> {
                    if (state.value.isEmpty()) {
                        item(key = "mcp-manager-empty") { SettingsNoteRow(stringResource(R.string.mcp_empty)) }
                    } else {
                        items(state.value, key = { "managed:" + it.name }) { server ->
                            ManagedServerCard(
                                server = server,
                                busy = busy,
                                probe = probes[server.name],
                                probeError = probeErrors[server.name],
                                onProbe = { probeServer(server.name) },
                                onRestart = { restartServer(server.name) },
                            )
                        }
                    }
                }
            }
            item(key = "mcp-custom-title") {
                Text(stringResource(R.string.mcp_custom_title), style = MaterialTheme.typography.titleMedium)
            }
            when (val state = custom) {
                is McpLoad.Loading -> item(key = "mcp-custom-loading") { SettingsNoteRow(loadingLabel) }
                is McpLoad.Unsupported -> item(key = "mcp-custom-unsupported") { SettingsNoteRow(stringResource(R.string.mcp_custom_unavailable)) }
                is McpLoad.Failed -> item(key = "mcp-custom-failed") {
                    LoadFailure(message = state.message, retryLabel = retryLabel, onRetry = { customRetry++ })
                }
                is McpLoad.Ready -> {
                    val list = state.value
                    if (list.servers.isEmpty()) {
                        item(key = "mcp-custom-empty") { SettingsNoteRow(stringResource(R.string.mcp_empty)) }
                    } else {
                        items(list.servers, key = { "custom:" + it.id }) { server ->
                            CustomServerCard(
                                server = server,
                                busy = busy,
                                onSetEnabled = { enabled ->
                                    val revision = list.revision ?: return@CustomServerCard actionError(offline)
                                    val api = store.apiForHost(host) ?: return@CustomServerCard actionError(offline)
                                    notice = null
                                    busy = "toggle:" + server.id
                                    scope.launch {
                                        val result = api.setCustomMcpServerEnabled(server.id, enabled, revision)
                                        if (result is RpcResult.Err) actionError(result.error.message)
                                        busy = null
                                        customRetry++
                                    }
                                },
                                onDelete = {
                                    val revision = list.revision ?: return@CustomServerCard actionError(offline)
                                    val api = store.apiForHost(host) ?: return@CustomServerCard actionError(offline)
                                    notice = null
                                    busy = "delete:" + server.id
                                    scope.launch {
                                        val result = api.removeCustomMcpServer(server.id, revision)
                                        if (result is RpcResult.Err) actionError(result.error.message)
                                        busy = null
                                        customRetry++
                                    }
                                },
                            )
                        }
                    }
                    item(key = "mcp-custom-add") {
                        AddCustomServerCard(
                            revision = list.revision,
                            busy = busy,
                            context = context,
                            offline = offline,
                            onSave = { draft ->
                                val revision = list.revision ?: return@AddCustomServerCard actionError(offline)
                                val api = store.apiForHost(host) ?: return@AddCustomServerCard actionError(offline)
                                notice = null
                                busy = "save"
                                scope.launch {
                                    val result = api.saveCustomMcpServer(draft, revision)
                                    if (result is RpcResult.Err) actionError(result.error.message)
                                    busy = null
                                    customRetry++
                                }
                            },
                        )
                    }
                }
            }
            item(key = "mcp-bottom-spacer") { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun LoadFailure(message: String, retryLabel: String, onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onRetry) { Text(retryLabel) }
    }
}

@Composable
private fun mcpStateLabel(state: String): String = when (state.lowercase()) {
    "connected", "ready" -> stringResource(R.string.mcp_state_connected)
    "connecting", "starting", "retrying", "loading", "authorizing" -> stringResource(R.string.mcp_state_connecting)
    "failed", "error" -> stringResource(R.string.mcp_state_failed)
    "stopped" -> stringResource(R.string.mcp_state_stopped)
    "off", "disabled" -> stringResource(R.string.mcp_state_disabled)
    else -> state
}

@Composable
private fun ManagedServerCard(
    server: McpManagedServer,
    busy: String?,
    probe: McpProbeResult?,
    probeError: String?,
    onProbe: () -> Unit,
    onRestart: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val loadingLabel = stringResource(R.string.common_loading)
    SettingsCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(server.name, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            Text(
                mcpStateLabel(server.status.state),
                style = MaterialTheme.typography.bodyMedium,
                color = if (server.status.state.equals("failed", true)) scheme.error else scheme.onSurfaceVariant,
            )
            server.status.reason?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            server.status.lastError?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.error)
            }
            probe?.let { result ->
                if (result.ok) {
                    Text(
                        context.getString(R.string.mcp_probe_ok, result.toolNames.size, result.durationMs.roundToInt()),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.primary,
                    )
                } else {
                    Text(
                        context.getString(R.string.mcp_probe_failed, result.message ?: result.stage ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.error,
                    )
                }
            }
            probeError?.let {
                Text(context.getString(R.string.mcp_probe_failed, it), style = MaterialTheme.typography.bodySmall, color = scheme.error)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = onProbe,
                    enabled = busy == null,
                    shape = RoundedCornerShape(22.dp),
                ) {
                    Text(if (busy == "probe:" + server.name) loadingLabel else stringResource(R.string.mcp_probe))
                }
                Button(
                    onClick = onRestart,
                    enabled = busy == null,
                    shape = RoundedCornerShape(22.dp),
                ) {
                    Text(if (busy == "restart:" + server.name) loadingLabel else stringResource(R.string.mcp_restart))
                }
            }
        }
    }
}

@Composable
private fun CustomServerCard(
    server: CustomMcpServer,
    busy: String?,
    onSetEnabled: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val enabled = server.state != "off" && server.state != "disabled"
    SettingsCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(server.name, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                    Text(mcpStateLabel(server.state), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onSetEnabled,
                    enabled = busy == null,
                )
            }
            server.error?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.error)
            }
            TextButton(onClick = onDelete, enabled = busy == null) {
                Text(stringResource(R.string.mcp_custom_delete), color = scheme.error)
            }
        }
    }
}

@Composable
private fun AddCustomServerCard(
    revision: String?,
    busy: String?,
    context: Context,
    offline: String,
    onSave: (McpServerDraft) -> Unit,
) {
    var showForm by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var transport by remember { mutableStateOf("streamable-http") }
    var url by remember { mutableStateOf("") }
    var command by remember { mutableStateOf("") }
    var argsText by remember { mutableStateOf("") }
    var envText by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    if (!showForm) {
        SettingsCard {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                OutlinedButton(
                    onClick = {
                        invalid = false
                        showForm = true
                    },
                    enabled = revision != null && busy == null,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.mcp_custom_add))
                }
            }
        }
        return
    }
    val isStdio = transport == "stdio"
    SettingsCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            McpField(name, { name = it }, stringResource(R.string.mcp_name))
            Text(stringResource(R.string.mcp_transport), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !isStdio, onClick = { transport = "streamable-http"; invalid = false }, label = { Text("HTTP") })
                FilterChip(selected = isStdio, onClick = { transport = "stdio"; invalid = false }, label = { Text("stdio") })
            }
            if (isStdio) {
                McpField(command, { command = it }, stringResource(R.string.mcp_command))
                McpField(
                    argsText,
                    { argsText = it },
                    stringResource(R.string.mcp_args),
                    singleLine = false,
                )
                McpField(
                    envText,
                    { envText = it },
                    stringResource(R.string.mcp_env),
                    singleLine = false,
                )
            } else {
                McpField(url, { url = it }, stringResource(R.string.mcp_url), keyboardType = KeyboardType.Uri)
                McpField(
                    token,
                    { token = it },
                    stringResource(R.string.mcp_token),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardType = KeyboardType.Password,
                )
            }
            if (invalid) {
                Text(context.getString(R.string.mcp_action_failed, offline), color = scheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    showForm = false
                    invalid = false
                }) { Text(stringResource(R.string.common_cancel)) }
                Button(
                    onClick = {
                        val cleanName = name.trim()
                        val cleanUrl = url.trim()
                        val cleanCommand = command.trim()
                        val valid = cleanName.isNotEmpty() && (if (isStdio) cleanCommand.isNotEmpty() else cleanUrl.isNotEmpty())
                        if (!valid) {
                            invalid = true
                        } else {
                            val args = if (isStdio) argsText.lines().map { it.trim() }.filter { it.isNotEmpty() } else emptyList()
                            val env = if (isStdio) envText.lines().mapNotNull { line ->
                                val trimmed = line.trim()
                                val eq = trimmed.indexOf('=')
                                if (eq > 0) McpDraftRow(key = trimmed.substring(0, eq).trim(), value = trimmed.substring(eq + 1)) else null
                            } else emptyList()
                            val cleanToken = token.trim()
                            onSave(
                                McpServerDraft(
                                    name = cleanName,
                                    transport = transport,
                                    url = if (isStdio) "" else cleanUrl,
                                    command = if (isStdio) cleanCommand else "",
                                    args = args,
                                    env = env,
                                    auth = if (!isStdio && cleanToken.isNotEmpty()) "token" else "none",
                                    token = if (!isStdio) cleanToken else "",
                                ),
                            )
                            showForm = false
                            name = ""; url = ""; command = ""; argsText = ""; envText = ""; token = ""; invalid = false
                        }
                    },
                    enabled = busy == null,
                    shape = RoundedCornerShape(22.dp),
                ) {
                    Text(stringResource(R.string.common_save))
                }
            }
        }
    }
}

@Composable
private fun McpField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = singleLine,
        label = { Text(label) },
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = visualTransformation,
    )
}
