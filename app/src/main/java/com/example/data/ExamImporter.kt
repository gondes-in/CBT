package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

object ExamImporter {

    const val WORD_TEMPLATE_EXAMPLE: String = """[WACANA]
Bacalah teks berikut untuk menjawab soal 1!
Nahdlatul Ulama berdiri pada 16 Rajab 1344 H (31 Januari 1926) di Surabaya.
[/WACANA]

[SOAL] Kapan Nahdlatul Ulama didirikan?
[A] 31 Januari 1926
[B] 17 Agustus 1945
[C] 22 Oktober 1945
[D] 10 November 1945
[KUNCI] A

[SOAL] Siapakah pencetus kalimat Wallahul Muwaffiq ila Aqwamith Thariq?
[A] KH. Hasyim Asy'ari
[B] KH. Ahmad Abdul Hamid
[C] KH. Wahab Chasbullah
[D] KH. Bisri Syansuri
[KUNCI] B"""

    const val EXCEL_CSV_TEMPLATE: String =
        "No,Wacana,Soal,A,B,C,D,E,Kunci\n" +
            "1,\"\",\"Kapan Nahdlatul Ulama didirikan?\",\"31 Januari 1926\",\"17 Agustus 1945\",\"22 Oktober 1945\",\"10 November 1945\",\"\",A\n" +
            "2,\"\",\"Siapakah Ketua Tanfidziyah PBNU pertama?\",\"KH. Wahab Chasbullah\",\"KH. Hasan Gipo\",\"KH. Hasyim Asy'ari\",\"KH. Bisri Syansuri\",\"\",B\n"

