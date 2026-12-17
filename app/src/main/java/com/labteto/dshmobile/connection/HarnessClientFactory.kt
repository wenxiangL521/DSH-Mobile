package com.labteto.dshmobile.connection

import okhttp3.Request

import com.labteto.dshmobile.core.wire.DshApiClient
import com.labteto.dshmobile.core.wire.OkHttpRpcTransport
import com.labteto.dshmobile.core.wire.RelayTls
import com.labteto.dshmobile.core.wire.RemoteStreamMux
import com.labteto.dshmobile.core.wire.WsChannel
import com.labteto.dshmobile.core.wire.dto.REMOTE_STREAM_MUX_PATH
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The host release version carried by the web index's boot graph. The graph is the host's own
 * identity (`globalThis["__DSH_BOOT__"] = {..., "release":{"version":...}}`), not a client
 * constant.
 */
internal fun hostReleaseFromIndex(html: String): String? {
    val start = html.indexOf("__DSH_BOOT__")
    if (start < 0) return null
    return Regex("\"release\"\\s*:\\s*\\{\\s*\"version\"\\s*:\\s*\"([^\"]+)\"")
        .find(html.substring(start))?.groupValues?.getOrNull(1)
}

/**
 * The one place a [DshApiClient] is built.
 *
 * Three facts have to agree for a call to reach a relay at all — the scheme, the certificate pin and
 * the bearer token — and they have to agree across the unary transport *and* the mux upgrade,
 * because the connection loop needs both to succeed inside one 3000ms generation. A relay refuses
 * an upgrade that arrives without the header, and the loop can only report that as a stream that
 * would not open. Splitting the assembly across the manager and the discovery engine is how one of
 * the three quietly goes missing, so it happens here or nowhere.
 *
 * Harness 0.1.2 reduced two downlink sockets to one, so there is a single [RemoteStreamMux] per
 * connection generation rather than a socket factory the client calls twice.
 */
@Singleton
class HarnessClientFactory @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val credentials: RelayCredentialStore,
    private val sessions: HarnessSessionStore,
    private val sshTunnel: SshTunnelManager,
) {
    /**
     * Pinned clients, one per fingerprint.
     *
     * Each carries its own `SSLContext` and connection pool, so building one per request would
     * throw away every kept-alive connection — the resident mux socket included. There is one
     * relay in play at a time and the key is a base64 hash, so the map never grows meaningfully.
     */
    private val pinned = ConcurrentHashMap<String, OkHttpClient>()

    /**
     * The HTTP client to reach [fingerprint]'s relay with, or the shared one when nothing is pinned.
     *
     * A null fingerprint means plaintext or a certificate the platform already trusts; both are
     * served correctly by the default trust store.
     */
    fun httpClient(fingerprint: String?): OkHttpClient =
        if (fingerprint == null) okHttpClient
        else pinned.getOrPut(fingerprint) { RelayTls.pinnedClient(okHttpClient, fingerprint) }

    /** The `Authorization` value for [config], or null when it is not a paired relay. */
    suspend fun authorizationFor(config: HostConfig): String? =
        if (config.isRelay) credentials.authorization(config.id) else null

    /**
     * The harness browser session for [config], or null.
     *
     * Only for a direct connection. Behind a relay the relay holds the harness session and
     * injects it upstream, so sending one from here would put the host's own credential on the
     * network — and the relay strips the header anyway.
     */
    private suspend fun cookieFor(config: HostConfig): String? =
        if (config.isRelay) null else sessions.cookie(config.id)

    /**
     * A client for [config], carrying whatever credential and pin that endpoint needs.
     *
     * [timeouts] is for probes; the live connection takes the transport's own 30s defaults, because
     * a long `session/page` on a big session is not a stalled request.
     */
    suspend fun clientFor(config: HostConfig, timeouts: ProbeTimeouts? = null): DshApiClient {
        val target = endpointFor(config)
        val http = httpClient(target.relayFingerprint)
        val authorization = authorizationFor(target)
        val base = target.baseUrl
        return DshApiClient(
            transport = OkHttpRpcTransport(
                baseUrl = base,
                client = http,
                connectTimeoutMs = timeouts?.connectMs ?: DEFAULT_TIMEOUT_MS,
                readTimeoutMs = timeouts?.readMs ?: DEFAULT_TIMEOUT_MS,
                authorization = authorization,
                cookie = cookieFor(config),
            ),
        )
    }

    /**
     * The mux carrying every stream of one connection generation.
     *
     * Separate from [clientFor] because its lifetime is the generation's, not the client's: the
     * connection loop builds a new one per attempt and closes it when the generation ends, while
     * the unary client outlives both.
     */
    suspend fun muxFor(config: HostConfig): RemoteStreamMux {
        val target = endpointFor(config)
        // The mux pings on its own, shorter interval so a link left half-open by a network switch is
        // noticed in seconds rather than at the app-wide 20 s ping (see WsChannel.MUX_PING_INTERVAL_MS).
        val http = WsChannel.livenessClient(httpClient(target.relayFingerprint))
        val authorization = authorizationFor(target)
        val base = target.baseUrl
        val cookie = cookieFor(target)
        return RemoteStreamMux { sink ->
            WsChannel(com.labteto.dshmobile.core.wire.resolveHarnessUrl(base, REMOTE_STREAM_MUX_PATH).toString(), http, sink, authorization, cookie)
        }
    }

    /**
     * Detect the host release from the web index boot graph. The graph publishes the host package
     * version; the same cookie/bearer used by the connection reaches the index. Null when the index
     * cannot be read or does not carry the release identity.
     */
    suspend fun fetchHostVersion(config: HostConfig): String? {
        val target = endpointFor(config)
        val http = httpClient(target.relayFingerprint)
        val authorization = authorizationFor(target)
        val cookie = cookieFor(config)
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(com.labteto.dshmobile.core.wire.resolveHarnessUrl(target.baseUrl, "/").toString())
                    .header("Accept", "text/html")
                    .apply {
                        authorization?.let { header("Authorization", it) }
                        cookie?.let { header("Cookie", it) }
                    }
                    .build()
                http.newBuilder().callTimeout(6, java.util.concurrent.TimeUnit.SECONDS).build()
                    .newCall(request).execute().use { response ->
                        if (!response.isSuccessful) return@use null
                        hostReleaseFromIndex(response.body?.string().orEmpty())
                    }
            }.getOrNull()
        }
    }

    /**
     * A client for an address nothing is remembered about yet — the LAN sweep and the manual field.
     *
     * Deliberately unauthenticated: an address that has not been paired has no credential to send,
     * and a relay answers such a probe with the 403 that routes the user to pairing.
     */
    fun anonymousClient(baseUrl: String, timeouts: ProbeTimeouts): DshApiClient = DshApiClient(
        transport = OkHttpRpcTransport(
            baseUrl = baseUrl,
            client = okHttpClient,
            connectTimeoutMs = timeouts.connectMs,
            readTimeoutMs = timeouts.readMs,
        ),
    )

    /** A client built from the connected host's state follows the active SSH tunnel, when one is open. */
    private fun endpointFor(config: HostConfig): HostConfig {
        val ssh = config.ssh ?: return config
        val port = sshTunnel.localPort(config.id) ?: return config
        return config.copy(
            host = "127.0.0.1",
            port = port,
            useTls = false,
            basePath = "",
            ssh = null,
            isLoopback = false,
        )
    }

    private companion object {
        /** The transport's own default, restated so a null [ProbeTimeouts] is explicit rather than magic. */
        const val DEFAULT_TIMEOUT_MS = 30_000L
    }
}
