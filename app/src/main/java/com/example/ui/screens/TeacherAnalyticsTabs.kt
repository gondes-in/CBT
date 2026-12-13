package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ItemAnalysisRow
import com.example.data.MadrasahRecapRow
import com.example.data.RankingRow
import com.example.data.UjianDoc
import com.example.ui.theme.IbmPlexMonoFamily

@Composable
fun TeacherRankingTab(
    selectedExam: UjianDoc?,
    rankingRows: List<RankingRow>,
    canRekap: Boolean = true,
    onRekapNow: () -> Unit,
    onExportRankingCsv: () -> Unit,
    onPrintCertificate: (RankingRow) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (selectedExam == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Pilih mapel terlebih dahulu.")
            }
            return
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Peringkat & Juara Otomatis — ${selectedExam.mapel.ifBlank { selectedExam.judul }}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Urutan dihitung otomatis dari Nilai tertinggi, lalu pelanggaran paling sedikit, lalu waktu tercepat.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (canRekap) {
                Button(
                    onClick = onRekapNow,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                ) {
                    Text("Hitung Ulang Nilai")
                }
            }
            OutlinedButton(
                onClick = onExportRankingCsv,
                enabled = rankingRows.isNotEmpty(),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("export_ranking_csv_button"),
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("Ekspor Ranking CSV")
            }
        }

        if (rankingRows.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Belum ada peserta berstatus Selesai yang sudah direkap nilainya.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(rankingRows, key = { it.row.uid }) { item ->
                    val r = item.row
                    val isTopThree = item.rank <= 3
                    val badgeBg = if (isTopThree) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                    val badgeFg = if (isTopThree) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            if (item.rank == 1) 1.5.dp else 1.dp,
                            if (item.rank == 1) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ranking_card_${item.rank}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    color = badgeBg,
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        if (isTopThree) {
                                            Icon(
                                                Icons.Default.EmojiEvents,
                                                contentDescription = null,
                                                tint = badgeFg,
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
                                        Text(
                                            text = "#${item.rank} • ${item.predikat}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeFg,
                                        )
                                    }
                                }

                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    val scoreLabel = if (selectedExam.skema == "poin") {
                                        "${r.nilai?.toInt() ?: 0} pts (${r.persen ?: 0.0}%)"
                                    } else {
                                        "${r.nilai ?: 0.0} / 100"
                                    }
                                    Text(
                                        text = scoreLabel,
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = IbmPlexMonoFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            Text(
                                text = r.nama,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Madrasah: ${r.asalMadrasah.ifBlank { "-" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val durText = item.durasiDetik?.let { sec ->
                                    "%dm %02ds".format(sec / 60L, sec % 60L)
                                } ?: "-"
                                Text(
                                    text = "B:${r.benar ?: 0} S:${r.salah ?: 0} • Pelanggaran:${r.pelanggaran} • Waktu:$durText",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = IbmPlexMonoFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedButton(
                                    onClick = { onPrintCertificate(item) },
                                    shape = RoundedCornerShape(6.dp),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .height(36.dp)
                                        .testTag("ranking_certificate_button_${item.rank}"),
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Sertifikat", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TeacherMadrasahTab(
    selectedExam: UjianDoc?,
    madrasahRows: List<MadrasahRecapRow>,
    onExportMadrasahCsv: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (selectedExam == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Pilih mapel terlebih dahulu.")
            }
            return
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Rekap per Madrasah (${madrasahRows.size} lembaga)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Statistik partisipasi & nilai per Asal Madrasah",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = onExportMadrasahCsv,
                enabled = madrasahRows.isNotEmpty(),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.testTag("export_madrasah_csv_button"),
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("Ekspor CSV")
            }
        }

        if (madrasahRows.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Belum ada peserta yang terdaftar pada mapel ini.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(madrasahRows, key = { it.asalMadrasah }) { m ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = m.asalMadrasah,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${m.selesaiCount}/${m.totalPeserta} selesai",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = IbmPlexMonoFamily),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }

                            val avgText = m.rataNilai?.let { "%.1f".format(it) } ?: "-"
                            val maxText = m.nilaiTertinggi?.let {
                                if (selectedExam.skema == "poin") "${it.toInt()}" else "%.1f".format(it)
                            } ?: "-"

                            Text(
                                text = "Rata-rata: $avgText • Nilai Tertinggi: $maxText • Pelanggaran: ${m.totalPelanggaran}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            if (!m.topStudentName.isNullOrBlank() && !m.topRankLabel.isNullOrBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    Text(
                                        text = "Prestasi Terbaik: ${m.topRankLabel} — ${m.topStudentName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeacherItemAnalysisTab(
    selectedExam: UjianDoc?,
    analysisRows: List<ItemAnalysisRow>,
    onExportAnalysisCsv: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (selectedExam == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Pilih mapel terlebih dahulu.")
            }
            return
        }

        val mudahCount = analysisRows.count { it.kategori == "Mudah" }
        val sedangCount = analysisRows.count { it.kategori == "Sedang" }
        val sukarCount = analysisRows.count { it.kategori == "Sukar" }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Analisis Butir Soal (${analysisRows.size} butir)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Mudah: $mudahCount • Sedang: $sedangCount • Sukar: $sukarCount",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = onExportAnalysisCsv,
                enabled = analysisRows.isNotEmpty(),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.testTag("export_analysis_csv_button"),
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("Ekspor CSV")
            }
        }

        if (analysisRows.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Belum ada butir soal untuk dianalisis.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(analysisRows, key = { it.no }) { item ->
                    val katColor = when (item.kategori) {
                        "Mudah" -> MaterialTheme.colorScheme.secondary
                        "Sedang" -> MaterialTheme.colorScheme.primary
                        "Sukar" -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Soal #${item.no} • Kunci: ${item.kunci.joinToString("/").ifBlank { "-" }}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = IbmPlexMonoFamily),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "${item.tingkatKesukaranPct}% Benar (${item.kategori})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = katColor,
                                )
                            }

                            if (item.teksRingkas.isNotBlank()) {
                                Text(
                                    text = item.teksRingkas,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            val progress = if (item.totalResponden > 0) {
                                (item.benarCount.toFloat() / item.totalResponden.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Text(
                                text = "Responden: ${item.totalResponden} • Benar: ${item.benarCount} • Sebagian: ${item.sebagianCount} • Salah: ${item.salahCount} • Kosong: ${item.kosongCount}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = IbmPlexMonoFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                listOf("A", "B", "C", "D", "E").forEach { optKey ->
                                    val count = item.opsiCounts[optKey] ?: 0
                                    val isKey = optKey in item.kunci
                                    Surface(
                                        color = if (isKey) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        shape = RoundedCornerShape(4.dp),
                                    ) {
                                        Text(
                                            text = "$optKey:$count",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = IbmPlexMonoFamily),
                                            fontWeight = if (isKey) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isKey) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