    fun parseSeedJson(rawJson: String, sourceLabel: String = "ke-nu-an.seed.json"): ImportedExamBundle {
        val root = JSONObject(rawJson)
        val ujianObj = root.optJSONObject("ujian")
        val parsedUjian = ujianObj?.let { u ->
            val poinObj = u.optJSONObject("poin")
            val petunjukArr = u.optJSONArray("petunjuk")
            val petunjukList = buildList {
                if (petunjukArr != null) {
                    for (i in 0 until petunjukArr.length()) {
                        val line = petunjukArr.optString(i).trim()
                        if (line.isNotEmpty()) add(line)
                    }
                }
            }
            UjianDoc(
                id = u.optString("id", "tsamaco-ke-nu-an"),
                judul = u.optString("judul", "TSAMACO V 2026 - Ke-NU-an [UJI]"),
                mapel = u.optString("mapel", "Ke-NU-an"),
                mapelId = u.optString("mapelId", "ke-nu-an"),
                bidang = u.optString("bidang", "agama"),
                sumber = u.optString("sumber", "tsamaco"),
                folder = u.optString("folder", ""),
                durasi = u.optLong("durasi", 120L),
                skema = u.optString("skema", "poin"),
                poin = PoinConfig(
                    benar = poinObj?.optLong("benar", 3L) ?: 3L,
                    salah = poinObj?.optLong("salah", -1L) ?: -1L,
                    kosong = poinObj?.optLong("kosong", 0L) ?: 0L,
                ),
                acakSoal = u.optBoolean("acakSoal", true),
                acakOpsi = u.optBoolean("acakOpsi", true),
                antiCurang = u.optBoolean("antiCurang", true),
                batas = u.optLong("batas", 3L),
                tampilNilai = u.optBoolean("tampilNilai", true),
                aktif = false, // Always keep false until teacher explicitly opens exam
                kunciTerverifikasi = u.optBoolean("kunciTerverifikasi", false),
                petunjuk = petunjukList.ifEmpty { DEFAULT_PETUNJUK },
            )
        }

        val soalArr = root.optJSONArray("soal") ?: throw IllegalArgumentException("Field 'soal' tidak ditemukan di JSON.")
        val items = mutableListOf<ImportedQuestionItem>()
        for (i in 0 until soalArr.length()) {
            val s = soalArr.getJSONObject(i)
            val no = s.optLong("no", (i + 1).toLong())
            val teks = s.optString("teks", "").trim()
            val wacana = s.optString("wacana", "").trim()
            val opsiObj = s.optJSONObject("opsi")
            val opsi = linkedMapOf<String, String>()
            if (opsiObj != null) {
                listOf("A", "B", "C", "D", "E").forEach { key ->
                    val valStr = opsiObj.optString(key, "").trim()
                    if (valStr.isNotEmpty()) opsi[key] = valStr
                }
            }
            val kunciRaw = s.opt("kunci")
            val kunciList = when (kunciRaw) {
                null -> emptyList()
                is org.json.JSONArray -> (0 until kunciRaw.length()).mapNotNull {
                    kunciRaw.optString(it).trim().uppercase().takeIf { c -> c in listOf("A", "B", "C", "D", "E") }
                }
                else -> kunciRaw.toString()
                    .orEmpty()
                    .split(",")
                    .map { it.trim().uppercase() }
                    .filter { it in listOf("A", "B", "C", "D", "E") }
            }.distinct().sorted()

            val warnings = mutableListOf<String>()
            if (opsi.size < 2) warnings.add("Kurang dari 2 opsi")
            if (kunciList.isEmpty()) warnings.add("Kunci kosong")

            items.add(
                ImportedQuestionItem(
                    no = no,
                    teks = teks,
                    wacanaText = wacana,
                    opsi = opsi,
                    kunci = kunciList,
                    warnings = warnings,
                )
            )
        }

        val checkObj = root.optJSONObject("kunciPerluDicek")
        val lowList = buildList {
            val arr = checkObj?.optJSONArray("rendah")
            if (arr != null) for (i in 0 until arr.length()) add(arr.optLong(i))
        }
        val medList = buildList {
            val arr = checkObj?.optJSONArray("sedang")
            if (arr != null) for (i in 0 until arr.length()) add(arr.optLong(i))
        }
        val catatanSoalMap = buildMap {
            val obj = root.optJSONObject("catatanSoal")
            if (obj != null) {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, obj.optString(k))
                }
            }
        }

        return ImportedExamBundle(
            title = parsedUjian?.judul ?: "Impor JSON ($sourceLabel)",
            sourceLabel = sourceLabel,
            suggestedUjian = parsedUjian?.copy(jumlahSoal = items.size.toLong()),
            questions = items,
            catatanKunci = root.optString("catatanKunci", ""),
            kunciPerluDicekRendah = lowList,
            kunciPerluDicekSedang = medList,
            catatanSoal = catatanSoalMap,
        )
    }

    fun parseDocxUri(context: Context, uri: Uri, fileName: String): ImportedExamBundle {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("Gagal membuka file .docx.")
        return parseDocxBytes(rawBytes, fileName)
    }

    fun parseDocxBytes(rawBytes: ByteArray, fileName: String): ImportedExamBundle {
        val entries = readZipEntries(rawBytes)

        val documentXml = entries["word/document.xml"]?.toString(Charsets.UTF_8)
            ?: throw IllegalArgumentException(
                "File word/document.xml tidak ditemukan. Pastikan dokumen berformat Word .docx (bukan .doc lama)."
            )
        val relsXml = entries["word/_rels/document.xml.rels"]?.toString(Charsets.UTF_8).orEmpty()

        val relMap = parseRelsXml(relsXml)
        val globalWarnings = mutableListOf<String>()
        val rIdToImageId = mutableMapOf<String, String>()
        val imagesDataUriById = mutableMapOf<String, String>()

        for ((rId, target) in relMap) {
            val cleanTarget = target.removePrefix("/").removePrefix("../")
            val zipPath = if (cleanTarget.startsWith("word/")) cleanTarget else "word/$cleanTarget"
            val bytes = entries[zipPath] ?: continue
            val lower = zipPath.lowercase()
            if (lower.endsWith(".emf") || lower.endsWith(".wmf")) {
                globalWarnings.add("Gambar $zipPath berformat EMF/WMF; konversi ke PNG/JPG di Word terlebih dahulu.")
                continue
            }
            val dataUri = compressBytesToDataUri(bytes)
            if (dataUri != null) {
                val imgId = "img_" + UUID.randomUUID().toString().take(8)
                rIdToImageId[rId] = imgId
                imagesDataUriById[imgId] = dataUri
            }
        }

        val numberingXml = entries["word/numbering.xml"]?.toString(Charsets.UTF_8).orEmpty()
        val numberingSpec = parseNumberingXml(numberingXml)
        val docExtraction = extractBlocksFromDocumentXml(documentXml, rIdToImageId, numberingSpec)
        globalWarnings.addAll(docExtraction.warnings)

        val questions = parseWordLines(docExtraction.lines, globalWarnings)
        if (questions.isEmpty()) {
            throw IllegalArgumentException(
                "Tidak ada soal yang terbaca di dokumen Word. Gunakan tag [SOAL] [A]..[E] [KUNCI] atau penomoran 1. ... A. ... B. ... Kunci: ..."
            )
        }

        return ImportedExamBundle(
            title = fileName.ifBlank { "Impor Word (.docx)" },
            sourceLabel = fileName,
            suggestedUjian = null,
            questions = questions,
            imagesDataUriById = imagesDataUriById,
            globalWarnings = globalWarnings.distinct(),
        )
    }

    fun parseXlsxUri(context: Context, uri: Uri, fileName: String): ImportedExamBundle {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("Gagal membuka file Excel .xlsx.")
        return parseXlsxBytes(rawBytes, fileName)
    }

    fun parseXlsxBytes(rawBytes: ByteArray, fileName: String): ImportedExamBundle {
        val entries = readZipEntries(rawBytes)
        val sheetPaths = resolveXlsxSheetPaths(entries)
        if (sheetPaths.isEmpty()) {
            throw IllegalArgumentException(
                "Worksheet Excel tidak ditemukan. Pastikan file berformat .xlsx (bukan .xls lama)."
            )
        }
        val sharedStrings = entries["xl/sharedStrings.xml"]?.toString(Charsets.UTF_8)
            ?.let(::parseXlsxSharedStrings)
            .orEmpty()

        val firstSheetXml = entries[sheetPaths.first()]?.toString(Charsets.UTF_8)
            ?: throw IllegalArgumentException("Isi sheet pertama Excel tidak dapat dibaca.")
        val rows = parseXlsxSheetRows(firstSheetXml, sharedStrings)
        return buildBundleFromTabularRows(rows, fileName.ifBlank { "Impor Excel (.xlsx)" }, fileName)
    }

    fun parseCsvUri(context: Context, uri: Uri, fileName: String): ImportedExamBundle {
        val rawText = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: throw IllegalArgumentException("Gagal membaca file CSV Excel.")
        return parseCsvText(rawText, fileName)
    }

    fun parseCsvText(rawText: String, fileName: String = "soal.csv"): ImportedExamBundle {
        val cleanText = rawText.removePrefix("\uFEFF")
        val sampleLines = cleanText.lineSequence().filter { it.isNotBlank() }.take(5).toList()
        val tabCount = sampleLines.sumOf { line -> line.count { it == '\t' } }
        val commaCount = sampleLines.sumOf { line -> line.count { it == ',' } }
        val semiCount = sampleLines.sumOf { line -> line.count { it == ';' } }
        val delimiter = when {
            tabCount > commaCount && tabCount > semiCount -> '\t'
            semiCount > commaCount -> ';'
            else -> ','
        }
        val rows = parseDelimitedRows(cleanText, delimiter)
        return buildBundleFromTabularRows(rows, fileName.ifBlank { "Impor Excel (.csv)" }, fileName)
    }

    fun parsePlainTextQuestions(
        rawText: String,
        title: String = "Impor Teks Soal",
        sourceLabel: String = "Google Docs",
    ): ImportedExamBundle {
        val lines = rawText.removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val warnings = mutableListOf<String>()
        val questions = parseWordLines(lines, warnings)
        if (questions.isEmpty()) {
            throw IllegalArgumentException(
                "Tidak ada soal terbaca dari dokumen. Gunakan tag [SOAL] [A]..[E] [KUNCI] atau penomoran 1. ... A. ... B. ... Kunci: ..."
            )
        }
        return ImportedExamBundle(
            title = title,
            sourceLabel = sourceLabel,
            suggestedUjian = null,
            questions = questions,
            globalWarnings = warnings.distinct(),
        )
    }

    private fun readZipEntries(rawBytes: ByteArray): Map<String, ByteArray> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(rawBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zis.readBytes()
                }
                entry = zis.nextEntry
            }
        }
        return entries
    }

    private fun resolveXlsxSheetPaths(entries: Map<String, ByteArray>): List<String> {
        val workbookXml = entries["xl/workbook.xml"]?.toString(Charsets.UTF_8)
        val relsXml = entries["xl/_rels/workbook.xml.rels"]?.toString(Charsets.UTF_8)
        if (workbookXml != null && relsXml != null) {
            val relTargets = mutableMapOf<String, String>()
            val relParser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
            relParser.setInput(StringReader(relsXml))
            var ev = relParser.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG && relParser.name.endsWith("Relationship")) {
                    val id = relParser.getAttributeValue(null, "Id").orEmpty()
                    val target = relParser.getAttributeValue(null, "Target").orEmpty()
                    if (id.isNotBlank() && target.isNotBlank()) {
                        val cleanTarget = target.removePrefix("/").removePrefix("../")
                        val normalized = if (cleanTarget.startsWith("xl/")) cleanTarget else "xl/$cleanTarget"
                        relTargets[id] = normalized
                    }
                }
                ev = relParser.next()
            }

            val orderedPaths = mutableListOf<String>()
            val wbParser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
            wbParser.setInput(StringReader(workbookXml))
            ev = wbParser.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG && wbParser.name.endsWith("sheet")) {
                    val rid = wbParser.getAttributeValue(null, "r:id")
                        ?: wbParser.getAttributeValue(null, "id")
                    val path = rid?.let { relTargets[it] }
                    if (path != null && entries.containsKey(path)) {
                        orderedPaths.add(path)
                    }
                }
                ev = wbParser.next()
            }
            if (orderedPaths.isNotEmpty()) return orderedPaths
        }
        return entries.keys
            .filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
            .sorted()
    }

    private fun parseXlsxSharedStrings(xml: String): List<String> {
        val result = mutableListOf<String>()
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
        parser.setInput(StringReader(xml))
        var inSi = false
        var inPhoneticRun = false
        val current = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "si" -> {
                            inSi = true
                            inPhoneticRun = false
                            current.clear()
                        }
                        "rPh" -> if (inSi) inPhoneticRun = true
                        "t" -> if (inSi && !inPhoneticRun) current.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "rPh" -> inPhoneticRun = false
                        "si" -> if (inSi) {
                            result.add(current.toString())
                            inSi = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseXlsxSheetRows(xml: String, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
        parser.setInput(StringReader(xml))

        var currentRow: MutableMap<Int, String>? = null
        var currentColIdx = -1
        var currentCellType = ""
        val cellVal = StringBuilder()
        var inInlineStr = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> currentRow = mutableMapOf()
                        "c" -> {
                            val ref = parser.getAttributeValue(null, "r").orEmpty()
                            currentColIdx = if (ref.isNotBlank()) {
                                excelRefToColIndex(ref)
                            } else {
                                (currentRow?.keys?.maxOrNull() ?: -1) + 1
                            }
                            currentCellType = parser.getAttributeValue(null, "t").orEmpty()
                            cellVal.clear()
                            inInlineStr = false
                        }
                        "is" -> inInlineStr = true
                        "v" -> cellVal.append(parser.nextText())
                        "t" -> if (inInlineStr || currentCellType == "inlineStr") cellVal.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "is" -> inInlineStr = false
                        "c" -> {
                            val rowMap = currentRow
                            if (rowMap != null && currentColIdx >= 0) {
                                val raw = cellVal.toString()
                                val decoded = when (currentCellType) {
                                    "s" -> {
                                        val idx = raw.trim().toIntOrNull()
                                        if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                                    }
                                    else -> raw
                                }
                                rowMap[currentColIdx] = decoded.trim()
                            }
                            currentColIdx = -1
                        }
                        "row" -> {
                            val rowMap = currentRow
                            if (rowMap != null && rowMap.isNotEmpty()) {
                                val maxCol = rowMap.keys.maxOrNull() ?: 0
                                val rowList = (0..maxCol).map { col -> rowMap[col].orEmpty() }
                                if (rowList.any { it.isNotBlank() }) rows.add(rowList)
                            }
                            currentRow = null
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun excelRefToColIndex(cellRef: String): Int {
        var col = 0
        for (ch in cellRef) {
            if (!ch.isLetter()) break
            col = col * 26 + (ch.uppercaseChar() - 'A' + 1)
        }
        return (col - 1).coerceAtLeast(0)
    }

    private fun parseDelimitedRows(text: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < text.length && text[i + 1] == '"') {
                            cell.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        cell.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == delimiter -> {
                    currentRow.add(cell.toString().trim())
                    cell.clear()
                }
                ch == '\r' || ch == '\n' -> {
                    if (ch == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    currentRow.add(cell.toString().trim())
                    cell.clear()
                    if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
                    currentRow = mutableListOf()
                }
                else -> cell.append(ch)
            }
            i++
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cell.toString().trim())
            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
        }
        return rows
    }

    private fun buildBundleFromTabularRows(
        rows: List<List<String>>,
        title: String,
        sourceLabel: String,
    ): ImportedExamBundle {
        if (rows.isEmpty()) {
            throw IllegalArgumentException("File Excel kosong. Pastikan sheet pertama berisi tabel soal.")
        }

        fun normalizeHeaderCell(raw: String): String {
            return raw.trim().lowercase()
                .replace(Regex("\\([^)]*\\)"), " ")
                .replace(Regex("[:.*_\\-]+"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        fun matchHeaderRole(clean: String): String? = when {
            clean in setOf("no", "nomor", "no soal", "number", "num", "urut") -> "no"
            clean in setOf("wacana", "bacaan", "teks wacana", "teks bacaan", "passage", "stimulus", "narasi") -> "wacana"
            clean in setOf("soal", "pertanyaan", "teks", "teks soal", "teks pertanyaan", "butir soal", "question", "question text", "isi soal") ||
                clean.startsWith("soal ") || clean.startsWith("pertanyaan ") -> "soal"
            clean in setOf("a", "opsi a", "pilihan a", "jawaban a", "opt a", "option a", "pil a") -> "a"
            clean in setOf("b", "opsi b", "pilihan b", "jawaban b", "opt b", "option b", "pil b") -> "b"
            clean in setOf("c", "opsi c", "pilihan c", "jawaban c", "opt c", "option c", "pil c") -> "c"
            clean in setOf("d", "opsi d", "pilihan d", "jawaban d", "opt d", "option d", "pil d") -> "d"
            clean in setOf("e", "opsi e", "pilihan e", "jawaban e", "opt e", "option e", "pil e") -> "e"
            clean in setOf("kunci", "jawaban", "kunci jawaban", "jawaban benar", "answer", "key", "answer key", "kj") -> "kunci"
            else -> null
        }

        // Pindai hingga 8 baris pertama agar Google Sheets yang memiliki baris judul tetap terbaca sebagai header.
        val maxHeaderScan = minOf(8, rows.size)
        var bestHeaderRowIdx = -1
        var bestHeaderScore = 0
        for (rowIdx in 0 until maxHeaderScan) {
            val roles = rows[rowIdx].mapNotNull { matchHeaderRole(normalizeHeaderCell(it)) }.toSet()
            val hasCoreQuestion = "soal" in roles
            val score = roles.size + if (hasCoreQuestion) 2 else 0
            if (hasCoreQuestion && roles.size >= 3 && score > bestHeaderScore) {
                bestHeaderScore = score
                bestHeaderRowIdx = rowIdx
            }
        }

        var idxNo = -1
        var idxWacana = -1
        var idxSoal = -1
        var idxA = -1
        var idxB = -1
        var idxC = -1
        var idxD = -1
        var idxE = -1
        var idxKunci = -1

        val dataRows = if (bestHeaderRowIdx >= 0) {
            val headerRow = rows[bestHeaderRowIdx]
            headerRow.forEachIndexed { idx, h ->
                when (matchHeaderRole(normalizeHeaderCell(h))) {
                    "no" -> if (idxNo < 0) idxNo = idx
                    "wacana" -> if (idxWacana < 0) idxWacana = idx
                    "soal" -> if (idxSoal < 0) idxSoal = idx
                    "a" -> if (idxA < 0) idxA = idx
                    "b" -> if (idxB < 0) idxB = idx
                    "c" -> if (idxC < 0) idxC = idx
                    "d" -> if (idxD < 0) idxD = idx
                    "e" -> if (idxE < 0) idxE = idx
                    "kunci" -> if (idxKunci < 0) idxKunci = idx
                }
            }
            rows.drop(bestHeaderRowIdx + 1)
        } else {
            // Positional fallback: No | Soal | A | B | C | D | [E] | Kunci
            val colCount = rows.maxOfOrNull { it.size } ?: 0
            when {
                colCount >= 9 -> {
                    idxNo = 0; idxWacana = 1; idxSoal = 2; idxA = 3; idxB = 4; idxC = 5; idxD = 6; idxE = 7; idxKunci = 8
                }
                colCount == 8 -> {
                    idxNo = 0; idxSoal = 1; idxA = 2; idxB = 3; idxC = 4; idxD = 5; idxE = 6; idxKunci = 7
                }
                colCount == 7 -> {
                    idxNo = 0; idxSoal = 1; idxA = 2; idxB = 3; idxC = 4; idxD = 5; idxKunci = 6
                }
                colCount >= 6 -> {
                    idxSoal = 0; idxA = 1; idxB = 2; idxC = 3; idxD = 4; idxKunci = colCount - 1
                }
                colCount == 5 -> {
                    idxSoal = 0; idxA = 1; idxB = 2; idxC = 3; idxD = 4
                }
                else -> throw IllegalArgumentException(
                    "Format kolom Excel tidak dikenali. Gunakan header: No, Wacana, Soal, A, B, C, D, E, Kunci."
                )
            }
            rows
        }

        if (idxSoal < 0) {
            throw IllegalArgumentException(
                "Kolom 'Soal' / 'Pertanyaan' tidak ditemukan. Gunakan header kolom: No, Wacana, Soal, A, B, C, D, E, Kunci."
            )
        }

        val items = mutableListOf<ImportedQuestionItem>()
        dataRows.forEach { row ->
            val teks = row.getOrNull(idxSoal).orEmpty().trim()
            val aVal = if (idxA >= 0) row.getOrNull(idxA).orEmpty().trim() else ""
            val bVal = if (idxB >= 0) row.getOrNull(idxB).orEmpty().trim() else ""
            val cVal = if (idxC >= 0) row.getOrNull(idxC).orEmpty().trim() else ""
            val dVal = if (idxD >= 0) row.getOrNull(idxD).orEmpty().trim() else ""
            val eVal = if (idxE >= 0) row.getOrNull(idxE).orEmpty().trim() else ""
            if (teks.isEmpty() && aVal.isEmpty() && bVal.isEmpty()) return@forEach

            val opsi = linkedMapOf<String, String>()
            if (aVal.isNotEmpty()) opsi["A"] = aVal
            if (bVal.isNotEmpty()) opsi["B"] = bVal
            if (cVal.isNotEmpty()) opsi["C"] = cVal
            if (dVal.isNotEmpty()) opsi["D"] = dVal
            if (eVal.isNotEmpty()) opsi["E"] = eVal

            val no = if (idxNo >= 0) {
                row.getOrNull(idxNo)?.trim()?.toDoubleOrNull()?.toLong() ?: (items.size + 1L)
            } else {
                items.size + 1L
            }
            val wacana = if (idxWacana >= 0) row.getOrNull(idxWacana).orEmpty().trim() else ""
            val rawKunci = if (idxKunci >= 0) row.getOrNull(idxKunci).orEmpty() else ""
            val kunciList = parseKeyString(rawKunci)

            val warnings = mutableListOf<String>()
            if (teks.isEmpty()) warnings.add("Teks soal kosong")
            if (opsi.size < 2) warnings.add("Kurang dari 2 opsi")
            if (kunciList.isEmpty()) warnings.add("Kunci kosong")

            items.add(
                ImportedQuestionItem(
                    no = no,
                    teks = teks,
                    wacanaText = wacana,
                    opsi = opsi,
                    kunci = kunciList,
                    warnings = warnings,
                )
            )
        }

        if (items.isEmpty()) {
            throw IllegalArgumentException("Tidak ada baris soal yang valid di file Excel.")
        }

        val globalWarnings = buildList {
            val missingKeyCount = items.count { it.kunci.isEmpty() }
            if (missingKeyCount > 0) {
                add("$missingKeyCount soal belum memiliki kunci jawaban; silakan pilih kunci di pratinjau sebelum menyimpan.")
            }
        }

        return ImportedExamBundle(
            title = title,
            sourceLabel = sourceLabel,
            suggestedUjian = null,
            questions = items,
            globalWarnings = globalWarnings,
        )
    }

    private fun parseKeyString(raw: String): List<String> {
        val cleaned = raw.trim().uppercase()
        if (cleaned.isEmpty()) return emptyList()
        return cleaned.split(Regex("[,;\\s/|+]+"))
            .map { it.trim() }
            .filter { it in listOf("A", "B", "C", "D", "E") }
            .distinct()
            .sorted()
    }

    private fun parseRelsXml(relsXml: String): Map<String, String> {
        if (relsXml.isBlank()) return emptyMap()
        val map = mutableMapOf<String, String>()
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
        parser.setInput(StringReader(relsXml))
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.endsWith("Relationship")) {
                val id = parser.getAttributeValue(null, "Id").orEmpty()
                val target = parser.getAttributeValue(null, "Target").orEmpty()
                val type = parser.getAttributeValue(null, "Type").orEmpty()
                if (id.isNotBlank() && type.contains("image")) {
                    map[id] = target
                }
            }
            event = parser.next()
        }
        return map
    }

    private fun compressBytesToDataUri(bytes: ByteArray): String? {
        return try {
            val original = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val maxW = 1200
            val scale = if (original.width > maxW) maxW.toFloat() / original.width.toFloat() else 1f
            val bmp = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    original,
                    (original.width * scale).toInt().coerceAtLeast(1),
                    (original.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            } else original
            val out = ByteArrayOutputStream()
            var q = 80
            bmp.compress(Bitmap.CompressFormat.JPEG, q, out)
            while (out.size() > 600_000 && q > 30) {
                out.reset()
                q -= 15
                bmp.compress(Bitmap.CompressFormat.JPEG, q, out)
            }
            "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    private data class DocExtraction(val lines: List<String>, val warnings: List<String>)

    private data class NumberingLevel(
        val format: String,
        val lvlText: String,
        val start: Int = 1,
    )

    private class NumberingSpec(
        private val numToAbstract: Map<String, String>,
        private val abstractLevels: Map<String, Map<Int, NumberingLevel>>,
    ) {
        private val counters = mutableMapOf<String, MutableMap<Int, Int>>()

        fun nextPrefix(numId: String, ilvl: Int): String {
            if (numId.isBlank() || numId == "0") return ""
            val abstractId = numToAbstract[numId] ?: return ""
            val level = abstractLevels[abstractId]?.get(ilvl) ?: return ""
            if (level.format == "bullet" || level.format == "none") return ""

            val levelMap = counters.getOrPut(numId) { mutableMapOf() }
            // Reset sub-level counters ketika parent level naik.
            val deeperLevels = levelMap.keys.filter { it > ilvl }
            for (d in deeperLevels) levelMap.remove(d)

            val nextVal = (levelMap[ilvl] ?: (level.start - 1)) + 1
            levelMap[ilvl] = nextVal

            val formatted = formatCounter(nextVal, level.format)
            val template = level.lvlText.ifBlank { "%${ilvl + 1}." }
            val prefix = template.replace("%${ilvl + 1}", formatted).trim()
            return if (prefix.isNotEmpty()) "$prefix " else ""
        }

        private fun formatCounter(value: Int, format: String): String = when (format) {
            "lowerLetter" -> {
                val idx = ((value - 1).coerceAtLeast(0)) % 26
                ('a' + idx).toString()
            }
            "upperLetter" -> {
                val idx = ((value - 1).coerceAtLeast(0)) % 26
                ('A' + idx).toString()
            }
            "lowerRoman" -> toRoman(value).lowercase()
            "upperRoman" -> toRoman(value)
            else -> value.toString()
        }

        private fun toRoman(num: Int): String {
            val map = listOf(1000 to "M", 900 to "CM", 500 to "D", 400 to "CD", 100 to "C", 90 to "XC", 50 to "L", 40 to "XL", 10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I")
            var n = num.coerceIn(1, 3999)
            val sb = StringBuilder()
            for ((v, s) in map) {
                while (n >= v) {
                    sb.append(s)
                    n -= v
                }
            }
            return sb.toString()
        }
    }

    private fun parseNumberingXml(xml: String): NumberingSpec {
        if (xml.isBlank()) return NumberingSpec(emptyMap(), emptyMap())
        val numToAbstract = mutableMapOf<String, String>()
        val abstractLevels = mutableMapOf<String, MutableMap<Int, NumberingLevel>>()

        runCatching {
            val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
            parser.setInput(StringReader(xml))
            var curAbstractId: String? = null
            var curIlvl: Int? = null
            var curFormat = "decimal"
            var curLvlText = ""
            var curStart = 1
            var curNumId: String? = null

            var ev = parser.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    XmlPullParser.START_TAG -> {
                        when (parser.name) {
                            "w:abstractNum" -> {
                                curAbstractId = parser.getAttributeValue(null, "w:abstractNumId")
                            }
                            "w:lvl" -> {
                                if (curAbstractId != null) {
                                    curIlvl = parser.getAttributeValue(null, "w:ilvl")?.toIntOrNull()
                                    curFormat = "decimal"
                                    curLvlText = ""
                                    curStart = 1
                                }
                            }
                            "w:numFmt" -> if (curIlvl != null) {
                                curFormat = parser.getAttributeValue(null, "w:val").orEmpty().ifBlank { "decimal" }
                            }
                            "w:lvlText" -> if (curIlvl != null) {
                                curLvlText = parser.getAttributeValue(null, "w:val").orEmpty()
                            }
                            "w:start" -> if (curIlvl != null) {
                                curStart = parser.getAttributeValue(null, "w:val")?.toIntOrNull() ?: 1
                            }
                            "w:num" -> {
                                curNumId = parser.getAttributeValue(null, "w:numId")
                            }
                            "w:abstractNumId" -> {
                                val numId = curNumId
                                if (numId != null) {
                                    val target = parser.getAttributeValue(null, "w:val").orEmpty()
                                    if (target.isNotBlank()) numToAbstract[numId] = target
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        when (parser.name) {
                            "w:lvl" -> {
                                val absId = curAbstractId
                                val lvl = curIlvl
                                if (absId != null && lvl != null) {
                                    abstractLevels.getOrPut(absId) { mutableMapOf() }[lvl] =
                                        NumberingLevel(curFormat, curLvlText, curStart)
                                }
                                curIlvl = null
                            }
                            "w:abstractNum" -> curAbstractId = null
                            "w:num" -> curNumId = null
                        }
                    }
                }
                ev = parser.next()
            }
        }
        return NumberingSpec(numToAbstract, abstractLevels)
    }

    private fun extractBlocksFromDocumentXml(
        xml: String,
        rIdToImageId: Map<String, String>,
        numberingSpec: NumberingSpec? = null,
    ): DocExtraction {
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
        parser.setInput(StringReader(xml))
        val lines = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "w:p" -> {
                        val pText = parseParagraph(parser, rIdToImageId, warnings, numberingSpec).trim()
                        if (pText.isNotEmpty()) lines.add(pText)
                    }
                    "w:tbl" -> {
                        val tableBlock = parseTable(parser, rIdToImageId, warnings)
                        if (tableBlock.isNotBlank()) lines.add(tableBlock)
                    }
                }
            }
            event = parser.next()
        }
        return DocExtraction(lines, warnings)
    }

    private fun parseParagraph(
        parser: XmlPullParser,
        rIdToImageId: Map<String, String>,
        warnings: MutableList<String>,
        numberingSpec: NumberingSpec? = null,
    ): String {
        val sb = StringBuilder()
        var inNumPr = false
        var numId = ""
        var ilvl = 0
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "w:numPr" -> {
                            inNumPr = true
                            depth++
                        }
                        "w:ilvl" -> {
                            if (inNumPr) ilvl = parser.getAttributeValue(null, "w:val")?.toIntOrNull() ?: 0
                            depth++
                        }
                        "w:numId" -> {
                            if (inNumPr) numId = parser.getAttributeValue(null, "w:val").orEmpty()
                            depth++
                        }
                        "w:t", "m:t" -> sb.append(parser.nextText())
                        "w:tab" -> sb.append(" ")
                        "w:br" -> sb.append("\n")
                        "w:object" -> {
                            warnings.add("Rumus OLE / MathType lama terdeteksi; konversi ke OMML Word agar rumus terbaca.")
                            skipTag(parser)
                        }
                        "m:oMathPara", "m:oMath" -> {
                            val isPara = parser.name == "m:oMathPara"
                            val latex = parseOmml(parser, warnings)
                            if (latex.isNotBlank()) {
                                sb.append(if (isPara) "$$${latex}$$" else "$${latex}$")
                            }
                        }
                        "a:blip", "v:imagedata" -> {
                            val rEmbed = parser.getAttributeValue(null, "r:embed")
                                ?: parser.getAttributeValue(null, "r:id")
                            val imgId = rEmbed?.let { rIdToImageId[it] }
                            if (imgId != null) sb.append(" [gambar:$imgId] ")
                            depth++
                        }
                        else -> depth++
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "w:numPr") inNumPr = false
                    depth--
                }
                XmlPullParser.END_DOCUMENT -> break
            }
        }
        val body = sb.toString()
        if (body.isBlank()) return ""
        val prefix = if (numberingSpec != null && numId.isNotBlank()) {
            numberingSpec.nextPrefix(numId, ilvl)
        } else ""
        return prefix + body
    }

    private fun parseTable(
        parser: XmlPullParser,
        rIdToImageId: Map<String, String>,
        warnings: MutableList<String>,
    ): String {
        val rows = mutableListOf<List<String>>()
        var currentRow: MutableList<String>? = null
        var currentCell = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "w:tr" -> {
                            currentRow = mutableListOf()
                            depth++
                        }
                        "w:tc" -> {
                            currentCell = StringBuilder()
                            depth++
                        }
                        "w:p" -> {
                            val text = parseParagraph(parser, rIdToImageId, warnings).trim()
                            if (text.isNotEmpty()) {
                                if (currentCell.isNotEmpty()) currentCell.append(" ")
                                currentCell.append(text.replace("|", "/").replace("\n", " "))
                            }
                        }
                        else -> depth++
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "w:tc" -> currentRow?.add(currentCell.toString().trim())
                        "w:tr" -> currentRow?.let { if (it.isNotEmpty()) rows.add(it) }
                    }
                    depth--
                }
                XmlPullParser.END_DOCUMENT -> break
            }
        }
        if (rows.isEmpty()) return ""
        return "[tabel]\n" + rows.joinToString("\n") { it.joinToString("|") } + "\n[/tabel]"
    }

    private fun parseOmml(parser: XmlPullParser, warnings: MutableList<String>): String {
        val tagName = parser.name
        val children = mutableListOf<Pair<String, String>>()
        val directText = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> {
                    val child = parser.name
                    when (child) {
                        "m:t", "w:t" -> directText.append(parser.nextText())
                        "m:num", "m:den", "m:e", "m:sup", "m:sub", "m:deg", "m:fName" -> {
                            children.add(child to parseOmml(parser, warnings))
                        }
                        "m:f", "m:sSup", "m:sSub", "m:sSubSup", "m:rad", "m:d", "m:nary", "m:acc", "m:bar", "m:func", "m:oMath" -> {
                            children.add(child to parseOmml(parser, warnings))
                        }
                        "m:fPr", "m:rPr", "m:ctrlPr", "m:radPr", "m:dPr", "m:naryPr", "m:accPr" -> skipTag(parser)
                        else -> depth++
                    }
                }
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> break
            }
        }
        val combinedChildren = children.joinToString("") { it.second }
        return when (tagName) {
            "m:f" -> {
                val num = children.firstOrNull { it.first == "m:num" }?.second.orEmpty()
                val den = children.firstOrNull { it.first == "m:den" }?.second.orEmpty()
                "\\frac{$num}{$den}"
            }
            "m:sSup" -> {
                val base = children.firstOrNull { it.first == "m:e" }?.second.orEmpty()
                val sup = children.firstOrNull { it.first == "m:sup" }?.second.orEmpty()
                "${base}^{$sup}"
            }
            "m:sSub" -> {
                val base = children.firstOrNull { it.first == "m:e" }?.second.orEmpty()
                val sub = children.firstOrNull { it.first == "m:sub" }?.second.orEmpty()
                "${base}_{$sub}"
            }
            "m:sSubSup" -> {
                val base = children.firstOrNull { it.first == "m:e" }?.second.orEmpty()
                val sub = children.firstOrNull { it.first == "m:sub" }?.second.orEmpty()
                val sup = children.firstOrNull { it.first == "m:sup" }?.second.orEmpty()
                "${base}_{$sub}^{$sup}"
            }
            "m:rad" -> {
                val deg = children.firstOrNull { it.first == "m:deg" }?.second.orEmpty()
                val body = children.firstOrNull { it.first == "m:e" }?.second.orEmpty()
                if (deg.isNotBlank()) "\\sqrt[$deg]{$body}" else "\\sqrt{$body}"
            }
            "m:d" -> {
                val inner = children.firstOrNull { it.first == "m:e" }?.second ?: combinedChildren
                "($inner)"
            }
            else -> directText.toString() + combinedChildren
        }
    }

    private fun skipTag(parser: XmlPullParser) {
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> break
            }
        }
    }

    private fun parseWordLines(
        lines: List<String>,
        warningsOut: MutableList<String>,
    ): List<ImportedQuestionItem> {
        val tagged = parseTaggedQuestions(lines)
        if (tagged.isNotEmpty()) return tagged
        val numbered = parseNumberedWordQuestions(lines)
        if (numbered.isNotEmpty()) {
            warningsOut.add("Dokumen dibaca menggunakan format penomoran standar (1. ... A. ... Kunci: ...). Periksa kesesuaian kunci sebelum menyimpan.")
        }
        return numbered
    }

    private fun parseTaggedQuestions(lines: List<String>): List<ImportedQuestionItem> {
        val result = mutableListOf<ImportedQuestionItem>()
        var currentWacana = ""
        var inWacana = false
        val wacanaBuf = StringBuilder()

        var inSoal = false
        var activeOption: String? = null
        val teksBuf = StringBuilder()
        val opsiMap = linkedMapOf<String, StringBuilder>()
        var kunciList = emptyList<String>()

        fun flushQuestion() {
            val teks = teksBuf.toString().trim()
            if (teks.isEmpty() && opsiMap.isEmpty()) return
            val cleanOpsi = opsiMap.mapValues { it.value.toString().trim() }.filterValues { it.isNotEmpty() }
            val warnings = mutableListOf<String>()
            if (cleanOpsi.size < 2) warnings.add("Kurang dari 2 opsi")
            if (kunciList.isEmpty()) warnings.add("Kunci kosong")
            result.add(
                ImportedQuestionItem(
                    no = (result.size + 1).toLong(),
                    teks = teks,
                    wacanaText = currentWacana,
                    opsi = cleanOpsi,
                    kunci = kunciList,
                    warnings = warnings,
                )
            )
            teksBuf.clear()
            opsiMap.clear()
            kunciList = emptyList()
            inSoal = false
            activeOption = null
        }

        val tagRegex = Regex("^\\[(WACANA|/WACANA|SOAL|A|B|C|D|E|KUNCI)]\\s*(.*)$", RegexOption.IGNORE_CASE)
        for (rawLine in lines) {
            val line = rawLine.trim()
            val m = tagRegex.matchEntire(line)
            if (m != null) {
                val tag = m.groupValues[1].uppercase()
                val rest = m.groupValues[2].trim()
                when (tag) {
                    "WACANA" -> {
                        inWacana = true
                        wacanaBuf.clear()
                        if (rest.isNotEmpty()) wacanaBuf.append(rest)
                    }
                    "/WACANA" -> {
                        inWacana = false
                        currentWacana = wacanaBuf.toString().trim()
                    }
                    "SOAL" -> {
                        if (inSoal) flushQuestion()
                        inSoal = true
                        activeOption = null
                        if (rest.isNotEmpty()) teksBuf.append(rest)
                    }
                    "A", "B", "C", "D", "E" -> {
                        inSoal = true
                        activeOption = tag
                        val sb = opsiMap.getOrPut(tag) { StringBuilder() }
                        if (rest.isNotEmpty()) sb.append(rest)
                    }
                    "KUNCI" -> {
                        kunciList = parseKeyString(rest)
                        activeOption = null
                    }
                }
            } else {
                when {
                    inWacana -> {
                        if (wacanaBuf.isNotEmpty()) wacanaBuf.append("\n")
                        wacanaBuf.append(line)
                    }
                    activeOption != null -> {
                        val opt = activeOption
                        if (opt != null) {
                            val sb = opsiMap.getOrPut(opt) { StringBuilder() }
                            if (sb.isNotEmpty()) sb.append("\n")
                            sb.append(line)
                        }
                    }
                    inSoal -> {
                        if (teksBuf.isNotEmpty()) teksBuf.append("\n")
                        teksBuf.append(line)
                    }
                }
            }
        }
        if (inSoal) flushQuestion()
        return result
    }

    private fun expandInlineOptions(lines: List<String>): List<String> {
        val inlineOptMarker = Regex("(?<=\\s)(?=(?:[A-Ea-e][.)]|\\([A-Ea-e]\\))\\s+)")
        val out = mutableListOf<String>()
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val parts = inlineOptMarker.split(trimmed).map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size >= 2 && parts.count { Regex("^(?:[A-Ea-e][.)]|\\([A-Ea-e]\\))\\s+").containsMatchIn(it) } >= 2) {
                out.addAll(parts)
            } else {
                out.add(trimmed)
            }
        }
        return out
    }

    private fun parseNumberedWordQuestions(lines: List<String>): List<ImportedQuestionItem> {
        val result = mutableListOf<ImportedQuestionItem>()
        val wacanaTagRegex = Regex("^\\[(WACANA|/WACANA)]\\s*(.*)$", RegexOption.IGNORE_CASE)
        val questionStartRegex = Regex(
            "^(?:soal\\s*(?:no\\.?\\s*)?|no\\.?\\s*|q\\s*)?\\(?(\\d{1,3})\\)?\\s*[.):\\-–]\\s+(.+)$",
            RegexOption.IGNORE_CASE,
        )
        val optionRegex = Regex("^(?:\\(([A-Ea-e])\\)|\\[([A-Ea-e])]|([A-Ea-e])[.):])\\s+(.+)$")
        val keyRegex = Regex(
            "^(?:kunci|jawaban|kunci\\s+jawaban|jawaban\\s+benar|answer|ans|kj|kunci\\s*[:\\-])\\s*[:\\-=]?\\s*(.+)$",
            RegexOption.IGNORE_CASE,
        )
        val answerKeySectionRegex = Regex("^(?:kunci\\s+jawaban|daftar\\s+kunci|answer\\s+key|kunci)\\s*:?\\s*$", RegexOption.IGNORE_CASE)
        val keyPairRegex = Regex("(\\d{1,3})\\s*[.):\\-\\s]+\\s*([A-Ea-e](?:\\s*[,;/]\\s*[A-Ea-e])*)")

        var currentWacana = ""
        var inWacana = false
        var inAnswerKeySection = false
        val wacanaBuf = StringBuilder()
        val trailingKeysByNo = mutableMapOf<Long, List<String>>()

        var currentNo: Long? = null
        val teksBuf = StringBuilder()
        val opsiMap = linkedMapOf<String, StringBuilder>()
        var activeOption: String? = null
        var kunciList = emptyList<String>()

        fun flush() {
            val no = currentNo ?: return
            val teks = teksBuf.toString().trim()
            val cleanOpsi = opsiMap.mapValues { it.value.toString().trim() }.filterValues { it.isNotEmpty() }
            if (teks.isEmpty() || cleanOpsi.size < 2) {
                teksBuf.clear(); opsiMap.clear(); activeOption = null; kunciList = emptyList(); currentNo = null
                return
            }
            result.add(
                ImportedQuestionItem(
                    no = no,
                    teks = teks,
                    wacanaText = currentWacana,
                    opsi = cleanOpsi,
                    kunci = kunciList,
                    warnings = emptyList(),
                )
            )
            teksBuf.clear()
            opsiMap.clear()
            activeOption = null
            kunciList = emptyList()
            currentNo = null
        }

        for (rawLine in expandInlineOptions(lines)) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val wMatch = wacanaTagRegex.matchEntire(line)
            if (wMatch != null) {
                val tag = wMatch.groupValues[1].uppercase()
                val rest = wMatch.groupValues[2].trim()
                if (tag == "WACANA") {
                    flush()
                    inAnswerKeySection = false
                    inWacana = true
                    wacanaBuf.clear()
                    if (rest.isNotEmpty()) wacanaBuf.append(rest)
                } else {
                    inWacana = false
                    currentWacana = wacanaBuf.toString().trim()
                }
                continue
            }
            if (inWacana) {
                if (wacanaBuf.isNotEmpty()) wacanaBuf.append("\n")
                wacanaBuf.append(line)
                continue
            }
            if (answerKeySectionRegex.matches(line)) {
                flush()
                inAnswerKeySection = true
                continue
            }
            if (inAnswerKeySection) {
                var matchedAny = false
                keyPairRegex.findAll(line).forEach { m ->
                    val kNo = m.groupValues[1].toLongOrNull()
                    val parsedKeys = parseKeyString(m.groupValues[2])
                    if (kNo != null && parsedKeys.isNotEmpty()) {
                        trailingKeysByNo[kNo] = parsedKeys
                        matchedAny = true
                    }
                }
                if (matchedAny) continue
            }

            val qMatch = questionStartRegex.matchEntire(line)
            val oMatch = optionRegex.matchEntire(line)
            val kMatch = keyRegex.matchEntire(line)

            when {
                qMatch != null && (activeOption == null || opsiMap.size >= 2 || kunciList.isNotEmpty()) -> {
                    flush()
                    inAnswerKeySection = false
                    currentNo = qMatch.groupValues[1].toLongOrNull() ?: (result.size + 1L)
                    teksBuf.append(qMatch.groupValues[2].trim())
                }
                oMatch != null && currentNo != null -> {
                    val letter = (oMatch.groupValues[1].ifEmpty {
                        oMatch.groupValues[2].ifEmpty { oMatch.groupValues[3] }
                    }).uppercase()
                    activeOption = letter
                    opsiMap.getOrPut(letter) { StringBuilder() }.append(oMatch.groupValues[4].trim())
                }
                kMatch != null && currentNo != null -> {
                    kunciList = parseKeyString(kMatch.groupValues[1])
                    activeOption = null
                }
                currentNo != null -> {
                    val opt = activeOption
                    if (opt != null) {
                        val sb = opsiMap.getOrPut(opt) { StringBuilder() }
                        if (sb.isNotEmpty()) sb.append("\n")
                        sb.append(line)
                    } else {
                        if (teksBuf.isNotEmpty()) teksBuf.append("\n")
                        teksBuf.append(line)
                    }
                }
            }
        }
        flush()

        // Apply trailing answer keys if any, check warnings, and guarantee unique sequential numbering
        val usedNos = mutableSetOf<Long>()
        val hasDuplicates = result.any { !usedNos.add(it.no) }
        return result.mapIndexed { idx, item ->
            val resolvedKey = if (item.kunci.isNotEmpty()) item.kunci else trailingKeysByNo[item.no].orEmpty()
            val validKey = resolvedKey.filter { it in item.opsi.keys }.distinct().sorted()
            val warnings = if (validKey.isEmpty()) listOf("Kunci kosong") else emptyList()
            item.copy(
                no = if (hasDuplicates || item.no <= 0L) (idx + 1).toLong() else item.no,
                kunci = validKey,
                warnings = warnings,
            )
        }
    }

    fun buildCsvScoreReport(ujian: UjianDoc, rows: List<MonitorRow>): String {
        val timeFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.forLanguageTag("id-ID"))
        val sb = StringBuilder()
        sb.appendLine("Ujian,${csvEscape(ujian.judul)}")
        sb.appendLine("Mapel,${csvEscape(ujian.mapel)}")
        sb.appendLine("Skema,${ujian.skema}")
        sb.appendLine()
        sb.appendLine("No,Nama Siswa,Asal Madrasah,Mapel Login,Status,Mulai,Selesai,Terjawab,Ragu,Kosong,Total Soal,Benar,Sebagian,Salah,Pelanggaran,Darurat,Tambahan Menit,Nilai,Maks,Persen")
        rows.forEachIndexed { index, r ->
            val startStr = r.mulaiMs?.let { timeFmt.format(Date(it)) } ?: ""
            val endStr = r.selesaiPadaMs?.let { timeFmt.format(Date(it)) } ?: ""
            sb.appendLine(
                listOf(
                    (index + 1).toString(),
                    csvEscape(r.nama),
                    csvEscape(r.asalMadrasah),
                    csvEscape(r.mapelLogin),
                    csvEscape(r.status),
                    csvEscape(startStr),
                    csvEscape(endStr),
                    r.terjawab.toString(),
                    r.raguCount.toString(),
                    r.belumTerjawab.toString(),
                    r.total.toString(),
                    r.benar?.toString() ?: "",
                    r.sebagian?.toString() ?: "",
                    r.salah?.toString() ?: "",
                    r.pelanggaran.toString(),
                    r.darurat.toString(),
                    r.tambahMenit.toString(),
                    r.nilai?.toString() ?: "",
                    r.maks?.toString() ?: "",
                    r.persen?.toString() ?: "",
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun buildRankingCsv(ujian: UjianDoc, ranking: List<RankingRow>): String {
        val sb = StringBuilder()
        sb.appendLine("Peringkat Mapel,${csvEscape(ujian.mapel.ifBlank { ujian.judul })}")
        sb.appendLine("Skema,${ujian.skema}")
        sb.appendLine()
        sb.appendLine("Peringkat,Predikat,Nama Siswa,Asal Madrasah,Nilai,Persen,Benar,Salah,Kosong,Pelanggaran,Durasi (detik)")
        ranking.forEach { item ->
            val r = item.row
            sb.appendLine(
                listOf(
                    item.rank.toString(),
                    csvEscape(item.predikat),
                    csvEscape(r.nama),
                    csvEscape(r.asalMadrasah.ifBlank { "-" }),
                    r.nilai?.toString() ?: "",
                    r.persen?.toString() ?: "",
                    r.benar?.toString() ?: "",
                    r.salah?.toString() ?: "",
                    r.kosong?.toString() ?: "",
                    r.pelanggaran.toString(),
                    item.durasiDetik?.toString() ?: "",
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun buildMadrasahRecapCsv(ujian: UjianDoc, recap: List<MadrasahRecapRow>): String {
        val sb = StringBuilder()
        sb.appendLine("Rekap per Madrasah,${csvEscape(ujian.mapel.ifBlank { ujian.judul })}")
        sb.appendLine()
        sb.appendLine("No,Asal Madrasah,Total Peserta,Selesai,Rata-rata Nilai,Nilai Tertinggi,Total Pelanggaran,Prestasi Terbaik")
        recap.forEachIndexed { index, m ->
            val best = if (!m.topStudentName.isNullOrBlank()) "${m.topRankLabel} (${m.topStudentName})" else "-"
            sb.appendLine(
                listOf(
                    (index + 1).toString(),
                    csvEscape(m.asalMadrasah),
                    m.totalPeserta.toString(),
                    m.selesaiCount.toString(),
                    m.rataNilai?.toString() ?: "",
                    m.nilaiTertinggi?.toString() ?: "",
                    m.totalPelanggaran.toString(),
                    csvEscape(best),
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun buildItemAnalysisCsv(ujian: UjianDoc, items: List<ItemAnalysisRow>): String {
        val sb = StringBuilder()
        sb.appendLine("Analisis Butir Soal,${csvEscape(ujian.mapel.ifBlank { ujian.judul })}")
        sb.appendLine()
        sb.appendLine("No Soal,Kunci,Responden,Benar,Sebagian,Salah,Kosong,Persen Benar,Kategori,Pilih A,Pilih B,Pilih C,Pilih D,Pilih E,Ringkasan Soal")
        items.forEach { it ->
            sb.appendLine(
                listOf(
                    it.no.toString(),
                    csvEscape(it.kunci.joinToString("/")),
                    it.totalResponden.toString(),
                    it.benarCount.toString(),
                    it.sebagianCount.toString(),
                    it.salahCount.toString(),
                    it.kosongCount.toString(),
                    it.tingkatKesukaranPct.toString(),
                    csvEscape(it.kategori),
                    (it.opsiCounts["A"] ?: 0).toString(),
                    (it.opsiCounts["B"] ?: 0).toString(),
                    (it.opsiCounts["C"] ?: 0).toString(),
                    (it.opsiCounts["D"] ?: 0).toString(),
                    (it.opsiCounts["E"] ?: 0).toString(),
                    csvEscape(it.teksRingkas),
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    private fun csvEscape(v: String): String {
        val escaped = v.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
