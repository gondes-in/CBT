package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class TemplateFormat(
    val ext: String,
    val mimeType: String,
    val fileName: String,
    val label: String,
    val subtitle: String,
) {
    DOCX(
        ext = "docx",
        mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        fileName = "Template_Soal_TSAMACO.docx",
        label = "Microsoft Word (.docx)",
        subtitle = "Format tag [WACANA], [SOAL], [A]..[E], [KUNCI] siap isi di Word / Google Docs",
    ),
    XLSX(
        ext = "xlsx",
        mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        fileName = "Template_Soal_TSAMACO.xlsx",
        label = "Microsoft Excel (.xlsx)",
        subtitle = "Sheet tabel kolom No, Wacana, Soal, A, B, C, D, E, Kunci siap isi di Excel",
    ),
    CSV(
        ext = "csv",
        mimeType = "text/csv",
        fileName = "Template_Soal_TSAMACO.csv",
        label = "CSV Tabel (.csv)",
        subtitle = "Format teks tabel ringan kompatibel Excel, Google Sheets, & LibreOffice",
    ),
    JSON(
        ext = "json",
        mimeType = "application/json",
        fileName = "Template_Soal_TSAMACO.json",
        label = "JSON Paket Soal (.json)",
        subtitle = "Format terstruktur lengkap dengan metadata mapel, folder, & daftar soal",
    ),
}

object ExamTemplateExporter {

    fun buildTemplateBytes(format: TemplateFormat): ByteArray {
        return when (format) {
            TemplateFormat.DOCX -> buildWordDocxTemplateBytes()
            TemplateFormat.XLSX -> buildExcelXlsxTemplateBytes()
            TemplateFormat.CSV -> buildCsvTemplateBytes()
            TemplateFormat.JSON -> buildJsonTemplateBytes()
        }
    }

    fun writeTemplateToUri(
        context: Context,
        uri: Uri,
        format: TemplateFormat,
    ): Result<Unit> {
        return runCatching {
            val bytes = buildTemplateBytes(format)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: throw IllegalStateException("Gagal membuka lokasi penyimpanan file.")
        }
    }

