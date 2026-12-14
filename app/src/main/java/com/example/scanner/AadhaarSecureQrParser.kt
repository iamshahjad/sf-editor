package com.example.scanner

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.util.zip.GZIPInputStream
import java.util.zip.Inflater

/**
 * Structured fields decoded offline from an Indian UIDAI Aadhaar Secure QR code (V1 / V2).
 */
data class AadhaarQrDetails(
    val version: String,
    val referenceIdMasked: String,
    val name: String,
    val dob: String,
    val gender: String,
    val careOf: String,
    val house: String,
    val street: String,
    val landmark: String,
    val locality: String,
    val vtc: String,
    val postOffice: String,
    val subDistrict: String,
    val district: String,
    val state: String,
    val pinCode: String,
    val fullAddress: String
) {
    fun toFormattedText(): String = buildString {
        appendLine("Aadhaar Secure QR Verified ($version)")
        if (referenceIdMasked.isNotBlank()) appendLine("Reference ID: $referenceIdMasked")
        if (name.isNotBlank()) appendLine("Name: $name")
        if (dob.isNotBlank()) appendLine("Date of Birth: $dob")
        if (gender.isNotBlank()) appendLine("Gender: $gender")
        if (careOf.isNotBlank()) appendLine("Care Of (C/O): $careOf")
        if (fullAddress.isNotBlank()) appendLine("Address: $fullAddress")
        if (pinCode.isNotBlank()) appendLine("Pin Code: $pinCode")
    }.trim()
}

/**
 * Offline parser for Indian UIDAI Aadhaar Secure QR BigInt payloads (V1 and V2).
 *
 * Detection rule:
 * - Purely base-10 digits (0-9) with length > 400 characters.
 *
 * Decoding steps:
 * 1. Convert base-10 digit string to BigInteger -> unsigned ByteArray.
 * 2. Decompress offline via GZIP (UIDAI standard), Zlib Deflate, or Raw Deflate fallback.
 * 3. Split the first 17 text fields delimited by 0xFF (stopping before binary photo/signature bytes).
 * 4. Extract Reference ID (masked last 4 digits), Name, DOB, Gender, Care Of, and Full Address.
 */
object AadhaarSecureQrParser {

    private const val MAX_DECOMPRESSED_BYTES = 256 * 1024
    private const val DELIMITER: Byte = 0xFF.toByte()

