package com.example

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ExamImporter
import com.example.data.GoogleFormFetcher
import com.example.data.StudentIdentity
import com.example.data.showViolationNotification
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GoogleFormFetcherRobolectricTest {

    @Test
    fun parsesPublicGoogleFormIntoNativeCbtQuestionsAndDetectsSignInWall() {
        val sampleHtml = """
            <html>
              <head><title>Ujian Bahasa Arab - Google Forms</title></head>
              <body>
                <form action="https://docs.google.com/forms/d/e/1FAIpQLSeDemo/formResponse">
                  <input type="hidden" name="fbzx" value="-9876543210" />
                  <input type="hidden" name="pageHistory" value="0" />
                </form>
                <script>
                  var FB_PUBLIC_LOAD_DATA_ = [null, [null, [
                    [101, "Nama Lengkap", null, 0, [[111111, null, 1]]],
                    [102, "Bacalah teks berikut", "Al-Qur'an diturunkan sebagai petunjuk.", 6],
                    [103, "Kitab suci umat Islam adalah...", null, 2, [[222222, [["Al-Qur'an"], ["Injil"], ["Taurat"], ["Zabur"]], 1]]],
                    [104, "Pilih dua rukun Islam", null, 4, [[333333, [["Syahadat"], ["Shalat"], ["Tidur"]], 0]]]
                  ], null, null, null, null, null, null, "Ujian PAI TSAMACO"], null, "Ujian PAI TSAMACO"];
                </script>
              </body>
            </html>
        """.trimIndent()

        val parsed = GoogleFormFetcher.parseFormOrJsonResponse(
            body = sampleHtml,
            resolvedUrl = "https://docs.google.com/forms/d/e/1FAIpQLSeDemo/viewform",
        )
        assertFalse(parsed.requiresSignIn)
        assertEquals("Ujian PAI TSAMACO", parsed.title)
        assertEquals("https://docs.google.com/forms/d/e/1FAIpQLSeDemo/formResponse", parsed.responseUrl)
        assertEquals("-9876543210", parsed.fbzx)
        assertEquals(2, parsed.questions.size)

        val q1 = parsed.questions[0]
        assertEquals("Bacalah teks berikut\nAl-Qur'an diturunkan sebagai petunjuk.", q1.wacana)
        assertFalse(q1.multi)
        assertEquals("Kitab suci umat Islam adalah...", q1.teks)
        assertEquals(4, q1.opsi.size)
        assertEquals("Al-Qur'an", q1.opsi[0].teks)

        val q2 = parsed.questions[1]
        assertTrue(q2.multi)
        assertEquals(3, q2.opsi.size)

        assertEquals(222222L, parsed.bindings[0].entryId)
        assertEquals("Injil", parsed.bindings[0].keyToOptionLabel["B"])

        val autoFill = GoogleFormFetcher.buildAutoFillTextEntries(
            parsed.textEntries,
            StudentIdentity(uid = "u1", nama = "Ahmad Fauzan", asalMadrasah = "MTs Amtsilati", mapelId = "pai", mapelNama = "PAI"),
        )
        assertEquals("Ahmad Fauzan", autoFill[111111L])

        val signInHtml = """<html><head><script>window.location="https://accounts.google.com/ServiceLogin";</script></head></html>"""
        val lockedParsed = GoogleFormFetcher.parseFormOrJsonResponse(
            body = signInHtml,
            resolvedUrl = "https://docs.google.com/forms/d/e/1FAIpQLSePrivate/viewform",
        )
        assertTrue(lockedParsed.requiresSignIn)
        assertTrue(lockedParsed.questions.isEmpty())
    }

    @Test
    fun violationNotificationPostsWhenPermittedAndSkipsSafelyWhenDenied() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = Shadows.shadowOf(nm)

        // When POST_NOTIFICATIONS is not granted, should skip gracefully without crashing
        showViolationNotification(app, "Peringatan", "Tes tanpa izin")
        assertTrue(shadowNm.allNotifications.isEmpty())

        // Once granted, should post high-priority notification with custom vector icon
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        showViolationNotification(app, "PERINGATAN PELANGGARAN UJIAN", "Peserta meninggalkan layar")
        assertEquals(1, shadowNm.allNotifications.size)
    }

    @Test
    @Config(sdk = [24])
    fun violationNotificationWorksOnAndroid7Api24() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = Shadows.shadowOf(nm)
        showViolationNotification(app, "PERINGATAN UJIAN", "Fokus berpindah")
        assertEquals(1, shadowNm.allNotifications.size)
    }

    @Test
    fun xlsxImportSkipsPhoneticRubyRunsInSharedStrings() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun putText(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            putText(
                "xl/workbook.xml",
                """<workbook xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Sheet1" sheetId="1" r:id="rId1"/></sheets></workbook>""",
            )
            putText(
                "xl/_rels/workbook.xml.rels",
                """<Relationships><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="/xl/worksheets/sheet1.xml"/></Relationships>""",
            )
            putText(
                "xl/sharedStrings.xml",
                """<sst><si><t>Soal</t></si><si><t>A</t></si><si><t>B</t></si><si><t>Kunci</t></si><si><t>Ibu Kota</t><rPh sb="0" eb="1"><t>RUBY</t></rPh></si><si><t>Jakarta</t></si><si><t>Bandung</t></si><si><t>A</t></si></sst>""",
            )
            putText(
                "xl/worksheets/sheet1.xml",
                """<worksheet><sheetData><row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c><c r="C1" t="s"><v>2</v></c><c r="D1" t="s"><v>3</v></c></row><row r="2"><c r="A2" t="s"><v>4</v></c><c r="B2" t="s"><v>5</v></c><c r="C2" t="s"><v>6</v></c><c r="D2" t="s"><v>7</v></c></row></sheetData></worksheet>""",
            )
        }
        val bundle = ExamImporter.parseXlsxBytes(baos.toByteArray(), "phonetic.xlsx")
        assertEquals(1, bundle.questions.size)
        assertEquals("Ibu Kota", bundle.questions[0].teks)
        assertEquals(listOf("A"), bundle.questions[0].kunci)
    }
}
