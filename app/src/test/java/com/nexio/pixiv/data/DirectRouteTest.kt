package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 免代理直连通道选择规则的单测。 */
class DirectRouteTest {

    private fun choose(
        enabled: Boolean = true,
        bypassed: Boolean = false,
        preference: DirectPreference = DirectPreference.AUTO,
        echSupported: Boolean = true,
        quicAvailable: Boolean = true,
        dohAvailable: Boolean = true,
        latencies: Map<DirectChannel, DirectLatency?> = emptyMap(),
        cooling: Set<DirectChannel> = emptySet(),
    ): DirectChannel? = DirectSelector.choose(
        enabled = enabled,
        bypassed = bypassed,
        preference = preference,
        echSupported = echSupported,
        quicAvailable = quicAvailable,
        dohAvailable = dohAvailable,
        latencies = latencies,
        cooling = cooling,
    )

    @Test
    fun returnsNullWhenDisabledBypassedOrNothingAvailable() {
        assertNull(choose(enabled = false))
        assertNull(choose(bypassed = true))
        assertNull(choose(echSupported = false, quicAvailable = false, dohAvailable = false))
    }

    @Test
    fun autoPicksLowestTotalLatency() {
        val latencies = mapOf(
            DirectChannel.ECH to DirectLatency(apiMs = 300, imageMs = 200),
            DirectChannel.QUIC to DirectLatency(apiMs = 100, imageMs = 120),
        )
        assertEquals(DirectChannel.QUIC, choose(latencies = latencies))
        assertEquals(
            DirectChannel.ECH,
            choose(
                latencies = mapOf(
                    DirectChannel.ECH to DirectLatency(100, 100),
                    DirectChannel.QUIC to DirectLatency(300, 200),
                ),
            ),
        )
    }

    @Test
    fun fixedPreferenceWinsWhenAvailable() {
        val quicFaster = mapOf(
            DirectChannel.ECH to DirectLatency(300, 300),
            DirectChannel.QUIC to DirectLatency(50, 50),
        )
        assertEquals(DirectChannel.ECH, choose(preference = DirectPreference.ECH, latencies = quicFaster))
        assertEquals(
            DirectChannel.QUIC,
            choose(
                preference = DirectPreference.QUIC,
                latencies = mapOf(
                    DirectChannel.ECH to DirectLatency(50, 50),
                    DirectChannel.QUIC to DirectLatency(300, 300),
                ),
            ),
        )
    }

    @Test
    fun fallsBackWhenPinnedChannelUnsupportedOrCooling() {
        assertEquals(
            DirectChannel.QUIC,
            choose(preference = DirectPreference.ECH, echSupported = false),
        )
        assertEquals(
            DirectChannel.QUIC,
            choose(preference = DirectPreference.ECH, cooling = setOf(DirectChannel.ECH)),
        )
        assertEquals(
            DirectChannel.ECH,
            choose(preference = DirectPreference.QUIC, cooling = setOf(DirectChannel.QUIC)),
        )
    }

    @Test
    fun autoSkipsCoolingChannelAndPrefersEchWithoutMeasurements() {
        val latencies = mapOf(
            DirectChannel.ECH to DirectLatency(50, 50),
            DirectChannel.QUIC to DirectLatency(200, 200),
            DirectChannel.DOH to DirectLatency(300, 300),
        )
        assertEquals(DirectChannel.QUIC, choose(latencies = latencies, cooling = setOf(DirectChannel.ECH)))
        assertEquals(DirectChannel.ECH, choose())
        assertEquals(DirectChannel.QUIC, choose(echSupported = false))
        assertEquals(DirectChannel.DOH, choose(echSupported = false, quicAvailable = false))
    }

    @Test
    fun autoCanPickDohAndFallsBackWhenPinnedDohIsUnavailable() {
        val latencies = mapOf(
            DirectChannel.ECH to DirectLatency(300, 300),
            DirectChannel.QUIC to DirectLatency(200, 200),
            DirectChannel.DOH to DirectLatency(50, 50),
        )
        assertEquals(DirectChannel.DOH, choose(latencies = latencies))
        assertEquals(
            DirectChannel.ECH,
            choose(preference = DirectPreference.DOH, dohAvailable = false),
        )
        assertEquals(
            DirectChannel.ECH,
            choose(preference = DirectPreference.DOH, cooling = setOf(DirectChannel.DOH)),
        )
        assertEquals(DirectChannel.DOH, choose(preference = DirectPreference.DOH))
    }

    @Test
    fun reportsAvailability() {
        val all = DirectSelector.available(echSupported = true, quicAvailable = true)
        assertEquals(listOf(DirectChannel.ECH, DirectChannel.QUIC, DirectChannel.DOH), all)
        val quicOnly = DirectSelector.available(echSupported = false, quicAvailable = true, dohAvailable = false)
        assertFalse(quicOnly.contains(DirectChannel.ECH))
        assertEquals(listOf(DirectChannel.QUIC), quicOnly)
    }

    @Test
    fun preferenceRoundTripsFromId() {
        assertEquals(DirectPreference.AUTO, DirectPreference.fromId(null))
        assertEquals(DirectPreference.QUIC, DirectPreference.fromId("quic"))
        assertEquals(DirectPreference.ECH, DirectPreference.fromId("ech"))
        assertEquals(DirectPreference.DOH, DirectPreference.fromId("doh"))
    }
}
