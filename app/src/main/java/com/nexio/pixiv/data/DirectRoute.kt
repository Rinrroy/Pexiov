package com.nexio.pixiv.data

/** 免代理直连通道：ECH 走加密握手，QUIC 走 UDP/HTTP3，DOH 走 DoH 解析 + SNI 绕过。 */
enum class DirectChannel(val id: String) {
    ECH("ech"),
    QUIC("quic"),
    DOH("doh"),
    ;

    companion object {
        fun fromId(id: String?): DirectChannel? = entries.firstOrNull { it.id == id }
    }
}

/** 用户偏好：自动按延迟选择，或固定某一条通道。 */
enum class DirectPreference(val id: String) {
    AUTO("auto"),
    ECH("ech"),
    QUIC("quic"),
    DOH("doh"),
    ;

    companion object {
        fun fromId(id: String?): DirectPreference = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

/** 一次测速的结果：接口请求耗时 + 图片请求耗时（毫秒）。 */
data class DirectLatency(val apiMs: Long, val imageMs: Long) {
    val totalMs: Long get() = apiMs + imageMs
}

/**
 * 直连通道选择的纯规则：
 * - 关闭或系统 VPN/代理抢路时走普通连接；
 * - 固定通道可用且没在冷却就按用户选的；
 * - 自动时选冷却期外延迟最低的；都没测出延迟就优先 ECH，再 QUIC，再 DOH；
 * - 固定通道不可用或在冷却，自动落到另一个可用通道。
 */
internal object DirectSelector {
    fun available(
        echSupported: Boolean,
        quicAvailable: Boolean,
        dohAvailable: Boolean = true,
    ): List<DirectChannel> = buildList {
        if (echSupported) add(DirectChannel.ECH)
        if (quicAvailable) add(DirectChannel.QUIC)
        if (dohAvailable) add(DirectChannel.DOH)
    }

    fun choose(
        enabled: Boolean,
        bypassed: Boolean,
        preference: DirectPreference,
        echSupported: Boolean,
        quicAvailable: Boolean,
        dohAvailable: Boolean = true,
        latencies: Map<DirectChannel, DirectLatency?>,
        cooling: Set<DirectChannel>,
    ): DirectChannel? {
        if (!enabled || bypassed) return null
        val all = available(echSupported, quicAvailable, dohAvailable)
        if (all.isEmpty()) return null
        val ready = all.filter { it !in cooling }.ifEmpty { all }
        val pinned = when (preference) {
            DirectPreference.AUTO -> null
            DirectPreference.ECH -> DirectChannel.ECH
            DirectPreference.QUIC -> DirectChannel.QUIC
            DirectPreference.DOH -> DirectChannel.DOH
        }
        if (pinned != null && pinned in ready) return pinned
        val measured = ready.mapNotNull { channel -> latencies[channel]?.let { channel to it.totalMs } }
        if (measured.isNotEmpty()) return measured.minByOrNull { it.second }?.first
        return ready.first()
    }
}
