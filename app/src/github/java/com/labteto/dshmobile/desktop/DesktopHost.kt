package com.labteto.dshmobile.desktop

import android.content.Context
import android.os.Build
import android.view.WindowManager
import com.labteto.dshmobile.R
import com.labteto.dshmobile.runtime.AndroidProcessTable
import com.labteto.dshmobile.runtime.ChrootCommand
import com.labteto.dshmobile.runtime.DesktopFeatureInstall
import com.labteto.dshmobile.runtime.GuestCommand
import com.labteto.dshmobile.runtime.GuestCommandRunner
import com.labteto.dshmobile.runtime.HarnessRuntimeController
import com.labteto.dshmobile.runtime.JvmProcessLauncher
import com.labteto.dshmobile.runtime.RuntimeLayout
import com.labteto.dshmobile.runtime.RuntimeState
import com.labteto.dshmobile.runtime.appSupplementaryGroups
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import javax.inject.Singleton

/**
 * Everything [DesktopManager] needs from the device, the runtime controller and the UI resources,
 * behind one narrow seam so the lifecycle can be driven from a plain JVM test. Production binds
 * this to [HarnessRuntimeController], /proc and the Android Context in [DesktopModule].
 */
internal interface DesktopHost {
    val layout: RuntimeLayout
    val runtimeState: StateFlow<RuntimeState>
    val chroot: StateFlow<Boolean>
    val nativeLibraryDir: File
    val uid: Int
    val gid: Int
    val groups: List<Int>

    /** The framebuffer geometry for the next desktop session. */
    fun vncGeometry(): String

    fun beginSession(): Boolean
    fun endSession()
    fun retainPid(pid: Int)
    fun releasePid(pid: Int)

    suspend fun runGuestCommand(
        command: GuestCommand,
        timeoutMs: Long,
        forceProot: Boolean,
        onLine: (String) -> Unit,
    ): GuestCommandRunner.Outcome?

    /**
     * Install the desktop through the runtime feature layer. The default keeps plain JVM fakes
     * (and old manifests) on the apt fallback.
     */
    suspend fun installDesktopFeature(onState: (RuntimeState) -> Unit = {}): DesktopFeatureInstall =
        DesktopFeatureInstall.NotAvailable

    /**
     * Whether the latest runtime release offers the signed desktop feature for this device, for
     * upgrading an old desktop install. The default keeps plain JVM fakes from showing the offer.
     */
    suspend fun desktopFeatureOffered(): Boolean = false

    fun prepareGuestRun()
    fun chrootAvailable(): Boolean
    fun chrootGranted(): Boolean
    fun findSu(): String?
    fun killDesktop()
    fun killGroup(pid: Int, startTime: Long, signal: Int)
}

/** The local VNC readiness probe: port listening first, then this start's password accepted. */
internal interface DesktopProbe {
    fun portOpen(port: Int): Boolean
    fun authReady(port: Int, password: String): Boolean
}

/** User-visible strings; production reads them from the Android resources. */
internal interface DesktopText {
    val installing: String
    val installFailed: String
    val startFailed: String
    fun exited(code: Int): String
    /** Shown when the latest release no longer offers the signed desktop feature. */
    val upgradeUnavailable: String get() = "The latest runtime release does not offer the signed desktop component."
    /** Shown for a failed legacy-desktop upgrade; the technical detail stays in the log. */
    val upgradeFailed: String get() = "Could not upgrade the desktop. Your existing desktop is unchanged."
    fun upgradeMissingFiles(missing: List<String>): String =
        "Missing desktop files: " + missing.joinToString(", ")
}

/**
 * The timings of a desktop session. The defaults are the values [DesktopManager] always used;
 * tests override them (or run on virtual time) so no test has to wait in real time.
 */
internal data class DesktopTiming(
    val readyTimeoutMs: Long = 20_000L,
    val readyPollMs: Long = 150L,
    val stopPollMs: Long = 50L,
    val prootTermGraceMs: Long = 2_500L,
    val prootQuitGraceMs: Long = 1_000L,
    val prootKillGraceMs: Long = 2_000L,
    val chrootTermGraceMs: Long = 3_000L,
    val chrootKillGraceMs: Long = 2_000L,
    val noRootWaitMs: Long = 2_000L,
    val installTimeoutMs: Long = 900_000L,
)

