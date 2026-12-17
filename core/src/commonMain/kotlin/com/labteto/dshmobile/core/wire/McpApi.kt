package com.labteto.dshmobile.core.wire

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
data class McpServerStatus(
    val state: String = "unknown",
    val reason: String? = null,
    val lastError: String? = null,
    val attempt: Int? = null,
    val maxAttempts: Int? = null,
    val toolCount: Int? = null,
    val connectedAt: Long? = null,
    val nextRetryAtMs: Long? = null,
)

@Serializable
data class McpAuthorizationAttempt(
    val id: String? = null,
    val phase: String = "unknown",
    val authorizationUrl: String? = null,
    val lastError: String? = null,
)

/** One row of the harness's `mcpManager/watch` snapshot. */
@Serializable
data class McpManagedServer(
    val name: String,
    val configured: Boolean = true,
    val status: McpServerStatus = McpServerStatus(),
    val authorization: McpAuthorizationAttempt? = null,
)

@Serializable
data class McpCleanupResult(val closeConfirmed: Boolean = false, val cleanupError: String? = null)

@Serializable
data class McpProbeResult(
    val ok: Boolean = false,
    val durationMs: Double = 0.0,
    val serverInfo: JsonObject? = null,
    val toolNames: List<String> = emptyList(),
    val truncated: Boolean? = null,
    val stage: String? = null,
    val message: String? = null,
    val cleanup: McpCleanupResult? = null,
)

/** One profile row of the experimental connectors bundle (`connectors/watchServers`). */
@Serializable
data class CustomMcpServer(
    val id: String,
    val name: String,
    val inherited: Boolean = false,
    val state: String = "unknown",
    val error: String? = null,
    val raw: JsonObject? = null,
)

@Serializable
data class CustomMcpServerList(
    val available: Boolean = false,
    val revision: String? = null,
    val servers: List<CustomMcpServer> = emptyList(),
)

@Serializable
data class McpDraftRow(
    val key: String,
    val value: String = "",
    val secret: Boolean = false,
    val ref: String? = null,
)

@Serializable
data class McpServerDraft(
    val name: String,
    val transport: String = "streamable-http",
    val url: String = "",
    val headers: List<McpDraftRow> = emptyList(),
    val command: String = "",
    val args: List<String> = emptyList(),
    val env: List<McpDraftRow> = emptyList(),
    val cwd: String = "",
    val auth: String = "none",
    val token: String = "",
    val tokenRef: String? = null,
    val clientId: String = "",
    val scope: String = "",
)

/** Standard mcpManager and experimental connectors RPCs over our existing transport. */
suspend fun DshApiClient.restartMcpServer(name: String): RpcResult<JsonElement> =
    call("mcpManager/restart", buildJsonObject { put("name", JsonPrimitive(name)) }, JsonElement.serializer())

suspend fun DshApiClient.probeMcpServer(name: String): RpcResult<McpProbeResult> =
    call("mcpManager/probe", buildJsonObject { put("name", JsonPrimitive(name)) }, McpProbeResult.serializer())

suspend fun DshApiClient.saveCustomMcpServer(
    draft: McpServerDraft,
    revision: String,
    id: String? = null,
): RpcResult<JsonElement> = call(
    "connectors/saveServer",
    buildJsonObject {
        put("draft", WireJson.encodeToJsonElement(McpServerDraft.serializer(), draft))
        put("revision", JsonPrimitive(revision))
        if (id != null) put("id", JsonPrimitive(id))
    },
    JsonElement.serializer(),
)

suspend fun DshApiClient.removeCustomMcpServer(id: String, revision: String): RpcResult<JsonElement> = call(
    "connectors/removeServer",
    buildJsonObject {
        put("id", JsonPrimitive(id))
        put("revision", JsonPrimitive(revision))
    },
    JsonElement.serializer(),
)

suspend fun DshApiClient.setCustomMcpServerEnabled(
    id: String,
    enabled: Boolean,
    revision: String,
): RpcResult<JsonElement> = call(
    "connectors/setServerEnabled",
    buildJsonObject {
        put("id", JsonPrimitive(id))
        put("enabled", JsonPrimitive(enabled))
        put("revision", JsonPrimitive(revision))
    },
    JsonElement.serializer(),
)
