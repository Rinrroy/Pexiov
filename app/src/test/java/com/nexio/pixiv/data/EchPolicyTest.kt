package com.nexio.pixiv.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 免代理直连（ECH）自动让路规则的单测。 */
class EchPolicyTest {

    @Test
    fun usesEchOnlyWhenSupportedEnabledAndNoVpnOrProxy() {
        assertTrue(EchPolicy.useEch(supported = true, enabled = true, vpn = false, proxy = false))
        assertFalse(EchPolicy.useEch(supported = true, enabled = true, vpn = true, proxy = false))
        assertFalse(EchPolicy.useEch(supported = true, enabled = true, vpn = false, proxy = true))
        assertFalse(EchPolicy.useEch(supported = true, enabled = false, vpn = false, proxy = false))
        assertFalse(EchPolicy.useEch(supported = false, enabled = true, vpn = false, proxy = false))
    }

    @Test
    fun detectsDirectAndPacProxy() {
        assertFalse(EchPolicy.hasProxy(null, null))
        assertFalse(EchPolicy.hasProxy("", null))
        assertFalse(EchPolicy.hasProxy("  ", ""))
        assertTrue(EchPolicy.hasProxy("127.0.0.1", null))
        assertTrue(EchPolicy.hasProxy(null, "http://wpad/wpad.dat"))
        assertTrue(EchPolicy.hasProxy("10.0.0.1", "http://wpad/wpad.dat"))
    }
}