/** Delegates the controller, /proc, root helper and device facts to their production sources. */
private class AndroidDesktopHost(
    private val context: Context,
    private val controller: HarnessRuntimeController,
) : DesktopHost {
    override val layout: RuntimeLayout get() = controller.layout
    override val runtimeState: StateFlow<RuntimeState> get() = controller.state
    override val chroot: StateFlow<Boolean> get() = controller.chroot
    override val nativeLibraryDir: File get() = File(context.applicationInfo.nativeLibraryDir)
    override val uid: Int get() = android.os.Process.myUid()
    override val gid: Int get() = android.os.Process.myUid()
    override val groups: List<Int> get() = appSupplementaryGroups()

    override fun vncGeometry(): String {
        val dm = context.resources.displayMetrics
        var w = dm.widthPixels
        var h = dm.heightPixels
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = context.getSystemService(WindowManager::class.java)?.currentWindowMetrics?.bounds
            if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                w = bounds.width()
                h = bounds.height()
            }
        }
        return DesktopFiles.vncGeometryFor(w, h, dm.density)
    }

    override fun beginSession(): Boolean = controller.beginDesktopSession()
    override fun endSession() = controller.endDesktopSession()
    override fun retainPid(pid: Int) = controller.retainDesktopPid(pid)
    override fun releasePid(pid: Int) = controller.releaseDesktopPid(pid)

    override suspend fun runGuestCommand(
        command: GuestCommand,
        timeoutMs: Long,
        forceProot: Boolean,
        onLine: (String) -> Unit,
    ): GuestCommandRunner.Outcome? = controller.runGuestCommand(command, timeoutMs, forceProot, onLine)

    override suspend fun installDesktopFeature(onState: (RuntimeState) -> Unit): DesktopFeatureInstall =
        controller.installDesktopFeature(onState)

    override suspend fun desktopFeatureOffered(): Boolean = controller.desktopFeatureOffered()

    override fun prepareGuestRun() = controller.prepareGuestRun()
    override fun chrootAvailable(): Boolean = ChrootCommand.RootShell.available()
    override fun chrootGranted(): Boolean = ChrootCommand.RootShell.isGranted()
    override fun findSu(): String? = ChrootCommand.RootShell.findSu()
    override fun killDesktop() = ChrootCommand.RootShell.killDesktop(layout, uid)
    override fun killGroup(pid: Int, startTime: Long, signal: Int) =
        ChrootCommand.RootShell.killGroup(layout, pid, startTime, signal)
}

/** The production VNC probe: a loopback socket and the real RFB handshake. */
private object SocketDesktopProbe : DesktopProbe {
    override fun portOpen(port: Int): Boolean = runCatching {
        Socket().use { socket ->
            socket.connect(InetSocketAddress("127.0.0.1", port), 150)
            true
        }
    }.getOrDefault(false)

    override fun authReady(port: Int, password: String): Boolean = VncClient.probeAuth(port, password)
}

/** Android string resources for the manager's state and failure messages. */
private class AndroidDesktopText(private val context: Context) : DesktopText {
    override val installing: String get() = context.getString(R.string.desktop_installing)
    override val installFailed: String get() = context.getString(R.string.desktop_install_failed)
    override val startFailed: String get() = context.getString(R.string.desktop_start_failed)
    override fun exited(code: Int): String = context.getString(R.string.desktop_exited, code)
    override val upgradeUnavailable: String get() = context.getString(R.string.desktop_upgrade_unavailable)
    override val upgradeFailed: String get() = context.getString(R.string.desktop_upgrade_failed)
    override fun upgradeMissingFiles(missing: List<String>): String =
        context.getString(R.string.desktop_upgrade_missing, missing.joinToString(", "))
}

/** Production wiring for [DesktopManager]; keeps it an app-scoped singleton for Hilt. */
@Module
@InstallIn(SingletonComponent::class)
object DesktopModule {
    @Provides
    @Singleton
    fun provideDesktopManager(
        @ApplicationContext context: Context,
        controller: HarnessRuntimeController,
    ): DesktopManager = DesktopManager(
        host = AndroidDesktopHost(context, controller),
        probe = SocketDesktopProbe,
        launcher = JvmProcessLauncher,
        procs = AndroidProcessTable,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        ioDispatcher = Dispatchers.IO,
        text = AndroidDesktopText(context),
        timing = DesktopTiming(),
    )
}
