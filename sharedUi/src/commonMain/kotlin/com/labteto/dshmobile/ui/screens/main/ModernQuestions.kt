package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.core.wire.WireJson
import com.labteto.dshmobile.data.QuestionCardState
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.ui.components.*
import kotlinx.serialization.builtins.ListSerializer
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.common_loading
import com.labteto.dshmobile.shared.resources.common_close
import com.labteto.dshmobile.shared.resources.common_offline
import com.labteto.dshmobile.shared.resources.harness_answered
import com.labteto.dshmobile.shared.resources.harness_reply_queued
import com.labteto.dshmobile.shared.resources.harness_take_time
import com.labteto.dshmobile.shared.resources.questions_dismiss
import com.labteto.dshmobile.shared.resources.ux_b_answer
import com.labteto.dshmobile.shared.resources.ux_b_continued
import com.labteto.dshmobile.shared.resources.ux_b_countdown_description
import com.labteto.dshmobile.shared.resources.ux_b_countdown_seconds
import com.labteto.dshmobile.shared.resources.ux_b_held
import com.labteto.dshmobile.shared.resources.ux_b_paused
import com.labteto.dshmobile.shared.resources.ux_b_skipped
import com.labteto.dshmobile.shared.resources.ux_b_view_answers
import com.labteto.dshmobile.shared.resources.ux_b_view_questions
import kotlinx.coroutines.launch

/**
 * The timed question surface (design 10's takeover, timed variant).
 *
 * Several questions can be in the air at once — one on screen and the rest parked — so the surface
 * opens with a horizontal strip of parked cards and then gives the newest one the body. The
 * countdown is part of the card's chrome: it says how long the agent will wait and offers the one
 * action that buys more time, without ever becoming a second place to answer.
 *
 * The question card itself (header, options, footer) is the shared `QuestionsPanel`; only the
 * chrome around it, the waiting line and the answered reply card are this file's.
 */
@Composable
internal fun ModernQuestions(store: SessionStore, sessionId: String?, modifier: Modifier = Modifier) {
    val available by store.timedQuestionsAvailable.collectAsStateWithLifecycle()
    if (available == false) return
    val offline = stringResource(Res.string.common_offline)
    val cards by store.questionSessions.cards.collectAsStateWithLifecycle()
    val drafts = rememberQuestionDraftStore()
    val hostKey = store.activeHostKey
    // A settled card has nothing left to answer, so what was typed into it has no further use. This
    // also catches a draft written a moment after its card was answered.
    LaunchedEffect(cards, hostKey) {
        cards.filter { it.state == "settled" }.forEach { drafts.drop(questionDraftKey(hostKey, it.key)) }
    }
    // Once a launch: whatever a crash or a card that never came back left behind, once it is old
    // enough that no timed question can still be waiting on it.
    LaunchedEffect(drafts) {
        drafts.sweep(liveKeys = cards.mapTo(mutableSetOf()) { questionDraftKey(hostKey, it.key) })
    }
    val sessionCards = cards.filter { it.sessionId == sessionId }
    var selected by remember(store.activeHostKey, sessionId) { mutableStateOf<String?>(null) }
    val newest = sessionCards.lastOrNull { it.state != "settled" && !it.hidden }?.key
    LaunchedEffect(newest) { if (newest != null) selected = newest }
    val shown = sessionCards.firstOrNull { it.key == selected && !it.hidden }
    if (sessionCards.isEmpty()) return
    Column(
        modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val otherCards = sessionCards.filter { it.key != shown?.key }
        if (otherCards.isNotEmpty()) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                otherCards.forEach { card ->
                    ParkedQuestionChip(
                        card = card,
                        onClick = {
                            store.questionSessions.hide(card.key, false)
                            selected = card.key
                        },
                    )
                }
            }
        }
        shown?.let { card ->
            key(store.activeHostKey, card.key) {
                val draftKey = questionDraftKey(store.activeHostKey, card.key)
                val saved = remember(draftKey) {
                    runCatching {
                        WireJson.decodeFromString(
                            ListSerializer(QuestionDraft.serializer()),
                            drafts.read(draftKey)!!,
                        )
                    }.getOrNull()
                }
                DisposableEffect(card.key) {
                    onDispose { store.questionSessions.focus(card.key, false) }
                }
                if (card.state == "settled" || card.queued) {
                    QuestionReplyCard(card, onHide = { store.questionSessions.hide(card.key, true) })
                } else {
                    QuestionsPanel(
                        requestKey = draftKey, questions = card.questions,
                        dismissIsLocal = true, enabled = card.ready, revision = "${card.state}/${card.ready}", initialDrafts = saved,
                        onDraftsChange = {
                            store.questionSessions.hold(card.key)
                            drafts.save(draftKey, WireJson.encodeToString(ListSerializer(QuestionDraft.serializer()), it))
                        },
                        onSubmit = {
                            val problem = store.questionSessions.answer(card.key, it)
                            // Taken: the answer is the host's now, and the draft has nothing to keep.
                            if (problem == null) drafts.drop(draftKey)
                            problem?.let { message -> if (message == "Disconnected") offline else message }
                        },
                        // Dismissing is the reader saying they are done with it.
                        onDismiss = { store.questionSessions.hide(card.key, true); drafts.drop(draftKey); null },
                        onFocusChange = { store.questionSessions.focus(card.key, it) },
                        statusContent = { QuestionWaitHeader(card, onHold = { store.questionSessions.hold(card.key) }) },
                    )
                }
            }
        }
    }
}

