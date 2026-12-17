package com.labteto.dshmobile.distribution

import android.content.Intent
import com.labteto.dshmobile.distribution.tips.TipJar
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * The Google Play distribution starts one thing of its own: settling tips. A tip paid with a slow
 * method is pending when the app closes and has to be consumed once it clears, or Play refunds it.
 *
 * [start] only records the request: opening the BillingClient connection belongs after the first
 * frame ([startAfterFirstFrame]), not in the application's startup path.
 */
@Singleton
class DistributionStartup @Inject constructor(private val tipJar: Provider<TipJar>) {
    private val requested = AtomicBoolean(false)
    private val started = AtomicBoolean(false)

    fun start() {
        requested.set(true)
    }

    /** Called after the first frame by MainActivity; opens Play Billing once per process. */
    fun startAfterFirstFrame() {
        if (!requested.get() || !started.compareAndSet(false, true)) return
        tipJar.get().syncInBackground()
    }
}

/** No intent means anything to this distribution. */
@Suppress("UNUSED_PARAMETER")
fun handleDistributionIntent(intent: Intent?) = Unit
