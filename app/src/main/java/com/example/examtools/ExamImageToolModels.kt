package com.example.examtools

enum class ExamImageToolType(
    val title: String,
    val shortSubtitle: String,
    val description: String,
    val defaultWidthPx: Int,
    val defaultHeightPx: Int,
    val defaultMaxKb: Int,
    val defaultMinKb: Int
) {
    PHOTO_RESIZER(
        title = "Photo Resizer",
        shortSubtitle = "Exact px & KB limits",
        description = "Resize applicant photographs to exact pixel dimensions and target KB limits for exam portals.",
        defaultWidthPx = 413,
        defaultHeightPx = 531,
        defaultMaxKb = 50,
        defaultMinKb = 20
    ),
    SIGNATURE_RESIZER(
        title = "Signature Resizer",
        shortSubtitle = "Crisp ink & 10-20 KB",
        description = "Crop, whiten background, enhance ink clarity and compress signatures for online forms.",
        defaultWidthPx = 472,
        defaultHeightPx = 236,
        defaultMaxKb = 20,
        defaultMinKb = 10
    ),
    THUMB_RESIZER(
        title = "Left/Right Thumb Resizer",
        shortSubtitle = "Thumb impression ready",
        description = "Prepare clear Left or Right thumb impressions with exact dimensions and portal KB limits.",
        defaultWidthPx = 240,
        defaultHeightPx = 240,
        defaultMaxKb = 50,
        defaultMinKb = 20
    ),
    PASSPORT_PHOTO_MAKER(
        title = "Passport Photo Maker",
        shortSubtitle = "Studio size & print sheet",
        description = "Create compliant passport photos with borders, name/date strip and printable A4 or 4×6 PDF sheets.",
        defaultWidthPx = 413,
        defaultHeightPx = 531,
        defaultMaxKb = 200,
        defaultMinKb = 20
    )
}

enum class ThumbSide(val label: String, val fileTag: String) {
    LEFT("Left Thumb", "LeftThumb"),
    RIGHT("Right Thumb", "RightThumb")
}

enum class PassportBgStyle(val label: String, val argbColor: Int?) {
    ORIGINAL("Original", null),
    PURE_WHITE("Pure White", 0xFFFFFFFF.toInt()),
    STUDIO_BLUE("Soft Blue", 0xFFDCEEFF.toInt()),
    LIGHT_GRAY("Light Gray", 0xFFF1F5F9.toInt())
}

enum class PassportSheetLayout(
    val label: String,
    val pageWidthPt: Float,
    val pageHeightPt: Float,
    val columns: Int,
    val rows: Int,
    val photoWidthMm: Float,
    val photoHeightMm: Float
) {
    SHEET_4X6_6("4×6 in • 6 Photos (35×45 mm)", 288f, 432f, 2, 3, 35f, 45f),
    SHEET_A4_12("A4 • 12 Photos (35×45 mm)", 595f, 842f, 4, 3, 35f, 45f),
    SHEET_A4_24("A4 • 24 Photos (35×45 mm)", 595f, 842f, 4, 6, 35f, 45f),
    SHEET_4X6_4_US("4×6 in • 4 Photos (2×2 in US)", 288f, 432f, 2, 2, 50.8f, 50.8f)
}

data class PortalPreset(
    val id: String,
    val label: String,
    val detail: String,
    val widthPx: Int,
    val heightPx: Int,
    val minKb: Int,
    val maxKb: Int,
    val enableInkCleanup: Boolean = false
)

