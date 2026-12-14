package com.example.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.util.zip.Deflater
import java.util.zip.GZIPOutputStream

class AadhaarSecureQrParserTest {

    private fun buildPayloadBytes(fields: List<String>, trailingBinarySize: Int = 256): ByteArray {
        val out = ByteArrayOutputStream()
        fields.forEach { field ->
            out.write(field.toByteArray(Charsets.ISO_8859_1))
            out.write(0xFF)
        }
        // Simulate binary JPEG2000 photo + 256-byte RSA signature containing 0xFF bytes
        repeat(trailingBinarySize) { idx ->
            out.write((idx * 37) and 0xFF)
        }
        return out.toByteArray()
    }

    private fun gzipBytes(raw: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(raw) }
        return out.toByteArray()
    }

    private fun deflateBytes(raw: ByteArray, nowrap: Boolean): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, nowrap)
        return try {
            deflater.setInput(raw)
            deflater.finish()
            val out = ByteArrayOutputStream()
            val buf = ByteArray(1024)
            while (!deflater.finished()) {
                val n = deflater.deflate(buf)
                if (n > 0) out.write(buf, 0, n) else break
            }
            out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private fun bytesToUnsignedDecimal(bytes: ByteArray): String =
        BigInteger(1, bytes).toString(10)

    @Test
    fun parsesUidaiV2GzipSecureQrPayload() {
        val fields = listOf(
            "V2",
            "3",
            "482120240510114500123",
            "Aarav Kumar Sharma",
            "15-08-1998",
            "M",
            "S/O Rajesh Kumar Sharma",
            "New Delhi",
            "Near Metro Station",
            "Flat 402",
            "Saket",
            "110017",
            "Saket PO",
            "Delhi",
            "MG Road",
            "Hauz Khas",
            "New Delhi"
        )
        val compressed = gzipBytes(buildPayloadBytes(fields, trailingBinarySize = 320))
        val bigIntQr = bytesToUnsignedDecimal(compressed)

        assertTrue("Expected > 400 digits, got ${bigIntQr.length}", bigIntQr.length > 400)
        assertTrue(AadhaarSecureQrParser.isCandidate(bigIntQr))

        val parsed = AadhaarSecureQrParser.parse(bigIntQr)
        assertNotNull(parsed)
        requireNotNull(parsed)
        assertEquals("V2", parsed.version)
        assertEquals("XXXX-XXXX-0123", parsed.referenceIdMasked)
        assertEquals("Aarav Kumar Sharma", parsed.name)
        assertEquals("15-08-1998", parsed.dob)
        assertEquals("Male", parsed.gender)
        assertEquals("S/O Rajesh Kumar Sharma", parsed.careOf)
        assertEquals("110017", parsed.pinCode)
        assertTrue(parsed.fullAddress.contains("Flat 402"))
        assertTrue(parsed.fullAddress.contains("MG Road"))
        assertTrue(parsed.fullAddress.contains("New Delhi"))
        assertTrue(parsed.fullAddress.contains("Delhi - 110017"))
    }

    @Test
    fun parsesUidaiV1ZlibDeflatePayload() {
        val fields = listOf(
            "2",
            "987620220101090000999",
            "Priya Verma",
            "04-03-2001",
            "F",
            "D/O Anil Verma",
            "Lucknow",
            "Opposite City Park",
            "12B",
            "Gomti Nagar",
            "226010",
            "Gomti Nagar",
            "Uttar Pradesh",
            "Station Road",
            "Lucknow",
            "Lucknow"
        )
        val compressed = deflateBytes(buildPayloadBytes(fields, trailingBinarySize = 320), nowrap = false)
        val bigIntQr = bytesToUnsignedDecimal(compressed)
        assertTrue(bigIntQr.length > 400)

        val parsed = AadhaarSecureQrParser.parse(bigIntQr)
        assertNotNull(parsed)
        requireNotNull(parsed)
        assertEquals("V1", parsed.version)
        assertEquals("XXXX-XXXX-0999", parsed.referenceIdMasked)
        assertEquals("Priya Verma", parsed.name)
        assertEquals("Female", parsed.gender)
        assertEquals("226010", parsed.pinCode)
    }

    @Test
    fun ignoresNormalUrlsUpiAndShortNumbers() {
        assertFalse(AadhaarSecureQrParser.isCandidate("https://uidai.gov.in"))
        assertNull(AadhaarSecureQrParser.parse("https://uidai.gov.in"))
        assertNull(AadhaarSecureQrParser.parse("upi://pay?pa=test@upi&pn=Test"))
        assertNull(AadhaarSecureQrParser.parse("123456789012"))
    }
}
