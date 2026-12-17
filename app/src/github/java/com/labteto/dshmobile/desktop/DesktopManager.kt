package com.labteto.dshmobile.desktop

import com.labteto.dshmobile.runtime.ChrootCommand
import com.labteto.dshmobile.runtime.DesktopFeatureInstall
import com.labteto.dshmobile.runtime.DesktopPidFile
import com.labteto.dshmobile.runtime.GuestBind
import com.labteto.dshmobile.runtime.GuestCommand
import com.labteto.dshmobile.runtime.GuestCommandRunner
import com.labteto.dshmobile.runtime.HarnessProcess
import com.labteto.dshmobile.runtime.InstalledRecord
import com.labteto.dshmobile.runtime.InstalledStore
import com.labteto.dshmobile.runtime.LaunchMode
import com.labteto.dshmobile.runtime.ManifestPolicy
import com.labteto.dshmobile.runtime.ProcessLauncher
import com.labteto.dshmobile.runtime.ProcessTable
import com.labteto.dshmobile.runtime.ProotCommand
import com.labteto.dshmobile.runtime.RuntimeState
import com.labteto.dshmobile.runtime.descendantsOf
import com.labteto.dshmobile.runtime.prepareGuestBindMounts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Singleton

/** The App-side state of the optional LXQt desktop (TigerVNC server + native RFB client). */
sealed interface DesktopState {
    data object NoRuntime : DesktopState
    data object NeedsInstall : DesktopState
    data class Installing(val detail: String? = null) : DesktopState
    data object Starting : DesktopState
    data class Running(val session: Long) : DesktopState
    data object Stopping : DesktopState
    data object Stopped : DesktopState
    data class Failed(val message: String, val detail: String = "") : DesktopState
}

/**
 * Manages the optional LXQt desktop inside the built-in Debian runtime.
 *
 * Packages are installed on demand (upstream runtime) or are already in our custom base layer
 * (`DSH-Mobile-Runtime`). VNC stays bound to 127.0.0.1 with a random per-start password. The
 * process runs as a normal runtime guest command through proot, or through the chroot launcher
 * when the root option is on; no systemd is involved.
 */
