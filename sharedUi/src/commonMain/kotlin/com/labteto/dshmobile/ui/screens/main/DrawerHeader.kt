@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.labteto.dshmobile.ui.screens.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.connection.ConnectionPhase
import com.labteto.dshmobile.data.SessionRow
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.chatlist_approve_long
import com.labteto.dshmobile.shared.resources.chatlist_needs_action
import com.labteto.dshmobile.shared.resources.chatlist_new_session
import com.labteto.dshmobile.shared.resources.chatlist_new_workspace
import com.labteto.dshmobile.shared.resources.chatlist_refresh
import com.labteto.dshmobile.shared.resources.chatlist_reorder_done
import com.labteto.dshmobile.shared.resources.chatlist_search_content_off
import com.labteto.dshmobile.shared.resources.chatlist_search_hint
import com.labteto.dshmobile.shared.resources.chatlist_sort_manual
import com.labteto.dshmobile.shared.resources.chatlist_sort_project
import com.labteto.dshmobile.shared.resources.chatlist_sort_title
import com.labteto.dshmobile.shared.resources.chatlist_sort_updated
import com.labteto.dshmobile.shared.resources.chatlist_subagents
import com.labteto.dshmobile.shared.resources.ink_chat_approve
import com.labteto.dshmobile.shared.resources.ink_chat_filter_all
import com.labteto.dshmobile.shared.resources.ink_chat_filter_needs_you
import com.labteto.dshmobile.shared.resources.ink_chat_filter_running
import com.labteto.dshmobile.shared.resources.ink_chat_more
import com.labteto.dshmobile.shared.resources.ink_chat_review
import com.labteto.dshmobile.shared.resources.settings_connection_disconnect
import com.labteto.dshmobile.shared.resources.ux_b_expanded
import com.labteto.dshmobile.shared.resources.ux_b_clear_search
import com.labteto.dshmobile.ui.components.DsIcons
import com.labteto.dshmobile.ui.components.FeatherIcons
import com.labteto.dshmobile.ui.components.MascotMark
import com.labteto.dshmobile.ui.components.MascotState
import com.labteto.dshmobile.ui.components.localizedCount
import com.labteto.dshmobile.ui.components.relativeTime
import org.jetbrains.compose.resources.stringResource

// ---------------------------------------------------------------------------
// Header controls
// ---------------------------------------------------------------------------

/** A row of chips that scrolls sideways and fades into [fadeColor] at its trailing edge. */
@Composable
fun FadingChipRow(
    fadeColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val fadeWidth = with(LocalDensity.current) { 32.dp.toPx() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawWithContent {
                drawContent()
                val start = if (rtl) 0f else size.width - fadeWidth
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = if (rtl) listOf(fadeColor, Color.Transparent) else listOf(Color.Transparent, fadeColor),
                        startX = start,
                        endX = start + fadeWidth,
                    ),
                    topLeft = Offset(start, 0f),
                    size = Size(fadeWidth, size.height),
                )
            }
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Where the drawer's title sits, how big it is and whether Sort has moved into the More menu: see [chooseTitleLayout]. */
internal enum class TitleLayout(val compact: Boolean, val stacked: Boolean, val wraps: Boolean, val sortFolded: Boolean) {
    /** The display size, every action beside it. What a phone's drawer has. */
    Beside(compact = false, stacked = false, wraps = false, sortFolded = false),

    /** The section-title size, still beside every action. A slightly narrower pane, or larger text. */
    BesideCompact(compact = true, stacked = false, wraps = false, sortFolded = false),

    /** The section-title size, beside Search and More, with the three orders in the More menu. A narrow docked pane. */
    BesideFolded(compact = true, stacked = false, wraps = false, sortFolded = true),

    /** The display size alone on its line, every action on the line below. */
    Stacked(compact = false, stacked = true, wraps = false, sortFolded = false),

    /** The section-title size alone on its line, every action below. */
    StackedCompact(compact = true, stacked = true, wraps = false, sortFolded = false),

    /** Too much text for any line at this size: the title wraps rather than lose a letter. */
    StackedWrapped(compact = true, stacked = true, wraps = true, sortFolded = false),
}

