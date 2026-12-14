package com.example.scanner

import android.net.Uri
import com.google.mlkit.vision.barcode.common.Barcode
import java.net.URLDecoder
import java.util.Locale

enum class SmartQrKind {
    AADHAAR_XML,
    PAN_ENCRYPTED,
    PAN_PLAIN,
    GOVT_DOCUMENT,
    UPI_PAYMENT,
    WIFI_CONFIG,
    CONTACT_CARD,
    WEB_URL,
    PRODUCT_PARCEL_BARCODE,
    PLAIN_TEXT
}

data class QrParsedField(
    val label: String,
    val value: String
)

data class SmartQrResult(
    val kind: SmartQrKind,
    val badgeTitle: String,
    val typeLabel: String,
    val subtitleNote: String? = null,
    val fields: List<QrParsedField>,
    val primaryActionLabel: String? = null,
    val primaryActionUri: String? = null,
    val secondaryCopyValue: String? = null,
    val secondaryCopyLabel: String? = null,
    val hideRawPayload: Boolean = false,
    val pdfTitle: String,
    val filePrefix: String,
    val contactInsertData: ContactInsertPayload? = null
) {
    fun toFormattedText(): String = buildString {
        appendLine(badgeTitle)
        subtitleNote?.takeIf { it.isNotBlank() }?.let { appendLine(it) }
        fields.forEach { field ->
            if (field.value.isNotBlank()) {
                appendLine("${field.label}: ${field.value}")
            }
        }
    }.trim()

    fun summaryLine(): String {
        val primary = fields.firstOrNull { it.value.isNotBlank() }?.value.orEmpty()
        val secondary = fields.drop(1).firstOrNull { it.value.isNotBlank() }?.value.orEmpty()
        return listOf(primary, secondary)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
            .ifBlank { badgeTitle }
    }
}

data class ContactInsertPayload(
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val organization: String = ""
)

data class PanExtractedDetails(
    val panNumber: String = "",
    val name: String = "",
    val fatherName: String = "",
    val dob: String = ""
) {
    val hasAnyField: Boolean
        get() = panNumber.isNotBlank() || name.isNotBlank() || fatherName.isNotBlank() || dob.isNotBlank()
}

/**
 * Offline structured parser for PAN Card QRs (encrypted + plain-text),
 * Indian Government document QRs (Voter ID e-EPIC, Driving Licence Sarathi,
 * Vehicle RC Vahan, RTPS / e-District, e-Shram, ABHA / DigiLocker),
 * and standard QR / 1D / 2D barcodes (UPI, Web URLs, Wi-Fi, VCARD/MECARD, Product/Parcel).
 *
 * NOTE: AadhaarSecureQrParser is invoked first and remains 100% untouched.
 */
object QrSmartDocumentParser {

    private val PAN_REGEX = Regex("\\b([A-Z]{5}[0-9]{4}[A-Z])\\b")
    private val DOB_REGEX = Regex("\\b(0?[1-9]|[12][0-9]|3[01])[/\\-.](0?[1-9]|1[0-2])[/\\-.](19[0-9]{2}|20[0-2][0-9])\\b")
    private val EPIC_REGEX = Regex("\\b([A-Z]{3}[0-9]{7})\\b")
    private val DL_REGEX = Regex("\\b([A-Z]{2}[0-9]{2}[\\s-]?[0-9]{11})\\b")
    private val VEHICLE_REG_REGEX = Regex("\\b([A-Z]{2}[0-9]{1,2}[A-Z]{1,3}[0-9]{4})\\b")
    private val UAN_REGEX = Regex("\\b([0-9]{12})\\b")
    private val ABHA_REGEX = Regex("\\b([0-9]{2}-[0-9]{4}-[0-9]{4}-[0-9]{4})\\b")

    private val RETAIL_BARCODE_FORMATS = setOf("EAN-13", "EAN-8", "UPC-A", "UPC-E")
    private val PARCEL_BARCODE_FORMATS = setOf(
        "Code 128", "Code 39", "Code 93", "ITF", "Codabar", "PDF417", "Aztec", "Data Matrix"
    )

