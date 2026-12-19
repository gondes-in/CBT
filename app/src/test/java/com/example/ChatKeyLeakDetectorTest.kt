package com.example.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatKeyLeakDetectorTest {

    @Test
    fun benignProctorMessagesAreAllowed() {
        val benign = listOf(
            "Waktu ujian tinggal 10 menit, silakan cek kembali jawaban Anda.",
            "Harap tetap fokus di layar ujian dan jangan membuka aplikasi lain.",
            "Peserta ruang 2 silakan lanjutkan pengerjaan.",
            "Sesi 1 kelas 9B harap tenang selama ujian berlangsung.",
            "Pastikan semua soal sudah terjawab sebelum menekan selesai.",
        )
        for (msg in benign) {
            val res = ChatKeyLeakDetector.analyze(msg)
            assertFalse("Expected benign message to pass: '$msg' (${res.reasons})", res.suspectedKeyLeak)
        }
    }

    @Test
    fun answerKeyPatternsAreDetected() {
        val leaks = listOf(
            "1.A 2.B 3.C",
            "No 5 jawabannya C",
            "nomor 12 pilih d",
            "kunci jawaban yang benar A",
            "A, C, B, D, A",
            "ABCD",
            "1a 2b 3c",
        )
        for (msg in leaks) {
            val res = ChatKeyLeakDetector.analyze(msg)
            assertTrue("Expected leak pattern to be flagged: '$msg'", res.suspectedKeyLeak)
        }
    }

    @Test
    fun exactKeyMatchFindsMatchingAnswers() {
        val keys = mapOf(
            "1" to listOf("C"),
            "2" to listOf("A"),
            "3" to listOf("B", "D"),
        )
        val hits = ChatKeyLeakDetector.matchAgainstAnswerKeys("No 1 C, 2.A, 3:E", keys)
        assertTrue(hits.any { it.contains("#1") && it.contains("C") })
        assertTrue(hits.any { it.contains("#2") && it.contains("A") })
        assertFalse(hits.any { it.contains("#3") })
    }
}
