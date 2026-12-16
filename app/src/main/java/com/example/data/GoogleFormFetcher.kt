package com.example.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import java.util.zip.ZipInputStream

data class GoogleFormTextEntryMeta(
    val entryId: Long,
    val label: String,
    val required: Boolean,
)

data class ParsedGoogleFormExam(
    val title: String,
    val finalUrl: String,
    val responseUrl: String,
    val fbzx: String,
    val pageHistory: String,
    val questions: List<RenderedQuestion>,
    val importedItems: List<ImportedQuestionItem>,
    val gambarMap: Map<String, String>,
    val bindings: List<GoogleFormQuestionBinding>,
    val textEntries: List<GoogleFormTextEntryMeta>,
    val requiresSignIn: Boolean = false,
    val warnings: List<String> = emptyList(),
)

object GoogleFormFetcher {

    suspend fun fetchFormAsExam(rawUrl: String): Result<ParsedGoogleFormExam> = withContext(Dispatchers.IO) {
        runCatching {
            val rawNormalized = normalizeExamFormUrl(rawUrl)
            require(rawNormalized.isNotBlank()) { "Tautan soal masih kosong." }
            val uri = runCatching { URI(rawNormalized) }.getOrNull()
                ?: throw IllegalArgumentException("Format tautan soal tidak valid.")
            val scheme = uri.scheme?.lowercase().orEmpty()
            require((scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()) {
                "Tautan harus diawali https:// atau http://."
            }
            val normalizedUrl = normalizeGoogleFormEditUrl(rawNormalized, uri)

            // 1. Google Drive folder guard & file download support
            if (isGoogleDriveFolderUrl(normalizedUrl)) {
                throw IllegalArgumentException(
                    "Tautan berupa folder Google Drive. Salin tautan langsung ke file soal (.pdf, .docx, .xlsx, .csv, .txt, atau .json)."
                )
            }
            val driveDownloadUrl = resolveGoogleDriveDownloadUrl(normalizedUrl)
            if (driveDownloadUrl != null) {
                val fetched = fetchGoogleDriveResource(driveDownloadUrl)
                if (looksLikeSignInResponse(fetched.finalUrl, fetched.bytes)) {
                    return@runCatching signInRequiredResult(fetched.finalUrl, "Google Drive")
                }
                return@runCatching parseFetchedResource(fetched, "Google Drive")
            }

            // 2. Google Sheets link (CSV + fallback XLSX)
            val sheetExportUrls = resolveGoogleSheetExportUrls(normalizedUrl)
            if (sheetExportUrls.isNotEmpty()) {
                return@runCatching fetchAndParseGoogleSheetUrls(sheetExportUrls)
            }

            // 3. Google Docs link (.docx with numbering.xml + fallback .txt)
            val docExportUrls = resolveGoogleDocExportUrls(normalizedUrl)
            if (docExportUrls.isNotEmpty()) {
                return@runCatching fetchAndParseGoogleDocUrls(docExportUrls)
            }

            // 4. Direct .pdf / .xlsx / .docx / .csv / .txt / .json URLs
            val lowerPath = uri.path?.lowercase().orEmpty()
            if (lowerPath.endsWith(".pdf") || lowerPath.endsWith(".xlsx") || lowerPath.endsWith(".docx") ||
                lowerPath.endsWith(".csv") || lowerPath.endsWith(".txt") || lowerPath.endsWith(".json")
            ) {
                val fetched = httpGetResourceFollowingRedirects(normalizedUrl)
                if (looksLikeSignInResponse(fetched.finalUrl, fetched.bytes)) {
                    return@runCatching signInRequiredResult(fetched.finalUrl)
                }
                return@runCatching parseFetchedResource(fetched, "Tautan Soal")
            }

            // 5. Google Forms (including forms.gle redirects), Drive redirects, or extensionless JSON/CSV/TXT/DOCX/XLSX/PDF links
            val fetched = httpGetResourceFollowingRedirects(normalizedUrl)
            if (looksLikeSignInResponse(fetched.finalUrl, fetched.bytes)) {
                return@runCatching signInRequiredResult(fetched.finalUrl)
            }
            // If a short link redirected into Google Drive / Sheets / Docs, handle it seamlessly
            val redirectedDrive = resolveGoogleDriveDownloadUrl(fetched.finalUrl)
            if (redirectedDrive != null && !fetched.finalUrl.contains("export=download", ignoreCase = true)) {
                val driveFetched = fetchGoogleDriveResource(redirectedDrive)
                if (looksLikeSignInResponse(driveFetched.finalUrl, driveFetched.bytes)) {
                    return@runCatching signInRequiredResult(driveFetched.finalUrl, "Google Drive")
                }
                return@runCatching parseFetchedResource(driveFetched, "Google Drive")
            }
            val redirectedSheets = resolveGoogleSheetExportUrls(fetched.finalUrl)
            if (redirectedSheets.isNotEmpty()) {
                return@runCatching fetchAndParseGoogleSheetUrls(redirectedSheets)
            }
            val redirectedDocs = resolveGoogleDocExportUrls(fetched.finalUrl)
            if (redirectedDocs.isNotEmpty()) {
                return@runCatching fetchAndParseGoogleDocUrls(redirectedDocs)
            }

            parseFetchedResource(fetched, "Tautan Soal")
        }
    }

    private fun fetchAndParseGoogleSheetUrls(sheetExportUrls: List<String>): ParsedGoogleFormExam {
        var lastErr: Throwable? = null
        for (exportUrl in sheetExportUrls) {
            val fetchedRes = runCatching { httpGetResourceFollowingRedirects(exportUrl) }
            if (fetchedRes.isFailure) {
                lastErr = fetchedRes.exceptionOrNull()
                continue
            }
            val fetched = fetchedRes.getOrThrow()
            if (looksLikeSignInResponse(fetched.finalUrl, fetched.bytes)) {
                return signInRequiredResult(fetched.finalUrl, "Google Sheets")
            }
            val bundleRes = runCatching {
                if (isZipBytes(fetched.bytes)) {
                    ExamImporter.parseXlsxBytes(fetched.bytes, "Google Sheets")
                } else {
                    val text = fetched.bytes.toString(Charsets.UTF_8)
                    if (looksLikeHtmlPage(text)) {
                        val extractedCsv = extractCsvFromPublishedSheetHtml(text)
                        if (extractedCsv != null) {
                            ExamImporter.parseCsvText(extractedCsv, "Google Sheets")
                        } else {
                            throw IllegalArgumentException(
                                "Google Sheets belum dibuka untuk publik. Ubah akses berbagi menjadi 'Siapa saja yang memiliki link dapat melihat'."
                            )
                        }
                    } else {
                        ExamImporter.parseCsvText(text, "Google Sheets")
                    }
                }
            }
            if (bundleRes.isSuccess) {
                return bundleToParsedExam(bundleRes.getOrThrow(), fetched.finalUrl)
            }
            lastErr = bundleRes.exceptionOrNull()
        }
        throw (lastErr ?: IllegalArgumentException(
            "Gagal membaca soal dari Google Sheets. Pastikan sheet disetel publik dan memiliki kolom Soal, A, B, C, D, Kunci."
        ))
    }

    private fun extractCsvFromPublishedSheetHtml(html: String): String? {
        val trMatches = Regex("<tr\\b[^>]*>(.*?)</tr>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .findAll(html)
            .toList()
        if (trMatches.size < 2) return null
        val cellRegex = Regex("<t[dh]\\b[^>]*>(.*?)</t[dh]>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val tagRegex = Regex("<[^>]+>")
        val rows = trMatches.mapNotNull { tr ->
            val cells = cellRegex.findAll(tr.groupValues[1]).map { td ->
                val raw = decodeBasicHtmlEntities(td.groupValues[1].replace(tagRegex, " "))
                    .replace(Regex("\\s+"), " ")
                    .trim()
                "\"" + raw.replace("\"", "\"\"") + "\""
            }.toList()
            if (cells.size >= 4) cells.joinToString(",") else null
        }
        return if (rows.size >= 2) rows.joinToString("\n") else null
    }

    private fun fetchAndParseGoogleDocUrls(docExportUrls: List<String>): ParsedGoogleFormExam {
        var lastErr: Throwable? = null
        for (exportUrl in docExportUrls) {
            val fetchedRes = runCatching { httpGetResourceFollowingRedirects(exportUrl) }
            if (fetchedRes.isFailure) {
                lastErr = fetchedRes.exceptionOrNull()
                continue
            }
            val fetched = fetchedRes.getOrThrow()
            if (looksLikeSignInResponse(fetched.finalUrl, fetched.bytes)) {
                return signInRequiredResult(fetched.finalUrl, "Google Docs")
            }
            val parsedBundle = runCatching {
                when {
                    isZipBytes(fetched.bytes) -> ExamImporter.parseDocxBytes(fetched.bytes, "Google Docs")
                    PdfTextExtractor.isPdfBytes(fetched.bytes) -> parsePdfBytesToBundle(fetched.bytes, "Google Docs", fetched.finalUrl)
                    else -> parseGoogleDocTextOrHtmlToBundle(fetched.bytes.toString(Charsets.UTF_8), fetched.finalUrl)
                }
            }
            if (parsedBundle.isSuccess) {
                return bundleToParsedExam(parsedBundle.getOrThrow(), fetched.finalUrl)
            }
            lastErr = parsedBundle.exceptionOrNull()
        }
        throw (lastErr ?: IllegalArgumentException(
            "Gagal mengambil soal dari tautan Google Docs. Pastikan akses dokumen disetel publik dan gunakan format [SOAL] atau penomoran 1. A-D."
        ))
    }

    private fun parsePdfBytesToBundle(bytes: ByteArray, title: String, sourceLabel: String): ImportedExamBundle {
        val extracted = PdfTextExtractor.extractText(bytes)
        if (!PdfTextExtractor.hasReadableText(extracted)) {
            throw IllegalArgumentException(
                "PDF berupa gambar/hasil scan tanpa teks yang bisa dibaca. Gunakan PDF berbasis teks, Google Docs, Google Sheets, atau Word (.docx)."
            )
        }
        return ExamImporter.parsePlainTextQuestions(
            rawText = extracted,
            title = title,
            sourceLabel = sourceLabel,
        )
    }

    fun parseGoogleSheetCsv(csvText: String, resolvedUrl: String = "Google Sheets"): ParsedGoogleFormExam {
        val bundle = ExamImporter.parseCsvText(csvText, "Google Sheets")
        return bundleToParsedExam(bundle, resolvedUrl)
    }

    fun parseGoogleDocTextOrHtml(body: String, resolvedUrl: String = "Google Docs"): ParsedGoogleFormExam {
        val bundle = parseGoogleDocTextOrHtmlToBundle(body, resolvedUrl)
        return bundleToParsedExam(bundle, resolvedUrl)
    }

    private fun parseGoogleDocTextOrHtmlToBundle(body: String, resolvedUrl: String): ImportedExamBundle {
        val cleanText = if (looksLikeHtmlPage(body)) {
            extractTextFromPublishedDocHtml(body)
        } else {
            body
        }
        val title = extractHtmlMetaTitle(body)?.takeIf { it.isNotBlank() } ?: "Google Docs"
        return ExamImporter.parsePlainTextQuestions(
            rawText = cleanText,
            title = title,
            sourceLabel = resolvedUrl,
        )
    }

    private fun bundleToParsedExam(bundle: ImportedExamBundle, resolvedUrl: String): ParsedGoogleFormExam {
        val rendered = bundle.questions.map { item ->
            RenderedQuestion(
                no = item.no,
                wacana = item.wacanaText,
                multi = item.kunci.size > 1,
                teks = item.teks,
                opsi = item.opsi.entries.map { (k, v) -> RenderedOption(key = k, teks = v) },
            )
        }
        return ParsedGoogleFormExam(
            title = bundle.title,
            finalUrl = resolvedUrl,
            responseUrl = "",
            fbzx = "",
            pageHistory = "0",
            questions = rendered,
            importedItems = bundle.questions,
            gambarMap = bundle.imagesDataUriById,
            bindings = emptyList(),
            textEntries = emptyList(),
            requiresSignIn = false,
            warnings = bundle.globalWarnings,
        )
    }

    internal data class FetchedResource(
        val finalUrl: String,
        val bytes: ByteArray,
        val contentType: String = "",
        val fileName: String = "",
    )

    internal fun isGoogleDriveFolderUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return false
        val host = uri.host?.lowercase().orEmpty()
        val path = uri.path?.lowercase().orEmpty()
        return host.contains("drive.google.com") && path.contains("/drive/folders/")
    }

    internal fun resolveGoogleDriveDownloadUrl(rawUrl: String): String? {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return null
        val host = uri.host?.lowercase().orEmpty()
        if (!host.contains("drive.google.com") && !host.contains("drive.usercontent.google.com")) {
            return null
        }
        val path = uri.path.orEmpty()
        if (path.contains("/drive/folders/")) return null

        val fileIdFromPath = Regex("/file/(?:u/\\d+/)?d/([^/?#]+)").find(path)?.groupValues?.getOrNull(1)
        val fileIdFromQuery = Regex("(?:^|[?&#])id=([^&#]+)").find(rawUrl)?.groupValues?.getOrNull(1)
        val fileId = (fileIdFromPath ?: fileIdFromQuery)?.trim().orEmpty()
        if (fileId.isBlank() || fileId.equals("e", ignoreCase = true)) return null
        return "https://drive.google.com/uc?export=download&id=$fileId"
    }

    private fun fetchGoogleDriveResource(downloadUrl: String): FetchedResource {
        val initial = httpGetResourceFollowingRedirects(downloadUrl)
        if (isZipBytes(initial.bytes) || PdfTextExtractor.isPdfBytes(initial.bytes)) return initial
        val preview = initial.bytes.take(12_000).toByteArray().toString(Charsets.UTF_8)
        if (!looksLikeHtmlPage(preview)) return initial
        // Handle Google Drive virus-scan / large file confirmation page
        val confirmUrl = extractDriveConfirmUrl(preview, initial.finalUrl)
        if (!confirmUrl.isNullOrBlank()) {
            return httpGetResourceFollowingRedirects(confirmUrl)
        }
        return initial
    }

    private fun extractDriveConfirmUrl(html: String, baseUrl: String): String? {
        val actionMatch = Regex(
            "<form[^>]*action=[\"']([^\"']*download[^\"']*)[\"'][^>]*>(.*?)</form>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        ).find(html)
        if (actionMatch != null) {
            val action = decodeBasicHtmlEntities(actionMatch.groupValues[1])
            val formBody = actionMatch.groupValues[2]
            val params = Regex("<input[^>]*name=[\"']([^\"']+)[\"'][^>]*value=[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE)
                .findAll(formBody)
                .map { m ->
                    "${URLEncoder.encode(m.groupValues[1], "UTF-8")}=${URLEncoder.encode(decodeBasicHtmlEntities(m.groupValues[2]), "UTF-8")}"
                }
                .joinToString("&")
            val resolvedAction = runCatching { URI(baseUrl).resolve(action).toString() }.getOrDefault(action)
            return if (params.isNotBlank()) {
                val sep = if (resolvedAction.contains("?")) "&" else "?"
                "$resolvedAction$sep$params"
            } else {
                resolvedAction
            }
        }
        val hrefMatch = Regex(
            "href=[\"']([^\"']*(?:confirm=|export=download)[^\"']*)[\"']",
            RegexOption.IGNORE_CASE,
        ).find(html)?.groupValues?.getOrNull(1)
        return hrefMatch?.let {
            val decoded = decodeBasicHtmlEntities(it)
            runCatching { URI(baseUrl).resolve(decoded).toString() }.getOrDefault(decoded)
        }
    }

    private fun parseFetchedResource(fetched: FetchedResource, sourceLabel: String): ParsedGoogleFormExam {
        val lowerName = fetched.fileName.lowercase()
        val lowerPath = runCatching { URI(fetched.finalUrl).path?.lowercase().orEmpty() }.getOrDefault("")
        val lowerType = fetched.contentType.lowercase()

        // 0. PDF file (.pdf, application/pdf, or %PDF- header)
        if (PdfTextExtractor.isPdfBytes(fetched.bytes) ||
            lowerName.endsWith(".pdf") ||
            lowerPath.endsWith(".pdf") ||
            lowerType.contains("application/pdf")
        ) {
            val pdfTitle = fetched.fileName.substringBeforeLast('.').takeIf { it.isNotBlank() } ?: "$sourceLabel (PDF)"
            val bundle = parsePdfBytesToBundle(fetched.bytes, pdfTitle, fetched.finalUrl)
            return bundleToParsedExam(bundle, fetched.finalUrl)
        }

        // 1. ZIP-based Office formats (.docx / .xlsx)
        if (isZipBytes(fetched.bytes)) {
            val officeType = detectZipOfficeType(fetched.bytes)
            val bundle = when {
                officeType == "xlsx" || lowerName.endsWith(".xlsx") || lowerPath.endsWith(".xlsx") ->
                    ExamImporter.parseXlsxBytes(fetched.bytes, "$sourceLabel (Excel)")
                officeType == "docx" || lowerName.endsWith(".docx") || lowerPath.endsWith(".docx") ->
                    ExamImporter.parseDocxBytes(fetched.bytes, "$sourceLabel (Word)")
                else -> throw IllegalArgumentException("File ZIP pada tautan bukan dokumen soal .docx atau .xlsx.")
            }
            return bundleToParsedExam(bundle, fetched.finalUrl)
        }

        val body = fetched.bytes.toString(Charsets.UTF_8)
        val trimmed = body.trimStart()

        // 2. JSON object or array
        if (trimmed.startsWith("{") || trimmed.startsWith("[") ||
            lowerName.endsWith(".json") || lowerPath.endsWith(".json") || lowerType.contains("application/json")
        ) {
            return parseFormOrJsonResponse(
                body = body,
                resolvedUrl = fetched.finalUrl,
                imageDownloader = ::downloadAndEncodeImageDataUri,
            )
        }

        // 3. Google Form HTML or login wall
        if (body.contains("FB_PUBLIC_LOAD_DATA_") || looksLikeHtmlPage(trimmed)) {
            if (body.contains("FB_PUBLIC_LOAD_DATA_")) {
                return parseFormOrJsonResponse(
                    body = body,
                    resolvedUrl = fetched.finalUrl,
                    imageDownloader = ::downloadAndEncodeImageDataUri,
                )
            }
            val looksLikeSignIn = body.contains("ServiceLogin", ignoreCase = true) ||
                body.contains("accounts.google.com", ignoreCase = true)
            if (looksLikeSignIn) {
                return signInRequiredResult(fetched.finalUrl, sourceLabel)
            }
            if (sourceLabel == "Google Drive" || sourceLabel == "Google Docs") {
                val bundle = runCatching { parseGoogleDocTextOrHtmlToBundle(body, fetched.finalUrl) }.getOrNull()
                if (bundle != null && bundle.questions.isNotEmpty()) {
                    return bundleToParsedExam(bundle, fetched.finalUrl)
                }
                throw IllegalArgumentException(
                    "$sourceLabel belum dibuka untuk publik atau bukan file soal yang didukung (.docx, .xlsx, .csv, .txt, .json)."
                )
            }
            throw IllegalArgumentException("Halaman tautan tidak memuat struktur soal Google Form atau dokumen soal publik.")
        }

        // 4. CSV (by extension, MIME, or header sniffing)
        if (lowerName.endsWith(".csv") || lowerPath.endsWith(".csv") || lowerType.contains("text/csv") || looksLikeCsvExam(trimmed)) {
            val csvRes = runCatching { ExamImporter.parseCsvText(body, "$sourceLabel (CSV)") }
            if (csvRes.isSuccess && csvRes.getOrThrow().questions.isNotEmpty()) {
                return bundleToParsedExam(csvRes.getOrThrow(), fetched.finalUrl)
            }
        }

        // 5. Plain text formatted questions (.txt or text/plain)
        val txtTitle = fetched.fileName.substringBeforeLast('.').takeIf { it.isNotBlank() } ?: sourceLabel
        val txtBundle = ExamImporter.parsePlainTextQuestions(
            rawText = body,
            title = txtTitle,
            sourceLabel = fetched.finalUrl,
        )
        if (txtBundle.questions.isNotEmpty()) {
            return bundleToParsedExam(txtBundle, fetched.finalUrl)
        }
        throw IllegalArgumentException("Isi tautan tidak mengandung format soal yang dikenali (gunakan format 1. A-D, [SOAL], CSV, JSON, atau Google Form publik).")
    }

    private fun detectZipOfficeType(bytes: ByteArray): String? {
        return runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name.lowercase()
                    if (name == "word/document.xml") return@use "docx"
                    if (name == "xl/workbook.xml") return@use "xlsx"
                    entry = zis.nextEntry
                }
                null
            }
        }.getOrNull()
    }

    private fun looksLikeCsvExam(text: String): Boolean {
        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() }?.lowercase().orEmpty()
        if (!firstLine.contains(",") && !firstLine.contains(";")) return false
        return firstLine.contains("soal") || firstLine.contains("pertanyaan") ||
            (firstLine.contains("a") && firstLine.contains("b") && firstLine.contains("c"))
    }