/** A parked question: what it is about and whether it is still live, as one tappable chip. */
@Composable
private fun ParkedQuestionChip(card: QuestionCardState, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val live = card.state != "settled" && !card.queued
    val label = stringResource(if (live) Res.string.ux_b_view_questions else Res.string.ux_b_view_answers)
    Surface(
        onClick = {
            haptics.selection()
            onClick()
        },
        shape = MaterialTheme.shapes.medium,
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (live) {
                StateDot(StateDotState.Warning, size = 8.dp)
            } else {
                StateDot(StateDotState.Done, size = 8.dp)
            }
            Column(Modifier.widthIn(max = 240.dp)) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (live) scheme.tertiary else scheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(
                    card.questions.firstOrNull()?.question.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The counted wait: status word, the remaining time, and the one-verb hold. */
@Composable
private fun QuestionWaitHeader(card: QuestionCardState, onHold: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val status = questionWaitStatus(card)
    val seconds = countdownSeconds(card.remainingMs ?: 0)
    val number = countdownNumber(seconds)
    val label = when (status) {
        QuestionWaitStatus.Countdown -> pluralStringResource(Res.plurals.ux_b_countdown_seconds, seconds, number)
        QuestionWaitStatus.Paused -> stringResource(Res.string.ux_b_paused)
        QuestionWaitStatus.Held -> stringResource(Res.string.ux_b_held)
        QuestionWaitStatus.Continued -> stringResource(Res.string.ux_b_continued)
        QuestionWaitStatus.Queued -> stringResource(Res.string.harness_reply_queued)
        QuestionWaitStatus.Settled -> stringResource(Res.string.harness_answered)
        QuestionWaitStatus.Waiting -> stringResource(if (card.ready) Res.string.ux_b_held else Res.string.common_loading)
    }
    val announcement = if (status == QuestionWaitStatus.Countdown) stringResource(Res.string.ux_b_countdown_description) else label
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Countdown ticks stay visual. Only a meaningful status change alters this live region.
        StateDot(
            when (status) {
                QuestionWaitStatus.Countdown -> StateDotState.Running
                QuestionWaitStatus.Paused, QuestionWaitStatus.Held -> StateDotState.Warning
                QuestionWaitStatus.Settled -> StateDotState.Done
                else -> StateDotState.Idle
            },
            size = 8.dp,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (status == QuestionWaitStatus.Countdown) scheme.primary else scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).clearAndSetSemantics {
                contentDescription = announcement
                liveRegion = LiveRegionMode.Polite
            },
        )
        if (card.remainingMs != null && !card.held && card.state != "continued") {
            TextButton(
                onClick = {
                    haptics.tap()
                    onHold()
                },
            ) { Text(stringResource(Res.string.harness_take_time)) }
        }
    }
}

/** The answered card: what was asked, what was answered, and the way back into the answers. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuestionReplyCard(card: QuestionCardState, onHide: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    var expanded by remember(card.key) { mutableStateOf(false) }
    val state = stringResource(if (card.queued && card.state != "settled") Res.string.harness_reply_queued else Res.string.harness_answered)
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
    ) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                StatusPill(state)
                Text(
                    card.questions.firstOrNull()?.question.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = {
                    haptics.tap()
                    onHide()
                },
            ) {
                Icon(DsIcons.Close, contentDescription = stringResource(Res.string.questions_dismiss))
            }
        }
        val firstAnswer = card.answers.orEmpty().firstOrNull { it.id == card.questions.firstOrNull()?.id }
        val summary = firstAnswer?.let { it.selected + listOfNotNull(it.custom?.takeIf(String::isNotBlank)) }.orEmpty()
        Text(
            if (summary.isEmpty()) stringResource(Res.string.ux_b_skipped) else summary.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        TextButton(
            onClick = {
                haptics.tap()
                expanded = true
            },
        ) { Text(stringResource(Res.string.ux_b_view_answers)) }
      }
    }
    if (expanded) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val scope = rememberCoroutineScope()
        val hide: (() -> Unit) -> Unit = remember(sheetState, scope) {
            var hiding = false
            val request: (() -> Unit) -> Unit = { then ->
                if (!hiding) {
                    hiding = true
                    scope.launch { sheetState.hide() }.invokeOnCompletion { then() }
                }
            }
            request
        }
        ModalBottomSheet(
            onDismissRequest = { expanded = false },
            sheetState = sheetState,
            containerColor = scheme.surfaceContainerLow,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(Res.string.ux_b_view_answers),
                        style = MaterialTheme.typography.headlineSmall,
                        color = scheme.onSurface,
                    )
                    Text(state, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                IconButton(
                    onClick = { hide { expanded = false } },
                    modifier = Modifier.testTag(DS_SHEET_CLOSE_TAG),
                ) {
                    Icon(DsIcons.Close, contentDescription = stringResource(Res.string.common_close))
                }
            }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                card.questions.forEach { question ->
                    val answer = card.answers.orEmpty().firstOrNull { it.id == question.id }
                    val values = answer?.let { it.selected + listOfNotNull(it.custom?.takeIf(String::isNotBlank)) }.orEmpty()
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHighest),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            question.header?.let {
                                Text(it.uppercase(), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                            }
                            Text(question.question, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
                            question.detail?.takeIf(String::isNotBlank)?.let { MarkdownText(it) }
                            Text(
                                stringResource(Res.string.ux_b_answer).uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = scheme.onSurfaceVariant,
                            )
                            Text(
                                if (values.isEmpty()) stringResource(Res.string.ux_b_skipped) else values.joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
