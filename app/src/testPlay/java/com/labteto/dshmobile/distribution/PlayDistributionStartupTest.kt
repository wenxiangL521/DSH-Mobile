package com.labteto.dshmobile.distribution

import com.labteto.dshmobile.distribution.tips.PurchaseOutcome
import com.labteto.dshmobile.distribution.tips.TipBilling
import com.labteto.dshmobile.distribution.tips.TipJar
import com.labteto.dshmobile.distribution.tips.TipProduct
import com.labteto.dshmobile.distribution.tips.TipPurchase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import javax.inject.Provider

/** The Play tip sync stays off the startup path until the first frame is drawn. */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayDistributionStartupTest {
    private class FakeBilling : TipBilling {
        override var onOutcome: ((PurchaseOutcome) -> Unit)? = null
        var connects = 0
        var ended = 0

        override suspend fun connect(): Boolean { connects++; return true }
        override suspend fun products(ids: List<String>): List<TipProduct> =
            listOf(TipProduct("tip_small", "Small", "$1.99"))
        override suspend fun launch(host: Any, productId: String): Boolean = true
        override suspend fun purchases(): List<TipPurchase> = emptyList()
        override suspend fun consume(token: String): Boolean = true
        override fun end() { ended++ }
    }

    @Test
    fun `billing waits for the first frame and runs once per process`() = runTest(StandardTestDispatcher()) {
        val billing = FakeBilling()
        val jar = TipJar(billing, this)
        val startup = DistributionStartup(Provider { jar })

        startup.startAfterFirstFrame()
        advanceUntilIdle()
        assertEquals("no billing before start()", 0, billing.connects)

        startup.start()
        advanceUntilIdle()
        assertEquals("start() only records the request", 0, billing.connects)

        startup.startAfterFirstFrame()
        advanceUntilIdle()
        assertEquals(1, billing.connects)
        assertEquals("the connection closes after the settlement", 1, billing.ended)

        startup.startAfterFirstFrame()
        advanceUntilIdle()
        assertEquals("the sync is idempotent per process", 1, billing.connects)
    }
}
