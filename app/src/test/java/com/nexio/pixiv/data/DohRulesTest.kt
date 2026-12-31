package com.nexio.pixiv.data

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** DoH 解析 / 自定义 Hosts / 图片镜像规则的单测。 */
class DohRulesTest {

    @Test
    fun parsesJsonIpsAndFiltersPolluted() {
        val body = """
            {"Status":0,"Answer":[
              {"name":"app-api.pixiv.net.","type":1,"TTL":120,"data":"104.18.42.239"},
              {"name":"app-api.pixiv.net.","type":1,"TTL":90,"data":"59.24.3.173"},
              {"name":"app-api.pixiv.net.","type":5,"TTL":300,"data":"cname.example."},
              {"name":"app-api.pixiv.net.","type":1,"TTL":200,"data":"172.64.145.17"},
              {"name":"app-api.pixiv.net.","type":1,"TTL":60,"data":"104.18.42.239"}
            ]}
        """.trimIndent()
        val (ips, ttl) = DohRules.parseJsonIps(body, "app-api.pixiv.net")
        assertEquals(listOf("104.18.42.239", "172.64.145.17"), ips)
        assertEquals(60L, ttl)
    }

    @Test
    fun filtersRealDnsPoisoningByExpectedNetwork() {
        val apiBody = """{"Status":0,"Answer":[
            {"type":1,"TTL":60,"data":"31.13.95.38"},
            {"type":1,"TTL":60,"data":"199.96.59.61"},
            {"type":1,"TTL":60,"data":"104.18.42.239"}
        ]}"""
        assertEquals(listOf("104.18.42.239"), DohRules.parseJsonIps(apiBody, "www.pixiv.net").first)
        val imageBody = """{"Status":0,"Answer":[
            {"type":1,"TTL":60,"data":"157.240.2.36"},
            {"type":1,"TTL":60,"data":"210.140.139.130"}
        ]}"""
        assertEquals(listOf("210.140.139.130"), DohRules.parseJsonIps(imageBody, "i.pximg.net").first)
        assertTrue(DohRules.isCloudflareIp("104.18.42.239"))
        assertFalse(DohRules.isCloudflareIp("31.13.95.38"))
    }

    @Test
    fun rejectsNonZeroDohStatus() {
        val failed = runCatching { DohRules.parseJsonIps("""{"Status":2}""", "x.pixiv.net") }
        assertTrue(failed.isFailure)
    }

    @Test
    fun parsesEchFromHttpsRecord() {
        val base64 = "AEX+DQBBjgAgACAe01tO/NRgnGKCrUIwp6GJBbkSp5p5uCRwObeuHdQAAAAEAAEAAQASY2xvdWRmbGFyZS1lY2guY29tAAA="
        val body = """{"Status":0,"Answer":[{"name":"cloudflare-ech.com.","type":65,"TTL":180,""" +
            """"data":"1 . alpn=\"h3\" ech=\"$base64\""}]}"""
        val parsed = DohRules.parseEchJson(body)
        assertNotNull(parsed)
        assertTrue(parsed!!.first.isNotEmpty())
        assertEquals(180L, parsed.second)
        assertNull(DohRules.parseEchJson("""{"Status":0,"Answer":[]}"""))
    }

    @Test
    fun parsesCustomHostsInBothOrdersWithComments() {
        val raw = """
            # comment
            app-api.pixiv.net 104.18.42.239
            210.140.139.134 i.pximg.net   # inline
            bad line here
            not_a_host 1.2.3.4
            i.pximg.net 210.140.139.135
        """.trimIndent()
        val map = DohRules.parseCustomHosts(raw)
        assertEquals(listOf("104.18.42.239"), map["app-api.pixiv.net"])
        assertEquals(listOf("210.140.139.134", "210.140.139.135"), map["i.pximg.net"])
        assertEquals(2, map.size)
    }

    @Test
    fun validatesCustomDohAndMirror() {
        assertTrue(DohRules.isValidCustomDohUrl("https://1.12.12.12/dns-query"))
        assertTrue(DohRules.isValidCustomDohUrl("https://doh.example.com/dns-query"))
        assertFalse(DohRules.isValidCustomDohUrl("http://1.1.1.1/dns-query"))
        assertFalse(DohRules.isValidCustomDohUrl("https:///dns-query"))
        assertFalse(DohRules.isValidCustomDohUrl("not a url"))
        assertTrue(DohRules.isValidMirrorHost("i.pixiv.re"))
        assertFalse(DohRules.isValidMirrorHost("https://i.pixiv.re"))
        assertFalse(DohRules.isValidMirrorHost("localhost"))
        assertFalse(DohRules.isValidMirrorHost(""))
    }

    @Test
    fun rewritesOnlyImageHosts() {
        val image = "https://i.pximg.net/c/768x1200_80/img-master/1_p0_master1200.jpg?x=1".toHttpUrl()
        val rewritten = DohRules.rewriteImageUrl(image, "i.pixiv.re")
        assertEquals("https://i.pixiv.re/c/768x1200_80/img-master/1_p0_master1200.jpg?x=1", rewritten.toString())
        val api = "https://app-api.pixiv.net/v1/x".toHttpUrl()
        assertNull(DohRules.rewriteImageUrl(api, "i.pixiv.re"))
        assertNull(DohRules.rewriteImageUrl(image, ""))
    }

    @Test
    fun providesProviderEndpointsAndFallbackPools() {
        assertEquals(
            listOf("https://1.12.12.12/dns-query", "https://120.53.53.53/dns-query", "https://223.5.5.5/resolve"),
            DohRules.endpoints(DohProvider.DNSPOD, ""),
        )
        assertEquals(listOf("https://223.5.5.5/resolve"), DohRules.endpoints(DohProvider.ALIDNS, ""))
        assertTrue(DohRules.endpoints(DohProvider.CUSTOM, "bad").isEmpty())
        assertTrue(DohRules.hasEndpoint(DohProvider.CUSTOM, "https://doh.example.com/dns-query"))
        assertTrue(DohRules.fallbackIps("app-api.pixiv.net").contains("104.18.42.239"))
        assertFalse(DohRules.fallbackIps("i.pximg.net").contains("210.140.139.134"))
        assertTrue(DohRules.fallbackIps("i.pximg.net").contains("210.140.139.135"))
        assertTrue(DohRules.fallbackIps("www.pixivision.net").contains("104.18.42.180"))
        assertTrue(DohRules.fallbackIps("example.com").isEmpty())
    }
}
