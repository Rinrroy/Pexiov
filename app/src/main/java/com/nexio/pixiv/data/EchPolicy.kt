package com.nexio.pixiv.data

/**
 * 免代理直连（ECH）什么时候真正生效的纯规则。
 *
 * ECH 客户端固定 `Proxy.NO_PROXY` 建连、不读系统 HTTP 代理；系统 VPN 也会把所有流量拉进 tun。
 * 所以系统 VPN 或系统代理在跑时自动让路，走普通连接，断开后自动恢复，用户不用手动切。
 */
internal object EchPolicy {
    fun useEch(supported: Boolean, enabled: Boolean, vpn: Boolean, proxy: Boolean): Boolean =
        supported && enabled && !vpn && !proxy

    /** 系统代理是否真的配了：直连代理有 host，或 PAC 有地址。 */
    fun hasProxy(host: String?, pacUrl: String?): Boolean = !host.isNullOrBlank() || !pacUrl.isNullOrBlank()
}