object ExamPortalPresets {
    fun presetsFor(tool: ExamImageToolType): List<PortalPreset> = when (tool) {
        ExamImageToolType.PHOTO_RESIZER -> listOf(
            PortalPreset("ssc_photo", "SSC / CHSL / CGL", "3.5×4.5 cm • 20-50 KB", 413, 531, 20, 50),
            PortalPreset("ibps_photo", "IBPS / SBI Bank", "200×230 px • 20-50 KB", 200, 230, 20, 50),
            PortalPreset("upsc_photo", "UPSC CSE / NDA", "350×350 px • 20-300 KB", 350, 350, 20, 300),
            PortalPreset("nta_photo", "NTA / JEE / NEET", "3.5×4.5 cm • 10-200 KB", 413, 531, 10, 200),
            PortalPreset("rrb_photo", "RRB Railway", "35×45 mm • 20-70 KB", 350, 450, 20, 70)
        )
        ExamImageToolType.SIGNATURE_RESIZER -> listOf(
            PortalPreset("ssc_sig", "SSC Signature", "4.0×2.0 cm • 10-20 KB", 472, 236, 10, 20, enableInkCleanup = true),
            PortalPreset("ibps_sig", "IBPS / Bank Sig", "140×60 px • 10-20 KB", 140, 60, 10, 20, enableInkCleanup = true),
            PortalPreset("upsc_sig", "UPSC Signature", "350×150 px • 20-100 KB", 350, 150, 20, 100, enableInkCleanup = true),
            PortalPreset("nta_sig", "NTA / NEET Sig", "4.0×2.0 cm • 4-30 KB", 400, 200, 4, 30, enableInkCleanup = true)
        )
        ExamImageToolType.THUMB_RESIZER -> listOf(
            PortalPreset("ibps_thumb", "IBPS / SBI Thumb", "240×240 px • 20-50 KB", 240, 240, 20, 50, enableInkCleanup = true),
            PortalPreset("nta_thumb", "NTA / JEE / NEET", "350×200 px • 10-200 KB", 350, 200, 10, 200, enableInkCleanup = true),
            PortalPreset("ssc_thumb", "State / SSC Form", "300×180 px • 10-50 KB", 300, 180, 10, 50, enableInkCleanup = true),
            PortalPreset("compact_thumb", "Compact Portal", "200×200 px • 10-30 KB", 200, 200, 10, 30, enableInkCleanup = true)
        )
        ExamImageToolType.PASSPORT_PHOTO_MAKER -> listOf(
            PortalPreset("in_passport", "India / UK / EU", "35×45 mm (300 DPI)", 413, 531, 20, 200),
            PortalPreset("us_visa", "US / Visa 2×2 in", "51×51 mm (300 DPI)", 600, 600, 20, 240),
            PortalPreset("stamp_size", "Stamp Size", "25×30 mm (300 DPI)", 295, 354, 15, 100),
            PortalPreset("pan_card", "PAN / ID Card", "25×35 mm (300 DPI)", 295, 413, 15, 100)
        )
    }
}

data class ExamImageConfig(
    val toolType: ExamImageToolType,
    val targetWidthPx: Int = toolType.defaultWidthPx,
    val targetHeightPx: Int = toolType.defaultHeightPx,
    val minKb: Int = toolType.defaultMinKb,
    val maxKb: Int = toolType.defaultMaxKb,
    val rotationDegrees: Int = 0,
    val centerCropToAspect: Boolean = true,
    val enhanceInkAndWhitenBg: Boolean = toolType == ExamImageToolType.SIGNATURE_RESIZER || toolType == ExamImageToolType.THUMB_RESIZER,
    val contrastBoost: Float = 1.0f,
    val addStudioBorder: Boolean = toolType == ExamImageToolType.PASSPORT_PHOTO_MAKER,
    val backgroundStyle: PassportBgStyle = PassportBgStyle.ORIGINAL,
    val captionName: String = "",
    val captionDate: String = "",
    val thumbSide: ThumbSide = ThumbSide.LEFT
)

data class ProcessedImageResult(
    val previewBitmap: android.graphics.Bitmap,
    val jpegBytes: ByteArray,
    val widthPx: Int,
    val heightPx: Int,
    val qualityUsed: Int
) {
    val sizeKb: Double get() = jpegBytes.size / 1024.0
}