@Singleton
class DesktopManager internal constructor(
    private val host: DesktopHost,
    private val probe: DesktopProbe,
    private val launcher: ProcessLauncher,
    private val procs: ProcessTable,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val text: DesktopText,
    private val timing: DesktopTiming = DesktopTiming(),
) {
    private val layout = host.layout
    private val store = InstalledStore(layout)
    private val opLock = Mutex()

    private val _state = MutableStateFlow<DesktopState>(DesktopState.NoRuntime)
    val state: StateFlow<DesktopState> = _state.asStateFlow()
    private val _viewerOpen = MutableStateFlow(false)
    val viewerOpen: StateFlow<Boolean> = _viewerOpen.asStateFlow()
    private val _log = MutableStateFlow("")
    val log: StateFlow<String> = _log.asStateFlow()

    /**
     * True when the desktop was installed the old way (a desktop feature is not in the installed
     * record), its files are complete, the desktop is stopped and the latest release offers the
     * signed `desktop` feature. Controlled by [refreshLegacyUpgrade]; never blocks the caller.
     */
    private val _legacyUpgradeAvailable = MutableStateFlow(false)
    val legacyUpgradeAvailable: StateFlow<Boolean> = _legacyUpgradeAvailable.asStateFlow()

    /** Why the last legacy desktop upgrade attempt did not succeed; null otherwise. */
    private val _upgradeError = MutableStateFlow<String?>(null)
    val upgradeError: StateFlow<String?> = _upgradeError.asStateFlow()

    private class Current(
        val process: HarnessProcess,
        val mode: LaunchMode,
        val session: Long,
        var reader: Job? = null,
    ) {
        @Volatile var pid: Int? = null
        @Volatile var startTime: Long = 0L
        val sessionReleased = AtomicBoolean(false)
    }

    private var current: Current? = null
    private var nextSession = 0L

    /** Guards the cached feature-offer check and its in-flight marker. */
    private val offerLock = Any()
    private var offerKey: String? = null
    private var offerResult: Boolean = false
    private var offerCheckingKey: String? = null

    /** The VNC password for the running desktop; null when stopped. */
    @Volatile
    var vncPassword: String? = null
        private set

    init {
        scope.launch {
            host.runtimeState.map { installedRecord() != null }.distinctUntilChanged().collect { installed ->
                if (!installed) {
                    if (current == null && _state.value !is DesktopState.Installing) {
                        _state.value = DesktopState.NoRuntime
                    }
                } else {
                    refreshIdle()
                }
            }
        }
        scope.launch {
            _state.collect { state ->
                if (state is DesktopState.Stopped) refreshLegacyUpgrade()
                else _legacyUpgradeAvailable.value = false
            }
        }
    }

    fun openViewer() {
        _viewerOpen.value = true
        // A freshly created manager starts as NoRuntime until its init collector reads
        // installed.json. Resolve that transient state once here so the first open does not
        // silently miss a ready desktop (while a true NoRuntime still never starts).
        if (_state.value is DesktopState.NoRuntime) refreshIdle()
        if (_state.value is DesktopState.Stopped) startDesktop()
    }

    fun closeViewer() {
        _viewerOpen.value = false
    }

    fun installDesktop() {
        scope.launch { opLock.withLock { installInternal() } }
    }

    fun installAndStart() {
        scope.launch {
            opLock.withLock {
                if (_state.value is DesktopState.Stopped || installInternal()) startInternal()
            }
        }
    }

    /**
     * Upgrade an old desktop install to the signed desktop feature of the latest release. Only
     * allowed while stopped with complete old binaries and a confirmed offer; other calls are
     * ignored. The existing desktop files stay usable if the attempt fails.
     */
    fun upgradeDesktop() {
        scope.launch {
            opLock.withLock { upgradeDesktopInternal() }
        }
    }

    fun startDesktop() {
        scope.launch { opLock.withLock { startInternal() } }
    }

    fun stopDesktop() {
        scope.launch { opLock.withLock { stopInternal() } }
    }

    private fun installedRecord() = runCatching { store.read() }.getOrNull()

    private fun missingBinaries(record: InstalledRecord): List<String> {
        val base = File(layout.root, record.base.dir)
        val missing = REQUIRED_BINARIES.filter { !File(base, it).isFile }.toMutableList()
        if (QSVG_PLUGIN_PATHS.none { File(base, it).isFile }) {
            missing += QSVG_PLUGIN_LABEL
        }
        return missing
    }

    private fun refreshIdle() {
        if (current != null) {
            _legacyUpgradeAvailable.value = false
            return
        }
        when (_state.value) {
            is DesktopState.Installing, is DesktopState.Starting, is DesktopState.Stopping -> return
            else -> Unit
        }
        val record = installedRecord() ?: run {
            _state.value = DesktopState.NoRuntime
            _legacyUpgradeAvailable.value = false
            return
        }
        _state.value = if (missingBinaries(record).isEmpty()) DesktopState.Stopped else DesktopState.NeedsInstall
        refreshLegacyUpgrade()
    }

    private fun offerKeyOf(record: InstalledRecord): String =
        record.releaseId + "#" + record.sequence + "#" + record.abi + "#" +
            record.features.joinToString(",") { it.id }

    private fun isLegacyCandidate(record: InstalledRecord?): Boolean =
        record != null &&
            record.features.none { it.id == ManifestPolicy.FEATURE_DESKTOP } &&
            missingBinaries(record).isEmpty()

    private fun rememberOffer(record: InstalledRecord, offered: Boolean) {
        val key = offerKeyOf(record)
        synchronized(offerLock) {
            offerKey = key
            offerResult = offered
        }
    }

    /**
     * Refresh [legacyUpgradeAvailable] without blocking the caller. The network check runs in
     * [scope] and its result is cached per installed record identity; failures are silent false.
     */
    private fun refreshLegacyUpgrade() {
        val record = installedRecord()
        val eligible = current == null &&
            _state.value is DesktopState.Stopped &&
            isLegacyCandidate(record)
        if (!eligible || record == null) {
            _legacyUpgradeAvailable.value = false
            return
        }
        val key = offerKeyOf(record)
        synchronized(offerLock) {
            if (offerKey == key) {
                _legacyUpgradeAvailable.value = offerResult
                return
            }
            if (offerCheckingKey == key) return
            offerCheckingKey = key
        }
        scope.launch {
            val offered = try {
                host.desktopFeatureOffered()
            } catch (e: CancellationException) {
                synchronized(offerLock) { if (offerCheckingKey == key) offerCheckingKey = null }
                throw e
            } catch (e: Exception) {
                false
            }
            synchronized(offerLock) {
                if (offerCheckingKey == key) offerCheckingKey = null
                if (offerKey != key) {
                    offerKey = key
                    offerResult = offered
                }
                val after = installedRecord()
                val stillEligible = current == null &&
                    _state.value is DesktopState.Stopped &&
                    isLegacyCandidate(after) &&
                    after != null && offerKeyOf(after) == key
                _legacyUpgradeAvailable.value = stillEligible && offerResult
            }
        }
    }

    private suspend fun upgradeDesktopInternal() {
        if (_state.value !is DesktopState.Stopped || current != null) return
        if (!_legacyUpgradeAvailable.value) return
        val record = installedRecord() ?: return
        if (!isLegacyCandidate(record)) {
            _legacyUpgradeAvailable.value = false
            return
        }
        _state.value = DesktopState.Installing(text.installing)
        _legacyUpgradeAvailable.value = false
        _log.value = ""
        _upgradeError.value = null
        val outcome = try {
            host.installDesktopFeature { runtimeState ->
                when (runtimeState) {
                    is RuntimeState.Downloading, is RuntimeState.Verifying,
                    is RuntimeState.Unpacking, is RuntimeState.Updating -> if (_state.value is DesktopState.Installing) {
                        _state.value = DesktopState.Installing(text.installing)
                    }
                    else -> Unit
                }
            }
        } catch (e: CancellationException) {
            if (current == null) _state.value = DesktopState.Stopped
            throw e
        } catch (e: Exception) {
            DesktopFeatureInstall.Failed(e.message ?: e.javaClass.simpleName)
        }
        when (outcome) {
            DesktopFeatureInstall.Installed -> {
                val after = installedRecord()
                val missing = after?.let { missingBinaries(it) }.orEmpty()
                if (after != null && missing.isEmpty()) {
                    rememberOffer(after, false)
                    _state.value = DesktopState.Stopped
                    _legacyUpgradeAvailable.value = false
                    _log.value = ""
                    _upgradeError.value = null
                } else {
                    val detail = if (after == null) {
                        text.upgradeFailed
                    } else {
                        text.upgradeMissingFiles(missing)
                    }
                    _log.value = detail
                    _upgradeError.value = detail
                    _state.value = DesktopState.Failed(text.installFailed, detail)
                    _legacyUpgradeAvailable.value = false
                }
            }
            DesktopFeatureInstall.NotAvailable -> {
                // The release changed under us: keep the old desktop usable and stop offering.
                rememberOffer(installedRecord() ?: record, false)
                val detail = text.upgradeUnavailable
                _log.value = detail
                _upgradeError.value = detail
                _state.value = DesktopState.Stopped
                _legacyUpgradeAvailable.value = false
            }
            is DesktopFeatureInstall.Failed -> {
                // Keep the old desktop usable: restore Stopped (Start stays available) and keep
                // the offer visible so the upgrade can be retried. The detail is in log/upgradeError.
                _log.value = outcome.detail
                _upgradeError.value = text.upgradeFailed
                _state.value = DesktopState.Stopped
                _legacyUpgradeAvailable.value = true
            }
        }
    }

    private suspend fun installInternal(): Boolean {
        val record = installedRecord() ?: run { _state.value = DesktopState.NoRuntime; return false }
        if (missingBinaries(record).isEmpty()) {
            if (current == null) _state.value = DesktopState.Stopped
            return true
        }
        if (current != null) return false
        _state.value = DesktopState.Installing(text.installing)
        _log.value = ""
        // Prefer the runtime feature layer (or an old manifest's desktop base) when the release
        // offers one. Only a release with neither falls back to installing packages with apt.
        val feature = host.installDesktopFeature { runtimeState ->
            when (runtimeState) {
                is RuntimeState.Downloading, is RuntimeState.Verifying,
                is RuntimeState.Unpacking, is RuntimeState.Updating -> if (_state.value is DesktopState.Installing) {
                    _state.value = DesktopState.Installing(text.installing)
                }
                else -> Unit
            }
        }
        when (feature) {
            DesktopFeatureInstall.Installed -> {
                val after = installedRecord()
                val missing = after?.let { missingBinaries(it) }.orEmpty()
                if (after != null && missing.isEmpty()) {
                    _state.value = DesktopState.Stopped
                    refreshLegacyUpgrade()
                    return true
                }
                val detail = if (after == null) {
                    "The runtime is no longer installed."
                } else {
                    "Missing desktop files: " + missing.joinToString(", ")
                }
                _log.value = detail
                _state.value = DesktopState.Failed(text.installFailed, detail)
                return false
            }
            DesktopFeatureInstall.NotAvailable -> installedRecord()?.let { rememberOffer(it, false) }
            is DesktopFeatureInstall.Failed -> {
                _log.value = feature.detail
                _state.value = DesktopState.Failed(text.installFailed, feature.detail)
                return false
            }
        }
        val tail = ArrayDeque<String>()
        val command = GuestCommand(
            argv = listOf(
                "/bin/sh", "-c",
                "export DEBIAN_FRONTEND=noninteractive; " +
                    "apt-get update && " +
                    "apt-get -o Dpkg::Options::=--force-confdef -o Dpkg::Options::=--force-confold " +
                    "-y --no-install-recommends install " + PACKAGE_NAMES.joinToString(" "),
            ),
            environment = mapOf(
                "HOME" to "/root",
                "USER" to "root",
                "LOGNAME" to "root",
                "PATH" to GUEST_PATH,
                "LANG" to "C.UTF-8",
                "TERM" to "dumb",
                "TMPDIR" to "/tmp",
            ),
            secretEnvironment = emptyMap(),
            workingDirectory = "/root",
            redact = emptyList(),
        )
        // apt/dpkg rely on proot's fake root; install there even when chroot mode is on.
        val outcome = host.runGuestCommand(command, timing.installTimeoutMs, forceProot = true) { raw ->
            val line = raw.trimEnd()
            if (line.isNotBlank()) {
                val clipped = line.take(200)
                synchronized(tail) {
                    tail.addLast(clipped)
                    while (tail.size > 6) tail.removeFirst()
                }
                _state.value = DesktopState.Installing(clipped)
            }
        }
        val after = installedRecord()
        val ok = outcome is GuestCommandRunner.Outcome.Exited && outcome.code == 0 &&
            after != null && missingBinaries(after).isEmpty()
        if (ok) {
            _state.value = DesktopState.Stopped
            refreshLegacyUpgrade()
            return true
        }
        val detail = synchronized(tail) { tail.joinToString("\n") }
        _log.value = detail
        _state.value = DesktopState.Failed(text.installFailed, detail)
        return false
    }

    private suspend fun startInternal(): Boolean {
        if (current != null) return true
        val record = installedRecord() ?: run { _state.value = DesktopState.NoRuntime; return false }
        if (missingBinaries(record).isNotEmpty()) {
            _state.value = DesktopState.NeedsInstall
            return false
        }
        _state.value = DesktopState.Starting
        _log.value = ""
        _upgradeError.value = null
        if (!host.beginSession()) {
            _log.value = "The runtime is busy; try again when it is idle."
            _state.value = DesktopState.Failed(text.startFailed, _log.value)
            return false
        }
        var leaseOwnedByCurrent = false
        try {
            if (probe.portOpen(VNC_PORT)) {
                _log.value = "Port " + VNC_PORT + " is already in use; waiting for the new desktop to take it over.\n"
            }
            val password = DesktopFiles.randomPassword()
            val geometry = host.vncGeometry()
            vncPassword = password
            val command = try {
                writeScript()
                writeDesktopConfigs()
                val extraBinds = prepareDesktopGuestFiles(record)
                prepareGuestBindMounts(File(layout.root, record.base.dir), extraBinds)
                host.prepareGuestRun()
                val guest = GuestCommand(
                    argv = listOf("/bin/sh", "/root/.dshm/start-desktop.sh"),
                    environment = mapOf(
                        "HOME" to "/root",
                        "USER" to "root",
                        "LOGNAME" to "root",
                        "PATH" to GUEST_PATH,
                        "LANG" to "C.UTF-8",
                        "TERM" to "dumb",
                        "TMPDIR" to "/tmp",
                        "DSHM_VNC_GEOMETRY" to geometry,
                    ),
                    secretEnvironment = mapOf("DSHM_VNC_PASSWORD" to password),
                    workingDirectory = "/root",
                    redact = listOf(password),
                    extraBinds = extraBinds,
                )
                val useChroot = host.chroot.value && runCatching {
                    withContext(ioDispatcher) { host.chrootAvailable() }
                }.getOrDefault(false)
                if (useChroot || host.chrootGranted()) {
                    withContext(ioDispatcher) { host.killDesktop() }
                }
                if (useChroot) {
                    ChrootCommand.buildGuest(
                        layout, record, guest,
                        host.uid, host.gid,
                        host.groups,
                        host.findSu() ?: "/system/bin/su",
                    )
                } else {
                    ProotCommand.buildGuest(host.nativeLibraryDir, layout, record, guest)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                vncPassword = null
                _state.value = DesktopState.Failed(e.message ?: text.startFailed, "")
                return false
            }
            val process = try {
                launcher.launch(
                    command.argv, command.environment,
                    command.removeFromEnvironment + System.getenv().keys,
                    layout.root,
                )
            } catch (e: Exception) {
                vncPassword = null
                _state.value = DesktopState.Failed(e.message ?: text.startFailed, "")
                return false
            }
            val session = ++nextSession
            val cur = Current(process, command.mode, session)
            current = cur
            leaseOwnedByCurrent = true
            cur.reader = scope.launch {
                var first = true
                try {
                    while (true) {
                        val raw = process.readLine() ?: break
                        if (first) {
                            first = false
                            val parts = raw.trim().split(Regex("\\s+"))
                            val parsed = parts.firstOrNull()?.toIntOrNull()
                            if (parsed != null) {
                                synchronized(cur) {
                                    cur.pid = parsed
                                    if (command.mode == LaunchMode.CHROOT) {
                                        cur.startTime = parts.getOrNull(1)?.toLongOrNull() ?: 0L
                                    }
                                    if (!cur.sessionReleased.get()) {
                                        host.retainPid(parsed)
                                        if (command.mode == LaunchMode.CHROOT && cur.startTime > 0) {
                                            runCatching { DesktopPidFile.write(layout, parsed, cur.startTime) }
                                        }
                                    }
                                }
                                continue
                            }
                        }
                        if (raw.isNotBlank()) {
                            val safe = raw.replace(password, "[redacted]")
                            synchronized(_log) {
                                _log.value = (_log.value + safe + "\n").takeLast(4_000)
                            }
                        }
                    }
                } catch (e: CancellationException) {
                } catch (e: Exception) {
                }
                val code = runCatching { process.awaitExit() }.getOrDefault(-1)
                if (current === cur) {
                    val wasStarting = _state.value is DesktopState.Starting
                    val wasRunning = _state.value is DesktopState.Running
                    current = null
                    vncPassword = null
                    if (wasRunning) {
                        _state.value = DesktopState.Failed(text.exited(code), _log.value)
                    } else if (wasStarting) {
                        _state.value = DesktopState.Failed(text.exited(code), _log.value)
                    }
                }
                releaseSession(cur)
            }
            val ready = withTimeoutOrNull(timing.readyTimeoutMs) {
                var ok = false
                while (!ok && process.isAlive) {
                    if (probe.authReady(VNC_PORT, password)) ok = true else delay(timing.readyPollMs)
                }
                ok
            } ?: false
            if (!ready) {
                val detail = _log.value
                val stillOurs = current === cur
                if (stillOurs) current = null
                stopProcess(cur)
                cur.reader?.cancel()
                releaseSession(cur)
                if (stillOurs) {
                    vncPassword = null
                    if (_state.value is DesktopState.Starting) {
                        _state.value = DesktopState.Failed(text.startFailed, detail)
                    }
                }
                return false
            }
            if (current === cur && process.isAlive) {
                _state.value = DesktopState.Running(session)
                return true
            }
            releaseSession(cur)
            return false
        } finally {
            if (!leaseOwnedByCurrent) {
                vncPassword = null
                host.endSession()
            }
        }
    }

    private suspend fun stopInternal() {
        val cur = current
        if (cur == null) {
            if (_state.value !is DesktopState.Installing && _state.value !is DesktopState.Stopping && _state.value !is DesktopState.NoRuntime) {
                refreshIdle()
            }
            return
        }
        current = null
        _state.value = DesktopState.Stopping
        stopProcess(cur)
        cur.reader?.cancel()
        releaseSession(cur)
        vncPassword = null
        _state.value = DesktopState.Stopped
    }

    /** Idempotent: give back the desktop's guest lease and pid registration once. */
    private fun releaseSession(cur: Current) {
        synchronized(cur) {
            if (!cur.sessionReleased.compareAndSet(false, true)) return
            cur.pid?.let { pid ->
                host.releasePid(pid)
                if (cur.mode == LaunchMode.CHROOT && cur.startTime > 0) {
                    runCatching { DesktopPidFile.clear(layout, pid, cur.startTime) }
                }
            }
            host.endSession()
        }
    }

    private suspend fun stopProcess(cur: Current) {
        val pid = cur.pid
        if (cur.mode == LaunchMode.CHROOT) {
            if (pid != null) {
                host.killGroup(pid, cur.startTime, ProcessTable.SIGTERM)
                withTimeoutOrNull(timing.chrootTermGraceMs) { while (cur.process.isAlive) delay(timing.stopPollMs) }
                if (cur.process.isAlive) {
                    host.killGroup(pid, cur.startTime, ProcessTable.SIGKILL)
                    withTimeoutOrNull(timing.chrootKillGraceMs) { while (cur.process.isAlive) delay(timing.stopPollMs) }
                }
            }
            withContext(ioDispatcher) { host.killDesktop() }
            return
        }
        val table = procs
        val root = pid ?: table.snapshot()
            .firstOrNull { it.ppid == table.selfPid && it.argv0.endsWith("/" + ProotCommand.PROOT) }?.pid
        if (root == null) {
            withTimeoutOrNull(timing.noRootWaitMs) { while (cur.process.isAlive) delay(timing.stopPollMs) }
            return
        }
        val tree = table.snapshot().descendantsOf(root)
        val guests = tree.filter { it.ppid == root }
        if (guests.isNotEmpty()) {
            guests.forEach { table.signal(it.pid, ProcessTable.SIGTERM) }
            withTimeoutOrNull(timing.prootTermGraceMs) { while (cur.process.isAlive) delay(timing.stopPollMs) }
        }
        if (cur.process.isAlive) {
            table.signal(root, ProcessTable.SIGQUIT)
            withTimeoutOrNull(timing.prootQuitGraceMs) { while (cur.process.isAlive) delay(timing.stopPollMs) }
        }
        if (cur.process.isAlive || guests.any { table.isAlive(it.pid) }) {
            val all = (table.snapshot().descendantsOf(root) + tree).map { it.pid }.distinct()
            all.forEach { table.signal(it, ProcessTable.SIGKILL) }
            table.signal(root, ProcessTable.SIGKILL)
            withTimeoutOrNull(timing.prootKillGraceMs) { while (cur.process.isAlive) delay(timing.stopPollMs) }
            table.snapshot().descendantsOf(root).forEach { table.signal(it.pid, ProcessTable.SIGKILL) }
        }
    }

    private fun writeScript() = DesktopFiles.writeScript(layout)

    private fun writeDesktopConfigs() = DesktopFiles.writeDesktopConfigs(layout)

    private fun prepareDesktopGuestFiles(record: InstalledRecord): List<GuestBind> {
        return DesktopFiles.prepareGuestFiles(layout, record, host.uid, host.gid)
    }

    companion object {
        const val VNC_PORT = 5901
        private const val GUEST_PATH = "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:/opt/node/bin"
        private val PACKAGE_NAMES = listOf(
            "lxqt-core",
            "openbox",
            "dbus-x11",
            "dbus",
            "tigervnc-standalone-server",
            "tigervnc-tools",
            "fonts-dejavu-core",
            "fonts-wqy-zenhei",
            "kf6-breeze-icon-theme",
            "hicolor-icon-theme",
            "qt6-svg-plugins",
        )
        private const val QSVG_PLUGIN_LABEL = "usr/lib/*/qt6/plugins/iconengines/libqsvgicon.so"
        internal val QSVG_PLUGIN_PATHS = listOf(
            "usr/lib/aarch64-linux-gnu/qt6/plugins/iconengines/libqsvgicon.so",
            "usr/lib/x86_64-linux-gnu/qt6/plugins/iconengines/libqsvgicon.so",
            "usr/lib/qt6/plugins/iconengines/libqsvgicon.so",
        )
        internal val REQUIRED_BINARIES = listOf(
            "usr/bin/Xtigervnc",
            "usr/bin/tigervncpasswd",
            "usr/bin/startlxqt",
            "usr/bin/openbox",
            "usr/bin/dbus-launch",
            "usr/share/icons/breeze/index.theme",
        )
    }
}