/**
 * The first layout, from the roomiest to the tightest, in which the title is not cut.
 */
internal fun chooseTitleLayout(
    fitsBeside: (compact: Boolean, folded: Boolean) -> Boolean,
    fitsAlone: (compact: Boolean) -> Boolean,
): TitleLayout = when {
    fitsBeside(false, false) -> TitleLayout.Beside
    fitsBeside(true, false) -> TitleLayout.BesideCompact
    fitsBeside(true, true) -> TitleLayout.BesideFolded
    fitsAlone(false) -> TitleLayout.Stacked
    fitsAlone(true) -> TitleLayout.StackedCompact
    else -> TitleLayout.StackedWrapped
}

/** Slack kept free on the title's line, so a title that fits by a hair is not clipped by rounding. */
private val TitleSlack = 4.dp

/**
 * The drawer's hero title, the secondary line under it, and the actions at its end.
 *
 * The title is never cut with an ellipsis: in a narrow pane it steps down a size, then Sort moves
 * into the More menu, then the title takes a line of its own and the actions go under it, then it
 * wraps; see [chooseTitleLayout].
 */
@Composable
fun DrawerTitleRow(
    title: String,
    subtitle: String,
    actionCount: Int,
    foldedActionCount: Int,
    compactTitle: Boolean = false,
    actions: @Composable RowScope.(sortFolded: Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val displayStyle = if (compactTitle) typography.titleLargeEmphasized else typography.headlineMediumEmphasized
    val compactStyle = if (compactTitle) typography.titleMedium else typography.titleLargeEmphasized
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val layout = remember(title, maxWidth, actionCount, foldedActionCount, density.density, density.fontScale, measurer) {
            fun fits(compact: Boolean, room: Dp): Boolean {
                val style = if (compact) compactStyle else displayStyle
                val needed = measurer.measure(title, style, softWrap = false, maxLines = 1).size.width
                return needed <= with(density) { (room - TitleSlack).roundToPx() }
            }
            chooseTitleLayout(
                fitsBeside = { compact, folded ->
                    fits(compact, maxWidth - ShellTouchTarget * (if (folded) foldedActionCount else actionCount))
                },
                fitsAlone = { compact -> fits(compact, maxWidth) },
            )
        }
        val titleStyle = (if (layout.compact) compactStyle else displayStyle)
            .copy(lineHeight = TextUnit.Unspecified)
        val titleText: @Composable () -> Unit = {
            Text(
                title,
                style = titleStyle,
                color = scheme.onSurface,
                maxLines = if (layout.wraps) Int.MAX_VALUE else 1,
                softWrap = layout.wraps,
                overflow = TextOverflow.Clip,
                modifier = if (layout.wraps) Modifier else Modifier.fillMaxWidth(),
            )
        }
        val subtitleText: @Composable (Modifier) -> Unit = { modifier ->
            Text(
                subtitle,
                style = typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = modifier.padding(top = 2.dp),
            )
        }
        if (layout.stacked) {
            Column(Modifier.fillMaxWidth()) {
                titleText()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    subtitleText(Modifier.weight(1f))
                    actions(layout.sortFolded)
                }
            }
        } else {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    titleText()
                    subtitleText(Modifier)
                }
                actions(layout.sortFolded)
            }
        }
    }
}

