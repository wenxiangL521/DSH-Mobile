package com.labteto.dshmobile.ui.screens.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.ui.components.MarkdownText
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor

internal data class Frontmatter(val fields: List<Pair<String, String>>, val body: String)

/** Safe YAML values only; malformed, oversized and unterminated headers stay visible as source. */
internal fun documentFrontmatter(text: String): Frontmatter? {
    val match = Regex("\\A\uFEFF?---[ \\t]*\\r?\\n([\\s\\S]*?)\\r?\\n(?:---|\\.\\.\\.)[ \\t]*(?:\\r?\\n|$)").find(text) ?: return null
    val header = match.groupValues[1]
    if (header.length > 16_384) return null
    return runCatching {
        val options = LoaderOptions().apply { maxAliasesForCollections = 0; codePointLimit = 16_384; nestingDepthLimit = 16; isAllowDuplicateKeys = false }
        val value = Yaml(SafeConstructor(options)).load<Any?>(header) as? Map<*, *> ?: return null
        fun display(value: Any?, depth: Int = 0): String {
            require(depth <= 16)
            return when(value) {
                null -> "null"
                is Map<*, *> -> value.entries.joinToString("\n") { "${it.key}: ${display(it.value, depth + 1)}" }
                is List<*> -> value.joinToString(", ") { display(it, depth + 1) }
                else -> value.toString()
            }
        }
        Frontmatter(value.entries.map { it.key.toString() to display(it.value) }, text.substring(match.range.last + 1))
    }.getOrNull()
}

@Composable
internal fun DocumentMarkdown(text: String) {
    val frontmatter = remember(text) { documentFrontmatter(text) }
    var expanded by remember(text) { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    Column {
        frontmatter?.let { metadata ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
                shape = MaterialTheme.shapes.medium,
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    val rotation by animateFloatAsState(
                        targetValue = if (expanded) 90f else 0f,
                        animationSpec = tween(durationMillis = 200),
                        label = "frontmatterChevron",
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { haptics.tap(); expanded = !expanded }
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp).rotate(rotation),
                            tint = scheme.onSurfaceVariant,
                        )
                        Text(
                            stringResource(R.string.harness_frontmatter),
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f).padding(start = 8.dp),
                        )
                        Text(
                            metadata.fields.size.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    AnimatedVisibility(
                        visible = expanded,
                        enter = fadeIn(tween(200)) + expandVertically(tween(200)),
                        exit = fadeOut(tween(150)) + shrinkVertically(tween(200)),
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 240.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            metadata.fields.forEach { (key, value) ->
                                Column {
                                    Text(key, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                    Text(value, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
                                }
                            }
                        }
                    }
                }
            }
        }
        MarkdownText(frontmatter?.body ?: text)
    }
}
