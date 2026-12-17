@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.labteto.dshmobile.ui.screens.harnesssettings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.withResumed
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.account.AccountController
import com.labteto.dshmobile.core.account.AccountFailure
import com.labteto.dshmobile.core.account.AccountNotice
import com.labteto.dshmobile.core.account.AccountPhase
import com.labteto.dshmobile.core.account.AccountUiState
import com.labteto.dshmobile.core.account.AccountWork
import com.labteto.dshmobile.core.account.Loadable
import com.labteto.dshmobile.core.account.SignInOutcome
import com.labteto.dshmobile.core.account.SignInProblem
import com.labteto.dshmobile.core.account.SignInProgress
import com.labteto.dshmobile.core.account.SignInRoute
import com.labteto.dshmobile.core.account.SignInStep
import com.labteto.dshmobile.core.account.SignOutImpact
import com.labteto.dshmobile.core.account.accountPollDelayMs
import com.labteto.dshmobile.core.account.browserLink
import com.labteto.dshmobile.core.account.browserTarget
import com.labteto.dshmobile.core.account.linkRefused
import com.labteto.dshmobile.core.rates.RateSource
import com.labteto.dshmobile.core.rates.RateTable
import com.labteto.dshmobile.core.usage.DEEPSEEK_ACCOUNT
import com.labteto.dshmobile.core.usage.walletRow
import com.labteto.dshmobile.core.usage.walletText
import com.labteto.dshmobile.core.wire.dto.AccountProfile
import com.labteto.dshmobile.core.wire.dto.AccountWallet
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import com.labteto.dshmobile.ui.screens.main.quotaLabels
import com.labteto.dshmobile.ui.screens.main.rememberBalanceEstimator
import com.labteto.dshmobile.ui.screens.main.technicalDisplay
import com.labteto.dshmobile.ui.screens.models.Notice
import com.labteto.dshmobile.ui.theme.LocalThemeCustomization
import com.labteto.dshmobile.ui.theme.ThemePreference
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.time.Instant
import java.util.Date

/**
 * DeepSeek sign-in for the connected harness: sign in through the browser, cancel one in progress, see
 * the profile and the balance, sign out.
 *
 * What is true of the harness is read from it (`account/getState`) whenever this page is shown, when the
 * app comes back to the front and while a sign-in runs.
 */
@Composable
internal fun AccountPageScreen(controller: AccountController, route: SignInRoute, onClose: () -> Unit) {
    val state by controller.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val progress = state.snapshot?.progress

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { controller.refresh() }
    val step = progress?.step
    LaunchedEffect(step) {
        if (step == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(accountPollDelayMs(step))
                controller.refresh()
            }
        }
    }

    SettingsPageFrame(
        title = stringResource(R.string.acct_title),
        subtitle = stringResource(R.string.acct_summary),
        onClose = onClose,
        onRefresh = { controller.refresh() },
    ) {
        when (val phase = state.phase) {
            AccountPhase.Loading -> AccountSkeleton()
            AccountPhase.Unavailable -> Notice(stringResource(R.string.acct_unavailable), warning = false)
            is AccountPhase.Failed -> ErrorCard(phase.failure, onRetry = { controller.load() })
            AccountPhase.Ready -> AccountReady(state, controller, route)
        }
    }
}

@Composable
private fun appIsDark(): Boolean = when (LocalThemeCustomization.current.preference) {
    ThemePreference.LIGHT -> false
    ThemePreference.DARK -> true
    ThemePreference.SYSTEM -> isSystemInDarkTheme()
}

