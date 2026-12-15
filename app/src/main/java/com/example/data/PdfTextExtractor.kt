package com.example.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream

/**
 * Ekstraktor teks PDF murni Kotlin (tanpa library pihak ketiga besar).
 * Mendukung:
 * - Stream PDF tanpa kompresi maupun FlateDecode (zlib / raw deflate).
 * - Text operator PDF standar: Tj, TJ, ', ", Td, TD, Tm, T*.
 * - String literal (...) beserta escape \n, \r, \t, \\, \(, \), dan oktal \ddd.
 * - Hex string <...> dengan dukungan ToUnicode CMap (bfchar/bfrange) dan UTF-16BE.
 */
object PdfTextExtractor {

    fun isPdfBytes(bytes: ByteArray): Boolean {
        if (bytes.size < 5) return false
        val limit = minOf(bytes.size - 4, 1024)
        for (i in 0..limit) {
            if (bytes[i] == '%'.code.toByte() &&
                bytes[i + 1] == 'P'.code.toByte() &&
                bytes[i + 2] == 'D'.code.toByte() &&
                bytes[i + 3] == 'F'.code.toByte() &&
                bytes[i + 4] == '-'.code.toByte()
            ) {
                return true
            }
        }
        return false
    }

    fun extractText(pdfBytes: ByteArray): String {
        if (!isPdfBytes(pdfBytes)) return ""

        val streams = extractAllStreams(pdfBytes)
        if (streams.isEmpty()) return ""

        // 1. Kumpulkan semua ToUnicode CMap yang ada di PDF agar PDF dari Google Docs / Word terbaca akurat.
        val toUnicodeMap = mutableMapOf<Int, String>()
        val decodedStreams = ArrayList<ByteArray>(streams.size)
        for (s in streams) {
            val decoded = decodeStreamIfNeeded(s.dict, s.rawBytes) ?: continue
            decodedStreams.add(decoded)
            val latin = decoded.toString(Charsets.ISO_8859_1)
            if (latin.contains("beginbfchar") || latin.contains("beginbfrange")) {
                parseToUnicodeCMap(latin, toUnicodeMap)
            }
        }

        // 2. Ekstrak teks dari setiap content stream yang memiliki blok BT ... ET.
        val pageTexts = mutableListOf<String>()
        for (decoded in decodedStreams) {
            val content = decoded.toString(Charsets.ISO_8859_1)
            if (!content.contains("BT") || !content.contains("ET")) continue
            if (content.contains("beginbfchar") || content.contains("beginbfrange")) continue
            val text = extractTextFromContentStream(content, toUnicodeMap).trim()
            if (text.isNotEmpty()) {
                pageTexts.add(text)
            }
        }

        return pageTexts
            .joinToString("\n")
            .lines()
            .map { normalizeWhitespace(it) }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    fun hasReadableText(extracted: String): Boolean {
        if (extracted.length < 15) return false
        val letterOrDigitCount = extracted.count { it.isLetterOrDigit() }
        return letterOrDigitCount >= 10 && letterOrDigitCount.toFloat() / extracted.length.toFloat() >= 0.35f
    }

    private data class RawPdfStream(val dict: String, val rawBytes: ByteArray)

    private fun extractAllStreams(pdfBytes: ByteArray): List<RawPdfStream> {
        val latin = pdfBytes.toString(Charsets.ISO_8859_1)
        val result = mutableListOf<RawPdfStream>()
        var searchFrom = 0
        val streamToken = "stream"
        val endStreamToken = "endstream"

        while (searchFrom < latin.length) {
            val idx = latin.indexOf(streamToken, searchFrom)
            if (idx < 0) break

            // Pastikan kata "stream" bukan bagian dari "endstream" atau identifier lain
            val prevChar = if (idx > 0) latin[idx - 1] else ' '
            if (prevChar.isLetterOrDigit()) {
                searchFrom = idx + streamToken.length
                continue
            }

            // Cek karakter tepat setelah "stream" harus CR/LF
            var dataStart = idx + streamToken.length
            when {
                dataStart + 1 < latin.length && latin[dataStart] == '\r' && latin[dataStart + 1] == '\n' -> {
                    dataStart += 2
                }
                dataStart < latin.length && (latin[dataStart] == '\n' || latin[dataStart] == '\r') -> {
                    dataStart += 1
                }
                else -> {
                    searchFrom = idx + streamToken.length
                    continue
                }
            }

            // Ambil dictionary object sebelum "stream"
            val dictStart = latin.lastIndexOf("<<", idx).coerceAtLeast((idx - 1024).coerceAtLeast(0))
            val dictEnd = latin.lastIndexOf(">>", idx).let { if (it in dictStart..idx) it + 2 else idx }
            val dict = latin.substring(dictStart, dictEnd)

            // Gunakan /Length jika valid, atau cari "endstream"
            val declaredLen = Regex("/Length\\s+(\\d+)\\b").find(dict)?.groupValues?.getOrNull(1)?.toIntOrNull()
            var dataEnd = -1
            if (declaredLen != null && declaredLen >= 0 && dataStart + declaredLen <= pdfBytes.size) {
                val afterDeclared = latin.indexOf(endStreamToken, dataStart + declaredLen)
                if (afterDeclared in (dataStart + declaredLen)..(dataStart + declaredLen + 8).coerceAtMost(latin.length)) {
                    dataEnd = dataStart + declaredLen
                }
            }
            if (dataEnd < 0) {
                val endIdx = latin.indexOf(endStreamToken, dataStart)
                if (endIdx < 0) break
                dataEnd = endIdx
                while (dataEnd > dataStart && (pdfBytes[dataEnd - 1] == '\n'.code.toByte() || pdfBytes[dataEnd - 1] == '\r'.code.toByte())) {
                    dataEnd--
                }
            }

            if (dataEnd > dataStart) {
                result.add(RawPdfStream(dict = dict, rawBytes = pdfBytes.copyOfRange(dataStart, dataEnd)))
            }
            searchFrom = (dataEnd + endStreamToken.length).coerceAtLeast(idx + streamToken.length)
        }
        return result
    }

    private fun decodeStreamIfNeeded(dict: String, rawBytes: ByteArray): ByteArray? {
        // Lewati stream gambar atau font biner murni agar hemat memori
        if (dict.contains("/Subtype /Image") || dict.contains("/Subtype/Image")) return null
        if (dict.contains("/DCTDecode") || dict.contains("/JPXDecode") || dict.contains("/CCITTFaxDecode")) return null

        val isFlate = dict.contains("/FlateDecode") || dict.contains("/Fl ") || dict.contains("/Fl/")
        if (!isFlate) return rawBytes

        // Coba zlib standar dulu, lalu fallback raw deflate
        val zlibResult = runCatching {
            InflaterInputStream(ByteArrayInputStream(rawBytes)).use { it.readBytes() }
        }.getOrNull()
        if (zlibResult != null && zlibResult.isNotEmpty()) return zlibResult

        return runCatching {
            val inflater = Inflater(true)
            try {
                InflaterInputStream(ByteArrayInputStream(rawBytes), inflater).use { it.readBytes() }
            } finally {
                inflater.end()
            }
        }.getOrNull()
    }

    private fun parseToUnicodeCMap(cmap: String, out: MutableMap<Int, String>) {
        // beginbfchar ... endbfchar
        val bfCharBlockRegex = Regex("beginbfchar(.*?)endbfchar", RegexOption.DOT_MATCHES_ALL)
        val bfCharPairRegex = Regex("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>")
        for (block in bfCharBlockRegex.findAll(cmap)) {
            for (pair in bfCharPairRegex.findAll(block.groupValues[1])) {
                val src = pair.groupValues[1].toIntOrNull(16) ?: continue
                val dst = decodeUtf16Hex(pair.groupValues[2])
                if (dst.isNotEmpty()) out[src] = dst
            }
        }

        // beginbfrange ... endbfrange
        val bfRangeBlockRegex = Regex("beginbfrange(.*?)endbfrange", RegexOption.DOT_MATCHES_ALL)
        val bfRangeSimpleRegex = Regex("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>")
        val bfRangeArrayRegex = Regex("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*\\[(.*?)]", RegexOption.DOT_MATCHES_ALL)
        for (block in bfRangeBlockRegex.findAll(cmap)) {
            val body = block.groupValues[1]
            for (m in bfRangeSimpleRegex.findAll(body)) {
                val start = m.groupValues[1].toIntOrNull(16) ?: continue
                val end = m.groupValues[2].toIntOrNull(16) ?: continue
                val targetStart = m.groupValues[3].toIntOrNull(16) ?: continue
                val count = (end - start).coerceAtMost(1024)
                for (offset in 0..count) {
                    val codePoint = targetStart + offset
                    if (codePoint in 1..0x10FFFF) {
                        out[start + offset] = String(Character.toChars(codePoint))
                    }
                }
            }
            for (m in bfRangeArrayRegex.findAll(body)) {
                val start = m.groupValues[1].toIntOrNull(16) ?: continue
                val end = m.groupValues[2].toIntOrNull(16) ?: continue
                val items = Regex("<([0-9A-Fa-f]+)>").findAll(m.groupValues[3]).map { it.groupValues[1] }.toList()
                val count = minOf(end - start + 1, items.size)
                for (offset in 0 until count) {
                    val decoded = decodeUtf16Hex(items[offset])
                    if (decoded.isNotEmpty()) out[start + offset] = decoded
                }
            }
        }
    }

    private fun extractTextFromContentStream(
        content: String,
        toUnicodeMap: Map<Int, String>,
    ): String {
        val sb = StringBuilder()
        var currentY: Double? = null
        var pos = 0

        while (pos < content.length) {
            val bt = findOperatorToken(content, "BT", pos)
            if (bt < 0) break
            val et = findOperatorToken(content, "ET", bt + 2)
            if (et < 0) break

            val block = content.substring(bt + 2, et)
            var i = 0
            val numStack = mutableListOf<Double>()
            var lastString = ""

            fun ensureNewLineIfNeeded(deltaY: Double?) {
                if (deltaY != null && kotlin.math.abs(deltaY) > 1.5 && sb.isNotEmpty() && sb.last() != '\n') {
                    sb.append('\n')
                }
            }

            while (i < block.length) {
                val ch = block[i]
                when {
                    ch.isWhitespace() -> i++
                    ch == '%' -> {
                        val nl = block.indexOf('\n', i)
                        i = if (nl < 0) block.length else nl + 1
                    }
                    ch == '(' -> {
                        val (str, nextIdx) = readLiteralString(block, i)
                        lastString = decodeLiteralBytes(str, toUnicodeMap)
                        i = nextIdx
                    }
                    ch == '<' -> {
                        if (i + 1 < block.length && block[i + 1] == '<') {
                            val closeDict = block.indexOf(">>", i + 2)
                            i = if (closeDict < 0) block.length else closeDict + 2
                        } else {
                            val close = block.indexOf('>', i + 1)
                            if (close < 0) {
                                i = block.length
                            } else {
                                val hex = block.substring(i + 1, close)
                                lastString = decodeHexString(hex, toUnicodeMap)
                                i = close + 1
                            }
                        }
                    }
                    ch == '[' -> {
                        val (arrText, nextIdx) = readTextArray(block, i, toUnicodeMap)
                        lastString = arrText
                        i = nextIdx
                    }
                    ch == '-' || ch == '+' || ch == '.' || ch.isDigit() -> {
                        val start = i
                        i++
                        while (i < block.length && (block[i].isDigit() || block[i] == '.')) i++
                        block.substring(start, i).toDoubleOrNull()?.let {
                            numStack.add(it)
                            if (numStack.size > 8) numStack.removeAt(0)
                        }
                    }
                    ch == '\'' -> {
                        if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                        sb.append(lastString)
                        lastString = ""
                        numStack.clear()
                        i++
                    }
                    ch == '"' -> {
                        if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                        sb.append(lastString)
                        lastString = ""
                        numStack.clear()
                        i++
                    }
                    else -> {
                        val start = i
                        while (i < block.length && !block[i].isWhitespace() && block[i] !in "()[]<>/{}%") i++
                        if (i == start) {
                            i++
                            continue
                        }
                        val op = block.substring(start, i)
                        when (op) {
                            "Tj", "TJ" -> {
                                if (lastString.isNotEmpty()) sb.append(lastString)
                                lastString = ""
                                numStack.clear()
                            }
                            "T*" -> {
                                if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                                numStack.clear()
                            }
                            "Td", "TD" -> {
                                val dy = numStack.lastOrNull()
                                ensureNewLineIfNeeded(dy)
                                numStack.clear()
                            }
                            "Tm" -> {
                                if (numStack.size >= 6) {
                                    val newY = numStack.last()
                                    val prevY = currentY
                                    if (prevY != null && kotlin.math.abs(newY - prevY) > 2.0) {
                                        if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                                    }
                                    currentY = newY
                                }
                                numStack.clear()
                            }
                            else -> {
                                if (op == "Tf" || op == "TL" || op == "Tc" || op == "Tw" || op == "Tz" || op == "Ts") {
                                    numStack.clear()
                                }
                            }
                        }
                    }
                }
            }
            if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
            pos = et + 2
        }

        return sb.toString()
    }

    private fun findOperatorToken(text: String, token: String, from: Int): Int {
        var idx = from
        while (idx < text.length) {
            val found = text.indexOf(token, idx)
            if (found < 0) return -1
            val beforeOk = found == 0 || !text[found - 1].isLetterOrDigit()
            val afterPos = found + token.length
            val afterOk = afterPos >= text.length || !text[afterPos].isLetterOrDigit()
            if (beforeOk && afterOk) return found
            idx = found + token.length
        }
        return -1
    }

    private fun readLiteralString(block: String, startIdx: Int): Pair<ByteArray, Int> {
        val out = ByteArrayOutputStream()
        var i = startIdx + 1
        var depth = 1
        while (i < block.length && depth > 0) {
            val ch = block[i]
            when (ch) {
                '\\' -> {
                    i++
                    if (i >= block.length) break
                    when (val esc = block[i]) {
                        'n' -> out.write('\n'.code)
                        'r' -> out.write('\r'.code)
                        't' -> out.write('\t'.code)
                        'b' -> out.write('\b'.code)
                        'f' -> out.write('\u000C'.code)
                        '(', ')', '\\' -> out.write(esc.code)
                        '\r' -> if (i + 1 < block.length && block[i + 1] == '\n') i++
                        '\n' -> Unit
                        in '0'..'7' -> {
                            val oct = StringBuilder().append(esc)
                            var k = 0
                            while (k < 2 && i + 1 < block.length && block[i + 1] in '0'..'7') {
                                i++
                                oct.append(block[i])
                                k++
                            }
                            out.write(oct.toString().toInt(8) and 0xFF)
                        }
                        else -> out.write(esc.code)
                    }
                }
                '(' -> {
                    depth++
                    out.write('('.code)
                }
                ')' -> {
                    depth--
                    if (depth > 0) out.write(')'.code)
                }
                else -> out.write(ch.code and 0xFF)
            }
            i++
        }
        return out.toByteArray() to i
    }

    private fun readTextArray(
        block: String,
        startIdx: Int,
        toUnicodeMap: Map<Int, String>,
    ): Pair<String, Int> {
        val sb = StringBuilder()
        var i = startIdx + 1
        while (i < block.length) {
            val ch = block[i]
            when {
                ch == ']' -> return sb.toString() to (i + 1)
                ch == '(' -> {
                    val (raw, nextIdx) = readLiteralString(block, i)
                    sb.append(decodeLiteralBytes(raw, toUnicodeMap))
                    i = nextIdx
                }
                ch == '<' -> {
                    val close = block.indexOf('>', i + 1)
                    if (close < 0) return sb.toString() to block.length
                    sb.append(decodeHexString(block.substring(i + 1, close), toUnicodeMap))
                    i = close + 1
                }
                ch == '-' || ch == '+' || ch == '.' || ch.isDigit() -> {
                    val numStart = i
                    i++
                    while (i < block.length && (block[i].isDigit() || block[i] == '.')) i++
                    val kern = block.substring(numStart, i).toDoubleOrNull() ?: 0.0
                    // Kerning negatif besar di array TJ biasanya berarti spasi antar kata
                    if (kern < -120.0 && sb.isNotEmpty() && sb.last() != ' ') {
                        sb.append(' ')
                    }
                }
                else -> i++
            }
        }
        return sb.toString() to i
    }

    private fun decodeLiteralBytes(raw: ByteArray, toUnicodeMap: Map<Int, String>): String {
        if (raw.isEmpty()) return ""
        if (raw.size >= 2 && raw[0] == 0xFE.toByte() && raw[1] == 0xFF.toByte()) {
            return String(raw, 2, raw.size - 2, Charsets.UTF_16BE)
        }
        if (toUnicodeMap.isNotEmpty() && raw.size % 2 == 0) {
            val mapped = decodeTwoByteWithCMap(raw, toUnicodeMap)
            if (mapped != null) return mapped
        }
        val sb = StringBuilder(raw.size)
        for (b in raw) {
            val u = b.toInt() and 0xFF
            val mapped = toUnicodeMap[u]
            if (mapped != null && toUnicodeMap.size > 4 && u !in 32..126) {
                sb.append(mapped)
            } else {
                sb.append(u.toChar())
            }
        }
        return sb.toString()
    }

    private fun decodeHexString(rawHex: String, toUnicodeMap: Map<Int, String>): String {
        val hex = rawHex.filter { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }
        if (hex.isEmpty()) return ""
        val padded = if (hex.length % 2 == 1) hex + "0" else hex
        val bytes = ByteArray(padded.length / 2) { idx ->
            padded.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        if (toUnicodeMap.isNotEmpty()) {
            if (bytes.size % 2 == 0) {
                val twoByte = decodeTwoByteWithCMap(bytes, toUnicodeMap)
                if (twoByte != null) return twoByte
            }
            val oneByteMatches = bytes.count { toUnicodeMap.containsKey(it.toInt() and 0xFF) }
            if (oneByteMatches >= bytes.size / 2) {
                return buildString {
                    for (b in bytes) {
                        val u = b.toInt() and 0xFF
                        append(toUnicodeMap[u] ?: u.toChar().toString())
                    }
                }
            }
        }
        return if (bytes.size >= 2 && bytes.size % 2 == 0 && bytes[0] == 0.toByte()) {
            String(bytes, Charsets.UTF_16BE)
        } else {
            bytes.toString(Charsets.ISO_8859_1)
        }
    }

    private fun decodeTwoByteWithCMap(bytes: ByteArray, toUnicodeMap: Map<Int, String>): String? {
        val pairCount = bytes.size / 2
        var matched = 0
        val sb = StringBuilder()
        for (i in 0 until pairCount) {
            val code = ((bytes[i * 2].toInt() and 0xFF) shl 8) or (bytes[i * 2 + 1].toInt() and 0xFF)
            val mapped = toUnicodeMap[code]
            if (mapped != null) {
                matched++
                sb.append(mapped)
            } else if (code in 32..126) {
                sb.append(code.toChar())
            }
        }
        return if (matched > 0 && matched >= pairCount / 2) sb.toString() else null
    }

    private fun decodeUtf16Hex(hex: String): String {
        val clean = hex.filter { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }
        if (clean.length < 2) return ""
        val padded = if (clean.length % 2 == 1) "0$clean" else clean
        val bytes = ByteArray(padded.length / 2) { idx ->
            padded.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
        return when {
            bytes.size == 1 -> (bytes[0].toInt() and 0xFF).toChar().toString()
            bytes.size % 2 == 0 -> String(bytes, Charsets.UTF_16BE)
            else -> bytes.toString(Charsets.UTF_8)
        }
    }

    private fun normalizeWhitespace(line: String): String {
        return line
            .replace('\u00A0', ' ')
            .replace(Regex("[\\t\\u000C ]+"), " ")
            .replace(Regex("[\\u0000-\\u0008\\u000B\\u000E-\\u001F]"), "")
            .trim()
    }
}