    internal fun resolveGoogleSheetExportUrl(rawUrl: String): String? =
        resolveGoogleSheetExportUrls(rawUrl).firstOrNull()

    internal fun resolveGoogleSheetExportUrls(rawUrl: String): List<String> {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return emptyList()
        val host = uri.host?.lowercase().orEmpty()
        if (!host.contains("docs.google.com")) return emptyList()
        val path = uri.path.orEmpty()
        if (!path.contains("/spreadsheets/")) return emptyList()

        val gid = Regex("(?:^|[?&#])gid=(\\d+)")
            .find(rawUrl)
            ?.groupValues
            ?.getOrNull(1)

        val pubMatch = Regex("/spreadsheets/(?:u/\\d+/)?d/e/([^/?#]+)").find(path)
        if (pubMatch != null) {
            val pubId = pubMatch.groupValues[1]
            val csvUrl = buildString {
                append("https://docs.google.com/spreadsheets/d/e/")
                append(pubId)
                append("/pub?output=csv")
                if (!gid.isNullOrBlank()) {
                    append("&single=true&gid=")
                    append(gid)
                }
            }
            return listOf(csvUrl)
        }

        val idMatch = Regex("/spreadsheets/(?:u/\\d+/)?d/([^/?#]+)").find(path) ?: return emptyList()
        val sheetId = idMatch.groupValues[1]
        if (sheetId == "e" || sheetId.isBlank()) return emptyList()
        val csvUrl = buildString {
            append("https://docs.google.com/spreadsheets/d/")
            append(sheetId)
            append("/export?format=csv")
            if (!gid.isNullOrBlank()) {
                append("&gid=")
                append(gid)
            }
        }
        val xlsxUrl = "https://docs.google.com/spreadsheets/d/$sheetId/export?format=xlsx"
        return listOf(csvUrl, xlsxUrl)
    }

