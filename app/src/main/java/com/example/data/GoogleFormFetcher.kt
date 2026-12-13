package com.example.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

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

            // 1. Google Sheets link
            val sheetExportUrl = resolveGoogleSheetExportUrl(normalizedUrl)
            if (sheetExportUrl != null) {
                val (finalUrl, bytes) = httpGetBytesFollowingRedirects(sheetExportUrl)
                if (looksLikeSignInResponse(finalUrl, bytes)) {
                    return@runCatching signInRequiredResult(finalUrl, "Google Sheets")
                }
                val bundle = if (isZipBytes(bytes)) {
                    ExamImporter.parseXlsxBytes(bytes, "Google Sheets")
                } else {
                    val text = bytes.toString(Charsets.UTF_8)
                    if (looksLikeHtmlPage(text)) {
                        throw IllegalArgumentException(
                            "Google Sheets belum dibuka untuk publik. Ubah akses berbagi menjadi 'Siapa saja yang memiliki link dapat melihat'."
                        )
                    }
                    ExamImporter.parseCsvText(text, "Google Sheets")
                }
                return@runCatching bundleToParsedExam(bundle, finalUrl)
            }

            // 2. Google Docs link
            val docExportUrls = resolveGoogleDocExportUrls(normalizedUrl)
            if (docExportUrls.isNotEmpty()) {
                var lastErr: Throwable? = null
                for (exportUrl in docExportUrls) {
                    val fetched = runCatching { httpGetBytesFollowingRedirects(exportUrl) }
                    if (fetched.isFailure) {
                        lastErr = fetched.exceptionOrNull()
                        continue
                    }
                    val (finalUrl, bytes) = fetched.getOrThrow()
                    if (looksLikeSignInResponse(finalUrl, bytes)) {
                        return@runCatching signInRequiredResult(finalUrl, "Google Docs")
                    }
                    val parsedBundle = runCatching {
                        if (isZipBytes(bytes)) {
                            ExamImporter.parseDocxBytes(bytes, "Google Docs")
                        } else {
                            parseGoogleDocTextOrHtmlToBundle(bytes.toString(Charsets.UTF_8), finalUrl)
                        }
                    }
                    if (parsedBundle.isSuccess) {
                        return@runCatching bundleToParsedExam(parsedBundle.getOrThrow(), finalUrl)
                    }
                    lastErr = parsedBundle.exceptionOrNull()
                }
                throw (lastErr ?: IllegalArgumentException(
                    "Gagal mengambil soal dari tautan Google Docs. Pastikan akses dokumen disetel publik dan gunakan format [SOAL] atau penomoran 1. A-D."
                ))
            }

            // 3. Direct .xlsx / .docx / .csv URLs
            val lowerPath = uri.path?.lowercase().orEmpty()
            if (lowerPath.endsWith(".xlsx") || lowerPath.endsWith(".docx") || lowerPath.endsWith(".csv")) {
                val (finalUrl, bytes) = httpGetBytesFollowingRedirects(normalizedUrl)
                if (looksLikeSignInResponse(finalUrl, bytes)) {
                    return@runCatching signInRequiredResult(finalUrl)
                }
                val bundle = when {
                    lowerPath.endsWith(".xlsx") -> ExamImporter.parseXlsxBytes(bytes, "Tautan Excel")
                    lowerPath.endsWith(".docx") -> ExamImporter.parseDocxBytes(bytes, "Tautan Word")
                    else -> ExamImporter.parseCsvText(bytes.toString(Charsets.UTF_8), "Tautan CSV")
                }
                return@runCatching bundleToParsedExam(bundle, finalUrl)
            }

            // 4. Google Forms HTML or JSON exam link
            val (finalUrl, bytes) = httpGetBytesFollowingRedirects(normalizedUrl)
            if (looksLikeSignInResponse(finalUrl, bytes)) {
                return@runCatching signInRequiredResult(finalUrl)
            }
            val body = bytes.toString(Charsets.UTF_8)
            parseFormOrJsonResponse(
                body = body,
                resolvedUrl = finalUrl,
                imageDownloader = ::downloadAndEncodeImageDataUri,
            )
        }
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

    internal fun resolveGoogleSheetExportUrl(rawUrl: String): String? {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return null
        val host = uri.host?.lowercase().orEmpty()
        if (!host.contains("docs.google.com")) return null
        val path = uri.path.orEmpty()
        if (!path.contains("/spreadsheets/")) return null

        val gid = Regex("(?:^|[?&#])gid=(\\d+)")
            .find(rawUrl)
            ?.groupValues
            ?.getOrNull(1)

        val pubMatch = Regex("/spreadsheets/(?:u/\\d+/)?d/e/([^/?#]+)").find(path)
        if (pubMatch != null) {
            val pubId = pubMatch.groupValues[1]
            return buildString {
                append("https://docs.google.com/spreadsheets/d/e/")
                append(pubId)
                append("/pub?output=csv")
                if (!gid.isNullOrBlank()) {
                    append("&single=true&gid=")
                    append(gid)
                }
            }
        }

        val idMatch = Regex("/spreadsheets/(?:u/\\d+/)?d/([^/?#]+)").find(path) ?: return null
        val sheetId = idMatch.groupValues[1]
        if (sheetId == "e" || sheetId.isBlank()) return null
        return buildString {
            append("https://docs.google.com/spreadsheets/d/")
            append(sheetId)
            append("/export?format=csv")
            if (!gid.isNullOrBlank()) {
                append("&gid=")
                append(gid)
            }
        }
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
        if (host.contains("docs.google.com") && path.contains("/forms/") && path.endsWith("/edit")) {
            val idx = rawUrl.indexOf("/edit")
            if (idx >= 0) {
                return rawUrl.substring(0, idx) + "/viewform" + rawUrl.substring(idx + 5)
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

    private fun httpGetBytesFollowingRedirects(initialUrl: String): Pair<String, ByteArray> {
        var currentUrl = initialUrl
        repeat(6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 15_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", MOBILE_USER_AGENT)
                setRequestProperty("Accept-Language", "id-ID,id;q=0.9,en-US;q=0.8,en;q=0.7")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")?.trim()
                    if (location.isNullOrBlank()) {
                        throw IllegalStateException("Redirect URL tidak valid.")
                    }
                    currentUrl = URI(currentUrl).resolve(location).toString()
                } else if (code in 200..299) {
                    val bytes = conn.inputStream.use { it.readBytes() }
                    return currentUrl to bytes
                } else {
                    throw IllegalStateException("Gagal mengakses tautan soal (HTTP $code).")
                }
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Terlalu banyak pengalihan tautan.")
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