/** The two primary things a person starts from the drawer, kept above the list instead of in a menu. */
@Composable
internal fun DrawerQuickActions(
    onNewSession: () -> Unit,
    onNewWorkspace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            onClick = onNewSession,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            shape = RoundedCornerShape(22.dp),
        ) {
            Icon(DsIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                stringResource(Res.string.chatlist_new_session),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        FilledTonalButton(
            onClick = onNewWorkspace,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            shape = RoundedCornerShape(22.dp),
        ) {
            Icon(DsIcons.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                stringResource(Res.string.chatlist_new_workspace),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The session-order control: an icon that opens the three orders, the current one checked. */
@Composable
internal fun SortButton(sort: String, onPick: (sort: String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    val options = listOf(
        SORT_MANUAL to stringResource(Res.string.chatlist_sort_manual),
        SORT_UPDATED to stringResource(Res.string.chatlist_sort_updated),
        SORT_PROJECT to stringResource(Res.string.chatlist_sort_project),
    )
    Box {
        ExpressiveTonalIconButton(onClick = { expanded = true }) {
            Icon(
                DsIcons.SwapVert,
                contentDescription = stringResource(Res.string.chatlist_sort_title),
                tint = scheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label, style = MaterialTheme.typography.bodyLarge) },
                    trailingIcon = {
                        if (sort == value) Icon(DsIcons.Check, contentDescription = null, tint = scheme.primary)
                    },
                    onClick = {
                        expanded = false
                        onPick(value)
                    },
                )
            }
        }
    }
}

/**
 * The creation and list operations: New session, New project, the three orders when Sort is folded
 * into this menu, Refresh, and Disconnect where the host has no Settings route. Management entries
 * (Workspaces, Automations, Projects on this phone, Archived, Desktop) live in the drawer's Tools
 * section instead of crowding this menu.
 */
@Composable
internal fun MoreMenu(
    onNewSession: () -> Unit,
    onNewWorkspace: () -> Unit,
    onRefresh: () -> Unit,
    onDisconnect: (() -> Unit)? = null,
    sort: String? = null,
    onSort: (sort: String) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    val sortOptions = if (sort != null) listOf(
        SORT_MANUAL to stringResource(Res.string.chatlist_sort_manual),
        SORT_UPDATED to stringResource(Res.string.chatlist_sort_updated),
        SORT_PROJECT to stringResource(Res.string.chatlist_sort_project),
    ) else emptyList()
    Box {
        ExpressiveTonalIconButton(onClick = { expanded = true }) {
            Icon(
                DsIcons.MoreVert,
                contentDescription = stringResource(Res.string.ink_chat_more),
                tint = scheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.chatlist_new_session), style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = { Icon(DsIcons.Add, contentDescription = null) },
                onClick = {
                    expanded = false
                    onNewSession()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.chatlist_new_workspace), style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = { Icon(DsIcons.AddOutlined, contentDescription = null) },
                onClick = {
                    expanded = false
                    onNewWorkspace()
                },
            )
            sortOptions.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label, style = MaterialTheme.typography.bodyLarge) },
                    trailingIcon = {
                        if (sort == value) Icon(DsIcons.Check, contentDescription = null, tint = scheme.primary)
                    },
                    onClick = {
                        expanded = false
                        onSort(value)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.chatlist_refresh), style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = { Icon(DsIcons.Refresh, contentDescription = null) },
                onClick = {
                    expanded = false
                    onRefresh()
                },
            )
            if (onDisconnect != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.settings_connection_disconnect), style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = { Icon(FeatherIcons.Server, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onDisconnect()
                    },
                )
            }
        }
    }
}

/**
 * The quick filters with their live counts, and the reorder hint that takes their place while a row
 * is held. Archived is managed from the Tools section rather than a fourth chip.
 */
