@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.labteto.dshmobile.ui.screens.pair

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.common_back
import com.labteto.dshmobile.shared.resources.pair_code_hint
import com.labteto.dshmobile.shared.resources.pair_code_label
import com.labteto.dshmobile.shared.resources.pair_fail_certificate
import com.labteto.dshmobile.shared.resources.pair_fail_code
import com.labteto.dshmobile.shared.resources.pair_fail_expired
import com.labteto.dshmobile.shared.resources.pair_fail_host_refused
import com.labteto.dshmobile.shared.resources.pair_fail_not_a_code
import com.labteto.dshmobile.shared.resources.pair_fail_not_a_relay
import com.labteto.dshmobile.shared.resources.pair_fail_rate_limited
import com.labteto.dshmobile.shared.resources.pair_fail_rejected
import com.labteto.dshmobile.shared.resources.pair_fail_too_new
import com.labteto.dshmobile.shared.resources.pair_fail_unreachable
import com.labteto.dshmobile.shared.resources.pair_fail_url
import com.labteto.dshmobile.shared.resources.pair_hero_title
import com.labteto.dshmobile.shared.resources.pair_key_first_use
import com.labteto.dshmobile.shared.resources.pair_key_plaintext
import com.labteto.dshmobile.shared.resources.pair_key_verified
import com.labteto.dshmobile.shared.resources.pair_manual_title
import com.labteto.dshmobile.shared.resources.pair_name_label
import com.labteto.dshmobile.shared.resources.pair_scan
import com.labteto.dshmobile.shared.resources.pair_scanned
import com.labteto.dshmobile.shared.resources.pair_step_run
import com.labteto.dshmobile.shared.resources.pair_step_scan
import com.labteto.dshmobile.shared.resources.pair_submit
import com.labteto.dshmobile.shared.resources.pair_subtitle
import com.labteto.dshmobile.shared.resources.pair_title
import com.labteto.dshmobile.shared.resources.pair_url_hint
import com.labteto.dshmobile.shared.resources.pair_url_label
import com.labteto.dshmobile.shared.resources.pair_working
import com.labteto.dshmobile.ui.components.DsIcons
import com.labteto.dshmobile.ui.components.MascotMark
import com.labteto.dshmobile.ui.components.MascotState
import com.labteto.dshmobile.ui.components.PlatformBackHandler
import com.labteto.dshmobile.ui.components.localizedCount
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** The command the pairing steps name; a literal, never translated. */
private const val PAIR_COMMAND = "dsh relay pair"

/** How long to wait for a new failure card to be laid out before scrolling to it. */
private const val FAILURE_SCROLL_DELAY_MS = 120L

/**
 * Enrol this device with a relay, by QR or by typed code.
 *
 * Both routes end in the same `POST /relay/pair`, but they do not establish the same thing, and
 * the screen says which one happened rather than reporting "paired" twice. The QR carries the
 * relay's public key, so the claim is verified before a byte leaves; a typed address has no key to
 * check against until the relay answers, so it is trusted on first contact.
 */
