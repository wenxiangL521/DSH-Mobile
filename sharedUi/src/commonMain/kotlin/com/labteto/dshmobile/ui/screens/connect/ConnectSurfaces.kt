@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.labteto.dshmobile.ui.screens.connect

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.connection.ConnectStage
import com.labteto.dshmobile.connection.HostConfig
import com.labteto.dshmobile.connection.parseHostInput
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.common_cancel
import com.labteto.dshmobile.shared.resources.connect_connecting_to
import com.labteto.dshmobile.shared.resources.connect_fail_certificate
import com.labteto.dshmobile.shared.resources.connect_fail_certificate_title
import com.labteto.dshmobile.shared.resources.connect_fail_dns
import com.labteto.dshmobile.shared.resources.connect_fail_fence_title
import com.labteto.dshmobile.shared.resources.connect_fail_invalid
import com.labteto.dshmobile.shared.resources.connect_fail_not_harness
import com.labteto.dshmobile.shared.resources.connect_fail_other
import com.labteto.dshmobile.shared.resources.connect_fail_pairing
import com.labteto.dshmobile.shared.resources.connect_fail_pairing_title
import com.labteto.dshmobile.shared.resources.connect_fail_refused
import com.labteto.dshmobile.shared.resources.connect_fail_relay_session
import com.labteto.dshmobile.shared.resources.connect_fail_relay_session_title
import com.labteto.dshmobile.shared.resources.connect_fail_streams
import com.labteto.dshmobile.shared.resources.connect_fail_subnet
import com.labteto.dshmobile.shared.resources.connect_fail_timeout
import com.labteto.dshmobile.shared.resources.connect_fail_tls
import com.labteto.dshmobile.shared.resources.connect_fail_unauthenticated
import com.labteto.dshmobile.shared.resources.connect_failed
import com.labteto.dshmobile.shared.resources.connect_failed_fence
import com.labteto.dshmobile.shared.resources.connect_forget_harness
import com.labteto.dshmobile.shared.resources.connect_lost_attempt
import com.labteto.dshmobile.shared.resources.connect_lost_body
import com.labteto.dshmobile.shared.resources.connect_lost_choose
import com.labteto.dshmobile.shared.resources.connect_lost_reconnecting
import com.labteto.dshmobile.shared.resources.connect_lost_retry_now
import com.labteto.dshmobile.shared.resources.connect_lost_tag
import com.labteto.dshmobile.shared.resources.connect_pair_again
import com.labteto.dshmobile.shared.resources.connect_sign_in
import com.labteto.dshmobile.shared.resources.connect_step_address
import com.labteto.dshmobile.shared.resources.connect_step_reaching
import com.labteto.dshmobile.shared.resources.connect_step_streams
import com.labteto.dshmobile.shared.resources.connect_step_verify
import com.labteto.dshmobile.shared.resources.connect_title
import com.labteto.dshmobile.shared.resources.connect_try_again
import com.labteto.dshmobile.shared.resources.connect_unreachable
import com.labteto.dshmobile.ui.components.DsIcons
import com.labteto.dshmobile.ui.components.localizedCount
import com.labteto.dshmobile.ui.components.MascotMark
import com.labteto.dshmobile.ui.components.MascotState
import com.labteto.dshmobile.ui.components.formatDurationMs
import org.jetbrains.compose.resources.stringResource

/** Tones for a compact status tag; each maps onto a Material 3 container pair. */
internal enum class TagTone { Neutral, Success, Warn, Error }