@Composable
internal fun DrawerFilterRow(
    filter: DrawerFilter,
    onFilter: (DrawerFilter) -> Unit,
    allCount: Int,
    runningCount: Int,
    needsYouCount: Int,
    holding: Boolean,
    hint: String,
    pressing: Boolean,
    onDone: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var hintShown by remember { mutableStateOf("") }
    if (hint.isNotEmpty()) hintShown = hint
    val chipsAlpha by animateFloatAsState(if (holding) 0f else 1f, tween(140), label = "chipsAlpha")
    Box(contentAlignment = Alignment.Center) {
        FadingChipRow(fadeColor = scheme.surfaceContainerLow, modifier = Modifier.alpha(chipsAlpha)) {
            ExpressivePill(
                selected = filter == DrawerFilter.All,
                onClick = { onFilter(DrawerFilter.All) },
                containerColor = if (filter == DrawerFilter.All) scheme.primaryContainer else scheme.surfaceBright,
                contentColor = if (filter == DrawerFilter.All) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                borderColor = if (filter == DrawerFilter.All) scheme.primary.copy(alpha = 0.35f) else scheme.outlineVariant.copy(alpha = 0.55f),
            ) {
                Text(
                    stringResource(Res.string.ink_chat_filter_all, localizedCount(allCount)),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
            ExpressivePill(
                selected = filter == DrawerFilter.Running,
                onClick = { onFilter(DrawerFilter.Running) },
                containerColor = if (filter == DrawerFilter.Running) scheme.primaryContainer else scheme.surfaceBright,
                contentColor = if (filter == DrawerFilter.Running) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                borderColor = if (filter == DrawerFilter.Running) scheme.primary.copy(alpha = 0.35f) else scheme.outlineVariant.copy(alpha = 0.55f),
            ) {
                Text(
                    stringResource(Res.string.ink_chat_filter_running, localizedCount(runningCount)),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
            ExpressivePill(
                selected = filter == DrawerFilter.NeedsYou,
                onClick = { onFilter(DrawerFilter.NeedsYou) },
                containerColor = if (filter == DrawerFilter.NeedsYou) scheme.primaryContainer else scheme.surfaceBright,
                contentColor = if (filter == DrawerFilter.NeedsYou) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                borderColor = if (filter == DrawerFilter.NeedsYou) scheme.primary.copy(alpha = 0.35f) else scheme.outlineVariant.copy(alpha = 0.55f),
            ) {
                Text(
                    stringResource(Res.string.ink_chat_filter_needs_you, localizedCount(needsYouCount)),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }
        ReorderHint(visible = holding, text = hintShown, pressing = pressing, onDone = onDone)
    }
}

/**
 * The search field, folded away while search is closed rather than holding a row of a phone-height
 * drawer, and the note that content search is off on this harness.
 */
@Composable
internal fun ColumnScope.DrawerSearch(
    open: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    focusTick: Int,
    contentSearchAvailable: Boolean,
    alwaysShow: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val placeholder = stringResource(Res.string.chatlist_search_hint)
    val clearLabel = stringResource(Res.string.ux_b_clear_search)
    LaunchedEffect(focusTick, open) {
        if (open) {
            withFrameNanos { }
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
    }
    AnimatedVisibility(visible = open || alwaysShow) {
        Column(modifier = Modifier.padding(top = 8.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { onQueryChange(it.replace('\n', ' ').replace('\r', ' ')) },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .semantics { contentDescription = placeholder },
                placeholder = {
                    Text(
                        placeholder,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(FeatherIcons.Search, contentDescription = null, tint = scheme.onSurfaceVariant)
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = {
                                onQueryChange("")
                                runCatching { focus.requestFocus() }
                            },
                        ) {
                            Icon(DsIcons.Close, contentDescription = clearLabel, tint = scheme.onSurfaceVariant)
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = RoundedCornerShape(22.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = scheme.surfaceBright,
                    unfocusedContainerColor = scheme.surfaceBright,
                    focusedBorderColor = scheme.primary,
                    unfocusedBorderColor = scheme.outlineVariant.copy(alpha = 0.55f),
                ),
                keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboard?.hide()
                        focusManager.clearFocus()
                    },
                ),
            )
            if (!contentSearchAvailable && query.isNotBlank()) {
                Text(
                    stringResource(Res.string.chatlist_search_content_off),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, start = 12.dp, end = 12.dp),
                )
            }
        }
    }
}

/** The one line of explanation shown while something is held: where it is allowed to go. */
@Composable
internal fun ReorderHint(
    visible: Boolean,
    text: String,
    pressing: Boolean,
    modifier: Modifier = Modifier,
    onDone: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(140)),
        exit = fadeOut(tween(160)),
    ) {
        Surface(
            shape = CircleShape,
            color = if (pressing) scheme.errorContainer else scheme.surfaceContainerHighest,
            contentColor = if (pressing) scheme.onErrorContainer else scheme.onSurface,
            shadowElevation = 3.dp,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (pressing) scheme.onErrorContainer else scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(start = 16.dp, end = if (onDone == null) 16.dp else 4.dp)
                        .padding(vertical = 8.dp)
                        .widthIn(max = 240.dp),
                )
                if (onDone != null) {
                    TextButton(onClick = onDone) {
                        Text(stringResource(Res.string.chatlist_reorder_done), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

/** How many lines of a command the needs-you card shows before it stops offering a one-tap approval. */
private const val COMMAND_PREVIEW_LINES = 4

/**
 * The one session that needs a person: mascot, label, its title, what the harness is asking to run,
 * and the two decisions. Material 3 card with tonal container and standard buttons.
 */
@Composable
fun NeedsYouCard(
    session: SessionRow,
    approvalTool: String?,
    approvalReason: String?,
    onReview: () -> Unit,
    onApprove: (() -> Unit)?,
    bounded: Boolean = false,
    onCollapse: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val expandedWord = stringResource(Res.string.ux_b_expanded)
    val command = approvalReason?.takeIf { it.isNotBlank() } ?: approvalTool
    var cutOff by remember(command) {
        mutableStateOf(command != null && (command.length > 160 || command.count { it == '\n' } >= COMMAND_PREVIEW_LINES))
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceBright,
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
    ) {
        Column(
            Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp, top = if (onCollapse != null) 0.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = if (onCollapse != null) {
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button, onClick = onCollapse)
                        .semantics(mergeDescendants = true) { stateDescription = expandedWord }
                } else {
                    Modifier
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MascotMark(state = MascotState.NeedsYou, size = 26.dp)
                Spacer(Modifier.size(8.dp))
                Text(
                    stringResource(Res.string.chatlist_needs_action).uppercase(),
                    style = typography.labelMedium,
                    color = scheme.error,
                    maxLines = 2,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    relativeTime(session.updatedAt),
                    style = typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
                if (onCollapse != null) {
                    Spacer(Modifier.size(8.dp))
                    Icon(
                        FeatherIcons.ChevronRight,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer { rotationZ = 90f },
                    )
                }
            }
            val body: @Composable ColumnScope.() -> Unit = {
                Text(
                    displaySessionTitle(session),
                    style = typography.titleSmallEmphasized,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (command != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = scheme.surfaceContainerHigh,
                    ) {
                        Text(
                            "$ " + command,
                            style = typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = scheme.onSurfaceVariant,
                            maxLines = COMMAND_PREVIEW_LINES,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { cutOff = it.hasVisualOverflow },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                    if (cutOff && onApprove != null) {
                        Text(
                            stringResource(Res.string.chatlist_approve_long),
                            style = typography.labelSmall,
                            color = scheme.error,
                        )
                    }
                }
            }
            if (bounded) {
                val scroll = rememberScrollState()
                Box(Modifier.weight(1f, fill = false)) {
                    Column(
                        modifier = Modifier.verticalScroll(scroll),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        content = body,
                    )
                }
            } else {
                body()
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onReview,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(22.dp),
                ) {
                    Text(stringResource(Res.string.ink_chat_review))
                }
                if (onApprove != null && !cutOff) {
                    Button(
                        onClick = onApprove,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(22.dp),
                    ) {
                        Text(stringResource(Res.string.ink_chat_approve))
                    }
                }
            }
        }
    }
}

/**
 * One search result: the session's own name first, then where it lives, then the matching excerpt.
 */
@Composable
internal fun SearchResultRow(hit: SearchHit, index: Int, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .arrival(index)
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceBright)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SessionRowLead(hit.session, 32.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = displaySessionTitle(hit.session),
                    style = typography.bodyLarge,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (hit.session.origin == "subagent") {
                    Spacer(Modifier.size(6.dp))
                    Surface(
                        shape = CircleShape,
                        color = scheme.secondaryContainer,
                        contentColor = scheme.onSecondaryContainer,
                    ) {
                        Text(
                            stringResource(Res.string.chatlist_subagents),
                            style = typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            hit.workspaceLabel.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    style = typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            hit.snippet?.let {
                Text(
                    text = it,
                    style = typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            relativeTime(hit.session.updatedAt),
            style = typography.labelSmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