@Composable
private fun AccountSkeleton() {
    val loading = stringResource(R.string.common_loading)
    Column(
        Modifier.fillMaxWidth().semantics { contentDescription = loading; liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(2) {
            OutlinedCard(
                modifier = Modifier.fillMaxWidth().height(96.dp),
                colors = CardDefaults.outlinedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {}
        }
    }
}

@Composable
private fun AccountReady(state: AccountUiState, controller: AccountController, route: SignInRoute) {
    val snapshot = state.snapshot ?: return
    val progress = snapshot.progress

    if (state.refreshFailed) Notice(stringResource(R.string.hs_refresh_failed), warning = true)
    state.actionFailure?.let { failure ->
        ErrorCard(failure, onRetry = retryOf(state.failedWork, controller, route))
    }

    if (progress != null) {
        ProgressCard(progress, state, controller, route)
        BrowserOpener(state, controller, progress)
    }
    if (snapshot.signedIn) {
        SignedInCards(state, controller)
    } else if (progress == null) {
        if (state.sessionEnded) Notice(stringResource(R.string.acct_session_ended), warning = true)
        SignedOutCard(state, controller, route, outcome = snapshot.outcome, retrying = snapshot.outcome != null || state.sessionEnded)
    }
}

private fun retryOf(work: AccountWork?, controller: AccountController, route: SignInRoute): (() -> Unit)? = when (work) {
    AccountWork.Starting -> (route as? SignInRoute.OnThisPhone)?.let { onPhone -> { controller.startSignIn(onPhone.callbackOrigin) } }
    AccountWork.Cancelling -> controller::cancelSignIn
    AccountWork.SigningOut -> controller::signOut
    null -> null
}

// ------------------------------------------------------------------------------------- signed out

@Composable
private fun SignedOutCard(state: AccountUiState, controller: AccountController, route: SignInRoute, outcome: SignInOutcome?, retrying: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = scheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (route) {
                is SignInRoute.OnThisPhone -> {
                    Text(stringResource(R.string.acct_signed_out_title), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, modifier = Modifier.semantics { heading() })
                    outcome?.let { OutcomeLine(it) }
                    Text(stringResource(R.string.acct_signed_out_body), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    SettingsButton(
                        text = stringResource(if (retrying) R.string.acct_sign_in_again else R.string.acct_sign_in),
                        onClick = {
                            haptics.tap()
                            controller.startSignIn(route.callbackOrigin)
                        },
                        enabled = state.working == null,
                        variant = SettingsButtonStyle.Primary,
                    )
                }
                SignInRoute.OnHarnessComputer -> {
                    Text(stringResource(R.string.acct_remote_title), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, modifier = Modifier.semantics { heading() })
                    outcome?.let { OutcomeLine(it) }
                    Text(stringResource(R.string.acct_remote_body), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    SettingsButton(stringResource(R.string.acct_check_again), onClick = { controller.refresh() })
                }
            }
        }
    }
}

@Composable
private fun OutcomeLine(outcome: SignInOutcome) {
    val scheme = MaterialTheme.colorScheme
    Text(
        outcomeText(outcome),
        style = MaterialTheme.typography.bodySmall,
        color = if (outcome is SignInOutcome.Cancelled) scheme.onSurfaceVariant else scheme.tertiary,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun outcomeText(outcome: SignInOutcome): String = when (outcome) {
    SignInOutcome.Cancelled -> stringResource(R.string.acct_outcome_cancelled)
    SignInOutcome.Expired -> stringResource(R.string.acct_outcome_expired)
    is SignInOutcome.Failed -> stringResource(R.string.acct_outcome_failed) + " " + stringResource(
        when (outcome.problem) {
            SignInProblem.PlatformUnreachable -> R.string.acct_reason_platform
            SignInProblem.Storage -> R.string.acct_reason_storage
            SignInProblem.Generic -> R.string.acct_reason_generic
        },
    )
}

// ------------------------------------------------------------------------------------- in progress

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProgressCard(progress: SignInProgress, state: AccountUiState, controller: AccountController, route: SignInRoute) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val dark = appIsDark()
    val onPhone = route is SignInRoute.OnThisPhone
    val link = if (onPhone) progress.browserTarget(dark) else null
    val callbackOrigin = (route as? SignInRoute.OnThisPhone)?.callbackOrigin
    val linkRefused = callbackOrigin != null && progress.linkRefused()
    var copied by remember(progress.attemptId) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2000)
            copied = false
        }
    }
    val body = when (progress.step) {
        SignInStep.Starting -> R.string.acct_progress_starting
        SignInStep.WaitingForBrowser -> if (onPhone) R.string.acct_progress_browser else R.string.acct_progress_remote
        SignInStep.Finishing -> R.string.acct_progress_finishing
    }
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = scheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(scheme.primary))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.acct_progress_title), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, modifier = Modifier.semantics { heading() })
            }
            Text(
                stringResource(body),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (linkRefused) {
                Text(
                    stringResource(R.string.acct_link_refused),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.tertiary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            } else if (state.openFailedFor == progress.attemptId) {
                Text(stringResource(R.string.acct_browser_missing), style = MaterialTheme.typography.bodySmall, color = scheme.tertiary)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (link != null) {
                    SettingsButton(
                        text = stringResource(R.string.acct_open_browser),
                        onClick = {
                            haptics.tap()
                            controller.browserOpened(progress.attemptId, opened = runCatching { uriHandler.openUri(link) }.isSuccess)
                        },
                        variant = SettingsButtonStyle.Primary,
                    )
                    SettingsButton(
                        text = stringResource(if (copied) R.string.acct_link_copied else R.string.acct_copy_link),
                        onClick = {
                            haptics.confirm()
                            copySensitive(context, context.getString(R.string.acct_title), link)
                            copied = true
                        },
                        variant = SettingsButtonStyle.Ghost,
                    )
                }
                if (linkRefused && callbackOrigin != null) {
                    SettingsButton(
                        text = stringResource(R.string.acct_try_again),
                        onClick = {
                            haptics.tap()
                            controller.retrySignIn(callbackOrigin)
                        },
                        enabled = state.working == null,
                        variant = SettingsButtonStyle.Primary,
                    )
                }
                SettingsButton(
                    text = stringResource(R.string.acct_cancel_sign_in),
                    onClick = {
                        haptics.tap()
                        controller.cancelSignIn()
                    },
                    enabled = progress.cancellable && state.working == null,
                )
            }
        }
    }
}

