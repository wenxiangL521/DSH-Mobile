package com.labteto.dshmobile.distribution

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.distribution.tips.TipJar
import com.labteto.dshmobile.distribution.tips.TipNotice
import com.labteto.dshmobile.distribution.tips.TipPhase
import com.labteto.dshmobile.ui.components.DsBottomSheet
import com.labteto.dshmobile.ui.components.DsIcons
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class TipJarViewModel @Inject constructor(val tipJar: TipJar) : ViewModel()

/** Settings, About: one row that opens the tip sheet. */
@Composable
fun SupportSettingsRows() {
    var open by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(stringResource(R.string.support_tip_row)) },
        trailingContent = { Icon(DsIcons.ChevronRight, contentDescription = null) },
        modifier = Modifier.fillMaxWidth().clickable { open = true },
    )
    if (open) TipSheet(onDismiss = { open = false })
}

@Composable
private fun TipSheet(onDismiss: () -> Unit) {
    val jar = hiltViewModel<TipJarViewModel>().tipJar
    DisposableEffect(jar) {
        jar.acquire()
        onDispose { jar.release() }
    }
    val state by jar.state.collectAsStateWithLifecycle()
    val host = LocalContext.current.findActivity()
    val colors = MaterialTheme.colorScheme
    DsBottomSheet(title = stringResource(R.string.support_tip_title), onDismiss = onDismiss) {
        Text(stringResource(R.string.support_tip_note), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        when (state.phase) {
            TipPhase.Loading -> Text(stringResource(R.string.common_loading), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            TipPhase.Unavailable -> Text(stringResource(R.string.support_tip_unavailable), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            TipPhase.Ready -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                state.products.forEach { product ->
                    val enabled = !state.busy && host != null
                    ListItem(
                        headlineContent = { Text(product.name.ifBlank { product.price }) },
                        trailingContent = { if (product.name.isNotBlank()) Text(product.price, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface) },
                        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled) { jar.buy(host!!, product.id) },
                    )
                }
            }
        }
        state.notice?.let { notice ->
            val text = when (notice) {
                TipNotice.Thanks -> R.string.support_tip_thanks
                TipNotice.Pending -> R.string.support_tip_pending
                TipNotice.Unavailable -> R.string.support_tip_unavailable
            }
            if (!(notice == TipNotice.Unavailable && state.phase == TipPhase.Unavailable)) {
                Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = colors.onSurface, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
