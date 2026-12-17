@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.labteto.dshmobile.ui.screens.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.labteto.dshmobile.core.wire.dto.ContextBreakdownView
import com.labteto.dshmobile.core.wire.dto.ContextPressureView
import com.labteto.dshmobile.core.wire.dto.FULL_ACCESS_PRESET
import com.labteto.dshmobile.core.wire.dto.PermissionSelect
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.chat_attachment_upload_failed
import com.labteto.dshmobile.shared.resources.chat_attachment_uploading
import com.labteto.dshmobile.shared.resources.chat_composer_attach_file
import com.labteto.dshmobile.shared.resources.chat_composer_commands
import com.labteto.dshmobile.shared.resources.chat_composer_expand
import com.labteto.dshmobile.shared.resources.chat_composer_fullscreen_title
import com.labteto.dshmobile.shared.resources.chat_composer_hint
import com.labteto.dshmobile.shared.resources.chat_composer_mode_queue_hint
import com.labteto.dshmobile.shared.resources.chat_composer_mode_steer_hint
import com.labteto.dshmobile.shared.resources.chat_composer_remove_file
import com.labteto.dshmobile.shared.resources.chat_composer_remove_image
import com.labteto.dshmobile.shared.resources.chat_composer_send
import com.labteto.dshmobile.shared.resources.chat_composer_stop
import com.labteto.dshmobile.shared.resources.common_back
import com.labteto.dshmobile.shared.resources.harness_add_reference
import com.labteto.dshmobile.shared.resources.hold_send_label
import com.labteto.dshmobile.shared.resources.hold_send_queue
import com.labteto.dshmobile.shared.resources.hold_send_steer
import com.labteto.dshmobile.shared.resources.ink_chat_steer_hint
import com.labteto.dshmobile.shared.resources.permission_preset
import com.labteto.dshmobile.shared.resources.photos_preparing
import com.labteto.dshmobile.shared.resources.ux_b_open_reference
import com.labteto.dshmobile.shared.resources.ux_b_remove_reference
import com.labteto.dshmobile.ui.components.ContextMeter
import com.labteto.dshmobile.ui.components.ContextMeterBarHeight
import com.labteto.dshmobile.ui.components.ContextMeterBarWidth
import com.labteto.dshmobile.ui.components.DsIcons
import com.labteto.dshmobile.ui.components.FeatherIcons
import com.labteto.dshmobile.ui.components.clickable
import com.labteto.dshmobile.ui.components.clickableWithHold
import com.labteto.dshmobile.ui.components.contextUsedText
import com.labteto.dshmobile.ui.components.horizontalWheelScroll
import com.labteto.dshmobile.ui.components.pressScale
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import com.labteto.dshmobile.ui.input.ComposerKeyOutcome
import com.labteto.dshmobile.ui.input.decideComposerKey
import com.labteto.dshmobile.ui.input.hardwareKeyboardAttached
import com.labteto.dshmobile.ui.input.insertNewline
import com.labteto.dshmobile.ui.input.isPasteChord
import com.labteto.dshmobile.ui.input.toComposerKeyPress
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource

private val ComposerCardPadding = PaddingValues(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 4.dp)
private val ActionRowMinHeight = 48.dp
private val ComposerGutter = 8.dp
private val TrayOverlap = 16.dp
private val TrayShape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
private val ChipHeight = 48.dp
private val WindowSettleMillis = 120L

/**
 * The message composer, laid out in Material 3: the + and the permission chip on the
 * left, the send affordance on the right.
 *
 * The model selector is deliberately not here — it moved to the top bar, which leaves this row
 * for the two controls you change mid-conversation and keeps the composer from wrapping on a
 * narrow phone.
 *
 * Shared by both apps (issue #141). What a platform cannot offer yet is a null here and is not drawn:
 * the + sheet ([onOpenSheet]), the @ picker ([onAddReference]), the page's attach button
 * ([onAttachFile]), pasting files ([onPasteFiles]) and dictation ([dictation]). Android passes all of
 * them. iOS passes none of them for now, and no [onSend] either until it sends (M6b).
 */
