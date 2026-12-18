package com.nexio.pixiv.data

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.IOException
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class EchRecordTest {
    private fun encode(write: DataOutputStream.() -> Unit): ByteArray = ByteArrayOutputStream().also {
        DataOutputStream(it).use(write)
    }.toByteArray()

    private fun response(address: Int = 0x68120a76, name: String = "cloudflare-ech.com", sizeDelta: Int = 0): ByteArray {
        val entry = encode {
            writeByte(1)
            writeShort(0x20)
            writeShort(32)
            write(ByteArray(32))
            writeShort(4)
            writeShort(1)
            writeShort(1)
            writeByte(0)
            writeByte(name.length)
            writeBytes(name)
            writeShort(0)
        }
        val answer = encode {
            writeShort(1)
            writeByte(0)
            writeShort(4)
            writeShort(4)
            writeInt(address)
            writeShort(5)
            writeShort(entry.size + 6)
            writeShort(entry.size + 4 + sizeDelta)
            writeShort(0xfe0d)
            writeShort(entry.size)
            write(entry)
        }
        return encode {
            val question = Base64.getUrlDecoder().decode(EchRecord.query)
            question[2] = 0x81.toByte()
            question[3] = 0x80.toByte()
            question[7] = 1
            write(question)
            writeShort(0xc00c)
            writeShort(65)
            writeShort(1)
            writeInt(90)
            writeShort(answer.size)
            write(answer)
        }
    }

    @Test
    fun extractsHintAndAccountsForAge() {
        val result = EchRecord.parse(response(), 17)
        assertEquals(73L, result.ttl)
        assertEquals(listOf("104.18.10.118"), result.edges)
        assertEquals(0L, EchRecord.parse(response(), 1000).ttl)
        assertEquals(listOf("104.18.11.118"), EchRecord.parse(response(0x68120b76)).edges)
    }

    @Test
    fun rejectsInvalidResponse() {
        assertThrows(IOException::class.java) { EchRecord.parse(response(0x7f000001)) }
        assertThrows(IOException::class.java) { EchRecord.parse(response(sizeDelta = 1)) }
        assertThrows(IOException::class.java) { EchRecord.parse(response(name = "cloudflare-ech.com.example")) }
        assertThrows(IOException::class.java) { EchRecord.parse(response().apply { this[2] = 0x83.toByte() }) }
        assertThrows(IOException::class.java) { EchRecord.parse(response().apply { this[3] = 3 }) }
        assertThrows(IOException::class.java) { EchRecord.parse(response().apply { this[16] = 0 }) }
        val valid = response()
        for (size in valid.indices) {
            assertThrows(IOException::class.java) { EchRecord.parse(valid.copyOf(size)) }
        }
    }
}