/** A compact status label placed on a Material 3 tonal container. */
@Composable
internal fun ConnectStatusTag(text: String, tone: TagTone) {
    val scheme = MaterialTheme.colorScheme
    val (background, content) = when (tone) {
        TagTone.Neutral -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
        TagTone.Success -> scheme.primaryContainer to scheme.onPrimaryContainer
        TagTone.Warn -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        TagTone.Error -> scheme.errorContainer to scheme.onErrorContainer
    }
    Surface(shape = MaterialTheme.shapes.small, color = background, contentColor = content) {
        Box(
            modifier = Modifier
                .heightIn(min = 24.dp)
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text,
                style = MaterialTheme.typography.labelSmall,
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Section label for the connect surfaces. */
@Composable
internal fun ConnectSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        action?.invoke()
    }
}

/**
 * The name to put in "Connecting to …" and "Sign in to …".
 *
 * The remembered record is authoritative and the attempted authority is the fallback for a
 * first-time manual address. A bare host:port is stripped to the host so the sentence reads like
 * a sentence.
 */
internal fun connectHostName(attempted: String?, remembered: List<HostConfig>): String? {
    val authority = attempted?.takeIf { it.isNotBlank() } ?: return null
    return remembered.firstOrNull { it.authority == authority }?.name
        ?: parseHostInput(authority)?.host
        ?: authority
}

/**
 * The connecting takeover: the harness being reached and the stages the pipeline actually
 * passed through, with measured durations only for stages this screen saw finish.
 */
@Composable
internal fun ConnectConnectingSurface(
    stage: ConnectStage,
    attempted: String?,
    remembered: List<HostConfig>,
    onCancel: () -> Unit,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val name = connectHostName(attempted, remembered)
    val host = attempted?.let { parseHostInput(it)?.host } ?: attempted.orEmpty()

    val seen = remember { mutableStateListOf<ConnectStage>() }
    val durations = remember { mutableStateMapOf<ConnectStage, Long>() }
    var tracked by remember { mutableStateOf(stage) }
    var trackedSince by remember { mutableLongStateOf(nowMs()) }
    LaunchedEffect(stage) {
        val now = nowMs()
        if (stage != tracked) {
            durations[tracked] = (now - trackedSince).coerceAtLeast(0L)
            tracked = stage
            trackedSince = now
        }
        if (stage in ConnectChecklist && stage !in seen) seen.add(stage)
    }

    val currentIndex = ConnectChecklist.indexOf(stage).let { if (it < 0) 0 else it }
    val rows = ConnectChecklist.filter { it in seen || ConnectChecklist.indexOf(it) >= currentIndex }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        MascotMark(size = 112.dp, state = MascotState.Connecting)
        Spacer(Modifier.height(20.dp))
        Text(
            if (name != null) stringResource(Res.string.connect_connecting_to, name) else stringResource(Res.string.connect_title),
            style = MaterialTheme.typography.headlineSmall,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (attempted != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                attempted,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(28.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            ) {
                rows.forEach { row ->
                    val rowIndex = ConnectChecklist.indexOf(row)
                    val state = when {
                        rowIndex < currentIndex -> ChecklistState.Done
                        rowIndex == currentIndex -> ChecklistState.Active
                        else -> ChecklistState.Pending
                    }
                    ConnectChecklistRow(
                        label = when (row) {
                            ConnectStage.Validating -> stringResource(Res.string.connect_step_address)
                            ConnectStage.Reaching -> stringResource(Res.string.connect_step_reaching, host)
                            ConnectStage.OpeningStreams -> stringResource(Res.string.connect_step_streams)
                            else -> stringResource(Res.string.connect_step_verify)
                        },
                        state = state,
                        durationMs = durations[row].takeIf { state == ChecklistState.Done },
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(Res.string.common_cancel))
            }
            if (onRetry != null) {
                Button(
                    onClick = onRetry,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Text(stringResource(Res.string.connect_try_again))
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

private val ConnectChecklist = listOf(
    ConnectStage.Validating,
    ConnectStage.Reaching,
    ConnectStage.OpeningStreams,
    ConnectStage.Verifying,
)

private enum class ChecklistState { Done, Active, Pending }

@Composable
private fun ConnectChecklistRow(label: String, state: ChecklistState, durationMs: Long?) {
    val scheme = MaterialTheme.colorScheme
    val labelColor = when (state) {
        ChecklistState.Done, ChecklistState.Active -> scheme.onSurface
        ChecklistState.Pending -> scheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            Crossfade(targetState = state, animationSpec = tween(180), label = "checklistMark") { current ->
                when (current) {
                    ChecklistState.Done -> Box(
                        modifier = Modifier
                            .size(24.dp)
                            .background(scheme.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            DsIcons.Check,
                            contentDescription = null,
                            tint = scheme.onPrimaryContainer,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    ChecklistState.Active -> CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = scheme.primary,
                        strokeWidth = 2.dp,
                    )
                    ChecklistState.Pending -> Box(
                        Modifier
                            .size(14.dp)
                            .background(scheme.outlineVariant, CircleShape),
                    )
                }
            }
        }
        Text(
            label,
            style = if (state == ChecklistState.Active) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyMedium,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (durationMs != null) {
            Text(
                formatDurationMs(durationMs),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/**
 * The connection-lost surface: the remembered harness marked unreachable and a bottom plate with
 * the next move (retry, sign in, pair again, or choose another harness).
 */
@Composable
internal fun ConnectLostSurface(
    failure: ConnectFailure,
    attempted: String?,
    remembered: List<HostConfig>,
    attempts: Int,
    retrying: Boolean,
    onRetry: (() -> Unit)?,
    onChooseAnother: () -> Unit,
    onPairAgain: () -> Unit,
    onSignIn: () -> Unit,
    onForget: ((HostConfig) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val name = connectHostName(attempted, remembered) ?: attempted
    val address = attempted ?: name.orEmpty()
    val tried = remember(attempted, remembered) {
        attempted?.let { authority -> remembered.firstOrNull { h -> h.authority == authority } }
    }
    val title = when {
        retrying && name != null -> stringResource(Res.string.connect_lost_reconnecting, name)
        else -> failureTitle(failure, address)
            ?: stringResource(Res.string.connect_failed, address)
    }
    val body = failureBody(failure, address)

    BoxWithConstraints(modifier.fillMaxSize()) {
        val compact = maxHeight < 560.dp
        val sheetMaxHeight = maxHeight * if (compact) 0.94f else 0.78f
        Column(Modifier.fillMaxSize()) {
            if (!compact) {
                Spacer(Modifier.height(16.dp))
                HarnessWarningCard(
                    name = name ?: address,
                    address = address,
                    attempts = attempts,
                    retrying = retrying,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = scheme.surfaceContainerLow,
                tonalElevation = 3.dp,
                shadowElevation = 6.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = sheetMaxHeight)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp)
                        .padding(top = 12.dp, bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(
                        Modifier
                            .width(32.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(scheme.outlineVariant),
                    )
                    MascotMark(size = 72.dp, state = MascotState.Offline)
                    Text(
                        title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = scheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (retrying) {
                        Text(
                            stringResource(Res.string.connect_lost_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    val leading: Pair<String, () -> Unit> = when {
                        onRetry != null -> stringResource(Res.string.connect_lost_retry_now) to onRetry
                        failure is ConnectFailure.Unauthenticated ->
                            stringResource(Res.string.connect_sign_in) to onSignIn
                        failure is ConnectFailure.PairingRequired || failure is ConnectFailure.CertificateChanged ->
                            stringResource(Res.string.connect_pair_again) to onPairAgain
                        else -> stringResource(Res.string.connect_lost_choose) to onChooseAnother
                    }
                    Button(
                        onClick = leading.second,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    ) {
                        Text(leading.first, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    }
                    if (leading.second !== onChooseAnother) {
                        OutlinedButton(
                            onClick = onChooseAnother,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(Res.string.connect_lost_choose), textAlign = TextAlign.Center)
                        }
                    }
                    if (onForget != null && tried != null) {
                        TextButton(onClick = { onForget(tried) }) {
                            Text(
                                stringResource(Res.string.connect_forget_harness),
                                color = scheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HarnessWarningCard(
    name: String,
    address: String,
    attempts: Int,
    retrying: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHigh),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MascotMark(size = 28.dp, state = if (retrying) MascotState.Connecting else MascotState.Offline)
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        address,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (attempts > 0) {
                        Text("·", style = MaterialTheme.typography.bodySmall, color = scheme.outline)
                        Text(
                            stringResource(Res.string.connect_lost_attempt, localizedCount(attempts)),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
            ConnectStatusTag(
                text = if (retrying) stringResource(Res.string.connect_lost_tag) else stringResource(Res.string.connect_unreachable),
                tone = if (retrying) TagTone.Warn else TagTone.Error,
            )
        }
    }
}

/** A placeholder card used while a discovery sweep is running. */
@Composable
internal fun DashedSkeletonCard(content: @Composable () -> Unit) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            content()
        }
    }
}

/** Compatibility wrappers retained for screens outside this rewrite. New screens use Material 3 directly. */

enum class ConnectButtonVariant { Primary, Outline, Ghost, Danger }

@Composable
fun DsConnectButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ConnectButtonVariant = ConnectButtonVariant.Primary,
    large: Boolean = false,
    enabled: Boolean = true,
) {
    val base = modifier.heightIn(min = if (large) 56.dp else 48.dp)
    val scheme = MaterialTheme.colorScheme
    when (variant) {
        ConnectButtonVariant.Primary -> Button(onClick = onClick, modifier = base, enabled = enabled) {
            Text(text, textAlign = TextAlign.Center)
        }
        ConnectButtonVariant.Outline -> OutlinedButton(onClick = onClick, modifier = base, enabled = enabled) {
            Text(text, textAlign = TextAlign.Center)
        }
        ConnectButtonVariant.Ghost -> TextButton(onClick = onClick, modifier = base, enabled = enabled) {
            Text(text, textAlign = TextAlign.Center)
        }
        ConnectButtonVariant.Danger -> Button(
            onClick = onClick,
            modifier = base,
            enabled = enabled,
            colors = ButtonDefaults.buttonColors(
                containerColor = scheme.error,
                contentColor = scheme.onError,
            ),
        ) {
            Text(text, textAlign = TextAlign.Center)
        }
    }
}

// ---- Failure copy ----------------------------------------------------------

/** Headline for a failure, or null when the body is the whole message. */
@Composable
internal fun failureTitle(failure: ConnectFailure, authority: String): String? = when {
    failure is ConnectFailure.TrustFence -> stringResource(Res.string.connect_fail_fence_title)
    failure is ConnectFailure.PairingRequired -> stringResource(Res.string.connect_fail_pairing_title)
    failure is ConnectFailure.RelayUnauthenticated -> stringResource(Res.string.connect_fail_relay_session_title)
    failure is ConnectFailure.CertificateChanged -> stringResource(Res.string.connect_fail_certificate_title)
    authority.isBlank() -> null
    else -> stringResource(Res.string.connect_failed, authority)
}

/** Why it failed and (where the app can know it) what fixes it. */
@Composable
internal fun failureBody(failure: ConnectFailure, authority: String): String {
    val address = parseHostInput(authority)
    val port = address?.port ?: if (address?.useTls == true) 443 else 80
    return when (failure) {
        ConnectFailure.InvalidInput -> stringResource(Res.string.connect_fail_invalid)
        is ConnectFailure.DifferentSubnet -> stringResource(
            Res.string.connect_fail_subnet,
            authority,
            failure.localPrefix ?: stringResource(Res.string.connect_unreachable),
        )
        ConnectFailure.Timeout -> stringResource(Res.string.connect_fail_timeout, authority, localizedCount(port))
        ConnectFailure.Refused -> stringResource(Res.string.connect_fail_refused, authority)
        ConnectFailure.TrustFence -> stringResource(Res.string.connect_failed_fence)
        ConnectFailure.Unauthenticated -> stringResource(Res.string.connect_fail_unauthenticated, authority)
        ConnectFailure.PairingRequired -> stringResource(Res.string.connect_fail_pairing)
        ConnectFailure.RelayUnauthenticated -> stringResource(Res.string.connect_fail_relay_session, authority)
        ConnectFailure.CertificateChanged -> stringResource(Res.string.connect_fail_certificate, authority)
        ConnectFailure.DnsFailure -> stringResource(Res.string.connect_fail_dns, authority)
        ConnectFailure.NotAHarness -> stringResource(Res.string.connect_fail_not_harness, authority)
        ConnectFailure.TlsFailure -> stringResource(Res.string.connect_fail_tls, authority)
        ConnectFailure.StreamsBlocked -> stringResource(Res.string.connect_fail_streams, authority)
        is ConnectFailure.Other -> stringResource(Res.string.connect_fail_other, authority, failure.detail)
    }
}

/** Whether trying the same thing again could work. */
internal fun ConnectFailure.isRetryable(): Boolean = when (this) {
    ConnectFailure.InvalidInput,
    ConnectFailure.PairingRequired,
    ConnectFailure.CertificateChanged,
    ConnectFailure.Unauthenticated,
    ConnectFailure.RelayUnauthenticated,
    -> false
    else -> true
}

/** Milliseconds on a monotonic clock; only differences are used (stage durations). */
private fun nowMs(): Long = SurfaceClockOrigin.elapsedNow().inWholeMilliseconds

private val SurfaceClockOrigin = kotlin.time.TimeSource.Monotonic.markNow()