@Composable
fun PairContent(
    state: PairUiState,
    controller: PairController,
    onClose: () -> Unit,
    scanner: PairScanner,
    prefillUrl: String? = null,
    initiallyScanning: Boolean = false,
    scrollToFailure: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    PlatformBackHandler(enabled = true, onBack = onClose)

    LaunchedEffect(prefillUrl) { prefillUrl?.let(controller::prefill) }
    LaunchedEffect(state.paired) {
        if (state.paired != null) {
            controller.acknowledgePaired()
            onClose()
        }
    }
    LaunchedEffect(state.failure) {
        if (state.failure != null) haptics.reject()
    }

    var scanning by rememberSaveable { mutableStateOf(initiallyScanning) }
    var focusCode by remember { mutableStateOf(false) }
    val codeFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val scrollState = rememberScrollState()
    LaunchedEffect(state.failure, scrollToFailure) {
        if (scrollToFailure && state.failure != null) {
            delay(FAILURE_SCROLL_DELAY_MS)
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }
    LaunchedEffect(focusCode) {
        if (focusCode) {
            scrollState.animateScrollTo(scrollState.maxValue)
            codeFocus.requestFocus()
            keyboard?.show()
            focusCode = false
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        snapAnimationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
    )
    val buttonColors = IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = scheme.surfaceContainerHighest,
        contentColor = scheme.onSurfaceVariant,
    )
    val buttonShapes = IconButtonDefaults.shapes(
        shape = IconButtonDefaults.smallRoundShape,
        pressedShape = IconButtonDefaults.smallPressedShape,
    )
    Surface(modifier = Modifier.fillMaxSize(), color = scheme.surfaceContainer) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                containerColor = scheme.surfaceContainer,
                topBar = {
                    LargeTopAppBar(
                        title = {
                            Text(
                                stringResource(Res.string.pair_title),
                                style = MaterialTheme.typography.titleLargeEmphasized,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        navigationIcon = {
                            FilledTonalIconButton(
                                onClick = onClose,
                                shapes = buttonShapes,
                                colors = buttonColors,
                            ) {
                                Icon(
                                    DsIcons.ArrowBack,
                                    contentDescription = stringResource(Res.string.common_back),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = scheme.surfaceContainer,
                            scrolledContainerColor = scheme.surfaceContainer,
                            titleContentColor = scheme.onSurface,
                            navigationIconContentColor = scheme.onSurfaceVariant,
                            actionIconContentColor = scheme.onSurfaceVariant,
                        ),
                        scrollBehavior = scrollBehavior,
                    )
                },
            ) { padding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(scrollState)
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    PairHero()

                    Button(
                        onClick = {
                            haptics.tap()
                            scanning = true
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        enabled = !state.busy,
                    ) {
                        Icon(DsIcons.QrCodeScanner, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(Res.string.pair_scan), style = MaterialTheme.typography.titleMedium)
                    }

                    state.scanned?.let { payload ->
                        Text(
                            stringResource(Res.string.pair_scanned, payload.url),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }

                    PairSteps()

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            stringResource(Res.string.pair_manual_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface,
                        )
                        OutlinedTextField(
                            value = state.url,
                            onValueChange = controller::setUrl,
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !state.busy,
                            label = { Text(stringResource(Res.string.pair_url_label)) },
                            placeholder = { Text(stringResource(Res.string.pair_url_hint)) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        )
                        OutlinedTextField(
                            value = state.code,
                            onValueChange = { controller.setCode(it.take(8)) },
                            modifier = Modifier.fillMaxWidth().focusRequester(codeFocus),
                            enabled = !state.busy,
                            label = { Text(stringResource(Res.string.pair_code_label)) },
                            supportingText = { Text(stringResource(Res.string.pair_code_hint)) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        )
                        OutlinedTextField(
                            value = state.deviceName,
                            onValueChange = controller::setDeviceName,
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !state.busy,
                            label = { Text(stringResource(Res.string.pair_name_label)) },
                            singleLine = true,
                        )
                        FilledTonalButton(
                            onClick = controller::submit,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                            enabled = !state.busy,
                        ) {
                            Text(
                                stringResource(
                                    if (state.busy) Res.string.pair_working else Res.string.pair_submit,
                                ),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }

                    TransportNotice(state.provenance())

                    state.failure?.let { failure -> PairFailureCard(failure) }
                }
            }

            AnimatedVisibility(
                visible = scanning,
                enter = fadeIn(tween(160)) + slideInVertically(tween(260)) { it },
                exit = fadeOut(tween(140)) + slideOutVertically(tween(200)) { it },
            ) {
                scanner(
                    { scanning = false },
                    { text ->
                        scanning = false
                        controller.onScanned(text)
                    },
                    {
                        scanning = false
                        focusCode = true
                    },
                )
            }
        }
    }
}

@Composable
private fun PairHero() {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MascotMark(size = 48.dp, state = MascotState.Idle)
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(Res.string.pair_hero_title),
                style = MaterialTheme.typography.headlineSmall,
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(Res.string.pair_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PairSteps() {
    val scheme = MaterialTheme.colorScheme
    val run = stringResource(Res.string.pair_step_run, PAIR_COMMAND)
    val runStyled = remember(run, scheme.surfaceContainerHighest, scheme.onSurface) {
        buildAnnotatedString {
            val at = run.indexOf(PAIR_COMMAND)
            if (at < 0) {
                append(run)
            } else {
                append(run.substring(0, at))
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        color = scheme.onSurface,
                        background = scheme.surfaceContainerHighest,
                    ),
                ) {
                    append(PAIR_COMMAND)
                }
                append(run.substring(at + PAIR_COMMAND.length))
            }
        }
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PairStep(number = 1, text = runStyled)
            PairStep(number = 2, text = AnnotatedString(stringResource(Res.string.pair_step_scan)))
        }
    }
}

@Composable
private fun PairStep(number: Int, text: AnnotatedString) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Surface(
            modifier = Modifier.size(26.dp),
            shape = CircleShape,
            color = scheme.secondaryContainer,
            contentColor = scheme.onSecondaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    number.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSecondaryContainer,
                )
            }
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TransportNotice(provenance: KeyProvenance) {
    val scheme = MaterialTheme.colorScheme
    val (text, verified) = when (provenance) {
        KeyProvenance.Verified -> stringResource(Res.string.pair_key_verified) to true
        KeyProvenance.TrustedOnFirstUse -> stringResource(Res.string.pair_key_first_use) to false
        KeyProvenance.Plaintext -> stringResource(Res.string.pair_key_plaintext) to false
    }
    val container = if (verified) scheme.primaryContainer else scheme.tertiaryContainer
    val content = if (verified) scheme.onPrimaryContainer else scheme.onTertiaryContainer
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = container,
        contentColor = content,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                if (verified) DsIcons.Check else DsIcons.Warning,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = content,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PairFailureCard(failure: PairFailure) {
    val scheme = MaterialTheme.colorScheme
    val body = when (failure) {
        PairFailure.NotAPairingCode -> stringResource(Res.string.pair_fail_not_a_code)
        is PairFailure.TooNew -> stringResource(Res.string.pair_fail_too_new, localizedCount(failure.version))
        PairFailure.Expired -> stringResource(Res.string.pair_fail_expired)
        PairFailure.Rejected -> stringResource(Res.string.pair_fail_rejected)
        is PairFailure.RateLimited ->
            stringResource(Res.string.pair_fail_rate_limited, localizedCount(failure.seconds.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()))
        is PairFailure.NotARelay -> stringResource(Res.string.pair_fail_not_a_relay, failure.authority)
        is PairFailure.HostRefused -> stringResource(Res.string.pair_fail_host_refused, failure.authority)
        is PairFailure.Unreachable -> stringResource(Res.string.pair_fail_unreachable, failure.authority)
        is PairFailure.CertificateMismatch ->
            stringResource(Res.string.pair_fail_certificate, failure.authority)
        PairFailure.InvalidUrl -> stringResource(Res.string.pair_fail_url)
        PairFailure.InvalidCode -> stringResource(Res.string.pair_fail_code)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = scheme.errorContainer,
        contentColor = scheme.onErrorContainer,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                DsIcons.Warning,
                contentDescription = null,
                tint = scheme.onErrorContainer,
                modifier = Modifier.size(16.dp),
            )
            Text(body, style = MaterialTheme.typography.bodySmall, color = scheme.onErrorContainer)
        }
    }
}