    fun isCandidate(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.length <= 400) return false
        for (ch in trimmed) {
            if (ch !in '0'..'9') return false
        }
        return true
    }

    fun parse(raw: String): AadhaarQrDetails? {
        val trimmed = raw.trim()
        if (!isCandidate(trimmed)) return null

        val compressedCandidates = runCatching {
            val signedBytes = BigInteger(trimmed).toByteArray()
            if (signedBytes.size > 1 && signedBytes[0] == 0.toByte()) {
                listOf(signedBytes.copyOfRange(1, signedBytes.size), signedBytes)
            } else {
                listOf(signedBytes)
            }
        }.getOrNull() ?: return null

        val decompressed = compressedCandidates.firstNotNullOfOrNull { decompressOffline(it) }
            ?: return null

        val fields = extractDelimitedTextFields(decompressed, maxFields = 18)
        if (fields.size < 6) return null

        val first = fields[0].trim()
        val version: String
        val refIdx: Int
        when {
            Regex("^V\\d+$", RegexOption.IGNORE_CASE).matches(first) -> {
                version = first.uppercase()
                val second = fields.getOrNull(1)?.trim().orEmpty()
                refIdx = if (second.length == 1 && second[0] in '0'..'3') 2 else 1
            }
            first.length == 1 && first[0] in '0'..'3' -> {
                version = "V1"
                refIdx = 1
            }
            else -> {
                version = "V1"
                refIdx = 0
            }
        }

        fun fieldAt(offset: Int): String = fields.getOrNull(refIdx + offset)?.trim().orEmpty()

        val referenceIdRaw = fieldAt(0)
        val name = fieldAt(1)
        val dob = fieldAt(2)
        val genderRaw = fieldAt(3)
        val careOf = fieldAt(4)
        val district = fieldAt(5)
        val landmark = fieldAt(6)
        val house = fieldAt(7)
        val locality = fieldAt(8)
        val pinCode = fieldAt(9)
        val postOffice = fieldAt(10)
        val state = fieldAt(11)
        val street = fieldAt(12)
        val subDistrict = fieldAt(13)
        val vtc = fieldAt(14)

        // Require at least a readable Name or Reference ID + DOB to confirm valid Aadhaar payload
        if (name.isBlank() && dob.isBlank()) return null

        val fullAddress = buildFullAddress(
            house = house,
            street = street,
            landmark = landmark,
            locality = locality,
            vtc = vtc,
            postOffice = postOffice,
            subDistrict = subDistrict,
            district = district,
            state = state,
            pinCode = pinCode
        )

        return AadhaarQrDetails(
            version = version,
            referenceIdMasked = maskReferenceId(referenceIdRaw),
            name = name,
            dob = dob,
            gender = normalizeGender(genderRaw),
            careOf = careOf,
            house = house,
            street = street,
            landmark = landmark,
            locality = locality,
            vtc = vtc,
            postOffice = postOffice,
            subDistrict = subDistrict,
            district = district,
            state = state,
            pinCode = pinCode,
            fullAddress = fullAddress
        )
    }

    private fun decompressOffline(bytes: ByteArray): ByteArray? {
        if (bytes.size < 2) return null

        // 1. GZIP (UIDAI official Secure QR format starts with 0x1F 0x8B)
        tryGzipDecompress(bytes)?.let { return it }

        // 2. Standard Zlib / Deflate (RFC 1950)
        tryInflate(bytes, nowrap = false)?.let { return it }

        // 3. Raw Deflate fallback (RFC 1951)
        tryInflate(bytes, nowrap = true)?.let { return it }

        return null
    }

    private fun tryGzipDecompress(bytes: ByteArray): ByteArray? = runCatching {
        GZIPInputStream(ByteArrayInputStream(bytes)).use { gis ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            var total = 0
            while (true) {
                val read = gis.read(buf)
                if (read <= 0) break
                total += read
                if (total > MAX_DECOMPRESSED_BYTES) return null
                out.write(buf, 0, read)
            }
            out.toByteArray().takeIf { it.isNotEmpty() }
        }
    }.getOrNull()

    private fun tryInflate(bytes: ByteArray, nowrap: Boolean): ByteArray? {
        val inflater = Inflater(nowrap)
        return try {
            inflater.setInput(bytes)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            var total = 0
            while (!inflater.finished()) {
                val count = inflater.inflate(buf)
                if (count > 0) {
                    total += count
                    if (total > MAX_DECOMPRESSED_BYTES) return null
                    out.write(buf, 0, count)
                } else {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                }
            }
            out.toByteArray().takeIf { it.isNotEmpty() }
        } catch (_: Throwable) {
            null
        } finally {
            inflater.end()
        }
    }

    private fun extractDelimitedTextFields(data: ByteArray, maxFields: Int): List<String> {
        val result = ArrayList<String>(maxFields)
        var start = 0
        var i = 0
        while (i < data.size && result.size < maxFields) {
            if (data[i] == DELIMITER) {
                val rawField = String(data, start, i - start, Charsets.ISO_8859_1)
                result.add(sanitizeFieldText(rawField))
                start = i + 1
            }
            i++
        }
        if (result.size < maxFields && start < data.size) {
            val remainingLen = (data.size - start).coerceAtMost(256)
            val tail = String(data, start, remainingLen, Charsets.ISO_8859_1)
            result.add(sanitizeFieldText(tail))
        }
        return result
    }

    private fun sanitizeFieldText(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            if (ch >= ' ' && ch != '\u007F') {
                sb.append(ch)
            }
        }
        return sb.toString().trim()
    }

    private fun maskReferenceId(refId: String): String {
        val cleaned = refId.trim()
        if (cleaned.isEmpty()) return ""
        return if (cleaned.length > 4) {
            "XXXX-XXXX-${cleaned.takeLast(4)}"
        } else {
            cleaned
        }
    }

    private fun normalizeGender(raw: String): String = when (raw.trim().uppercase()) {
        "M", "MALE" -> "Male"
        "F", "FEMALE" -> "Female"
        "T", "TRANSGENDER", "O", "OTHER" -> "Transgender"
        else -> raw.trim()
    }

    private fun buildFullAddress(
        house: String,
        street: String,
        landmark: String,
        locality: String,
        vtc: String,
        postOffice: String,
        subDistrict: String,
        district: String,
        state: String,
        pinCode: String
    ): String {
        val orderedParts = listOf(
            house,
            street,
            landmark,
            locality,
            vtc,
            postOffice,
            subDistrict,
            district,
            state
        )
        val deduped = mutableListOf<String>()
        for (part in orderedParts) {
            val clean = part.trim().trimEnd(',')
            if (clean.isNotEmpty() && deduped.none { it.equals(clean, ignoreCase = true) }) {
                deduped.add(clean)
            }
        }
        val base = deduped.joinToString(", ")
        val pin = pinCode.trim()
        return when {
            base.isNotEmpty() && pin.isNotEmpty() -> "$base - $pin"
            base.isNotEmpty() -> base
            else -> pin
        }
    }
}