    internal fun resolveGoogleDocExportUrls(rawUrl: String): List<String> {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return emptyList()
        val host = uri.host?.lowercase().orEmpty()
        if (!host.contains("docs.google.com")) return emptyList()
        val path = uri.path.orEmpty()
        if (!path.contains("/document/")) return emptyList()

        val pubMatch = Regex("/document/(?:u/\\d+/)?d/e/([^/?#]+)").find(path)
        if (pubMatch != null) {
            val pubId = pubMatch.groupValues[1]
            return listOf("https://docs.google.com/document/d/e/$pubId/pub")
        }

        val idMatch = Regex("/document/(?:u/\\d+/)?d/([^/?#]+)").find(path) ?: return emptyList()
        val docId = idMatch.groupValues[1]
        if (docId == "e" || docId.isBlank()) return emptyList()
        return listOf(
            "https://docs.google.com/document/d/$docId/export?format=docx",
            "https://docs.google.com/document/d/$docId/export?format=txt",
        )
    }

    internal fun extractTextFromPublishedDocHtml(html: String): String {
        val withoutScripts = html
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "\n")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "\n")
            .replace(Regex("<head[^>]*>.*?</head>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "\n")
        val withLineBreaks = withoutScripts
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</(?:p|div|li|tr|h[1-6])>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<(?:p|div|li|h[1-6])[^>]*>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</(?:td|th)>", RegexOption.IGNORE_CASE), " | ")
        val stripped = withLineBreaks.replace(Regex("<[^>]+>"), "")
        return decodeBasicHtmlEntities(stripped)
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    private fun decodeBasicHtmlEntities(text: String): String {
        return text
            .replace("&nbsp;", " ")
            .replace("&#160;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
    }

    private fun isZipBytes(bytes: ByteArray): Boolean {
        return bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
    }

    private fun looksLikeHtmlPage(text: String): Boolean {
        val head = text.trimStart().take(300).lowercase()
        return head.startsWith("<!doctype") || head.startsWith("<html")
    }

    private fun looksLikeSignInResponse(finalUrl: String, bytes: ByteArray): Boolean {
        val finalHost = runCatching { URI(finalUrl).host?.lowercase().orEmpty() }.getOrDefault("")
        if (finalHost.contains("accounts.google.com")) return true
        if (isZipBytes(bytes)) return false
        val preview = bytes.take(6_000).toByteArray().toString(Charsets.UTF_8)
        return looksLikeHtmlPage(preview) && (
            preview.contains("ServiceLogin", ignoreCase = true) ||
                preview.contains("accounts.google.com", ignoreCase = true)
            )
    }

    private fun signInRequiredResult(finalUrl: String, label: String = "Google Form"): ParsedGoogleFormExam {
        return ParsedGoogleFormExam(
            title = label,
            finalUrl = finalUrl,
            responseUrl = "",
            fbzx = "",
            pageHistory = "0",
            questions = emptyList(),
            importedItems = emptyList(),
            gambarMap = emptyMap(),
            bindings = emptyList(),
            textEntries = emptyList(),
            requiresSignIn = true,
        )
    }

    fun parseFormOrJsonResponse(
        body: String,
        resolvedUrl: String,
        imageDownloader: (String) -> String? = { null },
    ): ParsedGoogleFormExam {
        val trimmed = body.trimStart()
        if (trimmed.startsWith("{")) {
            return bundleToParsedExam(ExamImporter.parseSeedJson(trimmed, resolvedUrl), resolvedUrl)
        }
        if (trimmed.startsWith("[")) {
            val wrapped = "{\"ujian\":{\"judul\":\"Soal JSON\"},\"soal\":$trimmed}"
            return bundleToParsedExam(ExamImporter.parseSeedJson(wrapped, resolvedUrl), resolvedUrl)
        }

        val fbJson = extractFbPublicLoadDataJson(body)
        if (fbJson == null) {
            val looksLikeSignIn = body.contains("ServiceLogin", ignoreCase = true) ||
                body.contains("accounts.google.com", ignoreCase = true)
            if (looksLikeSignIn) {
                return ParsedGoogleFormExam(
                    title = "Google Form",
                    finalUrl = resolvedUrl,
                    responseUrl = "",
                    fbzx = "",
                    pageHistory = "0",
                    questions = emptyList(),
                    importedItems = emptyList(),
                    gambarMap = emptyMap(),
                    bindings = emptyList(),
                    textEntries = emptyList(),
                    requiresSignIn = true,
                )
            }
            throw IllegalArgumentException("Halaman tautan tidak memuat struktur soal Google Form publik.")
        }

        return parseFbPublicLoadData(
            fbJson = fbJson,
            html = body,
            resolvedUrl = resolvedUrl,
            imageDownloader = imageDownloader,
        )
    }

    internal fun extractFbPublicLoadDataJson(html: String): String? {
        val markerIdx = html.indexOf("FB_PUBLIC_LOAD_DATA_")
        if (markerIdx < 0) return null
        val startBracket = html.indexOf('[', startIndex = markerIdx)
        if (startBracket < 0) return null

        var depth = 0
        var inString = false
        var escaped = false
        for (i in startBracket until html.length) {
            val ch = html[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (inString) {
                when (ch) {
                    '\\' -> escaped = true
                    '"' -> inString = false
                }
                continue
            }
            when (ch) {
                '"' -> inString = true
                '[' -> depth++
                ']' -> {
                    depth--
                    if (depth == 0) {
                        return html.substring(startBracket, i + 1)
                    }
                }
            }
        }
        return null
    }

    private fun parseFbPublicLoadData(
        fbJson: String,
        html: String,
        resolvedUrl: String,
        imageDownloader: (String) -> String?,
    ): ParsedGoogleFormExam {
        val root = JSONArray(fbJson)
        val formData = root.optJSONArray(1)
        val formDesc = formData.optCleanString(0)
        val metaTitle = extractHtmlMetaTitle(html)
        val rawTitle = formData.optCleanString(8)
            .ifBlank { root.optCleanString(3) }
            .ifBlank { metaTitle.orEmpty() }
            .ifBlank { "Ujian Google Form" }

        val itemsArray = formData?.optJSONArray(1)
            ?: throw IllegalArgumentException("Daftar pertanyaan Google Form kosong.")

        val renderedList = mutableListOf<RenderedQuestion>()
        val importedList = mutableListOf<ImportedQuestionItem>()
        val bindingsList = mutableListOf<GoogleFormQuestionBinding>()
        val textEntriesList = mutableListOf<GoogleFormTextEntryMeta>()
        val gambarMap = mutableMapOf<String, String>()
        val warnings = mutableListOf<String>()

        var activeWacana = if (formDesc.length >= 40) formDesc else ""
        var pendingImageTag = ""
        val urlRegex = Regex("https://[^\"\\\\\\s]+")
        var pageIndex = 0
        val pageIndices = mutableListOf(0)

        for (i in 0 until itemsArray.length()) {
            val item = itemsArray.optJSONArray(i) ?: continue
            val itemTitle = item.optCleanString(1)
            val itemDesc = item.optCleanString(2)
            val itemType = item.optInt(3, -1)

            when (itemType) {
                // Section / Title / Passage block
                6, 8 -> {
                    if (itemType == 8) {
                        pageIndex++
                        pageIndices.add(pageIndex)
                    }
                    val combined = listOf(itemTitle, itemDesc)
                        .filter { it.isNotBlank() && !it.equals("Bagian tanpa judul", ignoreCase = true) }
                        .joinToString("\n")
                    activeWacana = combined
                    pendingImageTag = ""
                }

                // Standalone Image block preceding a question
                11 -> {
                    val imgUrl = findFirstImageUrl(item, urlRegex)
                    val imgTag = if (imgUrl != null) {
                        downloadImageAsTag(imgUrl, gambarMap, imageDownloader)
                    } else null
                    val caption = itemTitle.takeIf { it.isNotBlank() }
                    pendingImageTag = listOfNotNull(caption, imgTag).joinToString("\n")
                }

                // Short text / Paragraph (e.g. Nama Siswa, Asal Madrasah)
                0, 1 -> {
                    val inputs = item.optJSONArray(4)
                    val firstInput = inputs?.optJSONArray(0)
                    val entryId = firstInput?.optLong(0, -1L) ?: -1L
                    val required = firstInput?.optInt(2, 0) == 1
                    if (entryId > 0L) {
                        textEntriesList.add(
                            GoogleFormTextEntryMeta(
                                entryId = entryId,
                                label = itemTitle,
                                required = required,
                            )
                        )
                    }
                }

                // Linear Scale (5)
                5 -> {
                    val inputs = item.optJSONArray(4)
                    val firstInput = inputs?.optJSONArray(0)
                    val entryId = firstInput?.optLong(0, -1L) ?: -1L
                    val rawChoices = firstInput?.optJSONArray(1) ?: continue
                    val optionEntries = linkedMapOf<String, String>()
                    var letterIdx = 0
                    for (c in 0 until rawChoices.length()) {
                        val choiceArr = rawChoices.optJSONArray(c) ?: continue
                        val label = choiceArr.optCleanString(0)
                        if (label.isEmpty()) continue
                        val key = if (letterIdx < 26) ('A' + letterIdx).toString() else "O${letterIdx + 1}"
                        optionEntries[key] = label
                        letterIdx++
                    }
                    if (optionEntries.size < 2) continue
                    val questionNo = (renderedList.size + 1).toLong()
                    val prompt = listOfNotNull(
                        pendingImageTag.takeIf { it.isNotBlank() },
                        itemTitle.ifBlank { "Skala $questionNo" },
                    ).joinToString("\n")
                    pendingImageTag = ""
                    renderedList.add(
                        RenderedQuestion(
                            no = questionNo,
                            wacana = activeWacana,
                            multi = false,
                            teks = prompt,
                            opsi = optionEntries.map { (k, teks) -> RenderedOption(key = k, teks = teks) },
                        )
                    )
                    importedList.add(
                        ImportedQuestionItem(
                            no = questionNo,
                            teks = prompt,
                            wacanaText = activeWacana,
                            opsi = optionEntries,
                            kunci = emptyList(),
                            warnings = listOf("Kunci kosong"),
                        )
                    )
                    if (entryId > 0L) {
                        bindingsList.add(
                            GoogleFormQuestionBinding(
                                questionNo = questionNo,
                                entryId = entryId,
                                keyToOptionLabel = optionEntries,
                            )
                        )
                    }
                }

                // Multiple Choice Grid / Checkbox Grid (7)
                7 -> {
                    val rows = item.optJSONArray(4) ?: continue
                    for (r in 0 until rows.length()) {
                        val rowArr = rows.optJSONArray(r) ?: continue
                        val entryId = rowArr.optLong(0, -1L)
                        val rawCols = rowArr.optJSONArray(1) ?: continue
                        val rowLabel = rowArr.optJSONArray(3)?.optCleanString(0).orEmpty()
                        val isMultiRow = rowArr.optInt(11, 0) == 1
                        val optionEntries = linkedMapOf<String, String>()
                        var letterIdx = 0
                        for (c in 0 until rawCols.length()) {
                            val colArr = rawCols.optJSONArray(c) ?: continue
                            val label = colArr.optCleanString(0)
                            if (label.isEmpty()) continue
                            val key = if (letterIdx < 26) ('A' + letterIdx).toString() else "O${letterIdx + 1}"
                            optionEntries[key] = label
                            letterIdx++
                        }
                        if (optionEntries.size < 2) continue
                        val questionNo = (renderedList.size + 1).toLong()
                        val prompt = buildString {
                            if (pendingImageTag.isNotBlank()) {
                                append(pendingImageTag)
                                append("\n")
                            }
                            append(itemTitle.ifBlank { "Pertanyaan Grid" })
                            if (rowLabel.isNotBlank()) {
                                append(" — ")
                                append(rowLabel)
                            }
                        }
                        renderedList.add(
                            RenderedQuestion(
                                no = questionNo,
                                wacana = activeWacana,
                                multi = isMultiRow,
                                teks = prompt,
                                opsi = optionEntries.map { (k, teks) -> RenderedOption(key = k, teks = teks) },
                            )
                        )
                        importedList.add(
                            ImportedQuestionItem(
                                no = questionNo,
                                teks = prompt,
                                wacanaText = activeWacana,
                                opsi = optionEntries,
                                kunci = emptyList(),
                                warnings = listOf("Kunci kosong"),
                            )
                        )
                        if (entryId > 0L) {
                            bindingsList.add(
                                GoogleFormQuestionBinding(
                                    questionNo = questionNo,
                                    entryId = entryId,
                                    keyToOptionLabel = optionEntries,
                                )
                            )
                        }
                    }
                    pendingImageTag = ""
                }

                // Multiple Choice (2), Dropdown (3), Checkboxes (4)
                2, 3, 4 -> {
                    val inputs = item.optJSONArray(4)
                    val firstInput = inputs?.optJSONArray(0)
                    val entryId = firstInput?.optLong(0, -1L) ?: -1L
                    val rawChoices = firstInput?.optJSONArray(1) ?: continue

                    val optionEntries = linkedMapOf<String, String>()
                    var letterIdx = 0
                    for (c in 0 until rawChoices.length()) {
                        val choiceArr = rawChoices.optJSONArray(c) ?: continue
                        val label = choiceArr.optCleanString(0)
                        val isOther = choiceArr.optInt(4, 0) == 1
                        if (label.isEmpty() || isOther) continue
                        val key = if (letterIdx < 26) {
                            ('A' + letterIdx).toString()
                        } else {
                            "O${letterIdx + 1}"
                        }
                        optionEntries[key] = label
                        letterIdx++
                    }

                    if (optionEntries.size < 2) continue

                    val questionNo = (renderedList.size + 1).toLong()
                    val embeddedImgUrl = findFirstImageUrl(item, urlRegex)
                    val embeddedImgTag = if (embeddedImgUrl != null) {
                        downloadImageAsTag(embeddedImgUrl, gambarMap, imageDownloader)
                    } else null

                    val combinedWacana = listOf(activeWacana, itemDesc)
                        .filter { it.isNotBlank() }
                        .distinct()
                        .joinToString("\n\n")

                    val fullPrompt = listOfNotNull(
                        pendingImageTag.takeIf { it.isNotBlank() },
                        itemTitle.ifBlank { "Pertanyaan $questionNo" },
                        embeddedImgTag,
                    ).joinToString("\n")
                    pendingImageTag = ""

                    val isMulti = (itemType == 4)
                    val renderedOptions = optionEntries.map { (k, teks) ->
                        RenderedOption(key = k, teks = teks)
                    }

                    renderedList.add(
                        RenderedQuestion(
                            no = questionNo,
                            wacana = combinedWacana,
                            multi = isMulti,
                            teks = fullPrompt,
                            opsi = renderedOptions,
                        )
                    )

                    importedList.add(
                        ImportedQuestionItem(
                            no = questionNo,
                            teks = fullPrompt,
                            wacanaText = combinedWacana,
                            opsi = optionEntries,
                            kunci = emptyList(),
                            warnings = listOf("Kunci kosong"),
                        )
                    )

                    if (entryId > 0L) {
                        bindingsList.add(
                            GoogleFormQuestionBinding(
                                questionNo = questionNo,
                                entryId = entryId,
                                keyToOptionLabel = optionEntries,
                            )
                        )
                    }
                }
            }
        }

        val fbzx = extractHiddenInput(html, "fbzx").orEmpty()
        val pageHistory = extractHiddenInput(html, "pageHistory")
            ?.takeIf { it.isNotBlank() }
            ?: pageIndices.joinToString(",")
        val responseUrl = resolveFormResponseUrl(html, resolvedUrl)

        if (renderedList.isEmpty()) {
            warnings.add("Tidak ditemukan soal pilihan ganda pada Google Form ini.")
        }

        return ParsedGoogleFormExam(
            title = rawTitle,
            finalUrl = resolvedUrl,
            responseUrl = responseUrl,
            fbzx = fbzx,
            pageHistory = pageHistory,
            questions = renderedList,
            importedItems = importedList,
            gambarMap = gambarMap,
            bindings = bindingsList,
            textEntries = textEntriesList,
            requiresSignIn = false,
            warnings = warnings,
        )
    }

    fun buildAutoFillTextEntries(
        textEntries: List<GoogleFormTextEntryMeta>,
        identity: StudentIdentity,
    ): Map<Long, String> {
        val out = linkedMapOf<Long, String>()
        for (meta in textEntries) {
            val lower = meta.label.lowercase()
            val value = when {
                lower.contains("nama") || lower.contains("peserta") || lower.contains("siswa") -> identity.nama
                lower.contains("madrasah") || lower.contains("sekolah") || lower.contains("asal") || lower.contains("instansi") ->
                    identity.asalMadrasah.ifBlank { "-" }
                lower.contains("mapel") || lower.contains("pelajaran") -> identity.mapelNama
                meta.required -> identity.nama
                else -> null
            }
            if (!value.isNullOrBlank()) {
                out[meta.entryId] = value
            }
        }
        return out
    }

    suspend fun submitGoogleFormResponses(
        submitInfo: GoogleFormSubmitInfo,
        jawaban: Map<String, String>,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val targetUrl = submitInfo.responseUrl.trim()
            require(targetUrl.isNotBlank()) { "URL pengiriman Google Form kosong." }

            val params = mutableListOf<Pair<String, String>>()
            params.add("fvv" to "1")
            if (submitInfo.fbzx.isNotBlank()) {
                params.add("fbzx" to submitInfo.fbzx)
                params.add("draftResponse" to "[null,null,\"${submitInfo.fbzx}\"]")
            }
            if (submitInfo.pageHistory.isNotBlank()) {
                params.add("pageHistory" to submitInfo.pageHistory)
            }
            submitInfo.autoFillTextEntries.forEach { (entryId, value) ->
                params.add("entry.$entryId" to value)
            }
            for (binding in submitInfo.questionBindings) {
                val rawSelected = jawaban[binding.questionNo.toString()].orEmpty()
                val keys = rawSelected.split(",").map { it.trim().uppercase() }.filter { it.isNotEmpty() }
                for (k in keys) {
                    val label = binding.keyToOptionLabel[k]
                    if (!label.isNullOrBlank()) {
                        params.add("entry.${binding.entryId}" to label)
                    }
                }
            }

            val encodedBody = params.joinToString("&") { (k, v) ->
                "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
            }
            val bodyBytes = encodedBody.toByteArray(Charsets.UTF_8)

            val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15_000
                readTimeout = 15_000
                instanceFollowRedirects = true
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                setRequestProperty("User-Agent", MOBILE_USER_AGENT)
                setFixedLengthStreamingMode(bodyBytes.size)
            }
            try {
                conn.outputStream.use { it.write(bodyBytes) }
                val code = conn.responseCode
                if (code !in 200..399) {
                    throw IllegalStateException("Google Form menolak pengiriman (HTTP $code).")
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun downloadImageAsTag(
        url: String,
        gambarMap: MutableMap<String, String>,
        downloader: (String) -> String?,
    ): String? {
        val dataUri = downloader(url) ?: return null
        val imgId = "img_" + UUID.randomUUID().toString().take(8)
        gambarMap[imgId] = dataUri
        return "[gambar:$imgId]"
    }

    private fun findFirstImageUrl(item: JSONArray, urlRegex: Regex): String? {
        val candidateJson = listOfNotNull(
            item.optJSONArray(6)?.toString(),
            item.optJSONArray(9)?.toString(),
        ).joinToString(" ")
        if (candidateJson.isBlank()) return null
        return urlRegex.findAll(candidateJson)
            .map { it.value }
            .firstOrNull { url ->
                url.contains("googleusercontent.com", ignoreCase = true) ||
                    url.contains("ggpht.com", ignoreCase = true) ||
                    url.endsWith(".png", ignoreCase = true) ||
                    url.endsWith(".jpg", ignoreCase = true) ||
                    url.endsWith(".jpeg", ignoreCase = true)
            }
    }

    private fun JSONArray?.optCleanString(index: Int): String {
        if (this == null || index < 0 || index >= length() || isNull(index)) return ""
        return optString(index, "").trim().takeUnless { it.equals("null", ignoreCase = true) }.orEmpty()
    }

    internal fun normalizeGoogleFormEditUrl(rawUrl: String, uri: URI? = null): String {
        val parsed = uri ?: runCatching { URI(rawUrl) }.getOrNull() ?: return rawUrl
        val host = parsed.host?.lowercase().orEmpty()
        val path = parsed.path.orEmpty()
        if (host.contains("docs.google.com") && path.contains("/forms/")) {
            val normalizedPath = Regex("/(edit|preview|prefill)$", RegexOption.IGNORE_CASE)
                .replace(path, "/viewform")
            if (normalizedPath != path) {
                val query = parsed.rawQuery?.let { "?$it" }.orEmpty()
                return "${parsed.scheme ?: "https"}://${parsed.host}$normalizedPath$query"
            }
        }
        return rawUrl
    }

    internal fun extractHiddenInput(html: String, name: String): String? {
        val tagRegex = Regex("<input\\b[^>]*>", RegexOption.IGNORE_CASE)
        val nameRegex = Regex("\\bname\\s*=\\s*[\"']${Regex.escape(name)}[\"']", RegexOption.IGNORE_CASE)
        val valueRegex = Regex("\\bvalue\\s*=\\s*[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE)
        for (match in tagRegex.findAll(html)) {
            val tag = match.value
            if (nameRegex.containsMatchIn(tag)) {
                return valueRegex.find(tag)?.groupValues?.getOrNull(1) ?: ""
            }
        }
        return null
    }

    private fun extractHtmlMetaTitle(html: String): String? {
        val og = Regex(
            "<meta[^>]*property=[\"']og:title[\"'][^>]*content=[\"']([^\"']+)[\"'][^>]*>",
            RegexOption.IGNORE_CASE,
        ).find(html)?.groupValues?.getOrNull(1)?.trim()
        if (!og.isNullOrBlank()) return og
        return Regex("<title>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.getOrNull(1)?.trim()
            ?.removeSuffix(" - Google Forms")
            ?.removeSuffix(" - Google Formulir")
            ?.trim()
    }

    private fun resolveFormResponseUrl(html: String, resolvedViewUrl: String): String {
        val actionMatch = Regex(
            "<form[^>]*action=[\"']([^\"']*formResponse[^\"']*)[\"']",
            RegexOption.IGNORE_CASE,
        ).find(html)?.groupValues?.getOrNull(1)
        if (!actionMatch.isNullOrBlank()) {
            return if (actionMatch.startsWith("http", ignoreCase = true)) {
                actionMatch
            } else {
                "https://docs.google.com$actionMatch"
            }
        }
        val clean = resolvedViewUrl.substringBefore('?').substringBefore('#')
        return when {
            clean.endsWith("/viewform", ignoreCase = true) ->
                clean.substringBeforeLast("/viewform") + "/formResponse"
            clean.endsWith("/formResponse", ignoreCase = true) -> clean
            else -> clean.trimEnd('/') + "/formResponse"
        }
    }

    private fun httpGetResourceFollowingRedirects(initialUrl: String): FetchedResource {
        var currentUrl = initialUrl
        val cookieMap = linkedMapOf<String, String>()
        repeat(10) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", MOBILE_USER_AGENT)
                setRequestProperty("Accept-Language", "id-ID,id;q=0.9,en-US;q=0.8,en;q=0.7")
                if (cookieMap.isNotEmpty()) {
                    setRequestProperty(
                        "Cookie",
                        cookieMap.entries.joinToString("; ") { (k, v) -> "$k=$v" },
                    )
                }
            }
            try {
                val code = conn.responseCode
                conn.headerFields
                    ?.filterKeys { it != null && it.equals("Set-Cookie", ignoreCase = true) }
                    ?.values
                    ?.flatten()
                    ?.forEach { rawCookie ->
                        val pair = rawCookie.substringBefore(';').trim()
                        val eq = pair.indexOf('=')
                        if (eq > 0) {
                            cookieMap[pair.substring(0, eq).trim()] = pair.substring(eq + 1).trim()
                        }
                    }
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")?.trim()
                    if (location.isNullOrBlank()) {
                        throw IllegalStateException("Redirect URL tidak valid.")
                    }
                    currentUrl = URI(currentUrl).resolve(location).toString()
                } else if (code in 200..299) {
                    val contentType = conn.contentType.orEmpty()
                    val fileName = extractFileNameFromDisposition(conn.getHeaderField("Content-Disposition").orEmpty())
                    val bytes = conn.inputStream.use { it.readBytes() }
                    return FetchedResource(
                        finalUrl = currentUrl,
                        bytes = bytes,
                        contentType = contentType,
                        fileName = fileName,
                    )
                } else {
                    throw IllegalStateException("Gagal mengakses tautan soal (HTTP $code).")
                }
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Terlalu banyak pengalihan tautan.")
    }

    private fun extractFileNameFromDisposition(header: String): String {
        if (header.isBlank()) return ""
        val utf8Match = Regex("filename\\*=UTF-8''([^;]+)", RegexOption.IGNORE_CASE).find(header)?.groupValues?.getOrNull(1)
        if (!utf8Match.isNullOrBlank()) {
            return runCatching { java.net.URLDecoder.decode(utf8Match, "UTF-8") }.getOrDefault(utf8Match).trim('"')
        }
        return Regex("filename=[\"']?([^\"';]+)[\"']?", RegexOption.IGNORE_CASE)
            .find(header)?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    private fun downloadAndEncodeImageDataUri(imageUrl: String): String? {
        return runCatching {
            val conn = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", MOBILE_USER_AGENT)
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val raw = conn.inputStream.use { it.readBytes() }
                val original = BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: return@runCatching null
                val maxDim = 1100
                val scale = minOf(1f, maxDim.toFloat() / maxOf(original.width, original.height).toFloat())
                val bmp = if (scale < 1f) {
                    Bitmap.createScaledBitmap(
                        original,
                        (original.width * scale).toInt().coerceAtLeast(1),
                        (original.height * scale).toInt().coerceAtLeast(1),
                        true,
                    )
                } else original
                val out = ByteArrayOutputStream()
                var quality = 78
                bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
                while (out.size() > 450_000 && quality > 30) {
                    out.reset()
                    quality -= 15
                    bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
                }
                "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private const val MOBILE_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
}