@Composable
fun Composer(
    draft: String,
    onDraftChange: (String) -> Unit,
    attachments: List<PendingAttachment>,
    onRemoveAttachment: (Int) -> Unit,
    onRetryAttachment: (Int) -> Unit,
    permissions: PermissionSelect?,
    pendingPermission: String?,
    onPermissionPick: (String) -> Unit,
    contextBreakdown: ContextBreakdownView?,
    contextPressure: ContextPressureView?,
    running: Boolean,
    enabled: Boolean,
    /** Opens the + sheet (commands, attachments, delivery modes). Null leaves the + button out. */
    onOpenSheet: (() -> Unit)?,
    /** Null draws send disabled whatever the draft holds: a host that cannot send yet. */
    onSend: ((String) -> Unit)?,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    preparing: Boolean = false,
    /**
     * A send is on its way to the host. Send and the attach buttons wait for it, but the text field
     * does not: it used to be disabled with them, and a focused field that goes disabled loses its
     * focus and drops the keyboard, so every message needed a tap on the field before the next one.
     */
    submitting: Boolean = false,
    cursor: Int = draft.length,
    onCursorChange: (Int) -> Unit = {},
    references: List<DraftReference> = emptyList(),
    onOpenReference: (DraftReference) -> Unit = {},
    /** Opens the @ reference picker. Null leaves the @ buttons out, on the card and on the page. */
    onAddReference: (() -> Unit)? = {},
    /**
     * Sends with a delivery mode chosen for this one message, from holding send mid-turn. Null
     * leaves send with its tap alone.
     */
    onSendWith: ((text: String, mode: String) -> Unit)? = null,
    /** Bumped to move focus into the field, after something outside it fills the draft. */
    focusTick: Int = 0,
    /**
     * Drawn as the lifted drawer over the transcript rather than in the column's flow. Only the
     * elevation differs: in flow the card sits on the conversation, lifted it floats above it.
     */
    lifted: Boolean = false,
    /**
     * How many lines the editor is painting right now. The chat screen lifts the composer at two,
     * so the count that decides the drawer is the one the person can see — wrapped lines included —
     * and not the number of hard breaks in the string.
     */
    onLineCountChange: (Int) -> Unit = {},
    /**
     * Picks a file to send with this message, for the full-screen page's own attach button. Null
     * (the default) hides it there; the composer card reaches the same picker through its + sheet.
     */
    onAttachFile: (() -> Unit)? = null,
    /**
     * Called when Ctrl+V pastes and the host's clipboard holds a copied image or file instead of text.
     * The host reads its own clipboard (on Android the files are content:// addresses). Returns true
     * when it took them (they are in the tray), false to let the field paste whatever it can.
     */
    onPasteFiles: (() -> Boolean)? = null,
    /**
     * Dictation, as the host offers it: the phone's speech service on Android. Null (the default)
     * leaves the composer without a microphone; so does a host that has no recognition service,
     * whatever this says.
     */
    dictation: ComposerVoiceSource? = null,
) {
    var editor by remember { mutableStateOf(TextFieldValue(draft, androidx.compose.ui.text.TextRange(cursor))) }
    LaunchedEffect(draft, cursor) {
        if (editor.text != draft || editor.selection.end != cursor) {
            editor = editor.copy(text = draft, selection = androidx.compose.ui.text.TextRange(cursor.coerceIn(0, draft.length)))
        }
    }
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    // A hardware keyboard changes what Enter means: it sends, and Shift+Enter adds a line. The
    // platform reports one while a keyboard is attached (a Chromebook always has one) and none on a
    // bare phone, so the soft keyboard's behaviour is never touched.
    val hardwareKeyboard = hardwareKeyboardAttached()
    // A file that is still uploading has no receipt to cite yet, and one that failed never will;
    // the send affordance waits for the chips rather than sending a message that names neither.
    val attachmentsSettled = attachments.none { it is PendingAttachment.File && it.state !is FileUploadState.Ready }
    val canSend = onSend != null && enabled && !submitting && !preparing &&
        (draft.isNotBlank() || attachments.isNotEmpty()) && attachmentsSettled
    // The buttons that start something wait for a send in flight; the field itself stays live.
    val controlsEnabled = enabled && !submitting
    val currentDraft by rememberUpdatedState(draft)
    val currentOnDraftChange by rememberUpdatedState(onDraftChange)
    val currentOnSend by rememberUpdatedState(onSend)

    // Every edit, wherever it is typed, goes through the reference-aware one: a draft holding @
    // chips keeps its chip ranges adjusted when a character is inserted, and the page must not be
    // the one place that wrecks them.
    val applyEdit: (TextFieldValue) -> Unit = { edited ->
        val normalized = atomicReferenceEdit(editor.text, edited, references)
        editor = normalized
        onDraftChange(normalized.text)
        onCursorChange(normalized.selection.end)
    }

    // Dictation puts its text in through the same door as typing, at the caret as it is when the
    // take ends, so a recognised phrase is ordinary editable text and the chips stay whole.
    val voice = dictation?.rememberVoice(enabled) { spoken ->
        dictation.insert(editor.text, editor.selection.end, spoken)?.let { applyEdit(it) }
    }
    val currentVoice by rememberUpdatedState(voice)

    // One clear-then-deliver path for the send button, the hold menu and the full-screen page. The
    // field only follows the draft a frame later, and an IME update landing in that frame (the
    // keyboard finishing its composing word) carried the sent text back in, so it is cleared here
    // as well as through the draft. A take still running is dropped first: its text would otherwise
    // land in the next draft.
    fun submitDraft(deliver: (String) -> Unit) {
        currentVoice?.cancel?.invoke()
        val text = currentDraft
        editor = TextFieldValue("")
        currentOnDraftChange("")
        haptics.confirm()
        deliver(text)
    }
    var sendMenuOpen by remember { mutableStateOf(false) }
    var fieldFocused by remember { mutableStateOf(false) }
    val fieldFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // Text put back from the transcript is there to be edited, so the field takes focus and the
    // keyboard comes up with it rather than waiting for a tap on the field. Both, because a field
    // that kept focus after the keyboard was dismissed ignores a focus request and stays closed.
    LaunchedEffect(focusTick) {
        if (focusTick > 0 && enabled) {
            runCatching { fieldFocus.requestFocus() }
            if (!hardwareKeyboard) keyboard?.show()
        }
    }

    // What the drawer and the full-screen button both hang off: how many lines the draft paints.
    // The field pads its content before laying text out; the trailing icon takes the place of the
    // end padding. The width is read off the field itself rather than guessed from the screen.
    val measurer = rememberTextMeasurer()
    var fieldWidthPx by remember { mutableStateOf(0) }
    val micVoice = voice?.takeIf { enabled }
    val micShown = micVoice != null
    val textWidthPx = fieldWidthPx - with(LocalDensity.current) {
        (if (micShown) 64.dp else 32.dp).roundToPx()
    }
    val inputStyle = MaterialTheme.typography.bodyMedium
    val lineCount = remember(draft, textWidthPx, measurer, inputStyle) {
        if (textWidthPx <= 0 || draft.isEmpty()) {
            1
        } else {
            runCatching {
                measurer.measure(
                    text = androidx.compose.ui.text.AnnotatedString(draft),
                    style = inputStyle,
                    maxLines = 8,
                    constraints = Constraints(maxWidth = textWidthPx),
                ).lineCount
            }.getOrDefault(1).coerceAtLeast(1)
        }
    }
    var fullScreen by remember { mutableStateOf(false) }
    val pageState = remember { MutableTransitionState(false) }
    var pageWindowReady by remember { mutableStateOf(false) }
    val pageComposed = fullScreen || pageState.currentState || pageState.targetState
    LaunchedEffect(fullScreen) {
        if (fullScreen) {
            if (!pageState.currentState) snapshotFlow { pageWindowReady }.first { it }
            pageState.targetState = true
        } else {
            pageState.targetState = false
        }
    }
    val expanded = lineCount > 1
    LaunchedEffect(lineCount) { onLineCountChange(lineCount) }

    // Closing the page gives the field its keyboard back. It waits for the page's window to be gone
    // (the exit animation included): the field cannot take the keyboard from a window still on top.
    var pageWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(pageComposed) {
        if (pageWasOpen && !pageComposed && enabled) {
            runCatching { fieldFocus.requestFocus() }
            if (!hardwareKeyboard) keyboard?.show()
        }
        pageWasOpen = pageComposed
    }

    // What is attached lives in a tray directly above the card, not inside it: the tray is measured
    // first and counts in the block's height, so the cap below still leaves the card its action row.
    TrayAboveCard(
        modifier = modifier.fillMaxWidth().padding(horizontal = ComposerGutter, vertical = 4.dp),
        tray = { AttachmentTray(attachments, onRemoveAttachment, onRetryAttachment) },
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().animateContentSize(),
            shape = RoundedCornerShape(26.dp),
            color = scheme.surfaceBright,
            border = BorderStroke(1.dp, if (fieldFocused) scheme.primary else scheme.outlineVariant.copy(alpha = 0.55f)),
            shadowElevation = if (lifted) 6.dp else 0.dp,
        ) {
            BoxWithConstraints {
                // Reserve the action row before measuring any draft content, including attachments.
                // A weight needs a bound to divide: an unbounded caller keeps the plain wrapping column.
                val bounded = constraints.hasBoundedHeight
                Column(
                    Modifier.padding(ComposerCardPadding),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Column(
                        Modifier
                            .then(if (bounded) Modifier.weight(1f, fill = false) else Modifier)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (references.isNotEmpty()) {
                            val referenceScroll = rememberScrollState()
                            Row(
                                Modifier.fillMaxWidth().horizontalWheelScroll(referenceScroll).horizontalScroll(referenceScroll),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                references.forEach { reference ->
                                    val type = referenceKindLabel(reference.kind)
                                    val openLabel = stringResource(Res.string.ux_b_open_reference, type, reference.label)
                                    Surface(
                                        shape = CircleShape,
                                        color = scheme.surfaceContainerHighest,
                                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Row(
                                                Modifier
                                                    .heightIn(min = 48.dp)
                                                    .widthIn(min = 48.dp, max = 210.dp)
                                                    .clip(CircleShape)
                                                    .clickable { onOpenReference(reference) }
                                                    .semantics(mergeDescendants = true) { contentDescription = openLabel }
                                                    .padding(horizontal = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Icon(
                                                    referenceKindIcon(reference.kind),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                    tint = scheme.onSurfaceVariant,
                                                )
                                                Text(
                                                    technicalDisplay(reference.label),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = scheme.onSurfaceVariant,
                                                )
                                            }
                                            val removeLabel = stringResource(Res.string.ux_b_remove_reference, reference.label)
                                            IconButton(
                                                onClick = {
                                                    onDraftChange(draft.removeRange(reference.start, reference.end))
                                                    onCursorChange(reference.start)
                                                },
                                                modifier = Modifier.semantics { contentDescription = removeLabel },
                                            ) {
                                                Icon(DsIcons.Close, contentDescription = null, tint = scheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        TextField(
                            value = editor,
                            onValueChange = applyEdit,
                            visualTransformation = remember(references, scheme.primary, scheme.primaryContainer) {
                                ReferenceTransformation(
                                    references,
                                    androidx.compose.ui.text.SpanStyle(
                                        color = scheme.primary,
                                        background = scheme.primaryContainer,
                                    ),
                                )
                            }.let { base ->
                                // What is being heard is painted at the caret and is not in the draft
                                // until the take ends (see ComposerVoice.pending).
                                voice?.pending?.invoke(base, editor.text, editor.selection.end) ?: base
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .fillMaxWidth()
                                .onSizeChanged { fieldWidthPx = it.width }
                                .focusRequester(fieldFocus)
                                .onFocusChanged { fieldFocused = it.isFocused }
                                .onPreviewKeyEvent { event ->
                                    // Paste: a copied image or file goes to the attachment tray, anything with
                                    // text in it is left to the field's own paste.
                                    if (event.type == KeyEventType.KeyDown && isPasteChord(event)) {
                                        val files = onPasteFiles
                                        if (files != null && files()) return@onPreviewKeyEvent true
                                    }
                                    when (decideComposerKey(event.toComposerKeyPress(), hardwareKeyboard)) {
                                        ComposerKeyOutcome.Send -> {
                                            if (canSend) submitDraft { currentOnSend?.invoke(it) }
                                            true
                                        }
                                        ComposerKeyOutcome.Newline -> {
                                            applyEdit(insertNewline(editor))
                                            true
                                        }
                                        ComposerKeyOutcome.Swallow -> true
                                        ComposerKeyOutcome.Default -> false
                                    }
                                },
                            // No keyboardActions here. The field is multi-line, so the on-screen return
                            // key inserts a newline; with a hardware keyboard Enter and Ctrl/Cmd+Enter
                            // send and Shift+Enter adds a line (see decideComposerKey).
                            enabled = enabled,
                            placeholder = {
                                Text(
                                    stringResource(
                                        if (running) Res.string.ink_chat_steer_hint else Res.string.chat_composer_hint,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant,
                                )
                            },
                            minLines = 1,
                            maxLines = 8,
                            trailingIcon = if (expanded || micShown) {
                                {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (micVoice != null) micVoice.micButton()
                                        if (expanded) {
                                            val expandLabel = stringResource(Res.string.chat_composer_expand)
                                            IconButton(
                                                onClick = { fullScreen = true },
                                                modifier = Modifier.semantics { contentDescription = expandLabel },
                                            ) {
                                                Icon(
                                                    DsIcons.OpenInFull,
                                                    contentDescription = null,
                                                    tint = scheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                null
                            },
                            textStyle = inputStyle,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                disabledContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent,
                                cursorColor = scheme.primary,
                                focusedTextColor = scheme.onSurface,
                                unfocusedTextColor = scheme.onSurface,
                            ),
                        )
                        if (preparing) {
                            Text(
                                stringResource(Res.string.photos_preparing),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }

                    // While a take runs, and for the few seconds a message lives. It sits with the row
                    // of controls, which are measured first, so the editor is what gives way for it.
                    if (micVoice != null && micVoice.stripVisible) micVoice.strip()

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().heightIn(min = ActionRowMinHeight),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (onOpenSheet != null) {
                            val commandsLabel = stringResource(Res.string.chat_composer_commands)
                            ExpressiveTonalIconButton(
                                onClick = { haptics.tap(); onOpenSheet() },
                                enabled = controlsEnabled,
                                modifier = Modifier.semantics { contentDescription = commandsLabel },
                            ) {
                                Icon(DsIcons.Add, contentDescription = null)
                            }
                        }

                        if (onAddReference != null) {
                            val addLabel = stringResource(Res.string.harness_add_reference)
                            ExpressiveTonalIconButton(
                                onClick = { haptics.tap(); onAddReference() },
                                enabled = controlsEnabled,
                                modifier = Modifier.semantics { contentDescription = addLabel },
                            ) {
                                Icon(FeatherIcons.AtSign, contentDescription = null)
                            }
                        }

                        // The flexible space between the controls and send. The chip is the thing that
                        // lives here; the context meter only borrows what the chip leaves over, and only
                        // once the window is filling up (see ChipThenMeter and showsContextMeter).
                        val contextUsed = contextPressure?.usedRatio?.let { (it * 100).toInt() }
                        ChipThenMeter(
                            modifier = Modifier.weight(1f),
                            chip = {
                                PermissionChip(
                                    select = permissions,
                                    pending = pendingPermission,
                                    enabled = controlsEnabled,
                                    onPick = onPermissionPick,
                                )
                            },
                            meter = if (showsContextMeter(contextPressure) && contextUsed != null) {
                                {
                                    val used = contextUsedText(contextUsed)
                                    ContextMeter(
                                        contextBreakdown,
                                        contextPressure,
                                        Modifier.semantics { contentDescription = used },
                                    )
                                }
                            } else {
                                null
                            },
                        )

                        // Send is always present; stop joins it while a turn runs. Mid-turn a message
                        // can steer the running turn or wait for it to end in the + sheet, and holding
                        // send makes the choice for this message alone.
                        val sendFill by animateColorAsState(
                            if (canSend) scheme.primary else scheme.onSurface.copy(alpha = 0.12f),
                            tween(180),
                            label = "sendFill",
                        )
                        val sendTint by animateColorAsState(
                            if (canSend) scheme.onPrimary else scheme.onSurface.copy(alpha = 0.38f),
                            tween(180),
                            label = "sendTint",
                        )
                        val sendScale by animateFloatAsState(
                            if (canSend) 1f else 0.92f,
                            spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium),
                            label = "sendScale",
                        )
                        val sendWith = onSendWith?.takeIf { running && canSend }
                        val sendLabel = stringResource(Res.string.chat_composer_send)
                        val holdLabel = stringResource(Res.string.hold_send_label)
                        Box {
                            SendButton(
                                description = sendLabel,
                                enabled = canSend,
                                background = sendFill,
                                tint = sendTint,
                                onClick = { submitDraft { currentOnSend?.invoke(it) } },
                                onLongClick = sendWith?.let { { sendMenuOpen = true } },
                                longClickLabel = holdLabel,
                                modifier = Modifier.graphicsLayer { scaleX = sendScale; scaleY = sendScale },
                            )
                            // A turn that ends under the open menu takes it away: steering an idle
                            // session is refused, and queueing is then just a send.
                            LaunchedEffect(sendWith == null) { if (sendWith == null) sendMenuOpen = false }
                            if (sendMenuOpen && sendWith != null) {
                                val deliverWith = sendWith
                                DropdownMenu(
                                    expanded = true,
                                    onDismissRequest = { sendMenuOpen = false },
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(
                                                    stringResource(Res.string.hold_send_steer),
                                                    style = MaterialTheme.typography.bodyLarge,
                                                )
                                                Text(
                                                    stringResource(Res.string.chat_composer_mode_steer_hint),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = scheme.onSurfaceVariant,
                                                )
                                            }
                                        },
                                        leadingIcon = { Icon(DsIcons.Bolt, contentDescription = null) },
                                        onClick = {
                                            sendMenuOpen = false
                                            submitDraft { text -> deliverWith(text, "steer") }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(
                                                    stringResource(Res.string.hold_send_queue),
                                                    style = MaterialTheme.typography.bodyLarge,
                                                )
                                                Text(
                                                    stringResource(Res.string.chat_composer_mode_queue_hint),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = scheme.onSurfaceVariant,
                                                )
                                            }
                                        },
                                        leadingIcon = { Icon(DsIcons.Schedule, contentDescription = null) },
                                        onClick = {
                                            sendMenuOpen = false
                                            submitDraft { text -> deliverWith(text, "queue") }
                                        },
                                    )
                                }
                            }
                        }

                        // Grows its own width in and out, so the controls beside it slide over rather than
                        // jumping by a button's width the moment a turn starts or ends.
                        AnimatedVisibility(
                            visible = running,
                            enter = fadeIn(tween(150)) + expandHorizontally(tween(200)) + scaleIn(tween(150), initialScale = 0.85f),
                            exit = fadeOut(tween(150)) + shrinkHorizontally(tween(200)) + scaleOut(tween(150), targetScale = 0.85f),
                        ) {
                            val stopLabel = stringResource(Res.string.chat_composer_stop)
                            FilledIconButton(
                                onClick = {
                                    haptics.reject()
                                    onStop()
                                },
                                modifier = Modifier.semantics { contentDescription = stopLabel },
                                shapes = IconButtonDefaults.shapes(
                                    shape = IconButtonDefaults.smallRoundShape,
                                    pressedShape = IconButtonDefaults.smallPressedShape,
                                ),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = scheme.error,
                                    contentColor = scheme.onError,
                                ),
                            ) {
                                Icon(DsIcons.Stop, contentDescription = null)
                            }
                        }
                    }
                }
            }
        }
    }

    // The page edits the value the field is holding, not a copy of it: closing it puts the caret
    // back where the person left it, and a send from the page takes the same clear-then-deliver
    // path the send button does, so the drawer behind it cannot keep a draft that was already sent.
    if (pageComposed) {
        DisposableEffect(Unit) { onDispose { pageWindowReady = false } }
        FullScreenComposer(
            visibleState = pageState,
            onWindowReady = { pageWindowReady = true },
            value = editor,
            onValueChange = applyEdit,
            enabled = enabled,
            canSend = canSend,
            attachments = attachments,
            onRemoveAttachment = onRemoveAttachment,
            onRetryAttachment = onRetryAttachment,
            onAddReference = onAddReference,
            onAttachFile = onAttachFile,
            permissions = permissions,
            pendingPermission = pendingPermission,
            onPermissionPick = onPermissionPick,
            onSend = {
                submitDraft { text ->
                    currentOnSend?.invoke(text)
                    fullScreen = false
                }
            },
            onDismiss = { fullScreen = false },
        )
    }
}

/** Material 3 send button with the same hold behaviour as the rest of the composer. */
@Composable
private fun SendButton(
    description: String,
    enabled: Boolean,
    background: Color,
    tint: Color,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    longClickLabel: String,
    modifier: Modifier = Modifier,
) {
    if (onLongClick == null) {
        FilledIconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.semantics { contentDescription = description },
            shapes = IconButtonDefaults.shapes(
                shape = IconButtonDefaults.smallRoundShape,
                pressedShape = IconButtonDefaults.smallPressedShape,
            ),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = background,
                contentColor = tint,
                disabledContainerColor = background,
                disabledContentColor = tint,
            ),
        ) {
            Icon(DsIcons.ArrowUpward, contentDescription = null)
        }
    } else {
        val interaction = remember { MutableInteractionSource() }
        Box(
            modifier = modifier
                .size(48.dp)
                .clip(CircleShape)
                .semantics { contentDescription = description }
                .clickableWithHold(
                    holdLabel = longClickLabel,
                    onHold = onLongClick,
                    enabled = enabled,
                    role = androidx.compose.ui.semantics.Role.Button,
                    interactionSource = interaction,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.pressScale(interaction, 0.9f).size(40.dp),
                shape = CircleShape,
                color = background,
                contentColor = tint,
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(DsIcons.ArrowUpward, contentDescription = null, tint = tint)
                }
            }
        }
    }
}

/**
 * The composer with a page to itself, for a prompt too long to read in a card.
 *
 * It exists because of #87's other half: once a draft is several lines the card is no place to
 * write in — it is capped by the conversation above and the keyboard below — while the send row is
 * the thing that must never move. Here the draft gets every pixel between the bars, the keyboard
 * insets are applied through the Material 3 dialog window, and the send row sits above the keyboard
 * rather than under it.
 *
 * The page takes the composer's own value and change handler, so there is only ever one draft:
 * typing here is typing there, and dismissing is not a save.
 */
@Composable
private fun FullScreenComposer(
    visibleState: MutableTransitionState<Boolean>,
    onWindowReady: () -> Unit,
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    enabled: Boolean,
    canSend: Boolean,
    attachments: List<PendingAttachment>,
    onRemoveAttachment: (Int) -> Unit,
    onRetryAttachment: (Int) -> Unit,
    onAddReference: (() -> Unit)?,
    onAttachFile: (() -> Unit)?,
    permissions: PermissionSelect?,
    pendingPermission: String?,
    onPermissionPick: (String) -> Unit,
    onSend: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var viewportPx by remember { mutableStateOf(0) }
    // Opened to be typed in, so the keyboard comes up with the page rather than a tap later.
    LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos { }
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }
    // A field scrolls to its caret when the selection changes, not when it is measured, and this
    // one is measured twice — once with the page, once more when the keyboard takes its height.
    LaunchedEffect(viewportPx) {
        if (viewportPx <= 0 || value.text.isEmpty()) return@LaunchedEffect
        val caret = value.selection.end.coerceIn(0, value.text.length)
        onValueChange(value.copy(selection = androidx.compose.ui.text.TextRange(if (caret > 0) caret - 1 else 1)))
        androidx.compose.runtime.withFrameNanos { }
        onValueChange(value.copy(selection = androidx.compose.ui.text.TextRange(caret)))
    }
    FullScreenPage(onDismissRequest = onDismiss, visibleState = visibleState, onWindowReady = onWindowReady) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val backLabel = stringResource(Res.string.common_back)
            ExpressiveTonalIconButton(
                onClick = onDismiss,
                modifier = Modifier.semantics { contentDescription = backLabel },
            ) {
                Icon(DsIcons.ArrowBack, contentDescription = null, tint = scheme.onSurfaceVariant)
            }
            Text(
                stringResource(Res.string.chat_composer_fullscreen_title),
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onAddReference != null) {
                val addLabel = stringResource(Res.string.harness_add_reference)
                ExpressiveTonalIconButton(
                    onClick = { haptics.tap(); onAddReference() },
                    enabled = enabled,
                    modifier = Modifier.semantics { contentDescription = addLabel },
                ) {
                    Icon(FeatherIcons.AtSign, contentDescription = null)
                }
            }
            if (onAttachFile != null) {
                val attachLabel = stringResource(Res.string.chat_composer_attach_file)
                ExpressiveTonalIconButton(
                    onClick = { haptics.tap(); onAttachFile() },
                    enabled = enabled,
                    modifier = Modifier.semantics { contentDescription = attachLabel },
                ) {
                    Icon(DsIcons.AttachFile, contentDescription = null)
                }
            }
            PermissionChip(
                select = permissions,
                pending = pendingPermission,
                enabled = enabled,
                onPick = onPermissionPick,
                iconOnly = true,
            )
            val sendLabel = stringResource(Res.string.chat_composer_send)
            FilledIconButton(
                onClick = onSend,
                enabled = canSend,
                modifier = Modifier.semantics { contentDescription = sendLabel },
                shapes = IconButtonDefaults.shapes(
                    shape = IconButtonDefaults.smallRoundShape,
                    pressedShape = IconButtonDefaults.smallPressedShape,
                ),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = scheme.primary,
                    contentColor = scheme.onPrimary,
                ),
            ) {
                Icon(DsIcons.ArrowUpward, contentDescription = null)
            }
        }
        // What is going to be sent with this message stays visible on the page too.
        TrayAboveCard(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = ComposerGutter, vertical = 4.dp),
            tray = { AttachmentTray(attachments, onRemoveAttachment, onRetryAttachment) },
            fillCard = true,
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(22.dp),
                color = scheme.surfaceBright,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
            ) {
                TextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { viewportPx = it.height }
                        .focusRequester(focus)
                        // The page is for long text, so plain Enter keeps adding a line here; the
                        // send chord still sends, and Escape (the window's) goes back to the card.
                        .onPreviewKeyEvent { event ->
                            when (decideComposerKey(event.toComposerKeyPress(), hardwareKeyboard = false)) {
                                ComposerKeyOutcome.Send -> {
                                    if (canSend) onSend()
                                    true
                                }
                                ComposerKeyOutcome.Swallow -> true
                                else -> false
                            }
                        },
                    enabled = enabled,
                    placeholder = {
                        Text(
                            stringResource(Res.string.chat_composer_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyMedium,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        cursorColor = scheme.primary,
                        focusedTextColor = scheme.onSurface,
                        unfocusedTextColor = scheme.onSurface,
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullScreenPage(
    onDismissRequest: () -> Unit,
    visibleState: MutableTransitionState<Boolean>,
    onWindowReady: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    BasicAlertDialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val ready by rememberUpdatedState(onWindowReady)
        LaunchedEffect(Unit) {
            delay(WindowSettleMillis)
            ready()
        }
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = scheme.surfaceContainerLow,
            contentColor = scheme.onSurface,
        ) {
            AnimatedVisibility(
                visibleState = visibleState,
                modifier = Modifier.fillMaxSize(),
                enter = slideInVertically(tween(300, easing = FastOutSlowInEasing)) { it / 8 } +
                    fadeIn(tween(220, easing = FastOutSlowInEasing)),
                exit = slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it / 8 } +
                    fadeOut(tween(180, easing = FastOutSlowInEasing)),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
                    content = content,
                )
            }
        }
    }
}

