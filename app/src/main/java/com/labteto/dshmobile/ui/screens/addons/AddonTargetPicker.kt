@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.labteto.dshmobile.ui.screens.addons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.ui.components.rememberDsHaptics

/**
 * One choice of the Add-ons picker. [short] is the label in the side-by-side row ("Phone");
 * [long] is its full meaning ("Phone only"), read out by a screen reader and used when the choices
 * are stacked and a label has the whole width.
 */
internal data class AddonPickerOption(val key: String, val short: String, val long: String)

private val SegmentPadding = 12.dp
private val TrackPadding = 3.dp
private val TrackBorder = 1.dp
private val SegmentGap = 2.dp

/**
 * The choice for one add-on, as Material 3 segmented buttons when the short labels fit on one line,
 * and as a radio list when the labels need the whole width (large font or long translation).
 */
@Composable
internal fun AddonTargetPicker(
    options: List<AddonPickerOption>,
    selectedKey: String?,
    onSelect: (String) -> Unit,
    groupLabel: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberDsHaptics()
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelLarge
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val widths = remember(options, density, labelStyle) {
            options.map { measurer.measure(it.short, labelStyle, maxLines = 1, softWrap = false).size.width }
        }
        val padding = with(density) { SegmentPadding.roundToPx() }
        val rowFits = with(density) {
            addonPickerFitsOneLine(
                labelWidths = widths,
                available = constraints.maxWidth,
                segmentPadding = padding,
                gap = SegmentGap.roundToPx(),
                chrome = ((TrackPadding + TrackBorder) * 2).roundToPx(),
            )
        }
        val select: (AddonPickerOption) -> Unit = { option ->
            if (option.key != selectedKey) {
                haptics.selection()
                onSelect(option.key)
            }
        }
        if (rowFits) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = groupLabel },
            ) {
                options.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = option.key == selectedKey,
                        onClick = { select(option) },
                        enabled = enabled,
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                        label = {
                            Text(
                                option.short,
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.semantics { contentDescription = option.long },
                            )
                        },
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()
                    .semantics { contentDescription = groupLabel },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                options.forEach { option ->
                    val selected = option.key == selectedKey
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton) { select(option) }
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, onClick = null, enabled = enabled)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            option.long,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
