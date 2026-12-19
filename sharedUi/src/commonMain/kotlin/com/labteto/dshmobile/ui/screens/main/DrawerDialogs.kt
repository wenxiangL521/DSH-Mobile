package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.data.WorkspaceRow
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.chatlist_home_directory
import com.labteto.dshmobile.shared.resources.chatlist_new_session_in
import com.labteto.dshmobile.shared.resources.chatlist_new_workspace
import com.labteto.dshmobile.shared.resources.chatlist_no_workspaces
import com.labteto.dshmobile.shared.resources.chatlist_workspace_delete
import com.labteto.dshmobile.shared.resources.chatlist_workspace_delete_confirm
import com.labteto.dshmobile.shared.resources.chatlist_workspace_path
import com.labteto.dshmobile.shared.resources.chatlist_workspace_rename
import com.labteto.dshmobile.shared.resources.common_cancel
import com.labteto.dshmobile.shared.resources.common_remove
import com.labteto.dshmobile.shared.resources.common_save
import com.labteto.dshmobile.shared.resources.ink_chat_workspaces
import com.labteto.dshmobile.ui.components.DsIcons
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedTextFieldDefaults

/**
 * What a platform adds to the workspace list while it is open: actions at the end of each row, and the
 * dialogs those actions open. Android's built-in harness adds Files, zip and copy for a project.
 */
class WorkspaceListExtras(
    val rowActions: @Composable (WorkspaceRow) -> Unit,
    val dialogs: @Composable () -> Unit,
)

/** Where a new session starts: a workspace, or the harness's home directory. */
@Composable
internal fun NewSessionDialog(
    workspaces: List<WorkspaceRow>,
    homeCwd: String?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
    /** Rows after the home directory; on Android's built-in harness, the ways to start a project there. */
    extraRows: (@Composable ColumnScope.() -> Unit)? = null,
) {
    PickerDialog(title = stringResource(Res.string.chatlist_new_session_in), onDismiss = onDismiss) {
        if (workspaces.isEmpty()) {
            Text(
                stringResource(Res.string.chatlist_no_workspaces),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        workspaces.forEach { workspace ->
            SheetRow(
                title = workspace.title.ifBlank { basename(workspace.path) },
                subtitle = workspace.path,
                onClick = { onPick(workspace.workspaceId) },
            )
        }
        SheetRow(
            title = stringResource(Res.string.chatlist_home_directory),
            subtitle = homeCwd,
            onClick = { onPick(null) },
        )
        extraRows?.invoke(this)
    }
}

@Composable
internal fun NewWorkspaceDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
    /** A platform folder picker (Android SAF): its label, a hint, and the action. Null hides it. */
    folderLabel: String? = null,
    folderHint: String? = null,
    onPickFolder: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    var pathText by remember { mutableStateOf("") }
    PickerDialog(
        title = stringResource(Res.string.chatlist_new_workspace),
        onDismiss = onDismiss,
        showClose = false,
    ) {
        if (onPickFolder != null && folderLabel != null) {
            FilledTonalButton(
                onClick = onPickFolder,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(22.dp),
            ) {
                Icon(DsIcons.FolderOpen, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(folderLabel, style = MaterialTheme.typography.titleSmall)
            }
            if (folderHint != null) {
                Text(
                    folderHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
        }
        OutlinedTextField(
            value = pathText,
            onValueChange = { pathText = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(22.dp),
            placeholder = {
                Text(
                    stringResource(Res.string.chatlist_workspace_path),
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = scheme.surfaceBright,
                unfocusedContainerColor = scheme.surfaceBright,
                focusedBorderColor = scheme.primary,
                unfocusedBorderColor = scheme.outlineVariant.copy(alpha = 0.55f),
            ),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.common_cancel))
            }
            Spacer(Modifier.width(4.dp))
            FilledTonalButton(
                onClick = { onCreate(pathText.trim()) },
                enabled = pathText.isNotBlank(),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.heightIn(min = 40.dp),
            ) {
                Text(stringResource(Res.string.common_save), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

/**
 * Workspace rename and removal, the two verbs the old drawer had on a workspace header.
 *
 * The flat session list has no header to hold them, so they live behind the Tools section instead of
 * disappearing: a workspace is still a thing with a name and a registration.
 */
@Composable
internal fun WorkspacesDialog(
    workspaces: List<WorkspaceRow>,
    store: SessionStore,
    scope: CoroutineScope,
    /** What the platform adds to the list (see [WorkspaceListExtras]); given this dialog's dismiss. */
    extras: (@Composable (onDismiss: () -> Unit) -> WorkspaceListExtras)? = null,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var renaming by remember { mutableStateOf<WorkspaceRow?>(null) }
    val added = extras?.invoke(onDismiss)
    var deleting by remember { mutableStateOf<WorkspaceRow?>(null) }
    PickerDialog(title = stringResource(Res.string.ink_chat_workspaces), onDismiss = onDismiss) {
        if (workspaces.isEmpty()) {
            Text(
                stringResource(Res.string.chatlist_no_workspaces),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
        workspaces.forEach { workspace ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        workspace.title.ifBlank { basename(workspace.path) },
                        style = MaterialTheme.typography.bodyLarge,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        technicalDisplay(workspace.path),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                added?.rowActions?.invoke(workspace)
                IconButton(onClick = { renaming = workspace }) {
                    Icon(
                        DsIcons.Edit,
                        contentDescription = stringResource(Res.string.chatlist_workspace_rename),
                        tint = scheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { deleting = workspace }) {
                    Icon(
                        DsIcons.Delete,
                        contentDescription = stringResource(Res.string.chatlist_workspace_delete),
                        tint = scheme.error,
                    )
                }
            }
        }
    }
    added?.dialogs?.invoke()
    renaming?.let { workspace ->
        RenameDialog(
            initial = workspace.title,
            title = stringResource(Res.string.chatlist_workspace_rename),
            onDismiss = { renaming = null },
            onConfirm = {
                scope.launch { store.renameWorkspace(workspace.workspaceId, it) }
                renaming = null
            },
        )
    }
    deleting?.let { workspace ->
        ConfirmDialog(
            title = stringResource(Res.string.chatlist_workspace_delete),
            body = stringResource(Res.string.chatlist_workspace_delete_confirm),
            confirmLabel = stringResource(Res.string.common_remove),
            onDismiss = { deleting = null },
            onConfirm = {
                scope.launch { store.deleteWorkspace(workspace.workspaceId) }
                deleting = null
            },
        )
    }
}