/**
 * The permission preset chip.
 *
 * Renders nothing when the projection key is absent: that means the harness composes no permission
 * service at all, and a dead control would be worse than none. Labels come from the wire, because
 * the preset table is deployment-configurable — mapping ids to local strings would mislabel any
 * deployment that renamed one.
 */
@Composable
private fun PermissionChip(
    select: PermissionSelect?,
    pending: String?,
    enabled: Boolean,
    onPick: (String) -> Unit,
    /** The full-screen page's bar: the shield alone, with the preset name only in its description. */
    iconOnly: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    if (select == null) return
    var menuOpen by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf<String?>(null) }
    val effective = pending ?: select.currentValue
    val option = select.options.firstOrNull { it.value == effective }
    val label = permissionPresetLabel(effective, option?.name)

    Box {
        if (iconOnly) {
            // No room for the preset name in a bar of icons, so the shield carries the mode twice
            // over: the colour a glance can read, and a description a screen reader can.
            ExpressiveTonalIconButton(
                onClick = {
                    haptics.tap()
                    menuOpen = true
                },
                enabled = enabled,
                modifier = Modifier.semantics { contentDescription = label },
                containerColor = if (effective == FULL_ACCESS_PRESET) scheme.tertiaryContainer else scheme.surfaceContainerHighest,
                contentColor = if (effective == FULL_ACCESS_PRESET) scheme.onTertiaryContainer else scheme.onSurfaceVariant,
            ) {
                Icon(
                    DsIcons.Shield,
                    contentDescription = null,
                    tint = if (effective == FULL_ACCESS_PRESET) scheme.onTertiaryContainer else scheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        } else {
            val fullAccess = effective == FULL_ACCESS_PRESET
            AssistChip(
                onClick = {
                    haptics.tap()
                    menuOpen = true
                },
                // Never gated on pending: the switch in flight always ends, and a chip that went
                // dead while it waited took the whole control with it. A second pick replaces the first.
                enabled = enabled,
                shape = CircleShape,
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = if (fullAccess) scheme.tertiaryContainer else scheme.surfaceContainerHigh,
                    labelColor = if (fullAccess) scheme.onTertiaryContainer else scheme.onSurface,
                    leadingIconContentColor = if (fullAccess) scheme.onTertiaryContainer else scheme.onSurfaceVariant,
                ),
                border = AssistChipDefaults.assistChipBorder(
                    enabled = enabled,
                    borderColor = if (fullAccess) scheme.tertiary.copy(alpha = 0.35f) else scheme.outlineVariant.copy(alpha = 0.55f),
                ),
                label = {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.wrapContentHeight(Alignment.CenterVertically),
                    )
                },
                leadingIcon = {
                    if (pending != null) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = scheme.primary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            DsIcons.Shield,
                            contentDescription = null,
                            tint = if (fullAccess) scheme.onTertiaryContainer else scheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
            )
        }

        if (menuOpen) {
            PermissionMenu(
                select = select,
                current = effective,
                onDismiss = { menuOpen = false },
                onPick = { value ->
                    menuOpen = false
                    haptics.selection()
                    // Full access removes the approval prompt entirely, so it gets an explicit
                    // acknowledgement the way the desktop client does.
                    if (value == FULL_ACCESS_PRESET) confirming = value else onPick(value)
                },
            )
        }
    }

    confirming?.let { target ->
        FullAccessConfirmDialog(
            onDismiss = { confirming = null },
            onConfirm = {
                confirming = null
                onPick(target)
            },
        )
    }
}

