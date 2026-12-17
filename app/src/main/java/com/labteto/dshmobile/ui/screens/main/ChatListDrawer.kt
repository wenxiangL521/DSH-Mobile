package com.labteto.dshmobile.ui.screens.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import com.labteto.dshmobile.R
import com.labteto.dshmobile.connection.HostsStore
import com.labteto.dshmobile.distribution.rememberDrawerDesktop
import com.labteto.dshmobile.distribution.rememberDrawerProjects
import com.labteto.dshmobile.ui.rememberHostsStore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.flow.Flow

/**
 * The sessions drawer, as Android hosts it.
 *
 * [SessionDrawer] is the drawer itself and reads nothing that is Android's. This host gives it what
 * only Android has: the phone-side preferences in [HostsStore], the calendar from `java.time`, the
 * TalkBack announcement through the view, and, in the GitHub distribution, the built-in harness's
 * projects and the Desktop entry.
 */
@Composable
fun ChatListDrawer(
    onClose: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAutomations: () -> Unit = {},
    pinControl: (@Composable () -> Unit)? = null,
    newSessionRequest: Boolean = false,
    onNewSessionRequestHandled: () -> Unit = {},
    searchRequest: Boolean = false,
    onSearchRequestHandled: () -> Unit = {},
) {
    val hostsStore = rememberHostsStore()
    val prefs = remember(hostsStore) { HostsStoreDrawerPrefs(hostsStore) }
    val dialogs = remember { SessionDrawerDialogs() }
    val projects = rememberDrawerProjects(dialogs, onClose)
    val desktop = rememberDrawerDesktop()
    val view = LocalView.current
    val moveAnnounceFormat = stringResource(R.string.chatlist_move_announce)

    SessionDrawer(
        prefs = prefs,
        calendar = JavaTimeDrawerCalendar,
        dialogs = dialogs,
        onClose = onClose,
        onOpenSettings = onOpenSettings,
        onOpenAutomations = onOpenAutomations,
        pinControl = pinControl,
        announceMove = { position, size ->
            view.announceForAccessibility(String.format(moveAnnounceFormat, position, size))
        },
        projects = projects,
        newSessionRequest = newSessionRequest,
        onNewSessionRequestHandled = onNewSessionRequestHandled,
        searchRequest = searchRequest,
        onSearchRequestHandled = onSearchRequestHandled,
        desktop = desktop,
    )
}

/** [HostsStore] is where Android keeps the drawer's phone-side preferences. */
private class HostsStoreDrawerPrefs(private val hosts: HostsStore) : SessionDrawerPrefs {
    override val sessionSort: Flow<String> get() = hosts.sessionSort

    override suspend fun setSessionSort(value: String) {
        hosts.setSessionSort(value)
    }

    override fun ungroupedOrder(hostKey: String?): Flow<List<String>> = hosts.ungroupedOrder(hostKey)

    override suspend fun setUngroupedOrder(hostKey: String, ids: List<String>) {
        hosts.setUngroupedOrder(hostKey, ids)
    }

    override fun collapsedProjects(hostKey: String?): Flow<Set<String>> = hosts.collapsedProjects(hostKey)

    override suspend fun setProjectCollapsed(hostKey: String, projectKey: String, collapsed: Boolean) {
        hosts.setProjectCollapsed(hostKey, projectKey, collapsed)
    }
}

private val dayFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

/** Days are `java.time` epoch days in the device's zone. */
private object JavaTimeDrawerCalendar : DrawerCalendar {
    override fun dayOf(epochMs: Long): Long =
        Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    @Composable
    override fun label(day: Long): String = dayLabel(LocalDate.ofEpochDay(day))
}

@Composable
private fun dayLabel(day: LocalDate): String {
    val today = LocalDate.now()
    return when (day) {
        today -> stringResource(R.string.ink_chat_today)
        today.minusDays(1) -> stringResource(R.string.ink_chat_yesterday)
        else -> dayFormatter.format(day)
    }
}
