package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.example.core.preferences.AppPreferences
import com.example.core.preferences.AppSettingsState
import com.example.core.storage.DocumentFileManager
import com.example.examanalyzer.ExamResponseParser
import com.example.examanalyzer.MarkingPreset
import com.example.examanalyzer.MarkingScheme
import com.example.examanalyzer.QuestionOutcome
import com.example.examtools.ExamImageConfig
import com.example.examtools.ExamImageProcessor
import com.example.examtools.ExamImageToolType
import com.example.examtools.PassportSheetLayout
import com.example.pdftools.PdfToolkitEngine
import com.example.scanner.DocumentQuad
import com.example.scanner.ImageAdjustments
import com.example.scanner.ImageProcessingEngine
import com.example.scanner.ScanFilterType
import com.example.security.KeystoreCryptoManager
import com.example.security.PinBiometricManager
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SfEditorFeatureTest {

    @Test
    fun appNameMatchesSfEditor() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("SF PDF Tools", context.getString(R.string.app_name))
    }

    @Test
    fun keystoreCryptoEncryptsAndDecryptsRoundTrip() {
        val crypto = KeystoreCryptoManager()
        val secretPayload = "SF PDF Tools Confidential Local PDF Bytes 12345".toByteArray(Charsets.UTF_8)
        val encrypted = crypto.encryptBytes(secretPayload)
        assertFalse(secretPayload.contentEquals(encrypted))
        val decrypted = crypto.decryptBytes(encrypted)
        assertArrayEquals(secretPayload, decrypted)
    }

    @Test
    fun pinManagerHashesAndVerifiesCorrectly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pinManager = PinBiometricManager(context)
        pinManager.savePin("2580")
        assertTrue(pinManager.hasPinConfigured())
        assertTrue(pinManager.verifyPin("2580"))
        assertFalse(pinManager.verifyPin("9999"))
        pinManager.clearPin()
        assertFalse(pinManager.hasPinConfigured())
    }

    @Test
    fun imageProcessingEngineProcessesFiltersAndIdCardLayout() = runTest {
        val sample = Bitmap.createBitmap(240, 320, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sample)
        canvas.drawColor(Color.DKGRAY)
        val paint = Paint().apply { color = Color.WHITE }
        canvas.drawRect(30f, 40f, 210f, 280f, paint)

        val quad = ImageProcessingEngine.detectDocumentQuad(sample)
        assertTrue(quad.topRight.x > quad.topLeft.x)
        assertTrue(quad.bottomLeft.y > quad.topLeft.y)

        val bw = ImageProcessingEngine.processDocumentBitmap(
            sample,
            DocumentQuad(),
            ImageAdjustments(filter = ScanFilterType.BLACK_AND_WHITE)
        )
        assertTrue(bw.width >= 64 && bw.height >= 64)

        val (left, right) = ImageProcessingEngine.splitBookSpread(sample)
        assertEquals(sample.width / 2, left.width)
        assertEquals(sample.width - sample.width / 2, right.width)

        val idSheet = ImageProcessingEngine.composeIdCardSheet(left, right)
        assertEquals(1240, idSheet.width)
        assertEquals(1754, idSheet.height)

        sample.recycle()
        bw.recycle()
        left.recycle()
        right.recycle()
        idSheet.recycle()
    }

    @Test
    fun pdfToolkitPageSpecParserWorks() {
        val parsed = PdfToolkitEngine.parsePageSpec("1, 3-5, 2", maxPage = 6)
        assertEquals(listOf(1, 3, 4, 5, 2), parsed)
    }

    @Test
    fun fileManagerSanitizesAndConfinesPaths() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fm = DocumentFileManager(context)
        val safeName = fm.sanitizeFileName("../etc/passwd??My*Doc")
        assertFalse(safeName.contains("/"))
        assertFalse(safeName.contains("*"))

        val created = fm.createUniqueFile(fm.documentsDir, "TestReport", "pdf")
        fm.verifyInsideBaseDir(created, fm.documentsDir)
        assertTrue(created.canonicalPath.startsWith(fm.documentsDir.canonicalPath + File.separator))
    }

    @Test
    fun examResponseParserParsesHtmlCbtSheetAndCalculatesScorecard() {
        val cbtHtml = """
            <html><body>
            <h3>Section : Quantitative Aptitude</h3>
            <table>
              <tr><td>Q.1</td><td>Question ID :</td><td>630680101</td></tr>
              <tr><td>Status :</td><td>Answered</td></tr>
              <tr><td>Chosen Option :</td><td>2</td></tr>
              <tr><td>Correct Option :</td><td>B</td></tr>
            </table>
            <table>
              <tr><td>Q.2</td><td>Question ID :</td><td>630680102</td></tr>
              <tr><td>Status :</td><td>Answered</td></tr>
              <tr><td>Chosen Option :</td><td>1</td></tr>
              <tr><td>Correct Option :</td><td>C</td></tr>
            </table>
            <h3>Section : General Awareness</h3>
            <table>
              <tr><td>Q.3</td><td>Question ID :</td><td>630680103</td></tr>
              <tr><td>Status :</td><td>Not Answered</td></tr>
              <tr><td>Chosen Option :</td><td>--</td></tr>
              <tr><td>Correct Option :</td><td>D</td></tr>
            </table>
            <table>
              <tr><td>Q.4</td><td>Question ID :</td><td>630680104</td></tr>
              <tr><td>Status :</td><td>Answered</td></tr>
              <tr><td>Chosen Option :</td><td>4</td></tr>
              <tr><td>Correct Option :</td><td>4</td></tr>
            </table>
            </body></html>
        """.trimIndent()

        val items = ExamResponseParser.parseResponseSheetText(cbtHtml)
        assertEquals(4, items.size)
        assertEquals(QuestionOutcome.CORRECT, items[0].outcome)
        assertEquals(QuestionOutcome.WRONG, items[1].outcome)
        assertEquals(QuestionOutcome.UNATTEMPTED, items[2].outcome)
        assertEquals(QuestionOutcome.CORRECT, items[3].outcome)
        assertEquals("Quantitative Aptitude", items[0].section)
        assertEquals("General Awareness", items[2].section)

        val scorecard = ExamResponseParser.calculateScorecard(
            examTitle = "SSC Tier 1 Mock",
            items = items,
            scheme = MarkingScheme(MarkingPreset.SSC_STANDARD)
        )
        assertEquals(4, scorecard.totalQuestions)
        assertEquals(3, scorecard.attempted)
        assertEquals(1, scorecard.unattempted)
        assertEquals(2, scorecard.correct)
        assertEquals(1, scorecard.wrong)
        assertEquals(4.0, scorecard.positiveTotal, 0.001)
        assertEquals(0.5, scorecard.negativeDeduction, 0.001)
        assertEquals(3.5, scorecard.netScore, 0.001)
        assertEquals(8.0, scorecard.maxPossibleScore, 0.001)
        assertEquals(2, scorecard.sections.size)
    }

    @Test
    fun examResponseParserMergesExternalAnswerKeyByQuestionNumberAndId() {
        val rawResponses = """
            Q1: 1
            Q2: B
            Q3: -
            Q4: 3
        """.trimIndent()
        val parsed = ExamResponseParser.parseResponseSheetText(rawResponses)
        assertEquals(4, parsed.size)
        assertEquals(QuestionOutcome.KEY_MISSING, parsed[0].outcome)
        assertEquals(QuestionOutcome.UNATTEMPTED, parsed[2].outcome)

        val keyMap = ExamResponseParser.parseAnswerKeyText("1: A, 2: C, 3: D, 4: C")
        val graded = ExamResponseParser.applyAnswerKey(parsed, keyMap)

        assertEquals(QuestionOutcome.CORRECT, graded[0].outcome) // 1 == A
        assertEquals(QuestionOutcome.WRONG, graded[1].outcome)   // B != C
        assertEquals(QuestionOutcome.UNATTEMPTED, graded[2].outcome)
        assertEquals(QuestionOutcome.CORRECT, graded[3].outcome) // 3 == C

        val jeeScore = ExamResponseParser.calculateScorecard(
            examTitle = "JEE Practice",
            items = graded,
            scheme = MarkingScheme(MarkingPreset.JEE_NEET)
        )
        assertEquals(7.0, jeeScore.netScore, 0.001) // 2*4 - 1*1 = 7
        assertEquals(16.0, jeeScore.maxPossibleScore, 0.001)
    }

    @Test
    fun examImageProcessorResizesCompressesAndGeneratesPassportPdfSheet() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(source)
        canvas.drawColor(Color.rgb(230, 232, 235))
        val paint = Paint().apply { color = Color.rgb(20, 40, 120) }
        canvas.drawCircle(300f, 340f, 160f, paint)

        val photoResult = ExamImageProcessor.processImage(
            source = source,
            config = ExamImageConfig(
                toolType = ExamImageToolType.PHOTO_RESIZER,
                targetWidthPx = 200,
                targetHeightPx = 230,
                maxKb = 25,
                captionName = "AARAV SHARMA",
                captionDate = "10-12-2026"
            )
        )
        assertEquals(200, photoResult.widthPx)
        assertEquals(230, photoResult.heightPx)
        assertTrue(photoResult.jpegBytes.size <= 25 * 1024)

        val sigResult = ExamImageProcessor.processImage(
            source = source,
            config = ExamImageConfig(
                toolType = ExamImageToolType.SIGNATURE_RESIZER,
                targetWidthPx = 240,
                targetHeightPx = 100,
                maxKb = 15,
                enhanceInkAndWhitenBg = true
            )
        )
        assertEquals(240, sigResult.widthPx)
        assertEquals(100, sigResult.heightPx)
        assertTrue(sigResult.jpegBytes.size <= 15 * 1024)

        val outPdf = File(context.cacheDir, "passport_sheet_test.pdf")
        ExamImageProcessor.generatePassportSheetPdf(
            photoBytes = photoResult.jpegBytes,
            layout = PassportSheetLayout.SHEET_4X6_6,
            outputFile = outPdf
        )
        assertTrue(outPdf.exists() && outPdf.length() > 500L)

        outPdf.delete()
        source.recycle()
        photoResult.previewBitmap.recycle()
        sigResult.previewBitmap.recycle()
    }

    @Test
    fun defaultThemeIsPremiumLavenderLightAndPersistsChanges() = runTest {
        assertEquals(ThemeMode.LIGHT, AppSettingsState().themeMode)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)
        assertEquals(ThemeMode.LIGHT, prefs.settingsFlow.first().themeMode)

        prefs.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, prefs.settingsFlow.first().themeMode)

        prefs.setThemeMode(ThemeMode.SYSTEM)
        assertEquals(ThemeMode.SYSTEM, prefs.settingsFlow.first().themeMode)

        prefs.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, prefs.settingsFlow.first().themeMode)
    }
}
