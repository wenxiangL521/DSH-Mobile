package com.labteto.dshmobile.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.chatlist_drag_to_open
import com.labteto.dshmobile.shared.resources.chatlist_new_session
import com.labteto.dshmobile.shared.resources.chatlist_release_to_open
import com.labteto.dshmobile.shared.resources.chatlist_width_decrease
import com.labteto.dshmobile.shared.resources.chatlist_width_increase
import com.labteto.dshmobile.shared.resources.common_search
import com.labteto.dshmobile.shared.resources.ink_chat_sessions
import com.labteto.dshmobile.shared.resources.settings_title
import com.labteto.dshmobile.ui.components.DsIcons
import com.labteto.dshmobile.ui.components.FeatherIcons
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** What the chat's top bar offers for the chat list, which depends on where the list lives. */
enum class ListControl {
    OpenDrawer,
    Collapse,
    Expand,
    None,
}

fun sessionListControl(
    listDocked: Boolean,
    overlayList: Boolean,
    drawerOpen: Boolean,
    canCollapse: Boolean,
    listShown: Boolean,
): ListControl = when {
    overlayList -> if (drawerOpen) ListControl.Collapse else ListControl.Expand
    !listDocked -> ListControl.OpenDrawer
    !canCollapse -> ListControl.None
    listShown -> ListControl.Collapse
    else -> ListControl.Expand
}

/** The width of Material 3's standard navigation rail. */
private val RailWidth = 80.dp

/**
 * The frame the main screen sits in: a phone gets a standard Material 3 modal drawer, tablets and
 * expanded windows get a [NavigationRail] beside the docked list (and Details where it fits).
 */