/**
 * The composer's meter is 44dp wide and 6dp tall, so a fill under 6/44 of the window is narrower
 * than the bar is tall and draws as nothing: what is left is a bare grey pill that looks like a
 * stray element. Below this the bar has nothing to say, and the details panel (which has the room
 * for a label) still shows the exact figure.
 */
internal const val ContextMeterMinRatio = ContextMeterBarHeight.toFloat() / ContextMeterBarWidth

/** Whether the composer's row carries the context meter for [pressure] at all. */
internal fun showsContextMeter(pressure: ContextPressureView?): Boolean =
    (pressure?.usedRatio ?: 0f) >= ContextMeterMinRatio

/**
 * The flexible slot of the action row: the permission [chip] first, the context [meter] after it.
 *
 * The chip decides what the row is for, so it is measured with the whole slot and keeps its full
 * label whenever that label fits. The meter then takes the slot's far edge (beside send) only if a
 * whole bar fits in what the chip left, and is dropped otherwise, never squeezed to a sliver.
 */
@Composable
private fun ChipThenMeter(
    modifier: Modifier,
    chip: @Composable () -> Unit,
    meter: (@Composable () -> Unit)?,
) {
    SubcomposeLayout(modifier) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val chipPlaceable = subcompose(ChipMeterSlot.Chip) { Box { chip() } }.first().measure(loose)
        val gap = 8.dp.roundToPx()
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else chipPlaceable.width
        val meterFits = meter != null &&
            chipPlaceable.width + gap + ContextMeterBarWidth.dp.roundToPx() <= width
        val meterPlaceable = if (meterFits) {
            subcompose(ChipMeterSlot.Meter) { Box { meter?.invoke() } }.first().measure(Constraints())
        } else {
            null
        }
        val height = maxOf(chipPlaceable.height, meterPlaceable?.height ?: 0)
            .coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            chipPlaceable.placeRelative(0, (height - chipPlaceable.height) / 2)
            meterPlaceable?.placeRelative(width - meterPlaceable.width, (height - meterPlaceable.height) / 2)
        }
    }
}