    fun shareTemplateViaIntent(
        context: Context,
        format: TemplateFormat,
    ): Result<Unit> {
        return runCatching {
            val dir = File(context.cacheDir, "templates").apply { mkdirs() }
            val file = File(dir, format.fileName)
            file.writeBytes(buildTemplateBytes(format))
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = format.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, format.fileName)
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Template Soal CBT TSAMACO (${format.label}). Silakan isi sesuai format lalu kirim kembali ke Admin untuk diimpor.",
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(sendIntent, "Bagikan ${format.label}")
            )
        }
    }

    fun buildWordDocxTemplateBytes(): ByteArray {
        val sampleLines = listOf(
            "TEMPLATE SOAL CBT TSAMACO - MTs AMTSILATI BANGSRI",
            "Petunjuk: Isi soal menggunakan tag [SOAL], [A]..[E], [KUNCI]. Bagian [WACANA] bersifat opsional (hapus jika tidak dipakai).",
            "[WACANA]",
            "Bacalah teks berikut untuk menjawab soal nomor 1!",
            "Nahdlatul Ulama berdiri pada 16 Rajab 1344 H (31 Januari 1926) di Surabaya.",
            "[/WACANA]",
            "[SOAL] Kapan Nahdlatul Ulama didirikan?",
            "[A] 31 Januari 1926",
            "[B] 17 Agustus 1945",
            "[C] 22 Oktober 1945",
            "[D] 10 November 1945",
            "[E] 1 Juni 1945",
            "[KUNCI] A",
            "[WACANA]",
            "[/WACANA]",
            "[SOAL] Siapakah pencetus kalimat Wallahul Muwaffiq ila Aqwamith Thariq?",
            "[A] KH. Hasyim Asy'ari",
            "[B] KH. Ahmad Abdul Hamid",
            "[C] KH. Wahab Chasbullah",
            "[D] KH. Bisri Syansuri",
            "[E] KH. Hasan Gipo",
            "[KUNCI] B",
        )

        val paragraphsXml = sampleLines.joinToString("\n") { line ->
            "    <w:p><w:r><w:t xml:space=\"preserve\">${escapeXml(line)}</w:t></w:r></w:p>"
        }

        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>
$paragraphsXml
    <w:sectPr/>
  </w:body>
</w:document>"""

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        return writeZipBytes(
            mapOf(
                "[Content_Types].xml" to contentTypes.toByteArray(Charsets.UTF_8),
                "_rels/.rels" to rootRels.toByteArray(Charsets.UTF_8),
                "word/document.xml" to documentXml.toByteArray(Charsets.UTF_8),
            )
        )
    }

    fun buildExcelXlsxTemplateBytes(): ByteArray {
        val rows = listOf(
            listOf("No", "Wacana", "Soal", "A", "B", "C", "D", "E", "Kunci"),
            listOf(
                "1",
                "Nahdlatul Ulama berdiri pada 16 Rajab 1344 H (31 Januari 1926) di Surabaya.",
                "Kapan Nahdlatul Ulama didirikan?",
                "31 Januari 1926",
                "17 Agustus 1945",
                "22 Oktober 1945",
                "10 November 1945",
                "1 Juni 1945",
                "A",
            ),
            listOf(
                "2",
                "",
                "Siapakah Ketua Tanfidziyah PBNU pertama?",
                "KH. Wahab Chasbullah",
                "KH. Hasan Gipo",
                "KH. Hasyim Asy'ari",
                "KH. Bisri Syansuri",
                "KH. Ahmad Abdul Hamid",
                "B",
            ),
        )

        val rowsXml = rows.mapIndexed { rowIdx, cols ->
            val rNum = rowIdx + 1
            val cellsXml = cols.mapIndexed { colIdx, text ->
                val colLetter = ('A'.code + colIdx).toChar()
                "      <c r=\"$colLetter$rNum\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${escapeXml(text)}</t></is></c>"
            }.joinToString("\n")
            "    <row r=\"$rNum\">\n$cellsXml\n    </row>"
        }.joinToString("\n")

        val sheetXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>
$rowsXml
  </sheetData>
</worksheet>"""

        val workbookXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Template Soal" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""

        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        return writeZipBytes(
            mapOf(
                "[Content_Types].xml" to contentTypes.toByteArray(Charsets.UTF_8),
                "_rels/.rels" to rootRels.toByteArray(Charsets.UTF_8),
                "xl/workbook.xml" to workbookXml.toByteArray(Charsets.UTF_8),
                "xl/_rels/workbook.xml.rels" to workbookRels.toByteArray(Charsets.UTF_8),
                "xl/worksheets/sheet1.xml" to sheetXml.toByteArray(Charsets.UTF_8),
            )
        )
    }

    fun buildCsvTemplateBytes(): ByteArray {
        val withBom = "\uFEFF" + ExamImporter.EXCEL_CSV_TEMPLATE
        return withBom.toByteArray(Charsets.UTF_8)
    }

    fun buildJsonTemplateBytes(): ByteArray {
        val root = JSONObject().apply {
            put(
                "ujian",
                JSONObject().apply {
                    put("id", "ips-tsamaco-2026")
                    put("judul", "IPS TSAMACO 2026")
                    put("mapel", "IPS")
                    put("mapelId", "ips")
                    put("bidang", "sains")
                    put("sumber", "tsamaco")
                    put("folder", "TSAMACO 2026")
                    put("durasi", 120)
                    put("skema", "poin")
                    put(
                        "poin",
                        JSONObject().apply {
                            put("benar", 3)
                            put("salah", -1)
                            put("kosong", 0)
                        },
                    )
                    put("acakSoal", true)
                    put("acakOpsi", true)
                    put("antiCurang", true)
                    put("batas", 3)
                    put("tampilNilai", true)
                },
            )
            put(
                "soal",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("no", 1)
                            put("wacana", "Indonesia merupakan negara kepulauan yang terletak di antara dua samudra dan dua benua.")
                            put("teks", "Secara geografis, Indonesia diapit oleh Benua Asia dan Benua...")
                            put(
                                "opsi",
                                JSONObject().apply {
                                    put("A", "Australia")
                                    put("B", "Afrika")
                                    put("C", "Eropa")
                                    put("D", "Amerika")
                                },
                            )
                            put("kunci", JSONArray().put("A"))
                        },
                    )
                    put(
                        JSONObject().apply {
                            put("no", 2)
                            put("wacana", "")
                            put("teks", "Berikut ini yang merupakan organisasi pergerakan nasional pertama di Indonesia adalah...")
                            put(
                                "opsi",
                                JSONObject().apply {
                                    put("A", "Sarekat Islam")
                                    put("B", "Budi Utomo")
                                    put("C", "Indische Partij")
                                    put("D", "Taman Siswa")
                                },
                            )
                            put("kunci", JSONArray().put("B"))
                        },
                    )
                },
            )
        }
        return root.toString(2).toByteArray(Charsets.UTF_8)
    }

    private fun writeZipBytes(entries: Map<String, ByteArray>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            entries.forEach { (name, bytes) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private fun escapeXml(raw: String): String {
        return raw
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}
