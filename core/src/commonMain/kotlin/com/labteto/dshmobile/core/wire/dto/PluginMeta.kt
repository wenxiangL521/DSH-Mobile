package com.labteto.dshmobile.core.wire.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The display fields the harness reads from a plugin or bundle without running it.
 *
 * [title] and [description] are plain text, or objects of translations indexed by lowercase language
 * id with an English fallback (`{"en": "Relay", "zh-cn": "..."}`).
 */
@Serializable
data class PluginMeta(
    val title: JsonElement? = null,
    val description: JsonElement? = null,
    val icon: String? = null,
    val error: String? = null,
)

/**
 * The title for the first of [languageTags] the plugin translates (most specific first, such as
 * `zh-cn` then `zh`), else its English one, else any translation it has. Null when there is no
 * usable title, so the caller can fall back to the technical name.
 */
fun PluginMeta.titleFor(languageTags: List<String>): String? = localizedPluginText(title, languageTags)

fun PluginMeta.descriptionFor(languageTags: List<String>): String? = localizedPluginText(description, languageTags)

/** All translation/plain strings of title and description, for local search across languages. */
fun PluginMeta.searchableTexts(): List<String> = listOfNotNull(title, description).flatMap(::pluginTextValues)

fun localizedPluginText(value: JsonElement?, languageTags: List<String>): String? {
    value ?: return null
    if (value is JsonPrimitive) return value.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
    val translations = value as? JsonObject ?: return null
    fun text(key: String): String? =
        (translations[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
    val normalized = translations.entries.associate { (key, item) -> key.lowercase().replace('_', '-') to (item as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() } }
    languageTags.map { it.lowercase().replace('_', '-') }.firstNotNullOfOrNull { normalized[it] }?.let { return it }
    normalized["en"]?.let { return it }
    return normalized.values.firstNotNullOfOrNull { it }
}

private fun pluginTextValues(value: JsonElement): List<String> = when (value) {
    is JsonPrimitive -> value.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }?.let(::listOf).orEmpty()
    is JsonObject -> value.values.flatMap(::pluginTextValues)
    else -> emptyList()
}