@Composable
private fun BrowserOpener(state: AccountUiState, controller: AccountController, progress: SignInProgress) {
    val pending = state.openBrowserFor
    val url = progress.authorizeUrl
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val uriHandler = LocalUriHandler.current
    val dark = appIsDark()
    if (pending == null || pending != progress.attemptId || url == null) return
    LaunchedEffect(pending, url) {
        val target = browserLink(url, dark)
        lifecycle.withResumed {
            controller.browserOpened(pending, opened = target != null && runCatching { uriHandler.openUri(target) }.isSuccess)
        }
    }
}

// -------------------------------------------------------------------------------------- signed in

@Composable
private fun SignedInCards(state: AccountUiState, controller: AccountController) {
    val haptics = rememberDsHaptics()
    val scope = rememberCoroutineScope()
    var impact by remember { mutableStateOf<SignOutImpact?>(null) }
    var asking by remember { mutableStateOf(false) }

    Identity(state.profile)
    liveNotices(state.notices, Instant.now()).forEach { notice ->
        key(notice.id) {
            LaunchedEffect(notice.id) { controller.noticeShown(notice.id) }
            NoticeCard(notice) { controller.dismissNotice(notice.id) }
        }
    }
    BalanceCard(state.balance, onRetry = { controller.loadDetails() })
    Box(Modifier.fillMaxWidth()) {
        SettingsButton(
            text = stringResource(R.string.acct_sign_out),
            onClick = {
                haptics.tap()
                scope.launch {
                    asking = true
                    impact = controller.signOutImpact()
                    asking = false
                }
            },
            enabled = state.working == null && !asking,
        )
    }
    impact?.let { shown ->
        val scheme = MaterialTheme.colorScheme
        AlertDialog(
            onDismissRequest = { impact = null },
            title = { Text(stringResource(R.string.acct_sign_out_title)) },
            text = {
                Text(
                    stringResource(
                        when (shown) {
                            SignOutImpact.Idle -> R.string.acct_sign_out_idle
                            SignOutImpact.TasksRunning -> R.string.acct_sign_out_running
                            SignOutImpact.Unknown -> R.string.acct_sign_out_unknown
                        },
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        impact = null
                        haptics.reject()
                        controller.signOut()
                    },
                ) {
                    Text(stringResource(R.string.acct_sign_out), color = scheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { impact = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Composable
private fun Identity(profile: Loadable<AccountProfile>) {
    val scheme = MaterialTheme.colorScheme
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = scheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(scheme.primary))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.acct_signed_in), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
            }
            when (profile) {
                Loadable.Loading -> Text(stringResource(R.string.common_loading), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                Loadable.Failed -> Text(stringResource(R.string.acct_profile_unavailable), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                is Loadable.Ready -> {
                    Text(
                        profile.value.name ?: stringResource(R.string.acct_name_fallback),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                    profile.value.contact?.let {
                        Text(
                            technicalDisplay(it),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BalanceCard(balance: Loadable<AccountWallet>, onRetry: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val labels = quotaLabels()
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = scheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                stringResource(R.string.quota_balance_title),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            when (balance) {
                Loadable.Loading -> Text(stringResource(R.string.common_loading), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                Loadable.Failed -> {
                    Text(stringResource(R.string.quota_balance_failed), style = MaterialTheme.typography.bodyMedium, color = scheme.error)
                    SettingsButton(stringResource(R.string.common_retry), onRetry)
                }
                is Loadable.Ready -> {
                    val row = remember(balance) { walletRow(DEEPSEEK_ACCOUNT, balance.value, System.currentTimeMillis()) }
                    if (row.wallets.isEmpty() && row.bonusWallets.isEmpty()) {
                        Text(stringResource(R.string.acct_balance_none), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    }
                    val estimator = rememberBalanceEstimator(labels)
                    if (row.wallets.isNotEmpty()) {
                        Text(
                            estimator.withEstimate(row.wallets.joinToString(" · ") { walletText(it, labels) }, row.wallets),
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface,
                            modifier = Modifier.testTag("account-balance-main"),
                        )
                    }
                    row.bonusWallets.forEach {
                        Text(
                            stringResource(R.string.quota_balance_bonus, estimator.withEstimate(walletText(it, labels), listOf(it))),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    val shown = estimator.text(row.wallets) != null || row.bonusWallets.any { estimator.text(listOf(it)) != null }
                    if (shown) estimator.table?.let { RatesNote(it, Modifier.testTag("account-rates-source")) }
                }
            }
        }
    }
}

/** Where the rates come from; a link to the feed's own site, as its terms ask for. */
@Composable
private fun RatesNote(table: RateTable, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val uriHandler = LocalUriHandler.current
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(table.asOf, locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(table.asOf)) }
    Text(
        stringResource(
            if (table.source == RateSource.EXCHANGE_RATE_API) R.string.balance_rates_source else R.string.balance_rates_source_fallback,
            date,
        ),
        style = MaterialTheme.typography.labelSmall,
        color = scheme.onSurfaceVariant,
        textDecoration = TextDecoration.Underline,
        modifier = modifier.clickable(role = Role.Button) {
            runCatching { uriHandler.openUri(table.source.url) }
        },
    )
}

/** A notice from DeepSeek, such as a credited bonus. The words are the server's; closing it tells the harness. */
@Composable
private fun NoticeCard(bonus: AccountNotice, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = scheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                bonus.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.acct_bonus_title),
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            if (bonus.message.isNotBlank()) Text(bonus.message, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            SettingsButton(stringResource(R.string.acct_bonus_dismiss), onClick = onDismiss)
        }
    }
}

// ----------------------------------------------------------------------------------------- errors

@Composable
private fun ErrorCard(failure: AccountFailure, onRetry: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    val (text, detail) = failureText(failure)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = scheme.errorContainer, contentColor = scheme.onErrorContainer),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text,
                color = scheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (onRetry != null) SettingsButton(stringResource(R.string.common_retry), onClick = onRetry)
            SettingsDiagnostics(detail)
        }
    }
}

@Composable
private fun failureText(failure: AccountFailure): Pair<String, String?> = when (failure) {
    AccountFailure.Unavailable -> stringResource(R.string.acct_unavailable) to null
    is AccountFailure.PlatformUnreachable -> stringResource(R.string.acct_reason_platform) to failure.detail
    is AccountFailure.Storage -> stringResource(R.string.acct_reason_storage) to failure.detail
    is AccountFailure.Rejected -> stringResource(R.string.acct_fail_rejected) to failure.detail
    is AccountFailure.Unreachable -> stringResource(R.string.acct_fail_unreachable) to failure.detail
}