@Composable
fun AdaptiveShell(
    plan: ShellPlan,
    drawerState: DrawerState,
    listShown: Boolean,
    detailsShown: Boolean,
    list: @Composable (docked: Boolean) -> Unit,
    details: @Composable () -> Unit,
    chat: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    preferredListWidth: Dp? = null,
    onListWidthChange: (Dp) -> Unit = {},
    onListShownChange: (Boolean) -> Unit = {},
    overlayListWidth: Dp? = null,
    overlayList: Boolean = false,
    allowListReveal: Boolean = true,
    minimumListContentWidth: Dp = 240.dp,
    resizeListEnabled: Boolean = false,
    onRailNewSession: (() -> Unit)? = null,
    onRailSearch: (() -> Unit)? = null,
    onRailSettings: (() -> Unit)? = null,
) {
    val currentList by rememberUpdatedState(list)
    val currentChat by rememberUpdatedState(chat)
    val listSlot = remember { movableContentOf<Boolean> { docked -> currentList(docked) } }
    val chatSlot = remember { movableContentOf { currentChat() } }
    val railScope = rememberCoroutineScope()

    if (plan.kind == ShellKind.Compact) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            modifier = modifier,
            drawerContent = {
                ModalDrawerSheet(
                    drawerState = drawerState,
                    windowInsets = WindowInsets(0, 0, 0, 0),
                ) { listSlot(false) }
            },
        ) {
            chatSlot()
        }
        return
    }

    if (overlayList) {
        Row(Modifier.fillMaxSize()) {
            ShellNavigationRail(
                sessionsSelected = drawerState.targetValue == DrawerValue.Open,
                onSessions = {
                    railScope.launch {
                        if (drawerState.isOpen) drawerState.close() else drawerState.open()
                    }
                },
                onNewSession = onRailNewSession,
                onSearch = onRailSearch,
                onSettings = onRailSettings,
                modifier = Modifier.fillMaxHeight(),
            )
            ModalNavigationDrawer(
                drawerState = drawerState,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                drawerContent = {
                    ModalDrawerSheet(
                        drawerState = drawerState,
                        windowInsets = WindowInsets(0, 0, 0, 0),
                        modifier = if (overlayListWidth != null) Modifier.width(overlayListWidth) else Modifier,
                    ) { listSlot(false) }
                },
            ) {
                if (plan.detailsDockable && detailsShown) {
                    Row(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxHeight().consumeWindowInsets(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.End),
                        )) { chatSlot() }
                        Box(Modifier.width(plan.detailsWidth).fillMaxHeight().consumeWindowInsets(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Start),
                        )) { details() }
                    }
                } else chatSlot()
            }
        }
        return
    }

    val scheme = MaterialTheme.colorScheme
    val showList = plan.listDocked && (listShown || !plan.listCanCollapse)
    val showDetails = plan.detailsDockable && detailsShown
    val sides = WindowInsets.safeDrawing
    BoxWithConstraints(modifier.fillMaxSize()) {
        val availableWidth = (maxWidth - RailWidth).coerceAtLeast(0.dp)
        val resolveWidth: (Dp?, Boolean, Dp) -> Dp = { pref, detailsVisible, minimum ->
            if (!plan.listCanCollapse) {
                (plan.listWidth - RailWidth).coerceAtLeast(0.dp).coerceIn(0.dp, availableWidth)
            } else {
                resolveListWidth(plan, availableWidth, pref, detailsVisible, minimum)
            }
        }
        val listWidth = resolveWidth(preferredListWidth, detailsShown, minimumListContentWidth)
        val shellWidth = availableWidth
        val density = LocalDensity.current
        val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
        val currentWidth by rememberUpdatedState(listWidth)
        val changeWidth by rememberUpdatedState(onListWidthChange)
        val changeShown by rememberUpdatedState(onListShownChange)
        val scope = rememberCoroutineScope()
        val animated = remember { Animatable(if (showList) listWidth.value else 0f) }
        var dragged by remember { mutableStateOf<Float?>(null) }
        var cancelledWidth by remember { mutableStateOf<Float?>(null) }
        var openingDrag by remember { mutableStateOf(false) }
        var shownIntent by remember { mutableStateOf(showList) }
        var settling by remember { mutableStateOf<Job?>(null) }
        if (resizeListEnabled) {
            LaunchedEffect(showList, listWidth) {
                shownIntent = showList
                if (dragged == null) animated.animateTo(if (showList) listWidth.value else 0f, spring())
            }
        }
        val maximumWidth = resolveListWidth(plan, availableWidth, availableWidth, detailsShown, minimumListContentWidth)
            .value.coerceAtLeast(0f).let { if (!plan.listCanCollapse) listWidth.value else it }
        val visibleWidth = if (!resizeListEnabled) {
            if (showList) listWidth else 0.dp
        } else {
            (if (!plan.listCanCollapse) listWidth.value else dragged ?: cancelledWidth ?: animated.value)
                .coerceIn(0f, maximumWidth).dp
        }
        val visible = visibleWidth > 0.dp
        fun startDrag() {
            settling?.cancel()
            openingDrag = !shownIntent
            dragged = (dragged ?: cancelledWidth ?: animated.value).coerceIn(0f, maximumWidth)
            cancelledWidth = null
        }
        fun cancelDrag() {
            val width = dragged ?: return
            settling?.cancel()
            val target = if (shownIntent) listWidth.value else 0f
            cancelledWidth = width
            dragged = null
            settling = scope.launch {
                animated.snapTo(width)
                cancelledWidth = null
                animated.animateTo(target, spring())
            }
        }
        val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        val cancelCurrent by rememberUpdatedState({ cancelDrag() })
        DisposableEffect(lifecycleOwner) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) cancelCurrent()
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
        fun moveDrag(pixels: Float) {
            val width = dragged ?: return
            val maximum = resolveWidth(availableWidth, detailsShown, minimumListContentWidth).value
            dragged = (width + pixels / density.density).coerceIn(0f, maximum)
        }
        fun finishDrag(velocity: Float) {
            val width = dragged ?: return
            val minimum = resolveWidth(0.dp, detailsShown, minimumListContentWidth).value
            val target = if (openingDrag) {
                when {
                    velocity / density.density >= 800f -> listWidth.value
                    width >= minimum -> width.coerceAtMost(maximumWidth)
                    else -> 0f
                }
            } else settleListDrag(width, velocity / density.density, minimum, listWidth.value,
                resolveWidth(availableWidth, detailsShown, minimumListContentWidth).value)
            settling = scope.launch {
                animated.snapTo(width)
                dragged = null
                if (target > 0f && (!openingDrag || velocity / density.density < 800f)) changeWidth(target.dp)
                shownIntent = target > 0f
                changeShown(target > 0f)
                animated.animateTo(target, spring(), initialVelocity = velocity / density.density)
            }
        }
        Row(Modifier.fillMaxSize()) {
            ShellNavigationRail(
                sessionsSelected = showList,
                onSessions = { if (plan.listCanCollapse) changeShown(!showList) },
                onNewSession = onRailNewSession,
                onSearch = onRailSearch,
                onSettings = onRailSettings,
                modifier = Modifier.fillMaxHeight(),
            )
            if (visible || dragged != null) {
                key("session-list-pane") { Box(
                    Modifier
                        .width(visibleWidth)
                        .fillMaxHeight()
                        .consumeWindowInsets(sides.only(WindowInsetsSides.End))
                        .listPanelDrag(resizeListEnabled && plan.listCanCollapse, direction, ::startDrag, ::moveDrag, ::finishDrag,
                            { cancelDrag() }),
                ) { listSlot(true) } }
                if (plan.listGap > 0.dp) {
                    Box(Modifier.width(plan.listGap).fillMaxHeight().background(scheme.surface))
                } else {
                    VerticalDivider(
                        modifier = Modifier.fillMaxHeight(),
                        thickness = 1.dp,
                        color = scheme.outlineVariant,
                    )
                }
            }
            var chatInsets = WindowInsets(0, 0, 0, 0)
            if (showList) chatInsets = chatInsets.add(sides.only(WindowInsetsSides.Start))
            if (showDetails) chatInsets = chatInsets.add(sides.only(WindowInsetsSides.End))
            key("chat-pane") { Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .consumeWindowInsets(chatInsets)
                    .listPanelDrag(resizeListEnabled && plan.listCanCollapse && (showList || allowListReveal), direction, ::startDrag, ::moveDrag,
                        ::finishDrag, { cancelDrag() }),
            ) {
                chatSlot()
                if (openingDrag && dragged != null) {
                    val ready = dragged!! >= resolveWidth(0.dp, detailsShown, minimumListContentWidth).value
                    Surface(
                        shape = CircleShape,
                        color = if (ready) scheme.primary else scheme.inverseSurface,
                        contentColor = if (ready) scheme.onPrimary else scheme.inverseOnSurface,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .zIndex(2f)
                            .testTag("list-open-hint"),
                    ) {
                        Text(
                            stringResource(if (ready) Res.string.chatlist_release_to_open else Res.string.chatlist_drag_to_open),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            } }
            if (showDetails) {
                Box(
                    Modifier
                        .width(plan.detailsWidth)
                        .fillMaxHeight()
                        .consumeWindowInsets(sides.only(WindowInsetsSides.Start)),
                ) { details() }
            }
        }
        if (resizeListEnabled && showList && plan.listCanCollapse) {
            val increaseWidthDescription = stringResource(Res.string.chatlist_width_increase)
            val decreaseWidthDescription = stringResource(Res.string.chatlist_width_decrease)
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = RailWidth + visibleWidth - 12.dp)
                    .width(24.dp)
                    .fillMaxHeight()
                    .testTag("list-resize-handle")
                    .semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(increaseWidthDescription) {
                                changeWidth(resolveWidth(currentWidth + 32.dp, detailsShown, minimumListContentWidth)); true
                            },
                            CustomAccessibilityAction(decreaseWidthDescription) {
                                changeWidth(resolveWidth(currentWidth - 32.dp, detailsShown, minimumListContentWidth)); true
                            },
                        )
                    }
                    .listPanelDrag(true, direction, ::startDrag, ::moveDrag, ::finishDrag,
                        { cancelDrag() }),
            )
        }
    }
}