    /**
     * Checks if raw scanned text is a long pure-numeric string (>300 digits)
     * that did NOT decode as an Aadhaar Secure QR (i.e. NSDL/UTIITSL Encrypted PAN QR).
     */
    fun isEncryptedPanCandidate(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.length <= 300) return false
        for (ch in trimmed) {
            if (ch !in '0'..'9') return false
        }
        return true
    }

    /**
     * Legacy UIDAI Aadhaar XML QR (<PrintLetterBarcodeData ... />) parser.
     * Kept separate from AadhaarSecureQrParser so AadhaarSecureQrParser remains 100% unchanged.
     */
    fun parseAadhaarXmlIfMatched(raw: String): AadhaarQrDetails? {
        val trimmed = raw.trim()
        if (!trimmed.contains("PrintLetterBarcodeData", ignoreCase = true)) return null

        fun attr(name: String): String {
            val pattern = Regex("""\b$name\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
            return pattern.find(trimmed)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        }

        val uid = attr("uid")
        val name = attr("name")
        val genderRaw = attr("gender")
        val dob = attr("dob").ifBlank { attr("yob") }
        val careOf = attr("co")
        val house = attr("house")
        val street = attr("street")
        val landmark = attr("lm")
        val locality = attr("loc")
        val vtc = attr("vtc")
        val postOffice = attr("po")
        val subDistrict = attr("subdist")
        val district = attr("dist")
        val state = attr("state")
        val pinCode = attr("pc")

        if (name.isBlank() && uid.isBlank()) return null

        val maskedRef = if (uid.length > 4) "XXXX-XXXX-${uid.takeLast(4)}" else uid
        val gender = when (genderRaw.uppercase(Locale.US)) {
            "M", "MALE" -> "Male"
            "F", "FEMALE" -> "Female"
            "T", "TRANSGENDER" -> "Transgender"
            else -> genderRaw
        }
        val parts = listOf(house, street, landmark, locality, vtc, postOffice, subDistrict, district, state)
            .map { it.trim().trimEnd(',') }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase(Locale.US) }
        val baseAddr = parts.joinToString(", ")
        val fullAddress = when {
            baseAddr.isNotEmpty() && pinCode.isNotEmpty() -> "$baseAddr - $pinCode"
            baseAddr.isNotEmpty() -> baseAddr
            else -> pinCode
        }

        return AadhaarQrDetails(
            version = "XML",
            referenceIdMasked = maskedRef,
            name = name,
            dob = dob,
            gender = gender,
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

    /**
     * Builds the structured result for an Encrypted PAN Card QR (NSDL / UTIITSL)
     * enriched with on-device ML Kit OCR fields extracted from the captured frame/photo.
     */
    fun buildEncryptedPanResult(ocrText: String?): SmartQrResult {
        val extracted = if (!ocrText.isNullOrBlank()) extractPanFieldsFromText(ocrText) else PanExtractedDetails()
        val fields = buildList {
            add(
                QrParsedField(
                    label = "PAN Number",
                    value = extracted.panNumber.ifBlank { "Not detected — capture full PAN card" }
                )
            )
            if (extracted.name.isNotBlank()) {
                add(QrParsedField(label = "Name", value = extracted.name))
            }
            if (extracted.fatherName.isNotBlank()) {
                add(QrParsedField(label = "Father's Name", value = extracted.fatherName))
            }
            if (extracted.dob.isNotBlank()) {
                add(QrParsedField(label = "DOB", value = extracted.dob))
            }
            add(
                QrParsedField(
                    label = "QR Type",
                    value = "NSDL / UTIITSL Encrypted Official PAN QR"
                )
            )
        }
        val note = if (extracted.hasAnyField) {
            "Encrypted official PAN QR detected • Card fields extracted offline via on-device OCR."
        } else {
            "Encrypted official PAN QR detected. Hold the full PAN card inside the camera view or upload a clear full-card photo to auto-extract PAN Number, Name, Father's Name & DOB."
        }
        return SmartQrResult(
            kind = SmartQrKind.PAN_ENCRYPTED,
            badgeTitle = "PAN Card (Encrypted Official QR)",
            typeLabel = "PAN Card (Encrypted Official QR)",
            subtitleNote = note,
            fields = fields,
            hideRawPayload = true,
            pdfTitle = "SF PDF Tools - PAN Card Details",
            filePrefix = "PAN_Card"
        )
    }

    /**
     * Master classifier for non-Aadhaar payloads.
     */
    fun parseNonAadhaar(
        rawValue: String,
        formatLabel: String,
        valueType: Int,
        ocrText: String? = null
    ): SmartQrResult {
        val raw = rawValue.trim()

        // 1. Encrypted PAN Card QR (pure numeric > 300 digits) -> NEVER expose raw digits
        if (isEncryptedPanCandidate(raw)) {
            return buildEncryptedPanResult(ocrText)
        }

        // 2. Plain-Text PAN QR
        parsePlainPanQr(raw)?.let { return it }

        // 3. Other Indian Government Documents (URLs or structured payloads)
        parseGovernmentDocument(raw)?.let { return it }

        // 4. UPI Payment QR
        if (raw.startsWith("upi://", ignoreCase = true)) {
            return parseUpiQr(raw)
        }

        // 5. Wi-Fi QR
        if (raw.startsWith("WIFI:", ignoreCase = true)) {
            return parseWifiQr(raw)
        }

        // 6. Contact QR (VCARD / MECARD)
        if (raw.startsWith("BEGIN:VCARD", ignoreCase = true) || raw.startsWith("MECARD:", ignoreCase = true)) {
            return parseContactQr(raw)
        }

        // 7. Web URLs / Actionable Links
        if (isActionableWebOrScheme(valueType, raw)) {
            return parseWebUrl(raw)
        }

        // 8. 1D / 2D Product & Parcel Barcodes
        if (formatLabel in RETAIL_BARCODE_FORMATS || formatLabel in PARCEL_BARCODE_FORMATS) {
            return parseProductOrParcelBarcode(raw, formatLabel)
        }

        // 9. Plain Text fallback
        return SmartQrResult(
            kind = SmartQrKind.PLAIN_TEXT,
            badgeTitle = "$formatLabel • Text",
            typeLabel = "Text",
            fields = listOf(QrParsedField("Content", raw)),
            pdfTitle = "SF PDF Tools - QR & Barcode Scan",
            filePrefix = "QR_Scan"
        )
    }

    /**
     * Extracts PAN Number, Name, Father's Name, and DOB (DD/MM/YYYY) from
     * on-device OCR text or plain-text PAN QR strings.
     */
    fun extractPanFieldsFromText(text: String): PanExtractedDetails {
        val normalizedLines = text
            .replace("\r", "\n")
            .split("\n", "|", ";")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val upperFull = text.uppercase(Locale.US)
        val panMatch = PAN_REGEX.find(upperFull)?.groupValues?.getOrNull(1).orEmpty()
        val dobMatch = DOB_REGEX.find(text)?.let { m ->
            val dd = m.groupValues[1].padStart(2, '0')
            val mm = m.groupValues[2].padStart(2, '0')
            val yyyy = m.groupValues[3]
            "$dd/$mm/$yyyy"
        }.orEmpty()

        var name = ""
        var fatherName = ""

        // Pass 1: Key-value or labeled lines (supports both plain QR & labeled e-PAN cards)
        for (i in normalizedLines.indices) {
            val line = normalizedLines[i]
            val lower = line.lowercase(Locale.US)

            if (fatherName.isBlank() && (lower.contains("father") || lower.startsWith("f/n") || lower.startsWith("s/o") || lower.startsWith("d/o"))) {
                val inlineVal = extractAfterColonOrLabel(line, listOf("father's name", "fathers name", "father name", "father", "f/n", "s/o", "d/o"))
                if (isPlausiblePersonName(inlineVal)) {
                    fatherName = cleanPersonName(inlineVal)
                } else {
                    val nextLine = normalizedLines.getOrNull(i + 1).orEmpty()
                    if (isPlausiblePersonName(nextLine)) {
                        fatherName = cleanPersonName(nextLine)
                    }
                }
            } else if (name.isBlank() && !lower.contains("father") && (lower.startsWith("name") || lower.contains("/ name") || lower.contains("holder"))) {
                val inlineVal = extractAfterColonOrLabel(line, listOf("holder name", "card holder", "name"))
                if (isPlausiblePersonName(inlineVal)) {
                    name = cleanPersonName(inlineVal)
                } else {
                    val nextLine = normalizedLines.getOrNull(i + 1).orEmpty()
                    if (isPlausiblePersonName(nextLine)) {
                        name = cleanPersonName(nextLine)
                    }
                }
            }
        }

        // Pass 2: Classic unlabeled Indian PAN card layout
        // Typical order: INCOME TAX DEPARTMENT -> GOVT. OF INDIA -> [NAME] -> [FATHER'S NAME] -> [DOB] -> PAN
        if (name.isBlank() || fatherName.isBlank()) {
            val candidateNames = normalizedLines.filter { candidate ->
                isPlausiblePersonName(candidate) &&
                    !candidate.contains(panMatch.ifEmpty { "___NONE___" }, ignoreCase = true) &&
                    !DOB_REGEX.containsMatchIn(candidate)
            }
            if (name.isBlank() && candidateNames.isNotEmpty()) {
                name = cleanPersonName(candidateNames[0])
            }
            if (fatherName.isBlank()) {
                val second = candidateNames.firstOrNull { !it.equals(name, ignoreCase = true) }
                if (second != null) {
                    fatherName = cleanPersonName(second)
                }
            }
        }

        return PanExtractedDetails(
            panNumber = panMatch,
            name = name,
            fatherName = fatherName,
            dob = dobMatch
        )
    }

    private fun parsePlainPanQr(raw: String): SmartQrResult? {
        if (raw.startsWith("http://", true) || raw.startsWith("https://", true) || raw.startsWith("upi://", true)) {
            return null
        }
        val upper = raw.uppercase(Locale.US)
        val panMatch = PAN_REGEX.find(upper)?.groupValues?.getOrNull(1) ?: return null

        val lower = raw.lowercase(Locale.US)
        val hasPanContext = lower.contains("pan") ||
            lower.contains("income tax") ||
            lower.contains("father") ||
            lower.contains("dob") ||
            lower.contains("name") ||
            DOB_REGEX.containsMatchIn(raw) ||
            raw.trim().equals(panMatch, ignoreCase = true)

        if (!hasPanContext) return null

        val extracted = extractPanFieldsFromText(raw)
        val fields = buildList {
            add(QrParsedField("PAN Number", extracted.panNumber.ifBlank { panMatch }))
            if (extracted.name.isNotBlank()) add(QrParsedField("Name", extracted.name))
            if (extracted.fatherName.isNotBlank()) add(QrParsedField("Father's Name", extracted.fatherName))
            if (extracted.dob.isNotBlank()) add(QrParsedField("DOB", extracted.dob))
        }

        return SmartQrResult(
            kind = SmartQrKind.PAN_PLAIN,
            badgeTitle = "PAN Card QR Verified",
            typeLabel = "PAN Card",
            fields = fields,
            hideRawPayload = true,
            pdfTitle = "SF PDF Tools - PAN Card Details",
            filePrefix = "PAN_Card"
        )
    }

    private fun parseGovernmentDocument(raw: String): SmartQrResult? {
        val lower = raw.lowercase(Locale.US)
        val urlMatch = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE).find(raw)?.value

        val docSubtype: String? = when {
            lower.contains("voters.eci.gov.in") ||
                lower.contains("nvsp.in") ||
                lower.contains("electoralsearch") ||
                lower.contains("eci.gov.in") ||
                lower.contains("e-epic") ||
                (lower.contains("epic") && (lower.contains("voter") || lower.contains("elector") || EPIC_REGEX.containsMatchIn(raw.uppercase(Locale.US)))) ->
                "Voter ID (e-EPIC)"

            lower.contains("sarathi.parivahan.gov.in") ||
                (lower.contains("parivahan.gov.in") && (lower.contains("sarathi") || lower.contains("dl"))) ||
                lower.contains("driving licence") ||
                lower.contains("driving license") ||
                DL_REGEX.containsMatchIn(raw.uppercase(Locale.US)) ->
                "Driving Licence (Sarathi)"

            lower.contains("vahan.parivahan.gov.in") ||
                lower.contains("mparivahan") ||
                (lower.contains("parivahan.gov.in") && (lower.contains("vahan") || lower.contains("rc"))) ||
                (lower.contains("chassis") && lower.contains("engine")) ||
                (lower.contains("vehicle") && VEHICLE_REG_REGEX.containsMatchIn(raw.uppercase(Locale.US))) ->
                "Vehicle RC (Vahan)"

            lower.contains("serviceonline.gov.in") ||
                lower.contains("serviceonline.bihar.gov.in") ||
                lower.contains("edistrict") ||
                lower.contains("e-district") ||
                lower.contains("rtps") ||
                lower.contains("jharsewa") ||
                lower.contains("meeseva") ||
                lower.contains("saralharyana") ||
                lower.contains("crsorgi.gov.in") ||
                Regex("\\b(BRCCO|BICCO|BRRCO|BCO|RTPS)/", RegexOption.IGNORE_CASE).containsMatchIn(raw) ->
                "RTPS / e-District Certificate"

            lower.contains("eshram.gov.in") || lower.contains("e-shram") || lower.contains("eshram") ->
                "e-Shram Card"

            lower.contains("abha.abdm.gov.in") ||
                lower.contains("healthid.ndhm.gov.in") ||
                lower.contains("phr.abdm.gov.in") ||
                lower.contains("abdm.gov.in") ||
                lower.contains("healthidnumber") ||
                lower.contains("\"hidn\"") ||
                ABHA_REGEX.containsMatchIn(raw) ->
                "ABHA Health ID"

            lower.contains("digilocker.gov.in") ||
                lower.contains("meripehchaan.gov.in") ||
                lower.contains("nad.digilocker") ||
                lower.contains("parinammanjusha") ||
                lower.contains("digilocker") ->
                "DigiLocker Document"

            urlMatch != null && (lower.contains(".gov.in") || lower.contains(".nic.in")) ->
                "Official Govt. Verification Portal"

            else -> null
        }

        if (docSubtype == null) return null

        val fields = mutableListOf<QrParsedField>()
        fields.add(QrParsedField("Document Type", docSubtype))

        val upper = raw.uppercase(Locale.US)
        EPIC_REGEX.find(upper)?.groupValues?.getOrNull(1)?.let {
            if (docSubtype.contains("Voter")) fields.add(QrParsedField("EPIC Number", it))
        }
        DL_REGEX.find(upper)?.groupValues?.getOrNull(1)?.let {
            if (docSubtype.contains("Driving")) fields.add(QrParsedField("DL Number", it))
        }
        VEHICLE_REG_REGEX.find(upper)?.groupValues?.getOrNull(1)?.let {
            if (docSubtype.contains("Vehicle")) fields.add(QrParsedField("Registration No.", it))
        }
        ABHA_REGEX.find(raw)?.groupValues?.getOrNull(1)?.let {
            fields.add(QrParsedField("ABHA Number", it))
        }
        if (docSubtype.contains("e-Shram")) {
            UAN_REGEX.find(raw)?.groupValues?.getOrNull(1)?.let {
                fields.add(QrParsedField("UAN Number", it))
            }
        }

        // Parse embedded JSON or key:value / query-param metadata cleanly
        extractGenericKeyValues(raw).forEach { (k, v) ->
            if (fields.none { it.label.equals(k, ignoreCase = true) || it.value.equals(v, ignoreCase = true) }) {
                fields.add(QrParsedField(k, v))
            }
        }

        if (urlMatch != null) {
            val host = runCatching { Uri.parse(urlMatch).host.orEmpty() }.getOrDefault("")
            if (host.isNotBlank()) {
                fields.add(QrParsedField("Verification Portal", host))
            }
            fields.add(QrParsedField("Verification URL", urlMatch))
        } else if (fields.size <= 1) {
            fields.add(QrParsedField("Details", raw.take(320)))
        }

        val portalUri = urlMatch ?: defaultVerificationPortalFor(docSubtype)

        return SmartQrResult(
            kind = SmartQrKind.GOVT_DOCUMENT,
            badgeTitle = "Government Document",
            typeLabel = docSubtype,
            subtitleNote = "$docSubtype • Verified offline parser",
            fields = fields,
            primaryActionLabel = "Open Verification Portal",
            primaryActionUri = portalUri,
            hideRawPayload = true,
            pdfTitle = "SF PDF Tools - $docSubtype",
            filePrefix = "Govt_Doc"
        )
    }

    private fun defaultVerificationPortalFor(subtype: String): String = when {
        subtype.contains("Voter") -> "https://voters.eci.gov.in/"
        subtype.contains("Driving") -> "https://sarathi.parivahan.gov.in/"
        subtype.contains("Vehicle") -> "https://vahan.parivahan.gov.in/"
        subtype.contains("RTPS") -> "https://serviceonline.gov.in/"
        subtype.contains("e-Shram") -> "https://eshram.gov.in/"
        subtype.contains("ABHA") -> "https://abha.abdm.gov.in/"
        else -> "https://www.digilocker.gov.in/"
    }

    private fun parseUpiQr(raw: String): SmartQrResult {
        val uri = runCatching { Uri.parse(raw) }.getOrNull()
        val pa = uri?.getQueryParameter("pa").orEmpty()
        val pn = uri?.getQueryParameter("pn").orEmpty()
        val am = uri?.getQueryParameter("am").orEmpty()
        val cu = uri?.getQueryParameter("cu").orEmpty().ifBlank { "INR" }
        val tn = uri?.getQueryParameter("tn").orEmpty()
        val tr = uri?.getQueryParameter("tr").orEmpty()

        val fields = buildList {
            if (pn.isNotBlank()) add(QrParsedField("Payee Name", pn))
            if (pa.isNotBlank()) add(QrParsedField("UPI ID", pa))
            if (am.isNotBlank()) add(QrParsedField("Amount", "₹$am ($cu)"))
            if (tn.isNotBlank()) add(QrParsedField("Note", tn))
            if (tr.isNotBlank()) add(QrParsedField("Reference", tr))
            if (isEmpty()) add(QrParsedField("UPI URI", raw))
        }

        return SmartQrResult(
            kind = SmartQrKind.UPI_PAYMENT,
            badgeTitle = "UPI Payment QR",
            typeLabel = "UPI Payment",
            fields = fields,
            primaryActionLabel = "Open UPI App",
            primaryActionUri = raw,
            secondaryCopyValue = pa.ifBlank { raw },
            secondaryCopyLabel = if (pa.isNotBlank()) "Copy UPI ID" else null,
            hideRawPayload = true,
            pdfTitle = "SF PDF Tools - UPI Payment QR",
            filePrefix = "UPI_QR"
        )
    }

    private fun parseWifiQr(raw: String): SmartQrResult {
        val body = raw.removePrefix("WIFI:").removePrefix("wifi:")
        fun wifiParam(key: String): String {
            val regex = Regex("""(?:^|;)$key:((?:\\.|[^;])*)""", RegexOption.IGNORE_CASE)
            return regex.find(body)?.groupValues?.getOrNull(1)
                ?.replace("\\;", ";")
                ?.replace("\\:", ":")
                ?.replace("\\\\", "\\")
                ?.trim()
                .orEmpty()
        }

        val ssid = wifiParam("S")
        val security = wifiParam("T").ifBlank { "Open" }
        val password = wifiParam("P")
        val hidden = wifiParam("H")

        val fields = buildList {
            if (ssid.isNotBlank()) add(QrParsedField("Network (SSID)", ssid))
            add(QrParsedField("Security", security))
            if (password.isNotBlank()) add(QrParsedField("Password", password))
            if (hidden.equals("true", ignoreCase = true)) add(QrParsedField("Hidden Network", "Yes"))
        }

        return SmartQrResult(
            kind = SmartQrKind.WIFI_CONFIG,
            badgeTitle = "Wi-Fi Network QR",
            typeLabel = "Wi-Fi",
            fields = fields,
            secondaryCopyValue = password.ifBlank { null },
            secondaryCopyLabel = if (password.isNotBlank()) "Copy Password" else null,
            hideRawPayload = true,
            pdfTitle = "SF PDF Tools - Wi-Fi QR Details",
            filePrefix = "WiFi_QR"
        )
    }

    private fun parseContactQr(raw: String): SmartQrResult {
        var name = ""
        var phone = ""
        var email = ""
        var org = ""
        var title = ""
        var address = ""
        var url = ""

        if (raw.startsWith("MECARD:", ignoreCase = true)) {
            val body = raw.removePrefix("MECARD:").removePrefix("mecard:")
            fun meParam(key: String): String {
                val regex = Regex("""(?:^|;)$key:((?:\\.|[^;])*)""", RegexOption.IGNORE_CASE)
                return regex.find(body)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            }
            name = meParam("N").replace(",", " ").replace(Regex("\\s+"), " ").trim()
            phone = meParam("TEL")
            email = meParam("EMAIL")
            org = meParam("ORG")
            address = meParam("ADR")
            url = meParam("URL")
        } else {
            val lines = raw.replace("\r\n", "\n").split("\n")
            for (line in lines) {
                val colonIdx = line.indexOf(':')
                if (colonIdx <= 0) continue
                val keyPart = line.substring(0, colonIdx).uppercase(Locale.US)
                val valuePart = line.substring(colonIdx + 1).trim()
                if (valuePart.isBlank()) continue
                when {
                    keyPart == "FN" || keyPart.startsWith("FN;") -> name = valuePart
                    (keyPart == "N" || keyPart.startsWith("N;")) && name.isBlank() -> {
                        name = valuePart.split(";").filter { it.isNotBlank() }.reversed().joinToString(" ")
                    }
                    keyPart == "TEL" || keyPart.startsWith("TEL;") -> if (phone.isBlank()) phone = valuePart
                    keyPart == "EMAIL" || keyPart.startsWith("EMAIL;") -> if (email.isBlank()) email = valuePart
                    keyPart == "ORG" || keyPart.startsWith("ORG;") -> org = valuePart.replace(";", ", ")
                    keyPart == "TITLE" || keyPart.startsWith("TITLE;") -> title = valuePart
                    keyPart == "ADR" || keyPart.startsWith("ADR;") -> {
                        address = valuePart.split(";").map { it.trim() }.filter { it.isNotBlank() }.joinToString(", ")
                    }
                    keyPart == "URL" || keyPart.startsWith("URL;") -> url = valuePart
                }
            }
        }

        val fields = buildList {
            if (name.isNotBlank()) add(QrParsedField("Name", name))
            if (phone.isNotBlank()) add(QrParsedField("Phone", phone))
            if (email.isNotBlank()) add(QrParsedField("Email", email))
            if (org.isNotBlank()) add(QrParsedField("Organization", org))
            if (title.isNotBlank()) add(QrParsedField("Title", title))
            if (address.isNotBlank()) add(QrParsedField("Address", address))
            if (url.isNotBlank()) add(QrParsedField("Website", url))
            if (isEmpty()) add(QrParsedField("Contact Data", raw))
        }

        return SmartQrResult(
            kind = SmartQrKind.CONTACT_CARD,
            badgeTitle = "Contact Card",
            typeLabel = "Contact",
            fields = fields,
            primaryActionLabel = if (phone.isNotBlank()) "Call Contact" else null,
            primaryActionUri = if (phone.isNotBlank()) "tel:$phone" else null,
            hideRawPayload = true,
            pdfTitle = "SF PDF Tools - Contact Card",
            filePrefix = "Contact_QR",
            contactInsertData = ContactInsertPayload(
                name = name,
                phone = phone,
                email = email,
                organization = org
            )
        )
    }

    private fun parseWebUrl(raw: String): SmartQrResult {
        val normalized = normalizeUrl(raw)
        val uri = runCatching { Uri.parse(normalized) }.getOrNull()
        val host = uri?.host.orEmpty()
        val isSchemeLink = raw.startsWith("tel:", true) ||
            raw.startsWith("mailto:", true) ||
            raw.startsWith("geo:", true) ||
            raw.startsWith("smsto:", true)

        val badge = when {
            raw.startsWith("tel:", true) -> "Phone Number"
            raw.startsWith("mailto:", true) -> "Email Address"
            raw.startsWith("geo:", true) -> "Location Pin"
            else -> "Web Link"
        }

        val actionLabel = when {
            raw.startsWith("tel:", true) -> "Call Number"
            raw.startsWith("mailto:", true) -> "Send Email"
            raw.startsWith("geo:", true) -> "Open Map"
            else -> "Open Link"
        }

        val fields = buildList {
            if (!isSchemeLink && host.isNotBlank()) {
                add(QrParsedField("Domain", host))
            }
            add(QrParsedField(if (isSchemeLink) "Target" else "URL", raw))
        }

        return SmartQrResult(
            kind = SmartQrKind.WEB_URL,
            badgeTitle = badge,
            typeLabel = badge,
            fields = fields,
            primaryActionLabel = actionLabel,
            primaryActionUri = normalized,
            hideRawPayload = true,
            pdfTitle = "SF PDF Tools - $badge",
            filePrefix = "Web_QR"
        )
    }

    private fun parseProductOrParcelBarcode(raw: String, formatLabel: String): SmartQrResult {
        val isRetail = formatLabel in RETAIL_BARCODE_FORMATS
        val badge = if (isRetail) "Product Barcode ($formatLabel)" else "Parcel / Logistics Barcode ($formatLabel)"
        val gs1Origin = if (formatLabel == "EAN-13" && raw.length == 13 && raw.all { it.isDigit() }) {
            gs1CountryHint(raw.substring(0, 3))
        } else null

        val fields = buildList {
            add(QrParsedField("Format", formatLabel))
            add(QrParsedField("Code", raw))
            add(
                QrParsedField(
                    "Category",
                    if (isRetail) "Retail Product Barcode" else "Parcel / Tracking / Inventory Barcode"
                )
            )
            if (gs1Origin != null) {
                add(QrParsedField("GS1 Prefix Origin", gs1Origin))
            }
        }

        val lookupUrl = "https://www.google.com/search?q=${Uri.encode(raw)}"
        return SmartQrResult(
            kind = SmartQrKind.PRODUCT_PARCEL_BARCODE,
            badgeTitle = badge,
            typeLabel = if (isRetail) "Product Barcode" else "Parcel Barcode",
            fields = fields,
            primaryActionLabel = if (isRetail) "Lookup Product" else "Track / Search Code",
            primaryActionUri = lookupUrl,
            hideRawPayload = true,
            pdfTitle = "SF PDF Tools - $badge",
            filePrefix = "Barcode"
        )
    }

    private fun gs1CountryHint(prefix3: String): String? {
        val code = prefix3.toIntOrNull() ?: return null
        return when (code) {
            890 -> "India (GS1 India)"
            in 0..139 -> "USA / Canada"
            in 300..379 -> "France"
            in 400..440 -> "Germany"
            in 450..459, in 490..499 -> "Japan"
            in 500..509 -> "United Kingdom"
            in 690..699 -> "China"
            880 -> "South Korea"
            885 -> "Thailand"
            888 -> "Singapore"
            893 -> "Vietnam"
            899 -> "Indonesia"
            else -> null
        }
    }

    private fun extractGenericKeyValues(raw: String): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()

        // 1. Parse URL query params if present
        if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) {
            runCatching {
                val uri = Uri.parse(raw)
                val knownKeys = mapOf(
                    "name" to "Name",
                    "epic" to "EPIC Number",
                    "epicno" to "EPIC Number",
                    "dlno" to "DL Number",
                    "regno" to "Registration No.",
                    "regn_no" to "Registration No.",
                    "certno" to "Certificate No.",
                    "certificateno" to "Certificate No.",
                    "appno" to "Application No.",
                    "refno" to "Reference No.",
                    "id" to "Document ID",
                    "uan" to "UAN Number",
                    "abha" to "ABHA Number",
                    "dob" to "DOB"
                )
                uri.queryParameterNames.forEach { paramName ->
                    val mapped = knownKeys[paramName.lowercase(Locale.US)]
                    val value = uri.getQueryParameter(paramName)?.trim().orEmpty()
                    if (mapped != null && value.isNotBlank() && value.length <= 80) {
                        out.add(mapped to decodeUrlSafe(value))
                    }
                }
            }
        }

        // 2. Parse simple JSON string fields (e.g., ABHA / DigiLocker / e-Shram QR JSON)
        if (raw.trimStart().startsWith("{")) {
            val jsonPairRegex = Regex(""""([A-Za-z0-9_\s-]+)"\s*:\s*"([^"]+)"""")
            val jsonLabelMap = mapOf(
                "name" to "Name",
                "fullname" to "Name",
                "dob" to "DOB",
                "gender" to "Gender",
                "hidn" to "ABHA Number",
                "healthidnumber" to "ABHA Number",
                "hid" to "ABHA Address",
                "mobile" to "Mobile",
                "address" to "Address",
                "state" to "State",
                "statename" to "State",
                "dist" to "District",
                "distname" to "District",
                "district" to "District",
                "uan" to "UAN Number",
                "epic" to "EPIC Number",
                "dlno" to "DL Number",
                "regno" to "Registration No."
            )
            jsonPairRegex.findAll(raw).forEach { m ->
                val rawKey = m.groupValues[1].lowercase(Locale.US).replace(" ", "").replace("_", "").replace("-", "")
                val value = m.groupValues[2].trim()
                val label = jsonLabelMap[rawKey]
                if (label != null && value.isNotBlank() && value.length <= 120) {
                    out.add(label to value)
                }
            }
        }

        // 3. Parse multi-line Key: Value text (e.g., RTPS / Sarathi / Vahan plain text QRs)
        val lines = raw.replace("\r", "\n").split("\n")
        val kvRegex = Regex("""^([A-Za-z][A-Za-z0-9\s/'.()-]{1,28})\s*[:=-]\s*(.+)$""")
        lines.forEach { line ->
            val trimmed = line.trim()
            if (!trimmed.startsWith("http://", true) && !trimmed.startsWith("https://", true)) {
                val match = kvRegex.find(trimmed)
                if (match != null) {
                    val key = match.groupValues[1].trim()
                    val value = match.groupValues[2].trim()
                    if (value.isNotBlank() && value.length <= 120 && out.size < 8) {
                        out.add(key to value)
                    }
                }
            }
        }

        return out
    }

    private fun decodeUrlSafe(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

    private fun extractAfterColonOrLabel(line: String, labels: List<String>): String {
        val colonIdx = line.indexOf(':')
        if (colonIdx != -1 && colonIdx < line.length - 1) {
            return line.substring(colonIdx + 1).trim()
        }
        val lower = line.lowercase(Locale.US)
        for (lbl in labels) {
            val idx = lower.indexOf(lbl)
            if (idx != -1) {
                val remainder = line.substring(idx + lbl.length).trim(' ', ':', '-', '/', '.')
                if (remainder.isNotBlank()) return remainder
            }
        }
        return ""
    }

    private fun isPlausiblePersonName(raw: String): Boolean {
        val cleaned = cleanPersonName(raw)
        if (cleaned.length < 3 || cleaned.length > 48) return false
        if (cleaned.any { it.isDigit() }) return false
        val upper = cleaned.uppercase(Locale.US)
        val blocked = listOf(
            "INCOME TAX", "DEPARTMENT", "GOVT", "GOVERNMENT", "INDIA",
            "PERMANENT", "ACCOUNT", "NUMBER", "CARD", "SIGNATURE",
            "DATE OF BIRTH", "FATHER", "MOTHER", "NAME", "VALID", "E-PAN",
            "DIGITAL", "VERIFIED", "NSDL", "UTIITSL"
        )
        if (blocked.any { upper.contains(it) }) return false
        val letters = cleaned.count { it.isLetter() }
        return letters >= 3 && letters.toFloat() / cleaned.length.toFloat() >= 0.72f
    }

    private fun cleanPersonName(raw: String): String = raw
        .replace(Regex("[^A-Za-z.\\s]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun isActionableWebOrScheme(type: Int, raw: String): Boolean {
        if (type == Barcode.TYPE_URL) return true
        val lower = raw.lowercase(Locale.US)
        return lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("www.") ||
            lower.startsWith("tel:") ||
            lower.startsWith("mailto:") ||
            lower.startsWith("geo:") ||
            lower.startsWith("smsto:") ||
            Regex("^[a-z0-9.-]+\\.[a-z]{2,}(/.*)?$", RegexOption.IGNORE_CASE).matches(raw)
    }

    private fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        val lower = trimmed.lowercase(Locale.US)
        return when {
            lower.startsWith("http://") ||
                lower.startsWith("https://") ||
                lower.startsWith("upi://") ||
                lower.startsWith("tel:") ||
                lower.startsWith("mailto:") ||
                lower.startsWith("geo:") ||
                lower.startsWith("smsto:") -> trimmed
            else -> "https://$trimmed"
        }
    }
}
