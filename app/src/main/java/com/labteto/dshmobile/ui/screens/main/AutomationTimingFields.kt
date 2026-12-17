@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.labteto.dshmobile.ui.screens.main

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.ui.components.EmptyHero
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

@Composable
internal fun AutomationTimingFields(draft: TimingEditorDraft, onChange: (TimingEditorDraft) -> Unit, enabled: Boolean) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val formatter = scheduleFormatter()
    val haptics = rememberDsHaptics()
    val scheme = MaterialTheme.colorScheme
    val current = draft.current
    var zonesOpen by remember { mutableStateOf(false) }
    var zoneSearch by remember { mutableStateOf("") }
    val zones = remember(locale) {
        (listOf(ZoneId.systemDefault().id, current.zone, "UTC") + ZoneId.getAvailableZoneIds().sorted())
            .distinct().map { it to formatter.zone(it) }
    }
    SectionLabel(stringResource(R.string.harness_change_timing))
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(8.dp)) {
            listOf(
                "at" to R.string.harness_at,
                "every" to R.string.harness_every,
                "daily" to R.string.harness_daily,
                "weekly" to R.string.harness_weekly,
                "cron" to R.string.ux_a_cron_advanced,
            ).forEach { (kind, label) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(
                            draft.kind == kind,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = {
                                haptics.selection()
                                onChange(draft.select(kind))
                            },
                        )
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = draft.kind == kind,
                        onClick = null,
                        enabled = enabled,
                    )
                    Text(
                        stringResource(label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }
    if (draft.kind == "at") {
        SectionLabel(stringResource(R.string.ux_a_date))
        FeatureAction(current.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)), enabled) {
            DatePickerDialog(context, { _, year, month, day ->
                onChange(draft.edit { it.copy(date = LocalDate.of(year, month + 1, day)) })
            }, current.date.year, current.date.monthValue - 1, current.date.dayOfMonth).show()
        }
    }
    if (draft.kind in setOf("at", "daily", "weekly")) {
        SectionLabel(stringResource(R.string.ux_a_time))
        FeatureAction(current.time, enabled) {
            val time = runCatching { LocalTime.parse(current.time) }.getOrDefault(LocalTime.of(9, 0))
            TimePickerDialog(context, { _, hour, minute ->
                onChange(draft.edit { it.copy(time = time.withHour(hour).withMinute(minute).toString()) })
            }, time.hour, time.minute, android.text.format.DateFormat.is24HourFormat(context)).show()
        }
        FeatureField(current.time, { value -> onChange(draft.edit { it.copy(time = value) }) }, R.string.ux_a_precise_time, enabled, singleLine = true)
        if (runCatching { LocalTime.parse(current.time) }.isFailure) {
            Text(stringResource(R.string.ux_a_time_error), color = scheme.error, style = MaterialTheme.typography.labelSmall)
        }
    }
    if (draft.kind == "every") {
        FeatureField(current.amount, { value -> onChange(draft.edit { it.copy(amount = value) }) }, R.string.ux_a_interval_amount, enabled, singleLine = true)
        Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
            Column(Modifier.padding(8.dp)) {
                ScheduleUnit.entries.forEach { unit ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(current.unit == unit, enabled, Role.RadioButton) {
                                haptics.selection()
                                onChange(draft.edit { it.copy(unit = unit) })
                            }
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = current.unit == unit,
                            onClick = null,
                            enabled = enabled,
                        )
                        Text(
                            formatter.amount(1, unit),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        }
        if (!draft.valid) Text(stringResource(R.string.ux_a_interval_error), color = scheme.error, style = MaterialTheme.typography.labelSmall)
    }
    if (draft.kind == "weekly") {
        SectionLabel(stringResource(R.string.harness_weekly))
        Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
            Column(Modifier.padding(8.dp)) {
                DayOfWeek.entries.forEach { day ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            day.getDisplayName(TextStyle.FULL, locale),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = day.value in current.weekdays,
                            onCheckedChange = { checked ->
                                haptics.toggle(checked)
                                onChange(draft.edit {
                                    it.copy(weekdays = if (checked) it.weekdays + day.value else it.weekdays - day.value)
                                })
                            },
                            enabled = enabled,
                        )
                    }
                }
            }
        }
        if (current.weekdays.isEmpty()) Text(stringResource(R.string.ux_a_weekdays_error), color = scheme.error, style = MaterialTheme.typography.labelSmall)
    }
    if (draft.kind == "cron") {
        FeatureField(current.expression, { value -> onChange(draft.edit { it.copy(expression = value) }) }, R.string.harness_expression, enabled, singleLine = true)
        Text(
            if (draft.valid) formatter.cronPreview(current.expression) else stringResource(R.string.ux_a_cron_error),
            style = MaterialTheme.typography.labelSmall,
            color = if (draft.valid) scheme.onSurfaceVariant else scheme.error,
        )
    }
    if (draft.kind != "every") {
        SectionLabel(stringResource(R.string.ux_a_zone))
        OutlinedCard(
            modifier = Modifier.fillMaxWidth().then(
                if (enabled) Modifier.clickable { zonesOpen = true } else Modifier,
            ),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(
                formatter.zone(current.zone),
                Modifier.padding(horizontal = 16.dp).heightIn(min = 48.dp).padding(vertical = 14.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
            )
        }
        if (!draft.valid && draft.kind == "at" && runCatching { LocalTime.parse(current.time) }.isSuccess) {
            Text(stringResource(R.string.ux_a_time_error), color = scheme.error, style = MaterialTheme.typography.labelSmall)
        }
    }
    if (zonesOpen) FeaturePage(stringResource(R.string.ux_a_zone), { zonesOpen = false }) {
        FeatureField(zoneSearch, { zoneSearch = it }, R.string.ux_a_zone_search, singleLine = true)
        val matches = zones.filter { (id, label) -> id.contains(zoneSearch, true) || label.contains(zoneSearch, true) }
        if (matches.isEmpty()) EmptyHero(stringResource(R.string.harness_automation_no_matches), null, showPreview = false)
        matches.forEach { (id, label) ->
            OutlinedCard(
                modifier = Modifier.fillMaxWidth().clickable {
                    onChange(draft.edit { it.copy(zone = id) })
                    zonesOpen = false
                },
                shape = MaterialTheme.shapes.medium,
            ) {
                Text(
                    label,
                    Modifier.padding(horizontal = 16.dp).heightIn(min = 48.dp).padding(vertical = 14.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface,
                )
            }
        }
    }
}