/** The Material 3 navigation rail used beside docked panes on tablets and expanded windows. */
@Composable
private fun ShellNavigationRail(
    sessionsSelected: Boolean,
    onSessions: () -> Unit,
    onNewSession: (() -> Unit)?,
    onSearch: (() -> Unit)?,
    onSettings: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    NavigationRail(
        modifier = modifier.testTag("shell-nav-rail"),
        content = {
            NavigationRailItem(
                selected = sessionsSelected,
                onClick = onSessions,
                icon = { Icon(FeatherIcons.List, contentDescription = null) },
                label = { Text(stringResource(Res.string.ink_chat_sessions)) },
            )
            if (onNewSession != null) {
                NavigationRailItem(
                    selected = false,
                    onClick = onNewSession,
                    icon = { Icon(DsIcons.Add, contentDescription = null) },
                    label = { Text(stringResource(Res.string.chatlist_new_session)) },
                )
            }
            if (onSearch != null) {
                NavigationRailItem(
                    selected = false,
                    onClick = onSearch,
                    icon = { Icon(FeatherIcons.Search, contentDescription = null) },
                    label = { Text(stringResource(Res.string.common_search)) },
                )
            }
            if (onSettings != null) {
                NavigationRailItem(
                    selected = false,
                    onClick = onSettings,
                    icon = { Icon(DsIcons.SettingsOutlined, contentDescription = null) },
                    label = { Text(stringResource(Res.string.settings_title)) },
                )
            }
        },
    )
}
