package com.example

import android.media.AudioAttributes
import android.media.AudioManager
import com.example.data.CbtAnalyticsEngine
import com.example.data.CbtScoringEngine
import com.example.data.ExamImporter
import com.example.data.ExamTemplateExporter
import com.example.data.MonitorRow
import com.example.data.PoinConfig
import com.example.data.SoalDoc
import com.example.data.UjianDoc
import com.example.data.deriveStudentUid
import com.example.data.isAllowedFormNavigationUrl
import com.example.data.matchesConfiguredSecret
import com.example.data.matchesLoginMapel
import com.example.data.normalizeExamFormUrl
import com.example.data.resolveAlertStreamTarget
import com.example.data.resolveExamFolderName
import com.example.data.sha256Hex
import com.example.data.validateExamKeysReadyForVerification
import com.example.data.validateStudentMadrasah
import com.example.data.CbtRepository
import com.example.data.GoogleFormFetcher
import com.example.data.StudentIdentity
import com.example.data.RenderedQuestion
import com.example.data.isAuthorizedCloudEmail
import com.example.data.extractFirstUrlFromRawText
import com.example.data.resolveResumeQuestionIndex
import com.example.data.validateAndCleanExamLink
import com.example.data.validateStudentName
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CbtLogicUnitTest {

    @Test
    fun teacherCodeMatchesBothPlaintextBuildConfigAndSha256() {
        val sampleCode = "KodePengawasDemo"
        assertTrue(matchesConfiguredSecret(sampleCode, sampleCode))
        assertTrue(matchesConfiguredSecret("  $sampleCode  ", sha256Hex(sampleCode)))
        assertFalse(matchesConfiguredSecret("kodepengawasdemo", sha256Hex(sampleCode)))
        assertFalse(matchesConfiguredSecret("SalahKode", sha256Hex(sampleCode)))
        assertTrue(matchesConfiguredSecret("Amtsilati17", BuildConfig.TEACHER_CODE_SHA256))
        assertFalse(matchesConfiguredSecret("", BuildConfig.TEACHER_CODE_SHA256))
        assertTrue(BuildConfig.TEACHER_CODE_SHA256.isNotBlank())
    }

    @Test
    fun emergencyPinMatchesBothPlaintextBuildConfigAndSha256() {
        val samplePin = "426351"
        assertTrue(matchesConfiguredSecret(samplePin, samplePin))
        assertTrue(matchesConfiguredSecret(samplePin, sha256Hex(samplePin)))
        assertTrue(matchesConfiguredSecret(samplePin, BuildConfig.EMERGENCY_CODE_SHA256))
        assertFalse(matchesConfiguredSecret("123456", sha256Hex(samplePin)))
        assertFalse(matchesConfiguredSecret("", BuildConfig.EMERGENCY_CODE_SHA256))
        assertTrue(BuildConfig.EMERGENCY_CODE_SHA256.isNotBlank())
    }

    @Test
    fun pembimbingAndAdminCredentialsMatchConfiguredSecrets() {
        assertTrue(matchesConfiguredSecret("Amtsilati27", BuildConfig.PEMBIMBING_CODE_SHA256))
        assertFalse(matchesConfiguredSecret("KodeLain", BuildConfig.PEMBIMBING_CODE_SHA256))
        assertFalse(matchesConfiguredSecret("", BuildConfig.PEMBIMBING_CODE_SHA256))

        assertTrue(matchesConfiguredSecret("pacegondes", BuildConfig.ADMIN_USER_SHA256))
        assertTrue(matchesConfiguredSecret("  pacegondes ", BuildConfig.ADMIN_USER_SHA256))
        assertFalse(matchesConfiguredSecret("Pacegondes", BuildConfig.ADMIN_USER_SHA256))
        assertTrue(matchesConfiguredSecret("12140041", BuildConfig.ADMIN_CODE_SHA256))
        assertFalse(matchesConfiguredSecret("00000000", BuildConfig.ADMIN_CODE_SHA256))
    }

    @Test
    fun scoringEngineCalculatesPoinAndPersenCorrectly() {
        val ids = listOf(1L, 2L, 3L, 4L)
        val keys = mapOf(
            "1" to listOf("A"),
            "2" to listOf("B"),
            "3" to listOf("C"),
            "4" to listOf("D"),
        )
        val answers = mapOf(
            "1" to "A", // +3
            "2" to "C", // -1
            // 3 empty     0
            "4" to "D", // +3
        )
        val poinSummary = CbtScoringEngine.hitungPoin(ids, keys, answers, PoinConfig(3L, -1L, 0L))
        assertEquals(5.0, poinSummary.nilai, 0.001)
        assertEquals(12.0, poinSummary.maks, 0.001)
        assertEquals(2, poinSummary.benar)
        assertEquals(1, poinSummary.salah)
        assertEquals(1, poinSummary.kosong)

        val persenSummary = CbtScoringEngine.hitungPersen(ids, keys, answers)
        assertEquals(50.0, persenSummary.nilai, 0.001)
    }

    @Test
    fun studentUidAndValidationWorkDeterministically() {
        assertNull(validateStudentName("Ahmad Fauzan"))
        assertTrue(validateStudentName("Al") != null)
        assertNull(validateStudentMadrasah("MTs Amtsilati Bangsri"))
        assertNotNull(validateStudentMadrasah("M"))
        assertEquals(
            deriveStudentUid("ke-nu-an", "Ahmad Fauzan", "MTs Amtsilati"),
            deriveStudentUid("ke-nu-an", "  ahmad   fauzan ", "  mts  amtsilati "),
        )
        assertNotEquals(
            deriveStudentUid("ke-nu-an", "Ahmad Fauzan", "MTs A"),
            deriveStudentUid("ke-nu-an", "Ahmad Fauzan", "MTs B"),
        )
    }

    @Test
    fun examKeyVerificationValidationEnforcesQuestionsAndKeys() {
        val exam = UjianDoc(id = "tsamaco-ke-nu-an", mapel = "Ke-NU-an", jumlahSoal = 2L)
        val questions = listOf(
            SoalDoc(docId = "0001", no = 1L, teks = "Q1", opsi = mapOf("A" to "1", "B" to "2")),
            SoalDoc(docId = "0002", no = 2L, teks = "Q2", opsi = mapOf("A" to "1", "B" to "2")),
        )
        // Missing question list fails
        assertNotNull(validateExamKeysReadyForVerification(exam, emptyList(), emptyMap()))
        // Missing key for Q2 fails
        assertNotNull(validateExamKeysReadyForVerification(exam, questions, mapOf("1" to listOf("A"))))
        // Invalid option letter fails
        assertNotNull(validateExamKeysReadyForVerification(exam, questions, mapOf("1" to listOf("A"), "2" to listOf("E"))))
        // Complete valid keys succeed
        assertNull(validateExamKeysReadyForVerification(exam, questions, mapOf("1" to listOf("A"), "2" to listOf("B"))))
        // External formUrl on standard mapel (agama/sains) is ready without bank questions
        val formOnAgama = exam.copy(bidang = "agama", jumlahSoal = 0L, formUrl = "https://docs.google.com/forms/d/e/demo/viewform")
        assertNull(validateExamKeysReadyForVerification(formOnAgama, emptyList(), emptyMap()))
    }

    @Test
    fun analyticsEngineComputesRankingMadrasahRecapAndItemAnalysis() {
        val ujian = UjianDoc(id = "ke-nu-an", judul = "Ke-NU-an", mapel = "Ke-NU-an", skema = "poin")
        val q1 = SoalDoc(docId = "0001", no = 1L, teks = "Pendiri NU?", opsi = mapOf("A" to "Hasyim", "B" to "Ahmad"))
        val q2 = SoalDoc(docId = "0002", no = 2L, teks = "Tahun 1926?", opsi = mapOf("A" to "Ya", "B" to "Bukan"))
        val keys = mapOf("1" to listOf("A"), "2" to listOf("A"))

        val rows = listOf(
            MonitorRow(
                uid = "u1",
                nama = "Zaid",
                asalMadrasah = "MTs Amtsilati",
                mapelLogin = "Ke-NU-an",
                mapel = "Ke-NU-an",
                status = "Selesai",
                isOnline = false,
                terjawab = 2,
                raguCount = 0,
                belumTerjawab = 0,
                total = 2,
                sisaDetik = null,
                tambahMenit = 0L,
                pelanggaran = 1L,
                darurat = 0L,
                mulaiMs = 100_000L,
                selesaiPadaMs = 400_000L, // 300s
                nilai = 6.0,
                maks = 6.0,
                persen = 100.0,
                benar = 2L,
                sebagian = 0L,
                salah = 0L,
                kosong = 0L,
                orderedIds = listOf(1L, 2L),
                jawaban = mapOf("1" to "A", "2" to "A"),
            ),
            MonitorRow(
                uid = "u2",
                nama = "Budi",
                asalMadrasah = "MTs Darul Ulum",
                mapelLogin = "Ke-NU-an",
                mapel = "Ke-NU-an",
                status = "Selesai",
                isOnline = false,
                terjawab = 2,
                raguCount = 0,
                belumTerjawab = 0,
                total = 2,
                sisaDetik = null,
                tambahMenit = 0L,
                pelanggaran = 0L, // tie-break wins over u1
                darurat = 0L,
                mulaiMs = 100_000L,
                selesaiPadaMs = 350_000L, // 250s
                nilai = 6.0,
                maks = 6.0,
                persen = 100.0,
                benar = 2L,
                sebagian = 0L,
                salah = 0L,
                kosong = 0L,
                orderedIds = listOf(1L, 2L),
                jawaban = mapOf("1" to "A", "2" to "A"),
            ),
            MonitorRow(
                uid = "u3",
                nama = "Hasan",
                asalMadrasah = "MTs Amtsilati",
                mapelLogin = "Ke-NU-an",
                mapel = "Ke-NU-an",
                status = "Selesai",
                isOnline = false,
                terjawab = 2,
                raguCount = 0,
                belumTerjawab = 0,
                total = 2,
                sisaDetik = null,
                tambahMenit = 0L,
                pelanggaran = 0L,
                darurat = 0L,
                mulaiMs = 100_000L,
                selesaiPadaMs = 500_000L,
                nilai = 2.0,
                maks = 6.0,
                persen = 33.3,
                benar = 1L,
                sebagian = 0L,
                salah = 1L,
                kosong = 0L,
                orderedIds = listOf(1L, 2L),
                jawaban = mapOf("1" to "A", "2" to "B"),
            ),
        )

        val ranking = CbtAnalyticsEngine.buildRankingRows(rows)
        assertEquals(3, ranking.size)
        assertEquals("Budi", ranking[0].row.nama)
        assertEquals("Juara 1", ranking[0].predikat)
        assertEquals("Zaid", ranking[1].row.nama)
        assertEquals("Juara 2", ranking[1].predikat)
        assertEquals("Hasan", ranking[2].row.nama)
        assertEquals("Juara 3", ranking[2].predikat)

        val madrasahRecap = CbtAnalyticsEngine.buildMadrasahRecap(rows, ranking)
        assertEquals(2, madrasahRecap.size)
        assertEquals("MTs Darul Ulum", madrasahRecap[0].asalMadrasah)
        assertEquals(6.0, madrasahRecap[0].rataNilai ?: 0.0, 0.01)
        assertEquals("MTs Amtsilati", madrasahRecap[1].asalMadrasah)
        assertEquals(4.0, madrasahRecap[1].rataNilai ?: 0.0, 0.01)
        assertEquals("Zaid", madrasahRecap[1].topStudentName)

        val analysis = CbtAnalyticsEngine.buildItemAnalysis(listOf(q1, q2), keys, rows)
        assertEquals(2, analysis.size)
        assertEquals(100.0, analysis[0].tingkatKesukaranPct, 0.01)
        assertEquals("Mudah", analysis[0].kategori)
        assertEquals(66.7, analysis[1].tingkatKesukaranPct, 0.1)
        assertEquals("Sedang", analysis[1].kategori)
        assertEquals(1, analysis[1].salahCount)

        val rankCsv = ExamImporter.buildRankingCsv(ujian, ranking)
        assertTrue(rankCsv.contains("Juara 1"))
        assertTrue(rankCsv.contains("MTs Darul Ulum"))

        val madrasahCsv = ExamImporter.buildMadrasahRecapCsv(ujian, madrasahRecap)
        assertTrue(madrasahCsv.contains("MTs Amtsilati"))

        val analysisCsv = ExamImporter.buildItemAnalysisCsv(ujian, analysis)
        assertTrue(analysisCsv.contains("Sedang"))
    }

    @Test
    fun excelCsvImportParsesCommaAndSemicolonFormats() {
        val defaultBundle = ExamImporter.parseCsvText(ExamImporter.EXCEL_CSV_TEMPLATE, "template.csv")
        assertEquals(2, defaultBundle.questions.size)
        assertEquals(listOf("A"), defaultBundle.questions[0].kunci)
        assertEquals("KH. Hasan Gipo", defaultBundle.questions[1].opsi["B"])

        val semicolonCsv = """
            No;Wacana;Soal;A;B;C;D;Kunci
            1;"Teks bacaan";Siapakah pendiri NU?;KH. Hasyim Asy'ari;KH. Wahab;KH. Bisri;KH. Ahmad;"A, B"
        """.trimIndent()
        val semiBundle = ExamImporter.parseCsvText(semicolonCsv, "indo_excel.csv")
        assertEquals(1, semiBundle.questions.size)
        assertEquals("Teks bacaan", semiBundle.questions.first().wacanaText)
        assertEquals(listOf("A", "B"), semiBundle.questions.first().kunci)
        assertEquals(4, semiBundle.questions.first().opsi.size)
    }

    @Test
    fun detailedMonitorCsvExportIncludesFullTelemetry() {
        val ujian = UjianDoc(id = "ke-nu-an", judul = "Ke-NU-an", mapel = "Ke-NU-an", skema = "poin")
        val row = MonitorRow(
            uid = "u1",
            nama = "Siti Aminah",
            asalMadrasah = "MTs Amtsilati",
            mapelLogin = "Ke-NU-an",
            mapel = "Ke-NU-an",
            status = "Selesai",
            isOnline = false,
            terjawab = 8,
            raguCount = 1,
            belumTerjawab = 2,
            total = 10,
            sisaDetik = null,
            tambahMenit = 5L,
            pelanggaran = 2L,
            darurat = 1L,
            nilai = 22.0,
            maks = 30.0,
            persen = 73.3,
            benar = 8L,
            sebagian = 0L,
            salah = 2L,
            kosong = 0L,
        )
        val csv = ExamImporter.buildCsvScoreReport(ujian, listOf(row))
        assertTrue(csv.contains("Asal Madrasah"))
        assertTrue(csv.contains("MTs Amtsilati"))
        assertTrue(csv.contains(",8,1,2,10,8,0,2,2,1,5,22.0,30.0,73.3"))
    }

    @Test
    fun cloudUnavailableRepositoryDoesNotCrash() = runBlocking {
        val repo = CbtRepository(db = null, auth = null)
        assertFalse(repo.isCloudAvailable)
        assertNull(repo.currentAuthUser)
        assertNull(repo.authStateFlow().first())
        assertTrue(repo.observeActiveExams().first().isEmpty())
        val res = repo.prepareTwelveMapel()
        assertTrue(res.isFailure)
    }

    @Test
    fun alertStreamFallbackSelectsAudibleStream() {
        val alarmTarget = resolveAlertStreamTarget(alarmVol = 5, musicVol = 10, notifVol = 5)
        assertEquals(AudioManager.STREAM_ALARM, alarmTarget.streamType)
        assertEquals(AudioAttributes.USAGE_ALARM, alarmTarget.usage)

        val mediaFallback = resolveAlertStreamTarget(alarmVol = 0, musicVol = 8, notifVol = 4)
        assertEquals(AudioManager.STREAM_MUSIC, mediaFallback.streamType)
        assertEquals(AudioAttributes.USAGE_MEDIA, mediaFallback.usage)

        val notifFallback = resolveAlertStreamTarget(alarmVol = 0, musicVol = 0, notifVol = 3)
        assertEquals(AudioManager.STREAM_NOTIFICATION, notifFallback.streamType)
        assertEquals(AudioAttributes.USAGE_NOTIFICATION, notifFallback.usage)
    }

    @Test
    fun lockedGoogleFormUrlPolicyAllowsFormAndBlocksCheatingSites() {
        val raw = "docs.google.com/forms/d/e/1FAIpQLSeExample/viewform"
        val normalized = normalizeExamFormUrl(raw)
        assertEquals("https://$raw", normalized)

        assertTrue(isAllowedFormNavigationUrl(normalized, normalized))
        assertTrue(isAllowedFormNavigationUrl("https://docs.google.com/forms/u/0/d/e/1FAIpQLSeExample/formResponse", normalized))
        assertTrue(isAllowedFormNavigationUrl("https://accounts.google.com/ServiceLogin", normalized))
        assertFalse(isAllowedFormNavigationUrl("https://www.google.com/search?q=jawaban", normalized))
        assertFalse(isAllowedFormNavigationUrl("https://chatgpt.com/", normalized))
        assertFalse(isAllowedFormNavigationUrl("intent://scan/#Intent;end", normalized))
    }

    @Test
    fun googleFormExtractorAndAutoFillWorkWithoutAndroidJson() {
        val sampleHtml = """
            <script>
              var FB_PUBLIC_LOAD_DATA_ = [null, [null, [[101, "Nama", null, 0, [[111, null, 1]]]], null], "Judul"];
            </script>
        """.trimIndent()
        val extracted = GoogleFormFetcher.extractFbPublicLoadDataJson(sampleHtml)
        assertNotNull(extracted)
        assertTrue(extracted!!.startsWith("[null"))
        assertTrue(extracted.endsWith("\"Judul\"]"))

        val autoFill = GoogleFormFetcher.buildAutoFillTextEntries(
            listOf(
                com.example.data.GoogleFormTextEntryMeta(111L, "Nama Lengkap", true),
                com.example.data.GoogleFormTextEntryMeta(112L, "Asal Madrasah", true),
            ),
            StudentIdentity(uid = "u1", nama = "Ahmad Fauzan", asalMadrasah = "MTs Amtsilati", mapelId = "pai", mapelNama = "PAI"),
        )
        assertEquals("Ahmad Fauzan", autoFill[111L])
        assertEquals("MTs Amtsilati", autoFill[112L])
    }

    @Test
    fun googleSheetsUrlResolverAndCsvParserWork() {
        assertEquals(
            "https://docs.google.com/spreadsheets/d/1AbCdEfGhIjK/export?format=csv&gid=456",
            GoogleFormFetcher.resolveGoogleSheetExportUrl(
                "https://docs.google.com/spreadsheets/d/1AbCdEfGhIjK/edit?usp=sharing&gid=456#gid=456"
            ),
        )
        assertEquals(
            "https://docs.google.com/spreadsheets/d/e/2PACX-1vDemo/pub?output=csv&single=true&gid=0",
            GoogleFormFetcher.resolveGoogleSheetExportUrl(
                "https://docs.google.com/spreadsheets/d/e/2PACX-1vDemo/pubhtml?gid=0&single=true"
            ),
        )
        assertNull(GoogleFormFetcher.resolveGoogleSheetExportUrl("https://docs.google.com/forms/d/e/1FAIpQLSe/viewform"))

        val sheetCsv = """
            No,Wacana,Soal,A,B,C,D,Kunci
            1,"Sejarah NU",Tahun berapakah NU didirikan?,1924,1925,1926,1927,C
            2,,Siapakah muassis NU?,KH. Hasyim Asy'ari,KH. Ahmad Dahlan,KH. Wahab Hasbullah,KH. Bisri Syansuri,A
        """.trimIndent()
        val parsed = GoogleFormFetcher.parseGoogleSheetCsv(sheetCsv)
        assertEquals(2, parsed.questions.size)
        assertEquals("Sejarah NU", parsed.questions[0].wacana)
        assertEquals("Tahun berapakah NU didirikan?", parsed.questions[0].teks)
        assertEquals(listOf("C"), parsed.importedItems[0].kunci)
        assertEquals("KH. Hasyim Asy'ari", parsed.questions[1].opsi[0].teks)

        // 5-column fallback without Kunci column
        val fiveColCsv = """
            Soal,A,B,C,D
            Ibukota Jawa Tengah adalah?,Semarang,Surabaya,Bandung,Yogyakarta
        """.trimIndent()
        val fiveColParsed = GoogleFormFetcher.parseGoogleSheetCsv(fiveColCsv)
        assertEquals(1, fiveColParsed.questions.size)
        assertEquals("Semarang", fiveColParsed.questions[0].opsi[0].teks)
    }

    @Test
    fun googleDocsUrlResolverAndParserWork() {
        assertEquals(
            listOf(
                "https://docs.google.com/document/d/1DocIdSample/export?format=docx",
                "https://docs.google.com/document/d/1DocIdSample/export?format=txt",
            ),
            GoogleFormFetcher.resolveGoogleDocExportUrls("https://docs.google.com/document/d/1DocIdSample/edit?usp=sharing"),
        )
        assertEquals(
            listOf("https://docs.google.com/document/d/e/2PACX-DocPub/pub"),
            GoogleFormFetcher.resolveGoogleDocExportUrls("https://docs.google.com/document/d/e/2PACX-DocPub/pub"),
        )

        val publishedHtml = """
            <html>
              <head><title>Soal Fiqih - Google Docs</title></head>
              <body>
                <div id="contents">
                  <p>[SOAL] 1. Hukum shalat fardhu bagi muslim mukallaf adalah...</p>
                  <p>[A] Wajib 'ain</p>
                  <p>[B] Sunnah muakkad</p>
                  <p>[C] Mubah</p>
                  <p>[D] Makruh</p>
                  <p>[KUNCI] A</p>
                </div>
              </body>
            </html>
        """.trimIndent()
        val parsed = GoogleFormFetcher.parseGoogleDocTextOrHtml(publishedHtml)
        assertEquals(1, parsed.questions.size)
        assertTrue(parsed.questions[0].teks.contains("Hukum shalat fardhu"))
        assertEquals("Wajib 'ain", parsed.questions[0].opsi[0].teks)
        assertEquals(listOf("A"), parsed.importedItems[0].kunci)
    }

    @Test
    fun handlesMultiAccountUrlsEditFormLinksReversedInputsAndNumberedWacana() {
        assertEquals(
            "https://docs.google.com/spreadsheets/d/1SheetMulti/export?format=csv&gid=12",
            GoogleFormFetcher.resolveGoogleSheetExportUrl(
                "https://docs.google.com/spreadsheets/u/0/d/1SheetMulti/edit?gid=12#gid=12"
            ),
        )
        assertEquals(
            listOf(
                "https://docs.google.com/document/d/1DocMulti/export?format=docx",
                "https://docs.google.com/document/d/1DocMulti/export?format=txt",
            ),
            GoogleFormFetcher.resolveGoogleDocExportUrls("https://docs.google.com/document/u/1/d/1DocMulti/edit"),
        )
        assertEquals(
            "https://docs.google.com/forms/d/1FormIdSample/viewform?usp=sf_link",
            GoogleFormFetcher.normalizeGoogleFormEditUrl(
                "https://docs.google.com/forms/d/1FormIdSample/edit?usp=sf_link"
            ),
        )
        val reversedHtml = """<input value="token-777" type="hidden" name="fbzx">"""
        assertEquals("token-777", GoogleFormFetcher.extractHiddenInput(reversedHtml, "fbzx"))

        val numberedWithWacana = """
            [WACANA]
            Bacalah paragraf singkat ini sebelum menjawab.
            [/WACANA]
            1. Apa topik utama bacaan di atas?
            A. Pilihan satu
            B. Pilihan dua
            C. Pilihan tiga
            D. Pilihan empat
            Kunci: B
        """.trimIndent()
        val bundle = ExamImporter.parsePlainTextQuestions(numberedWithWacana)
        assertEquals(1, bundle.questions.size)
        assertEquals("Bacalah paragraf singkat ini sebelum menjawab.", bundle.questions[0].wacanaText)
        assertEquals(listOf("B"), bundle.questions[0].kunci)
    }

    @Test
    fun `isEmulatorBuild detects emulator and cuttlefish while keeping physical devices protected`() {
        assertTrue(
            com.example.ui.screens.isEmulatorBuild(
                fingerprint = "google/sdk_gphone64_x86_64/emu64xa:15/AP31/123:userdebug/dev-keys",
                model = "sdk_gphone64_x86_64",
                manufacturer = "Google",
                brand = "google",
                device = "emu64xa",
                product = "sdk_gphone64_x86_64",
                hardware = "ranchu",
                board = "goldfish_x86_64",
            )
        )
        assertTrue(
            com.example.ui.screens.isEmulatorBuild(
                fingerprint = "google/aosp_cf_x86_64_phone/vsoc_x86_64:14/test/1:userdebug/test-keys",
                model = "Cuttlefish x86_64 phone",
                manufacturer = "Google",
                brand = "google",
                device = "vsoc_x86_64",
                product = "aosp_cf_x86_64_phone",
                hardware = "cutf_cvm",
                board = "cutf_cvm",
            )
        )
        assertTrue(
            com.example.ui.screens.isEmulatorBuild(
                fingerprint = "generic/redroid_x86_64/redroid_x86_64:14/test/1:userdebug/test-keys",
                model = "redroid",
                manufacturer = "unknown",
                brand = "generic",
                device = "redroid_x86_64",
                product = "redroid_x86_64",
                hardware = "virtio",
                board = "unknown",
            )
        )
        assertFalse(
            com.example.ui.screens.isEmulatorBuild(
                fingerprint = "samsung/a54xnsxx/a54x:14/UP1A.231005.007/A546EXXU5BWL2:user/release-keys",
                model = "SM-A546E",
                manufacturer = "samsung",
                brand = "samsung",
                device = "a54x",
                product = "a54xnsxx",
                hardware = "s5e8835",
                board = "s5e8835",
            )
        )
    }

    @Test
    fun `authorizedCloudEmailAndResumeQuestionIndexBehaveCorrectly`() {
        assertTrue(isAuthorizedCloudEmail("mtstsamaco@gmail.com"))
        assertTrue(isAuthorizedCloudEmail("  MTSTSAMACO@GMAIL.COM "))
        assertFalse(isAuthorizedCloudEmail("mtsstamaco@gmail.com"))
        assertFalse(isAuthorizedCloudEmail("kelasdokumen7@gmail.com"))
        assertFalse(isAuthorizedCloudEmail("siswa@gmail.com"))
        assertFalse(isAuthorizedCloudEmail(null))

        val questions = listOf(
            RenderedQuestion(no = 1L, wacana = "", multi = false, teks = "Q1", opsi = emptyList()),
            RenderedQuestion(no = 2L, wacana = "", multi = false, teks = "Q2", opsi = emptyList()),
            RenderedQuestion(no = 3L, wacana = "", multi = false, teks = "Q3", opsi = emptyList()),
        )
        // Fresh attempt starts at index 0
        assertEquals(0, resolveResumeQuestionIndex(questions, emptyMap()))
        // Answered Q1 -> jumps to index 1 (Q2)
        assertEquals(1, resolveResumeQuestionIndex(questions, mapOf("1" to "A")))
        // Answered Q1 and Q3 -> jumps to index 1 (first unanswered Q2)
        assertEquals(1, resolveResumeQuestionIndex(questions, mapOf("1" to "A", "3" to "B")))
        // Answered all -> defaults safely to 0
        assertEquals(0, resolveResumeQuestionIndex(questions, mapOf("1" to "A", "2" to "B", "3" to "C")))
    }

    @Test
    fun `resolveExamFolderName and matchesLoginMapel filter and group student exams strictly`() {
        val ips2026 = UjianDoc(id = "ips-tsamaco-2026", judul = "IPS TSAMACO 2026", mapel = "IPS", mapelId = "ips", bidang = "sains")
        val ipsTryout1 = UjianDoc(id = "ips-to1", judul = "IPS Tryout 1", mapel = "IPS", mapelId = "ips", bidang = "sains")
        val ipsMaarif = UjianDoc(id = "ips-maarif", judul = "IPS LP. Ma'arif", mapel = "IPS", mapelId = "ips", bidang = "sains")
        val ipsExplicit = UjianDoc(id = "tsamaco-ips", judul = "Paket IPS", mapel = "IPS", mapelId = "ips", folder = "TSAMACO 2023")
        val mathExam = UjianDoc(id = "tsamaco-matematika", judul = "Matematika TSAMACO 2026", mapel = "Matematika", mapelId = "matematika", bidang = "sains")
        val linkExam = UjianDoc(id = "form", judul = "Soal Link Matematika", mapel = "Lainnya / Soal Link", mapelId = "form", bidang = "form", sumber = "form")

        assertEquals("TSAMACO 2026", resolveExamFolderName(ips2026))
        assertEquals("Tryout 1", resolveExamFolderName(ipsTryout1))
        assertEquals("LP. Ma'arif", resolveExamFolderName(ipsMaarif))
        assertEquals("TSAMACO 2023", resolveExamFolderName(ipsExplicit))
        assertEquals("Soal Link", resolveExamFolderName(linkExam))

        assertTrue(matchesLoginMapel(ips2026, "ips"))
        assertTrue(matchesLoginMapel(ipsTryout1, "ips"))
        assertTrue(matchesLoginMapel(ipsMaarif, "ips"))
        assertTrue(matchesLoginMapel(ipsExplicit, "ips"))
        assertFalse(matchesLoginMapel(mathExam, "ips"))
        assertFalse(matchesLoginMapel(linkExam, "ips"))

        assertTrue(matchesLoginMapel(linkExam, "form"))
        assertFalse(matchesLoginMapel(ips2026, "form"))
    }

    @Test
    fun `examTemplateExporter builds valid csv template that roundtrips via ExamImporter`() {
        val csvBytes = ExamTemplateExporter.buildCsvTemplateBytes()
        val csvBundle = ExamImporter.parseCsvText(csvBytes.decodeToString(), "Template_Soal_TSAMACO.csv")
        assertEquals(2, csvBundle.questions.size)
        assertEquals(listOf("A"), csvBundle.questions[0].kunci)
        assertEquals(listOf("B"), csvBundle.questions[1].kunci)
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

    @Test
    fun `alert volume 95 percent greeting and passcode hashing work correctly`() {
        assertEquals(14, com.example.data.computeBoostedAlertVolume(15, 0.95f))
        assertEquals(10, com.example.data.computeBoostedAlertVolume(10, 0.95f))
        assertEquals(95, com.example.data.computeBoostedAlertVolume(100, 0.95f))
        assertEquals(1, com.example.data.computeBoostedAlertVolume(1, 0.95f))

        assertEquals("Halo, Selamat Pagi", com.example.data.greetingForHour(7).greeting)
        assertFalse(com.example.data.greetingForHour(7).isNight)
        assertEquals("Halo, Selamat Siang", com.example.data.greetingForHour(13).greeting)
        assertEquals("Halo, Selamat Sore", com.example.data.greetingForHour(16).greeting)
        assertTrue(com.example.data.greetingForHour(21).isNight)

        val hash = com.example.data.hashSecurityPasscode("Ujian2026", "entry_app")
        assertTrue(hash.isNotBlank())
        assertTrue(com.example.data.verifySecurityPasscode("Ujian2026", hash, "entry_app"))
        assertFalse(com.example.data.verifySecurityPasscode("Salah123", hash, "entry_app"))
        assertFalse(com.example.data.verifySecurityPasscode("Ujian2026", hash, "exit_app"))
        assertTrue(com.example.data.verifySecurityPasscode("", "", "entry_app"))
    }

    @Test
    fun `google drive links form variants and json array parse cleanly`() {
        assertEquals(
            "https://drive.google.com/uc?export=download&id=1AbCdEfGhIj",
            GoogleFormFetcher.resolveGoogleDriveDownloadUrl("https://drive.google.com/file/d/1AbCdEfGhIj/view?usp=sharing"),
        )
        assertEquals(
            "https://drive.google.com/uc?export=download&id=9XyZ123",
            GoogleFormFetcher.resolveGoogleDriveDownloadUrl("https://drive.google.com/open?id=9XyZ123"),
        )
        assertNull(
            GoogleFormFetcher.resolveGoogleDriveDownloadUrl("https://drive.google.com/drive/folders/1FolderId"),
        )
        assertTrue(
            GoogleFormFetcher.isGoogleDriveFolderUrl("https://drive.google.com/drive/folders/1FolderId"),
        )

        assertEquals(
            "https://docs.google.com/forms/d/e/1FAIpQLSabc/viewform?usp=sf_link",
            GoogleFormFetcher.normalizeGoogleFormEditUrl("https://docs.google.com/forms/d/e/1FAIpQLSabc/preview?usp=sf_link"),
        )
        assertEquals(
            "https://docs.google.com/forms/d/1FormId/viewform",
            GoogleFormFetcher.normalizeGoogleFormEditUrl("https://docs.google.com/forms/d/1FormId/edit"),
        )
        assertEquals(
            "https://docs.google.com/forms/d/1FormId/viewform",
            GoogleFormFetcher.normalizeGoogleFormEditUrl("https://docs.google.com/forms/d/1FormId/prefill"),
        )
        assertEquals(
            "https://drive.google.com/uc?export=download&id=777abc",
            GoogleFormFetcher.resolveGoogleDriveDownloadUrl("https://drive.usercontent.google.com/download?id=777abc&export=download"),
        )
        assertNull(
            GoogleFormFetcher.resolveGoogleDriveDownloadUrl("https://docs.google.com/forms/d/1FormId/viewform"),
        )
    }

    @Test
    fun `pdf text extractor parses flatedecode pdf with inline options into native questions`() {
        val pdfContentStream = """
            BT
            /F1 12 Tf
            72 720 Td
            (Soal No. 1: Ibu kota Indonesia adalah...) Tj
            0 -18 Td
            [(A. Jakarta) -300 (B. Bandung) -300 (C. Surabaya) -300 (D. Medan)] TJ
            0 -18 Td
            (Kunci: A) Tj
            0 -24 Td
            (2. Tahun berdirinya NU adalah...) Tj
            0 -18 Td
            ((A) 1924 (B) 1925 (C) 1926 (D) 1927) Tj
            0 -18 Td
            (Jawaban: C) Tj
            ET
        """.trimIndent().toByteArray(Charsets.ISO_8859_1)

        val baos = java.io.ByteArrayOutputStream()
        java.util.zip.DeflaterOutputStream(baos).use { it.write(pdfContentStream) }
        val compressed = baos.toByteArray()

        val pdfOut = java.io.ByteArrayOutputStream()
        pdfOut.write("%PDF-1.4\n1 0 obj\n<< /Length ${compressed.size} /Filter /FlateDecode >>\nstream\n".toByteArray(Charsets.ISO_8859_1))
        pdfOut.write(compressed)
        pdfOut.write("\nendstream\nendobj\n%%EOF".toByteArray(Charsets.ISO_8859_1))
        val pdfBytes = pdfOut.toByteArray()

        assertTrue(com.example.data.PdfTextExtractor.isPdfBytes(pdfBytes))
        val extracted = com.example.data.PdfTextExtractor.extractText(pdfBytes)
        assertTrue(com.example.data.PdfTextExtractor.hasReadableText(extracted))

        val bundle = ExamImporter.parsePlainTextQuestions(extracted, title = "Soal PDF")
        assertEquals(2, bundle.questions.size)
        assertTrue(bundle.questions[0].teks.contains("Ibu kota Indonesia"))
        assertEquals("Jakarta", bundle.questions[0].opsi["A"])
        assertEquals("Medan", bundle.questions[0].opsi["D"])
        assertEquals(listOf("A"), bundle.questions[0].kunci)
        assertEquals("1926", bundle.questions[1].opsi["C"])
        assertEquals(listOf("C"), bundle.questions[1].kunci)
    }

    @Test
    fun `google sheets with title rows custom headers and xlsx fallback parse cleanly`() {
        val urls = GoogleFormFetcher.resolveGoogleSheetExportUrls(
            "https://docs.google.com/spreadsheets/d/1SheetDemo/edit?usp=sharing"
        )
        assertEquals(2, urls.size)
        assertTrue(urls[0].contains("/export?format=csv"))
        assertTrue(urls[1].contains("/export?format=xlsx"))

        val sheetWithTitle = """
            BANK SOAL UTS TSAMACO 2026,,,,,,,
            Mata Pelajaran: Ke-NU-an,,,,,,,
            No.,Teks Bacaan,Butir Soal,Pilihan A,Pilihan B,Pilihan C,Pilihan D,Kunci Jawaban (A-D)
            1,Sejarah Singkat,Siapa pendiri NU?,KH. Hasyim Asy'ari,KH. Wahab,KH. Bisri,KH. Ahmad,A
        """.trimIndent()
        val parsed = GoogleFormFetcher.parseGoogleSheetCsv(sheetWithTitle)
        assertEquals(1, parsed.questions.size)
        assertEquals("Sejarah Singkat", parsed.questions[0].wacana)
        assertEquals("Siapa pendiri NU?", parsed.questions[0].teks)
        assertEquals("KH. Hasyim Asy'ari", parsed.questions[0].opsi[0].teks)
        assertEquals(listOf("A"), parsed.importedItems[0].kunci)

        val tsvSheet = "No\tSoal\tA\tB\tC\tD\tKunci\n1\tRukun Islam berjumlah?\t3\t4\t5\t6\tC"
        val tsvParsed = ExamImporter.parseCsvText(tsvSheet, "soal.tsv")
        assertEquals(1, tsvParsed.questions.size)
        assertEquals(listOf("C"), tsvParsed.questions[0].kunci)
    }

    @Test
    fun `link and qr url matcher binds to existing Admin cloud exams cleanly`() {
        val adminForm = UjianDoc(
            id = "tsamaco-matematika",
            judul = "Matematika Link",
            mapel = "Matematika",
            mapelId = "matematika",
            bidang = "sains",
            sumber = "form",
            aktif = true,
            formUrl = "https://docs.google.com/forms/d/e/1FAIpQLScDemo/viewform?usp=sf_link",
        )
        val stubForm = UjianDoc(
            id = "link-0123456789",
            judul = "Google Form",
            mapel = "Soal Link",
            mapelId = "form",
            bidang = "form",
            sumber = "form",
            aktif = true,
            formUrl = "https://docs.google.com/forms/d/e/1FAIpQLScDemo/viewform",
        )
        val sheetExam = UjianDoc(
            id = "form-ke-nu-an-01",
            judul = "Ke-NU-an Sheets",
            mapel = "Link",
            mapelId = "form",
            bidang = "form",
            sumber = "form",
            aktif = true,
            formUrl = "https://docs.google.com/spreadsheets/d/1SheetDemo/edit?usp=sharing",
        )

        assertTrue(com.example.data.areEquivalentExamUrls(adminForm.formUrl, stubForm.formUrl))
        assertTrue(
            com.example.data.areEquivalentExamUrls(
                "https://docs.google.com/spreadsheets/u/1/d/1SheetDemo/edit#gid=0",
                sheetExam.formUrl,
            )
        )
        assertFalse(
            com.example.data.areEquivalentExamUrls(
                "https://docs.google.com/forms/d/e/1FAIpQLScOther/viewform",
                adminForm.formUrl,
            )
        )

        // Prefers explicit Admin exam over stub if both have the same URL
        val matched = com.example.data.findMatchingExamByUrl(
            listOf(stubForm, adminForm, sheetExam),
            "https://docs.google.com/forms/d/e/1FAIpQLScDemo/viewform?usp=header",
        )
        assertEquals("tsamaco-matematika", matched?.id)
        assertEquals(
            "form-ke-nu-an-01",
            com.example.data.findMatchingExamByUrl(
                listOf(stubForm, adminForm, sheetExam),
                "https://docs.google.com/spreadsheets/d/1SheetDemo/export?format=csv",
            )?.id,
        )
        assertTrue(com.example.data.isLinkOrQrStubId("link-abcdef1234"))
        assertTrue(com.example.data.isLinkOrQrStubId("qr-1234567890"))
        assertFalse(com.example.data.isLinkOrQrStubId("tsamaco-matematika"))
    }

    @Test
    fun `scoring engine deduplicates keys and answers and aligns with item analysis`() {
        val ids = listOf(1L, 2L, 3L, 4L)
        val keys = mapOf(
            "1" to listOf("A", "A", ""), // duplicate + blank key should behave like single key ["A"]
            "2" to listOf("B", "C", "D"), // 3-option multi-select
            "3" to listOf("A"),
            "4" to emptyList(), // unkeyed question must be excluded from denominator & breakdown
        )
        val answers = mapOf(
            "1" to "A,A", // duplicate answer must count once as Benar
            "2" to "B,C,E", // 2 right - 1 wrong = 1/3 -> Sebagian in both engines
            "3" to "", // Kosong
            "4" to "D", // Unkeyed -> ignored
        )

        val persen = CbtScoringEngine.hitungPersen(ids, keys, answers)
        assertEquals(1, persen.benar)
        assertEquals(1, persen.sebagian)
        assertEquals(0, persen.salah)
        assertEquals(1, persen.kosong)
        assertEquals(44.44, persen.nilai, 0.01) // ((1 + 1/3 + 0) / 3) * 100

        val poin = CbtScoringEngine.hitungPoin(ids, keys, answers, PoinConfig(benar = 4, salah = -1, kosong = 0))
        assertEquals(1, poin.benar)
        assertEquals(1, poin.salah) // Q2 exact match failed
        assertEquals(1, poin.kosong) // Q3 blank
        assertEquals(3.0, poin.nilai, 0.01) // 4 + (-1) + 0
        assertEquals(12.0, poin.maks, 0.01) // 3 gradable * 4
        assertEquals(25.0, poin.persen, 0.01)

        val questions = ids.map { no -> SoalDoc(docId = "q$no", no = no, teks = "Soal $no", opsi = mapOf("A" to "A", "B" to "B", "C" to "C", "D" to "D", "E" to "E")) }
        val row = MonitorRow(
            uid = "s_1",
            nama = "Peserta Uji",
            asalMadrasah = "MTs Uji",
            mapelLogin = "IPA",
            mapel = "IPA",
            status = "Selesai",
            isOnline = false,
            terjawab = 3,
            total = 4,
            raguCount = 0,
            belumTerjawab = 1,
            sisaDetik = 0L,
            tambahMenit = 0L,
            pelanggaran = 0L,
            darurat = 0L,
            deviceId = null,
            mulaiMs = null,
            selesaiPadaMs = null,
            lastSeenMs = 0L,
            nilai = 44.44,
            maks = 100.0,
            persen = 44.44,
            orderedIds = ids,
            jawaban = answers,
        )
        val analysis = CbtAnalyticsEngine.buildItemAnalysis(questions, keys, listOf(row))
        assertEquals(1, analysis[0].benarCount)
        assertEquals(1, analysis[1].sebagianCount)
        assertEquals(1, analysis[2].kosongCount)
    }
}