private enum class ChipMeterSlot { Chip, Meter }

// ---------------------------------------------------------------------------
// Attachments: the tray above the card
// ---------------------------------------------------------------------------

/**
 * What the tray adds above the card once something is attached: 8dp, one 48dp chip, 8dp. The chat
 * screen adds it to the composer's caps, so a card keeps the room it has without a tray.
 */
val AttachmentTrayHeight = 8.dp + ChipHeight + 8.dp

/**
 * A [tray] directly above a [card], the card drawn over the tray's lower [TrayOverlap].
 *
 * The tray is measured first and the card gets what is left, so a tall tray can never take the
 * card's own room: the composer's action row lives in the card and is the thing that must never
 * lose its height (#87). The tray's height is whatever its animation reports, so while it unfolds
 * the card simply rides up with it. With [fillCard] the card takes all of the bounded room that is
 * left, which is how the full-screen page lays its editor out.
 */
@Composable
private fun TrayAboveCard(
    tray: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    fillCard: Boolean = false,
    card: @Composable () -> Unit,
) {
    Layout(
        content = {
            Box { tray() }
            Box { card() }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val overlap = TrayOverlap.roundToPx()
        val trayPlaceable = measurables[0].measure(constraints.copy(minHeight = 0))
        val trayShown = if (trayPlaceable.height == 0) 0 else trayPlaceable.height - minOf(overlap, trayPlaceable.height)
        val bounded = constraints.hasBoundedHeight
        val room = if (bounded) (constraints.maxHeight - trayShown).coerceAtLeast(0) else Constraints.Infinity
        val cardPlaceable = measurables[1].measure(
            constraints.copy(minHeight = if (fillCard && bounded) room else 0, maxHeight = room),
        )
        val width = maxOf(trayPlaceable.width, cardPlaceable.width).coerceIn(constraints.minWidth, constraints.maxWidth)
        layout(width, trayShown + cardPlaceable.height) {
            trayPlaceable.place(0, 0)
            cardPlaceable.place(0, trayShown)
        }
    }
}

/**
 * Everything picked for this message, in one horizontally scrolling strip that unfolds above the
 * composer card when the first file arrives and folds back into it when the last one leaves.
 */
@Composable
private fun AttachmentTray(
    attachments: List<PendingAttachment>,
    onRemove: (Int) -> Unit,
    onRetry: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val remembered = remember { arrayOfNulls<List<PendingAttachment>>(1) }
    if (attachments.isNotEmpty()) remembered[0] = attachments.toList()
    val shown = remembered[0].orEmpty()
    val liveCount by rememberUpdatedState(attachments.size)
    AnimatedVisibility(
        visible = attachments.isNotEmpty(),
        enter = expandVertically(tween(240, easing = FastOutSlowInEasing), expandFrom = Alignment.Bottom) +
            fadeIn(tween(200, easing = FastOutSlowInEasing)),
        exit = shrinkVertically(tween(220, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Bottom) +
            fadeOut(tween(160, easing = FastOutSlowInEasing)),
    ) {
        // Once the fold has finished the chips (and the encoded images behind them) are not kept.
        DisposableEffect(Unit) {
            onDispose { if (liveCount == 0) remembered[0] = null }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = TrayShape,
            color = scheme.surfaceContainerLow,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
        ) {
            val keys = remember(shown) { attachmentKeys(shown) }
            val trayState = androidx.compose.foundation.lazy.rememberLazyListState()
            LazyRow(
                state = trayState,
                modifier = Modifier.horizontalWheelScroll(trayState),
                contentPadding = PaddingValues(start = 12.dp, top = 8.dp, end = 12.dp, bottom = 8.dp + TrayOverlap),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(shown, key = { index, _ -> keys[index] }) { index, attachment ->
                    AttachmentChip(
                        attachment = attachment,
                        // The tray outlives its list by an animation: a tap on a chip that is already
                        // folding away must not reach for an index that is no longer there.
                        onRemove = { if (index < liveCount) onRemove(index) },
                        onRetry = { if (index < liveCount) onRetry(index) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

/**
 * Stable, unique keys for the lazy row, so a chip that stays keeps its place while its neighbours
 * come and go. A file's key is its upload id, which survives its state changing. An image has no
 * id, so it is keyed by identity; the suffix makes a duplicate impossible.
 */
private fun attachmentKeys(items: List<PendingAttachment>): List<Any> {
    val seen = HashSet<Any>()
    return items.map { item ->
        val base: Any = when (item) {
            is PendingAttachment.File -> "file:" + item.id
            is PendingAttachment.Image -> "image:" + identityHash(item)
        }
        var key = base
        var n = 1
        while (!seen.add(key)) key = "${base}#${n++}"
        key
    }
}

/** One chip in the tray: what it is, and a remove button on its trailing edge. */
@Composable
private fun AttachmentChip(
    attachment: PendingAttachment,
    onRemove: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val failed = (attachment as? PendingAttachment.File)?.state is FileUploadState.Failed
    Surface(
        modifier = modifier.height(ChipHeight),
        shape = RoundedCornerShape(16.dp),
        color = scheme.surfaceBright,
        border = BorderStroke(1.dp, if (failed) scheme.error else scheme.outlineVariant.copy(alpha = 0.55f)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            when (attachment) {
                is PendingAttachment.Image -> Box(Modifier.size(ChipHeight).background(scheme.surfaceContainerHigh)) {
                    attachment.preview?.let {
                        Image(
                            bitmap = it,
                            contentDescription = attachment.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                is PendingAttachment.File -> FileAttachmentBody(attachment, onRetry)
            }
            RemoveButton(
                description = stringResource(
                    if (attachment is PendingAttachment.File) Res.string.chat_composer_remove_file
                    else Res.string.chat_composer_remove_image,
                ),
                onClick = onRemove,
            )
        }
    }
}

/** The small x that takes a pending attachment out of the message. */
@Composable
private fun RemoveButton(description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    IconButton(
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = description },
    ) {
        Icon(DsIcons.Close, contentDescription = null, tint = scheme.onSurfaceVariant)
    }
}

/**
 * A file chip's face: name, then either its size, its upload progress, or the failure. A failed
 * upload is retried by tapping the face itself; the remove button beside it stays where it is on
 * every kind.
 */
@Composable
private fun FileAttachmentBody(file: PendingAttachment.File, onRetry: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val failed = file.state is FileUploadState.Failed
    Row(
        modifier = Modifier
            .widthIn(min = 96.dp, max = 200.dp)
            .fillMaxHeight()
            .clickable(enabled = failed, onClick = onRetry)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (val state = file.state) {
            is FileUploadState.Uploading -> CircularProgressIndicator(
                progress = {
                    if (file.size > 0) (state.sent.toFloat() / file.size).coerceIn(0f, 1f) else 0f
                },
                modifier = Modifier.size(18.dp),
                color = scheme.primary,
                trackColor = scheme.surfaceContainerHighest,
                strokeWidth = 2.dp,
            )
            else -> Icon(
                DsIcons.Description,
                contentDescription = null,
                tint = if (failed) scheme.error else scheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        Column {
            Text(
                file.name,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                when (val state = file.state) {
                    is FileUploadState.Uploading -> stringResource(Res.string.chat_attachment_uploading)
                    is FileUploadState.Ready -> fileSizeText(state.file.bytes)
                    is FileUploadState.Failed -> stringResource(Res.string.chat_attachment_upload_failed)
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (failed) scheme.error else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
