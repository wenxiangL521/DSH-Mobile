@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.wire.dto.MessageFeedbackDeleteRequest
import com.labteto.dshmobile.core.wire.dto.MessageFeedbackFailure
import com.labteto.dshmobile.core.wire.dto.MessageFeedbackItem
import com.labteto.dshmobile.core.wire.dto.MessageFeedbackPutRequest
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Thumbs up/down on one message: loads the current rating when there is one, writes or removes it,
 * and keeps a conflict recoverable by holding the host's returned version.
 */
@Composable
internal fun FeedbackDialog(store: SessionStore, key: ComposerKey, messageId: String, positive: Boolean, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    var note by remember(key, messageId) { mutableStateOf("") }
    var current by remember(key, messageId) { mutableStateOf<MessageFeedbackItem?>(null) }
    var busy by remember { mutableStateOf(true) }
    var loaded by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<FeedbackProblem?>(null) }
    val scope = rememberCoroutineScope()
    suspend fun refresh() {
        val result = store.apiForHost(key.host)?.messageFeedbackList(key.sessionId)?.requireValue()
            ?: throw FeedbackOfflineException()
        if (!result.ok) throw FeedbackRejectedException(result.error?.code)
        current = result.value?.items?.firstOrNull { it.messageId == messageId }
        note = current?.note.orEmpty()
        loaded = true
    }
    fun submit(remove: Boolean) {
        if (busy || !loaded) return
        busy = true; problem = null
        scope.launch {
            try {
                val api = store.apiForHost(key.host) ?: throw FeedbackOfflineException()
                val failure = if (remove) {
                    val version = current?.version ?: return@launch
                    val result = api.messageFeedbackDelete(MessageFeedbackDeleteRequest(key.sessionId, messageId, version)).requireValue()
                    if (result.ok) null else result.error ?: MessageFeedbackFailure("unknown")
                } else {
                    val result = api.messageFeedbackPut(MessageFeedbackPutRequest(key.sessionId, messageId,
                        if (positive) "positive" else "negative", current?.version, note.takeIf { it.isNotBlank() })).requireValue()
                    if (result.ok) null else result.error ?: MessageFeedbackFailure("unknown")
                }
                if (failure != null) {
                    if (failure.code == "version-conflict") current = failure.current
                    problem = feedbackProblem(failure.code)
                    haptics.reject()
                } else {
                    haptics.confirm()
                    onDismiss()
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { problem = feedbackProblemOf(e); haptics.reject() }
            finally { busy = false }
        }
    }
    LaunchedEffect(key, messageId) {
        try { refresh() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { problem = feedbackProblemOf(e) }
        finally { busy = false }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (positive) R.string.chat_feedback_up else R.string.chat_feedback_down))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    label = { Text(stringResource(R.string.feedback_note), style = MaterialTheme.typography.labelSmall) },
                    textStyle = MaterialTheme.typography.bodyMedium,
                    shape = MaterialTheme.shapes.small,
                )
                problem?.let {
                    Text(
                        stringResource(it.messageRes),
                        color = scheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (!loaded && !busy) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                busy = true
                                scope.launch {
                                    try { refresh(); problem = null }
                                    catch (e: CancellationException) { throw e }
                                    catch (e: Exception) { problem = feedbackProblemOf(e) }
                                    finally { busy = false }
                                }
                            },
                        ) {
                            Text(stringResource(R.string.common_retry))
                        }
                    }
                }
                if (current != null) {
                    OutlinedButton(
                        onClick = { submit(true) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.common_remove))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { submit(false) },
                enabled = !busy && loaded,
            ) {
                Text(stringResource(R.string.feedback_send))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
        shape = MaterialTheme.shapes.large,
        containerColor = scheme.surfaceContainerHigh,
    )
}

/** Why a feedback call did not go through, in terms the reader can act on. */
internal enum class FeedbackProblem(val messageRes: Int) {
    Conflict(R.string.feedback_error_conflict),
    Offline(R.string.common_offline),
    Generic(R.string.feedback_error_generic),
}

/** The host's failure code as a [FeedbackProblem]; only a version conflict has a code worth naming. */
internal fun feedbackProblem(code: String?): FeedbackProblem =
    if (code == "version-conflict") FeedbackProblem.Conflict else FeedbackProblem.Generic

internal class FeedbackOfflineException : Exception()

internal class FeedbackRejectedException(val code: String?) : Exception(code)

/** What a thrown failure means to the reader: no connection, a named refusal, or just "it failed". */
internal fun feedbackProblemOf(failure: Throwable): FeedbackProblem = when (failure) {
    is FeedbackOfflineException -> FeedbackProblem.Offline
    is FeedbackRejectedException -> feedbackProblem(failure.code)
    else -> FeedbackProblem.Generic
}
