package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ExamImporter
import com.example.data.ExamTemplateExporter
import com.example.data.extractFirstUrlFromRawText
import com.example.data.validateAndCleanExamLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("CBT TSAMACO", appName)
  }

  @Test
  fun `word excel and json exported templates roundtrip via ExamImporter`() {
    val docxBytes = ExamTemplateExporter.buildWordDocxTemplateBytes()
    val docxBundle = ExamImporter.parseDocxBytes(docxBytes, "Template_Soal_TSAMACO.docx")
    assertEquals(2, docxBundle.questions.size)
    assertEquals(listOf("A"), docxBundle.questions[0].kunci)
    assertEquals(listOf("B"), docxBundle.questions[1].kunci)

    val xlsxBytes = ExamTemplateExporter.buildExcelXlsxTemplateBytes()
    val xlsxBundle = ExamImporter.parseXlsxBytes(xlsxBytes, "Template_Soal_TSAMACO.xlsx")
    assertEquals(2, xlsxBundle.questions.size)
    assertEquals(listOf("A"), xlsxBundle.questions[0].kunci)
    assertEquals(listOf("B"), xlsxBundle.questions[1].kunci)

    val jsonBytes = ExamTemplateExporter.buildJsonTemplateBytes()
    val jsonBundle = ExamImporter.parseSeedJson(jsonBytes.decodeToString(), "Template_Soal_TSAMACO.json")
    assertEquals(2, jsonBundle.questions.size)
    assertEquals("TSAMACO 2026", jsonBundle.suggestedUjian?.folder)
    assertEquals("ips", jsonBundle.suggestedUjian?.mapelId)
  }

  @Test
  fun `exam link extractor handles whatsapp messages bare domains and invalid input`() {
    val waMessage = "Silakan kerjakan soal UTS:\u200B https://docs.google.com/forms/d/e/1FAIpQLSe123/viewform?usp=sf_link). Selamat!"
    val waResult = validateAndCleanExamLink(waMessage)
    assertTrue(waResult.isValid)
    assertEquals("https://docs.google.com/forms/d/e/1FAIpQLSe123/viewform?usp=sf_link", waResult.normalizedUrl)
    assertEquals("Google Form", waResult.sourceLabel)
    assertEquals("docs.google.com", waResult.host)

    val bareResult = validateAndCleanExamLink("forms.gle/AbCd12345,")
    assertTrue(bareResult.isValid)
    assertEquals("https://forms.gle/AbCd12345", bareResult.normalizedUrl)
    assertEquals("Google Form", bareResult.sourceLabel)

    val sheetsResult = validateAndCleanExamLink("https://docs.google.com/spreadsheets/d/abc/edit")
    assertTrue(sheetsResult.isValid)
    assertEquals("Google Sheets", sheetsResult.sourceLabel)

    assertEquals("https://forms.gle/xyz", extractFirstUrlFromRawText("Link: https://forms.gle/xyz."))

    val invalidResult = validateAndCleanExamLink("ini bukan link soal")
    assertFalse(invalidResult.isValid)
  }
}
