package com.labteto.dshmobile.desktop

import android.graphics.Bitmap
import kotlinx.coroutines.flow.StateFlow

/**
 * The part of the native VNC client the desktop viewer drives.
 *
 * [VncClient] is the production implementation. Keeping the viewer behind this small seam lets
 * UI tests substitute a fake surface and check pointer, resize, keyboard, retry and disposal
 * behaviour without a real RFB server or a rendered Bitmap.
 */
internal interface VncSurface {
    val state: StateFlow<VncState>
    val frame: StateFlow<VncFrame>
    val width: Int
    val height: Int
    val bitmap: Bitmap?
    val resizeProblem: StateFlow<VncResizeProblem?>
    val clipboard: StateFlow<String?>

    fun connect()
    fun disconnect()
    fun pointer(x: Int, y: Int, buttonMask: Int)
    fun key(keysym: Int, down: Boolean)
    fun tapKey(keysym: Int)
    fun typeText(text: String)
    fun sendClipboard(text: String)
    fun requestDesktopSize(targetWidth: Int, targetHeight: Int)
}
