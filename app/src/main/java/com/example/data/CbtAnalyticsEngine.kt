package com.example.data

import kotlin.math.roundToLong

data class RankingRow(
    val rank: Int,
    val predikat: String,
    val row: MonitorRow,
    val durasiDetik: Long?,
)

data class MadrasahRecapRow(
    val asalMadrasah: String,
    val totalPeserta: Int,
    val selesaiCount: Int,
    val rataNilai: Double?,
    val nilaiTertinggi: Double?,
    val totalPelanggaran: Long,
    val topStudentName: String?,
    val topRankLabel: String?,
)

data class ItemAnalysisRow(
    val no: Long,
    val teksRingkas: String,
    val kunci: List<String>,
    val totalResponden: Int,
    val benarCount: Int,
    val sebagianCount: Int,
    val salahCount: Int,
    val kosongCount: Int,
    val opsiCounts: Map<String, Int>,
    val tingkatKesukaranPct: Double,
    val kategori: String,
)

object CbtAnalyticsEngine {

    fun predikatForRank(rank: Int): String = when (rank) {
        1 -> "Juara 1"
        2 -> "Juara 2"
        3 -> "Juara 3"
        4 -> "Harapan 1"
        5 -> "Harapan 2"
        6 -> "Harapan 3"
        else -> "Peringkat $rank"
    }

    fun buildRankingRows(rows: List<MonitorRow>): List<RankingRow> {
        val graded = rows.filter { it.status == "Selesai" && it.nilai != null }
        val sorted = graded.sortedWith(
            compareByDescending<MonitorRow> { it.nilai ?: Double.NEGATIVE_INFINITY }
                .thenByDescending { it.persen ?: Double.NEGATIVE_INFINITY }
                .thenBy { it.pelanggaran }
                .thenBy { row ->
                    val s = row.mulaiMs
                    val e = row.selesaiPadaMs
                    if (s != null && e != null && e >= s) (e - s) else Long.MAX_VALUE
                }
                .thenBy { it.nama.lowercase() }
        )
        return sorted.mapIndexed { index, r ->
            val rank = index + 1
            val s = r.mulaiMs
            val e = r.selesaiPadaMs
            val durSec = if (s != null && e != null && e >= s) (e - s) / 1000L else null
            RankingRow(
                rank = rank,
                predikat = predikatForRank(rank),
                row = r,
                durasiDetik = durSec,
            )
        }
    }

    fun buildMadrasahRecap(
        rows: List<MonitorRow>,
        rankingRows: List<RankingRow> = buildRankingRows(rows),
    ): List<MadrasahRecapRow> {
        if (rows.isEmpty()) return emptyList()
        val rankByUid = rankingRows.associateBy { it.row.uid }
        val grouped = rows.groupBy { r ->
            r.asalMadrasah.trim().ifBlank { "Belum Diisi" }
        }
        return grouped.map { (madrasah, list) ->
            val finished = list.filter { it.status == "Selesai" }
            val scores = finished.mapNotNull { it.nilai }
            val avg = if (scores.isNotEmpty()) {
                ((scores.average() * 100.0).roundToLong() / 100.0)
            } else null
            val topRank = list.mapNotNull { rankByUid[it.uid] }.minByOrNull { it.rank }
            MadrasahRecapRow(
                asalMadrasah = madrasah,
                totalPeserta = list.size,
                selesaiCount = finished.size,
                rataNilai = avg,
                nilaiTertinggi = scores.maxOrNull(),
                totalPelanggaran = list.sumOf { it.pelanggaran },
                topStudentName = topRank?.row?.nama,
                topRankLabel = topRank?.predikat,
            )
        }.sortedWith(
            compareByDescending<MadrasahRecapRow> { it.rataNilai ?: Double.NEGATIVE_INFINITY }
                .thenByDescending { it.nilaiTertinggi ?: Double.NEGATIVE_INFINITY }
                .thenByDescending { it.selesaiCount }
                .thenBy { it.asalMadrasah.lowercase() }
        )
    }

    fun buildItemAnalysis(
        questions: List<SoalDoc>,
        keysMap: Map<String, List<String>>,
        rows: List<MonitorRow>,
    ): List<ItemAnalysisRow> {
        if (questions.isEmpty()) return emptyList()
        val respondents = rows.filter { it.status == "Selesai" || it.jawaban.isNotEmpty() }
        val orderedQuestions = questions.sortedBy { it.no }
        return orderedQuestions.map { q ->
            val qKey = q.no.toString()
            val correctKeys = keysMap[qKey].orEmpty().map { it.trim().uppercase() }.filter { it.isNotEmpty() }.distinct().sorted()
            val correctJoined = correctKeys.joinToString(",")
            val opsiCounts = linkedMapOf("A" to 0, "B" to 0, "C" to 0, "D" to 0, "E" to 0)
            var benar = 0
            var sebagian = 0
            var salah = 0
            var kosong = 0

            val eligibleRespondents = respondents.filter { r ->
                r.orderedIds.isEmpty() || q.no in r.orderedIds
            }

            for (r in eligibleRespondents) {
                val rawAns = r.jawaban[qKey].orEmpty()
                val chosen = rawAns.split(",")
                    .map { it.trim().uppercase() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .sorted()
                if (chosen.isEmpty()) {
                    kosong++
                } else {
                    chosen.forEach { letter ->
                        if (opsiCounts.containsKey(letter)) {
                            opsiCounts[letter] = (opsiCounts[letter] ?: 0) + 1
                        }
                    }
                    val chosenJoined = chosen.joinToString(",")
                    val bCount = chosen.count { it in correctKeys }
                    val sCount = chosen.size - bCount
                    val partialScore = if (correctKeys.isNotEmpty()) {
                        ((bCount - sCount).toDouble() / correctKeys.size.toDouble())
                    } else 0.0
                    when {
                        correctKeys.isEmpty() -> Unit
                        chosenJoined == correctJoined -> benar++
                        partialScore > 0.0 -> sebagian++
                        else -> salah++
                    }
                }
            }

            val totalResp = eligibleRespondents.size
            val pct = if (totalResp > 0) {
                ((benar.toDouble() / totalResp.toDouble()) * 1000.0).roundToLong() / 10.0
            } else 0.0

            val kategori = when {
                totalResp == 0 -> "Belum Ada Data"
                pct >= 70.0 -> "Mudah"
                pct >= 30.0 -> "Sedang"
                else -> "Sukar"
            }

            val cleanText = q.teks
                .replace(Regex("\\[tabel][\\s\\S]*?\\[/tabel]"), "[Tabel]")
                .replace(Regex("\\[gambar:[^\\]]+]"), "[Gambar]")
                .replace("\n", " ")
                .trim()
                .take(90)

            ItemAnalysisRow(
                no = q.no,
                teksRingkas = cleanText,
                kunci = correctKeys,
                totalResponden = totalResp,
                benarCount = benar,
                sebagianCount = sebagian,
                salahCount = salah,
                kosongCount = kosong,
                opsiCounts = opsiCounts,
                tingkatKesukaranPct = pct,
                kategori = kategori,
            )
        }
    }
}
