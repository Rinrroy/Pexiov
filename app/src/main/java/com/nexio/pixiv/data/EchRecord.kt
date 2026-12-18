package com.nexio.pixiv.data

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.IOException

/** Only accepts the answer to our fixed, single-question HTTPS query. */
internal data class EchRecord(val config: ByteArray, val edges: List<String>, val ttl: Long) {
    companion object {
        private val question = "\u000ecloudflare-ech\u0003com\u0000\u0000A\u0000\u0001".toByteArray()

        val query: String = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
            byteArrayOf(0, 0, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0) + question,
        )

        private fun DataInputStream.bytes(n: Int): ByteArray = ByteArray(n).also { readFully(it) }

        private fun checkDns(ok: Boolean) {
            if (!ok) throw IOException("Invalid HTTPS record")
        }

        // 只接受已知格式且 public_name 完全匹配的配置，密钥和算法交给平台校验。
        private fun validateConfig(config: ByteArray) {
            val list = DataInputStream(ByteArrayInputStream(config))
            checkDns(list.readUnsignedShort() == list.available() && list.available() > 0)
            while (list.available() > 0) {
                checkDns(list.readUnsignedShort() == 0xfe0d)
                val entry = DataInputStream(ByteArrayInputStream(list.bytes(list.readUnsignedShort())))
                entry.readUnsignedByte() // config_id
                entry.readUnsignedShort() // kem_id
                val keyLength = entry.readUnsignedShort()
                checkDns(keyLength > 0 && entry.skipBytes(keyLength) == keyLength)
                val suites = entry.readUnsignedShort()
                checkDns(suites >= 4 && suites % 4 == 0 && entry.skipBytes(suites) == suites)
                entry.readUnsignedByte() // maximum_name_length
                checkDns(entry.bytes(entry.readUnsignedByte()).contentEquals("cloudflare-ech.com".toByteArray()))
                checkDns(entry.readUnsignedShort() == entry.available())
            }
        }

        fun parse(wire: ByteArray, age: Long = 0): EchRecord {
            val input = DataInputStream(ByteArrayInputStream(wire))
            checkDns(input.readUnsignedShort() == 0 && input.readUnsignedShort() and 0xfa0f == 0x8000)
            checkDns(input.readUnsignedShort() == 1 && input.readUnsignedShort() > 0)
            input.readInt()
            checkDns(input.bytes(question.size).contentEquals(question))
            when (input.readUnsignedByte()) {
                192 -> checkDns(input.readUnsignedByte() == 12)
                14 -> checkDns(input.bytes(19).contentEquals(question.copyOfRange(1, 20)))
                else -> throw IOException("Unexpected answer name")
            }
            checkDns(input.readUnsignedShort() == 65 && input.readUnsignedShort() == 1)
            val ttl = input.readInt().toLong() - age.coerceAtLeast(0)
            val data = DataInputStream(ByteArrayInputStream(input.bytes(input.readUnsignedShort())))
            checkDns(data.readUnsignedShort() > 0 && data.readUnsignedByte() == 0)
            val edges = mutableListOf<String>()
            var config = byteArrayOf()
            var lastKey = -1
            while (data.available() > 0) {
                val key = data.readUnsignedShort()
                checkDns(key > lastKey)
                lastKey = key
                val size = data.readUnsignedShort()
                val value = data.bytes(size)
                when (key) {
                    4 -> {
                        checkDns(size % 4 == 0)
                        value.toList().chunked(4).forEach { group ->
                            val ip = group.joinToString(".") { (it.toInt() and 255).toString() }
                            if (ip == "104.18.10.118" || ip == "104.18.11.118") edges += ip
                        }
                    }
                    5 -> config = value
                }
            }
            validateConfig(config)
            checkDns(edges.isNotEmpty())
            return EchRecord(config, edges.distinct(), ttl.coerceIn(0, 3600))
        }
    }
}
