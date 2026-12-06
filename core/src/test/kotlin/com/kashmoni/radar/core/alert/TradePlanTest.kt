package com.kashmoni.radar.core.alert

import com.kashmoni.radar.core.market.MarketClass
import com.kashmoni.radar.core.plan.TradePlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TradePlanTest {

    @Test
    fun eurusd_sizesFromRisk() {
        val p = TradePlan.compute(
            TradePlan.Input("EURUSD", MarketClass.FOREX, buy = true, entry = 1.1000, stop = 1.0980, targetR = 2.0, balance = 1000.0, riskPct = 1.0),
        )
        assertTrue(p.ok)
        assertEquals(10.0, p.riskMoney, 1e-9)
        assertEquals(5000.0, p.units, 1e-6)          // $10 / 0.0020
        assertEquals(0.05, p.lots!!, 1e-9)
        assertEquals(1.1040, p.target, 1e-9)
    }

    @Test
    fun gold_inOunces() {
        val p = TradePlan.compute(
            TradePlan.Input("XAUUSD", MarketClass.METALS, buy = false, entry = 2000.0, stop = 2010.0, targetR = 1.5, balance = 2000.0, riskPct = 1.0),
        )
        assertTrue(p.ok)
        assertEquals(2.0, p.units, 1e-9)               // $20 / $10
        assertEquals(0.02, p.lots!!, 1e-9)
        assertEquals(1985.0, p.target, 1e-9)
    }

    @Test
    fun chase_andWrongSide() {
        val chase = TradePlan.compute(
            TradePlan.Input("BTCUSDT", MarketClass.CRYPTO_SPOT, true, entry = 101.5, stop = 98.0, targetR = 2.0, balance = 1000.0, riskPct = 1.0, signalPrice = 100.0),
        )
        assertTrue(chase.ok)
        assertTrue(chase.chasing)                     // ran 0.75R (100→101.5 vs 2 to the stop) > 0.5R
        val wrong = TradePlan.compute(TradePlan.Input("BTCUSDT", MarketClass.CRYPTO_SPOT, true, 100.0, 101.0, 2.0, 1000.0, 1.0))
        assertFalse(wrong.ok)
        val spotShort = TradePlan.compute(TradePlan.Input("BTCUSDT", MarketClass.CRYPTO_SPOT, false, 100.0, 101.0, 2.0, 1000.0, 1.0))
        assertFalse(spotShort.ok)
    }
}
