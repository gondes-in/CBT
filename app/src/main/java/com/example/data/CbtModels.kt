package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.MessageDigest
import java.text.Normalizer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

val AUTHORIZED_CLOUD_EMAILS: Set<String> = setOf(
    "mtstsamaco@gmail.com",
)

fun isAuthorizedCloudEmail(email: String?): Boolean {
    val clean = email?.trim()?.lowercase().orEmpty()
    return clean.isNotEmpty() && clean in AUTHORIZED_CLOUD_EMAILS
}

enum class TeacherRole {
    NONE,
    PENGAWAS,
    PEMBIMBING,
    ADMIN,
}

data class MapelOption(
    val id: String,
    val nama: String,
    val bidang: String, // "agama" | "sains" | "form"
) {
    val ujianId: String get() = if (bidang == "form") "form" else "tsamaco-$id"
}

val DAFTAR_MAPEL: List<MapelOption> = listOf(
    // Bidang Agama
    MapelOption("alquran-hadits", "Al-Qur'an Hadits", "agama"),
    MapelOption("akidah-akhlak", "Akidah Akhlak", "agama"),
    MapelOption("fiqih", "Fiqih", "agama"),
    MapelOption("ski", "SKI / Sejarah Kebudayaan Islam", "agama"),
    MapelOption("bahasa-arab", "Bahasa Arab", "agama"),
    MapelOption("ke-nu-an", "Ke-NU-an", "agama"),
    // Bidang Sains dan Umum
    MapelOption("matematika", "Matematika", "sains"),
    MapelOption("ipa", "IPA", "sains"),
    MapelOption("ips", "IPS", "sains"),
    MapelOption("pkn", "PKn / PPKn", "sains"),
    MapelOption("bahasa-indonesia", "Bahasa Indonesia", "sains"),
    MapelOption("bahasa-inggris", "Bahasa Inggris", "sains"),
)

val MAPEL_FORM_OPTION = MapelOption("form", "Link", "form")

val DEFAULT_PETUNJUK: List<String> = listOf(
    "Berdoalah sebelum mengerjakan.",
    "Periksa kembali jawaban sebelum menekan tombol Selesai.",
    "Dilarang meninggalkan layar ujian atau membuka aplikasi lain saat ujian berlangsung.",
)

@Keep
@IgnoreExtraProperties
data class PoinConfig(
    val benar: Long = 3L,
    val salah: Long = -1L,
    val kosong: Long = 0L,
)

@Keep
@IgnoreExtraProperties
data class UjianDoc(
    @DocumentId val id: String = "",
    val judul: String = "CBT TSAMACO",
    val mapel: String = "",
    val mapelId: String = "",
    val bidang: String = "agama",
    val sumber: String = "tsamaco",
    val folder: String = "",
    val durasi: Long = 120L,
    val jumlahSoal: Long = 0L,
    val skema: String = "poin", // "poin" | "persen"
    val poin: PoinConfig = PoinConfig(),
    val acakSoal: Boolean = true,
    val acakOpsi: Boolean = true,
    val aktif: Boolean = false,
    val antiCurang: Boolean = true,
    val batas: Long = 3L,
    val tampilNilai: Boolean = true,
    val petunjuk: List<String> = DEFAULT_PETUNJUK,
    val kunciTerverifikasi: Boolean = false,
    val pinDaruratHash: String = "",
    val formUrl: String = "",
    val staffMessageText: String = "",
    val staffMessageSender: String = "",
    val staffMessageAtMs: Long = 0L,
    val staffMessageNonce: Long = 0L,
)

const val DEFAULT_MAX_VIOLATIONS: Int = 3

fun resolveMaxViolations(antiCurang: Boolean, rawBatas: Long): Int {
    if (!antiCurang) return 0
    return if (rawBatas in 1L..DEFAULT_MAX_VIOLATIONS.toLong()) rawBatas.toInt() else DEFAULT_MAX_VIOLATIONS
}

data class StaffViolationAlert(
    val id: Long,
    val ujianId: String,
    val uid: String,
    val studentName: String,
    val asalMadrasah: String,
    val mapel: String,
    val violationText: String,
    val count: Int,
    val maxLimit: Int,
    val timestampMs: Long,
)

data class StudentAdminMessage(
    val id: Long,
    val sender: String = "Admin CBT",
    val text: String,
    val timestampMs: Long,
)

@Keep
@IgnoreExtraProperties
data class CloudHubStatus(
    val cloudReady: Boolean = false,
    val adminEmail: String = "",
    val updatedAtMs: Long = 0L,
)

data class CloudReadinessCheckState(
    val isChecking: Boolean = false,
    val lastCheckedAtMs: Long? = null,
    val serverReachable: Boolean? = null,
    val hubCloudReady: Boolean = false,
    val activeCloudExamsCount: Int = 0,
    val latencyMs: Long? = null,
    val errorMessage: String? = null,
)

@Keep
@IgnoreExtraProperties
data class PengawasStatusDoc(
    @DocumentId val sessionId: String = "",
    val deviceId: String = "",
    val label: String = "",
    val mapelId: String = "",
    val mapel: String = "",
    val status: String = "Aktif", // "Aktif" | "Keluar"
    val online: Boolean = false,
    val lastAction: String = "",
    val loginAtMs: Long = 0L,
    val lastSeenMs: Long = 0L,
)

data class PengawasMonitorRow(
    val ujianId: String,
    val sessionId: String,
    val deviceId: String,
    val label: String,
    val mapelId: String,
    val mapel: String,
    val examJudul: String,
    val status: String,
    val isOnline: Boolean,
    val lastAction: String,
    val loginAtMs: Long,
    val lastSeenMs: Long,
)

fun derivePengawasSessionId(mapelId: String, deviceId: String): String {
    val cleanMapel = mapelId.trim().lowercase().ifEmpty { "umum" }
    val cleanDev = deviceId.trim().ifEmpty { "device" }
    return "p_" + sha256Hex("pengawas|$cleanMapel|$cleanDev").take(24)
}

@Keep
@IgnoreExtraProperties
data class PesanAuditLogDoc(
    @DocumentId val id: String = "",
    val senderRole: String = "Pengawas", // "Pengawas" | "Admin"
    val senderLabel: String = "",
    val senderDeviceId: String = "",
    val targetType: String = "individu", // "individu" | "siaran"
    val targetUid: String = "",
    val targetNama: String = "",
    val text: String = "",
    val sentAtMs: Long = 0L,
    val suspectedKeyLeak: Boolean = false,
    val leakReasons: List<String> = emptyList(),
    val blocked: Boolean = false,
)

data class PesanAuditLogRow(
    val ujianId: String,
    val mapel: String,
    val id: String,
    val senderRole: String,
    val senderLabel: String,
    val senderDeviceId: String,
    val targetType: String,
    val targetUid: String,
    val targetNama: String,
    val text: String,
    val sentAtMs: Long,
    val suspectedKeyLeak: Boolean,
    val leakReasons: List<String>,
    val blocked: Boolean,
)

val FOLDER_SUGGESTIONS: List<String> = listOf(
    "TSAMACO 2026",
    "TSAMACO 2023",
    "Tryout",
    "Tryout 1",
    "LP. Ma'arif",
    "Latihan",
)

fun resolveExamFolderName(exam: UjianDoc): String {
    val explicit = exam.folder.trim()
    if (explicit.isNotEmpty()) return explicit
    val title = exam.judul.trim()
    val lower = title.lowercase()
    return when {
        "ma'arif" in lower || "maarif" in lower -> "LP. Ma'arif"
        "tryout" in lower || "try out" in lower -> {
            val numMatch = Regex("try\\s*out\\s*(\\d+)", RegexOption.IGNORE_CASE).find(title)
            if (numMatch != null) "Tryout ${numMatch.groupValues[1]}" else "Tryout"
        }
        "tsamaco" in lower || exam.sumber == "tsamaco" -> {
            val yearMatch = Regex("\\b(20\\d{2})\\b").find(title)
            if (yearMatch != null) "TSAMACO ${yearMatch.groupValues[1]}" else "TSAMACO"
        }
        "latihan" in lower -> "Latihan"
        exam.bidang == "form" || exam.sumber == "form" -> "Soal Link"
        else -> "Umum"
    }
}

fun matchesLoginMapel(exam: UjianDoc, loginMapelId: String): Boolean {
    val cleanId = loginMapelId.trim().lowercase()
    if (cleanId.isEmpty()) return true
    if (cleanId == MAPEL_FORM_OPTION.id) {
        return exam.mapelId == MAPEL_FORM_OPTION.id ||
            exam.bidang == "form" ||
            exam.sumber == "form" ||
            exam.id == "form"
    }
    val examMapelId = exam.mapelId.trim().lowercase()
    val examId = exam.id.trim().lowercase()
    val examMapelName = exam.mapel.trim().lowercase()
    val targetOption = DAFTAR_MAPEL.firstOrNull { it.id == cleanId }
    val targetName = targetOption?.nama?.trim()?.lowercase().orEmpty()

    if (examMapelId == cleanId || examId == "tsamaco-$cleanId" || examId == cleanId) return true
    if (targetName.isNotEmpty() && (examMapelName == targetName || examMapelName.contains(targetName) || targetName.contains(examMapelName))) return true
    if (cleanId in examMapelId || examMapelId in cleanId) return true
    return false
}

@Keep
@IgnoreExtraProperties
data class SoalDoc(
    @DocumentId val docId: String = "",
    val no: Long = 0L,
    val teks: String = "",
    val opsi: Map<String, String> = emptyMap(),
    val wacanaId: String = "",
    val multi: Boolean = false,
)

@Keep
@IgnoreExtraProperties
data class WacanaDoc(
    @DocumentId val docId: String = "",
    val isi: String = "",
)

@Keep
@IgnoreExtraProperties
data class KunciDoc(
    @DocumentId val docId: String = "",
    val k: Map<String, List<String>> = emptyMap(),
)

@Keep
@IgnoreExtraProperties
data class PesertaDoc(
    @DocumentId val uid: String = "",
    val nama: String = "",
    val asalMadrasah: String = "",
    val mapelLogin: String = "",
    val mapel: String = "",
    @ServerTimestamp val mulai: Timestamp? = null,
    val tambahMenit: Long = 0L,
    val urutan: Map<String, Any?> = emptyMap(),
    val jawaban: Map<String, String> = emptyMap(),
    val ragu: Map<String, Boolean> = emptyMap(),
    val deviceId: String? = null,
    val lastSeenMs: Long = 0L,
    val pelanggaran: Long = 0L,
    val darurat: Long = 0L,
    val selesai: Boolean = false,
    val nilai: Double? = null,
    val maks: Double? = null,
    val persen: Double? = null,
    val benar: Long? = null,
    val sebagian: Long? = null,
    val salah: Long? = null,
    val kosong: Long? = null,
    @ServerTimestamp val selesaiPada: Timestamp? = null,
    val adminLocked: Boolean = false,
    val forceExitNonce: Long = 0L,
    val adminMessageText: String = "",
    val adminMessageSender: String = "",
    val adminMessageAtMs: Long = 0L,
    val adminMessageNonce: Long = 0L,
)

@Keep
@IgnoreExtraProperties
data class PelanggaranLog(
    @DocumentId val docId: String = "",
    val jenis: String = "",
    val detik: Long = 0L,
    @ServerTimestamp val t: Timestamp? = null,
)

data class StudentIdentity(
    val uid: String,
    val nama: String,
    val asalMadrasah: String = "",
    val mapelId: String,
    val mapelNama: String,
)

data class RenderedOption(
    val key: String,
    val teks: String,
)

data class RenderedQuestion(
    val no: Long,
    val wacana: String,
    val multi: Boolean,
    val teks: String,
    val opsi: List<RenderedOption>,
)

fun resolveResumeQuestionIndex(
    questions: List<RenderedQuestion>,
    jawaban: Map<String, String>,
): Int {
    if (questions.isEmpty() || jawaban.isEmpty()) return 0
    val firstUnanswered = questions.indexOfFirst { q ->
        jawaban[q.no.toString()].isNullOrBlank()
    }
    return if (firstUnanswered >= 0) firstUnanswered else 0
}

data class ScoreSummary(
    val nilai: Double,
    val maks: Double,
    val persen: Double,
    val skema: String,
    val benar: Int,
    val sebagian: Int,
    val salah: Int,
    val kosong: Int,
)

data class GoogleFormQuestionBinding(
    val questionNo: Long,
    val entryId: Long,
    val keyToOptionLabel: Map<String, String>,
)

data class GoogleFormSubmitInfo(
    val responseUrl: String,
    val fbzx: String = "",
    val pageHistory: String = "0",
    val questionBindings: List<GoogleFormQuestionBinding> = emptyList(),
    val autoFillTextEntries: Map<Long, String> = emptyMap(),
)

data class ExamSessionData(
    val ujianId: String,
    val uid: String,
    val finished: Boolean,
    val judul: String,
    val mapel: String,
    val mapelLogin: String,
    val nama: String,
    val asalMadrasah: String = "",
    val skema: String,
    val poin: PoinConfig,
    val tampilNilai: Boolean,
    val sisaDetik: Long,
    val baseElapsedMs: Long,
    val durasiTotalMenit: Long,
    val startedAtServerMs: Long,
    val questions: List<RenderedQuestion>,
    val gambarMap: Map<String, String>,
    val jawaban: Map<String, String>,
    val ragu: Map<String, Boolean>,
    val antiCurang: Boolean,
    val batasPelanggaran: Int,
    val pelanggaran: Int,
    val darurat: Int,
    val hasEmergencyPin: Boolean,
    val pinDaruratHash: String,
    val scoreSummary: ScoreSummary?,
    val isLocal: Boolean = false,
    val formUrl: String = "",
    val formSubmitInfo: GoogleFormSubmitInfo? = null,
    val linkLocalKeys: Map<String, List<String>> = emptyMap(),
    val isWebViewFormMode: Boolean = false,
    val adminLocked: Boolean = false,
    val initialForceExitNonce: Long = 0L,
    val initialAdminMessageNonce: Long = 0L,
)

data class MonitorRow(
    val uid: String,
    val nama: String,
    val asalMadrasah: String = "",
    val mapelLogin: String,
    val mapel: String,
    val status: String, // "Mengerjakan" | "Selesai"
    val isOnline: Boolean,
    val terjawab: Int,
    val total: Int,
    val raguCount: Int = 0,
    val belumTerjawab: Int = 0,
    val sisaDetik: Long?,
    val tambahMenit: Long,
    val pelanggaran: Long,
    val darurat: Long,
    val deviceId: String? = null,
    val mulaiMs: Long? = null,
    val selesaiPadaMs: Long? = null,
    val lastSeenMs: Long = 0L,
    val nilai: Double?,
    val maks: Double?,
    val persen: Double?,
    val benar: Long? = null,
    val sebagian: Long? = null,
    val salah: Long? = null,
    val kosong: Long? = null,
    val orderedIds: List<Long> = emptyList(),
    val jawaban: Map<String, String> = emptyMap(),
    val ragu: Map<String, Boolean> = emptyMap(),
    val adminLocked: Boolean = false,
    val forceExitNonce: Long = 0L,
)

data class ImportedQuestionItem(
    val no: Long,
    val teks: String,
    val wacanaText: String = "",
    val opsi: Map<String, String>,
    val kunci: List<String>,
    val warnings: List<String> = emptyList(),
)

data class ImportedExamBundle(
    val title: String,
    val sourceLabel: String,
    val suggestedUjian: UjianDoc?,
    val questions: List<ImportedQuestionItem>,
    val imagesDataUriById: Map<String, String> = emptyMap(),
    val catatanKunci: String = "",
    val kunciPerluDicekRendah: List<Long> = emptyList(),
    val kunciPerluDicekSedang: List<Long> = emptyList(),
    val catatanSoal: Map<String, String> = emptyMap(),
    val globalWarnings: List<String> = emptyList(),
)

class DeviceLockedException(message: String) : Exception(message)

fun normalizeStudentName(raw: String): String {
    val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
    val stripped = decomposed.replace(Regex("\\p{M}+"), "")
    return stripped.lowercase().replace(Regex("\\s+"), " ").trim()
}

fun sha256Hex(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

fun matchesConfiguredSecret(input: String, configured: String): Boolean {
    val cleanInput = input.trim()
    val cleanConfig = configured.trim()
    if (cleanInput.isEmpty() || cleanConfig.isEmpty()) return false
    val expectedDigest = if (cleanConfig.matches(Regex("^[a-fA-F0-9]{64}$"))) {
        cleanConfig.lowercase()
    } else {
        sha256Hex(cleanConfig).lowercase()
    }
    val inputDigest = sha256Hex(cleanInput).lowercase()
    return MessageDigest.isEqual(
        inputDigest.toByteArray(Charsets.UTF_8),
        expectedDigest.toByteArray(Charsets.UTF_8),
    )
}

fun deriveStudentUid(mapelId: String, nama: String, asalMadrasah: String = ""): String {
    val normName = normalizeStudentName(nama)
    val normMadrasah = normalizeStudentName(asalMadrasah)
    val key = if (normMadrasah.isNotBlank()) {
        "${mapelId.trim()}|$normName|$normMadrasah"
    } else {
        "${mapelId.trim()}|$normName"
    }
    return "s_" + sha256Hex(key).take(24)
}

fun normalizeExamFormUrl(rawUrl: String): String {
    val cleaned = rawUrl
        .replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
        .trim()
    if (cleaned.isEmpty()) return ""
    val extracted = extractFirstUrlFromRawText(cleaned)
    return if (extracted.startsWith("http://", ignoreCase = true) ||
        extracted.startsWith("https://", ignoreCase = true)
    ) {
        extracted
    } else {
        "https://$extracted"
    }
}

private fun extractCanonicalGoogleResourceKey(url: String): String? {
    val lower = url.lowercase()
    val formPublished = Regex("docs\\.google\\.com/forms/(?:u/\\d+/)?d/e/([a-zA-Z0-9_-]+)").find(url)
    if (formPublished != null && "docs.google.com/forms" in lower) {
        return "gform-pub:${formPublished.groupValues[1]}"
    }
    val formDirect = Regex("docs\\.google\\.com/forms/(?:u/\\d+/)?d/([a-zA-Z0-9_-]+)").find(url)
    if (formDirect != null && "docs.google.com/forms" in lower) {
        return "gform:${formDirect.groupValues[1]}"
    }
    val docsMatch = Regex("docs\\.google\\.com/document/(?:u/\\d+/)?d/([a-zA-Z0-9_-]+)").find(url)
    if (docsMatch != null && "docs.google.com/document" in lower) {
        return "gdoc:${docsMatch.groupValues[1]}"
    }
    val sheetsMatch = Regex("docs\\.google\\.com/spreadsheets/(?:u/\\d+/)?d/([a-zA-Z0-9_-]+)").find(url)
    if (sheetsMatch != null && "docs.google.com/spreadsheets" in lower) {
        return "gsheet:${sheetsMatch.groupValues[1]}"
    }
    val driveFile = Regex("drive\\.google\\.com/file/d/([a-zA-Z0-9_-]+)").find(url)
    if (driveFile != null && "drive.google.com" in lower) {
        return "gdrive:${driveFile.groupValues[1]}"
    }
    val driveOpenId = Regex("drive\\.google\\.com/(?:open|uc)\\?[^#]*\\bid=([a-zA-Z0-9_-]+)").find(url)
    if (driveOpenId != null && "drive.google.com" in lower) {
        return "gdrive:${driveOpenId.groupValues[1]}"
    }
    return null
}

private fun canonicalComparableUrl(rawUrl: String): String {
    val norm = normalizeExamFormUrl(rawUrl)
    if (norm.isBlank()) return ""
    val uri = runCatching { java.net.URI(norm) }.getOrNull() ?: return norm.trimEnd('/').lowercase()
    val host = uri.host?.lowercase()?.removePrefix("www.")?.trimEnd('.').orEmpty()
    val path = uri.path?.trimEnd('/').orEmpty()
    val query = uri.rawQuery
        ?.split("&")
        ?.filter { param ->
            val key = param.substringBefore("=").lowercase()
            key.isNotBlank() && key != "usp" && key != "edit" && key != "pli" && !key.startsWith("utm_")
        }
        ?.sorted()
        ?.joinToString("&")
        .orEmpty()
    return buildString {
        append(host)
        append(path)
        if (query.isNotEmpty()) {
            append("?")
            append(query)
        }
    }
}

fun areEquivalentExamUrls(urlA: String, urlB: String): Boolean {
    val cleanA = normalizeExamFormUrl(urlA)
    val cleanB = normalizeExamFormUrl(urlB)
    if (cleanA.isBlank() || cleanB.isBlank()) return false
    if (cleanA.trimEnd('/').equals(cleanB.trimEnd('/'), ignoreCase = true)) return true
    val googleA = extractCanonicalGoogleResourceKey(cleanA)
    val googleB = extractCanonicalGoogleResourceKey(cleanB)
    if (googleA != null && googleB != null) return googleA == googleB
    return canonicalComparableUrl(cleanA) == canonicalComparableUrl(cleanB)
}

fun findMatchingExamByUrl(exams: List<UjianDoc>, rawUrl: String): UjianDoc? {
    val norm = normalizeExamFormUrl(rawUrl)
    if (norm.isBlank()) return null
    val matching = exams.filter { it.formUrl.isNotBlank() && areEquivalentExamUrls(it.formUrl, norm) }
    if (matching.isEmpty()) return null
    // Prefer an explicit Admin-created exam over an auto-created link-/qr- stub if both exist.
    return matching.firstOrNull { !it.id.startsWith("link-") && !it.id.startsWith("qr-") }
        ?: matching.first()
}

fun isLinkOrQrStubId(ujianId: String): Boolean =
    ujianId.startsWith("link-") || ujianId.startsWith("qr-")

data class ExamLinkValidationResult(
    val normalizedUrl: String = "",
    val host: String = "",
    val sourceLabel: String = "",
    val errorMessage: String? = null,
) {
    val isValid: Boolean get() = errorMessage == null && normalizedUrl.isNotBlank()
}

fun extractFirstUrlFromRawText(rawText: String): String {
    val sanitized = rawText
        .replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
        .trim()
    if (sanitized.isEmpty()) return ""

    // First look for an explicit http:// or https:// URL inside longer messages (e.g. WhatsApp text)
    val explicitMatch = Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE).find(sanitized)
    if (explicitMatch != null) {
        return trimTrailingUrlPunctuation(explicitMatch.value)
    }

    // Fallback: look for bare domain URLs like forms.gle/xxx or docs.google.com/forms/...
    val bareMatch = Regex(
        "(?:^|\\s)((?:[a-zA-Z0-9-]+\\.)+[a-zA-Z]{2,}(?:/[^\\s<>\"']*)?)",
        RegexOption.IGNORE_CASE,
    ).find(sanitized)
    if (bareMatch != null) {
        return trimTrailingUrlPunctuation(bareMatch.groupValues[1])
    }

    return trimTrailingUrlPunctuation(sanitized)
}

private fun trimTrailingUrlPunctuation(url: String): String {
    var result = url.trim()
    while (result.isNotEmpty() && result.last() in charArrayOf('.', ',', ';', ':', ')', ']', '}', '>', '"', '\'')) {
        result = result.dropLast(1)
    }
    return result
}

fun detectExamLinkSourceLabel(url: String): String {
    val lower = url.lowercase()
    return when {
        "docs.google.com/forms" in lower || "forms.gle" in lower || "google.com/forms" in lower -> "Google Form"
        "docs.google.com/spreadsheets" in lower -> "Google Sheets"
        "docs.google.com/document" in lower -> "Google Docs"
        "drive.google.com" in lower -> "Google Drive"
        "quizizz.com" in lower -> "Quizizz"
        "forms.office.com" in lower || "forms.cloud.microsoft" in lower -> "Microsoft Forms"
        else -> {
            val host = runCatching { java.net.URI(url).host?.removePrefix("www.").orEmpty() }.getOrDefault("")
            if (host.isNotBlank()) host else "Tautan Soal"
        }
    }
}

fun validateAndCleanExamLink(rawInput: String): ExamLinkValidationResult {
    val cleanedRaw = rawInput
        .replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
        .trim()
    if (cleanedRaw.isEmpty()) {
        return ExamLinkValidationResult(
            errorMessage = "Tempel atau masukkan tautan soal terlebih dahulu.",
        )
    }
    val extracted = extractFirstUrlFromRawText(cleanedRaw)
    val normalized = if (extracted.startsWith("http://", ignoreCase = true) ||
        extracted.startsWith("https://", ignoreCase = true)
    ) {
        extracted
    } else {
        "https://$extracted"
    }
    val parsedUri = runCatching { java.net.URI(normalized) }.getOrNull()
        ?: return ExamLinkValidationResult(
            errorMessage = "Format tautan tidak valid. Contoh: https://docs.google.com/forms/... atau https://forms.gle/...",
        )
    val scheme = parsedUri.scheme?.lowercase().orEmpty()
    val host = parsedUri.host?.trim()?.removePrefix("www.").orEmpty()
    if ((scheme != "http" && scheme != "https") || !host.contains(".") || host.contains(" ")) {
        return ExamLinkValidationResult(
            errorMessage = "Masukkan tautan soal yang valid (contoh: https://docs.google.com/forms/... atau https://forms.gle/...).",
        )
    }
    return ExamLinkValidationResult(
        normalizedUrl = normalized,
        host = host,
        sourceLabel = detectExamLinkSourceLabel(normalized),
        errorMessage = null,
    )
}

fun isAllowedFormNavigationUrl(targetUrl: String?, initialFormUrl: String): Boolean {
    val rawTarget = targetUrl?.trim().orEmpty()
    if (rawTarget.isEmpty()) return false
    if (rawTarget == "about:blank") return true

    val parsedTarget = runCatching { java.net.URI(rawTarget) }.getOrNull() ?: return false
    val scheme = parsedTarget.scheme?.lowercase().orEmpty()
    if (scheme != "https" && scheme != "http") return false

    val targetHost = parsedTarget.host?.lowercase()?.trimEnd('.') ?: return false
    val targetPath = parsedTarget.path?.lowercase().orEmpty()

    val normalizedInitial = normalizeExamFormUrl(initialFormUrl)
    val initialHost = runCatching { java.net.URI(normalizedInitial).host?.lowercase()?.trimEnd('.') }.getOrNull()
    if (!initialHost.isNullOrBlank()) {
        if (targetHost == initialHost ||
            targetHost.endsWith(".$initialHost") ||
            initialHost.endsWith(".$targetHost")
        ) {
            return true
        }
    }

    val alwaysAllowedHosts = setOf(
        "docs.google.com",
        "forms.gle",
        "accounts.google.com",
        "accounts.youtube.com",
        "myaccount.google.com",
        "apis.google.com",
        "ssl.gstatic.com",
        "www.gstatic.com",
        "gstatic.com",
        "fonts.googleapis.com",
        "fonts.gstatic.com",
        "drive.google.com",
    )
    if (targetHost in alwaysAllowedHosts ||
        targetHost.endsWith(".googleusercontent.com") ||
        targetHost.endsWith(".gstatic.com")
    ) {
        return true
    }

    if (targetHost == "google.com" || targetHost == "www.google.com") {
        return targetPath.startsWith("/forms") ||
            targetPath.startsWith("/accounts") ||
            targetPath.startsWith("/gsi") ||
            targetPath.startsWith("/recaptcha")
    }

    return false
}

fun validateStudentName(raw: String): String? {
    val trimmed = raw.trim().replace(Regex("\\s+"), " ")
    if (trimmed.length !in 3..60) {
        return "Nama siswa harus 3 hingga 60 karakter."
    }
    if (!trimmed.matches(Regex("^[\\p{L} .'-]+$"))) {
        return "Nama hanya boleh huruf, spasi, titik, apostrof ('), atau tanda hubung (-)."
    }
    return null
}

fun validateStudentMadrasah(raw: String): String? {
    val trimmed = raw.trim().replace(Regex("\\s+"), " ")
    if (trimmed.length !in 2..80) {
        return "Asal madrasah/sekolah harus 2 hingga 80 karakter."
    }
    if (!trimmed.matches(Regex("^[\\p{L}\\p{N} .,'/()-]+$"))) {
        return "Asal madrasah hanya boleh huruf, angka, spasi, titik, koma, garis miring, atau tanda hubung."
    }
    return null
}

fun validateExamKeysReadyForVerification(
    ujian: UjianDoc,
    questions: List<SoalDoc>,
    keysMap: Map<String, List<String>>,
): String? {
    if (ujian.formUrl.isNotBlank() && questions.isEmpty()) {
        return null
    }
    if (questions.isEmpty()) {
        return "Tidak dapat memverifikasi kunci: bank soal masih kosong."
    }
    val missingNos = questions.filter { q ->
        val keys = keysMap[q.no.toString()].orEmpty()
        keys.isEmpty() || keys.none { it in q.opsi.keys }
    }.map { it.no }
    if (missingNos.isNotEmpty()) {
        val sample = missingNos.take(5).joinToString(", ")
        val suffix = if (missingNos.size > 5) ", dst." else ""
        return "Tidak dapat memverifikasi: ${missingNos.size} soal belum memiliki kunci valid (No. $sample$suffix)."
    }
    return null
}

object CbtScoringEngine {
    fun hitung(
        ujian: UjianDoc,
        orderedIds: List<Long>,
        kunciMap: Map<String, List<String>>,
        jawaban: Map<String, String>,
    ): ScoreSummary {
        return if (ujian.skema == "poin") {
            hitungPoin(orderedIds, kunciMap, jawaban, ujian.poin)
        } else {
            hitungPersen(orderedIds, kunciMap, jawaban)
        }
    }

    fun hitungPersen(
        ids: List<Long>,
        kunciMap: Map<String, List<String>>,
        jawaban: Map<String, String>,
    ): ScoreSummary {
        var benar = 0
        var sebagian = 0
        var salah = 0
        var kosong = 0
        var total = 0.0

        for (id in ids) {
            val idStr = id.toString()
            val k = kunciMap[idStr].orEmpty()
                .map { it.trim().uppercase() }
                .filter { it.isNotEmpty() }
                .distinct()
            val p = jawaban[idStr].orEmpty()
                .split(",")
                .map { it.trim().uppercase() }
                .filter { it.isNotEmpty() }
                .distinct()

            if (k.isEmpty()) {
                // No answer key configured yet for this question; exclude from formula & breakdown.
                continue
            }

            if (p.isEmpty()) {
                kosong++
                continue
            }

            var b = 0
            var s = 0
            for (choice in p) {
                if (k.contains(choice)) b++ else s++
            }
            val skor = max(0.0, min(1.0, (b - s).toDouble() / k.size.toDouble()))
            total += skor
            when {
                b == k.size && s == 0 -> benar++
                skor > 0.0 -> sebagian++
                else -> salah++
            }
        }

        val gradableCount = benar + sebagian + salah + kosong
        val nilai = if (gradableCount > 0) {
            ((total / gradableCount.toDouble()) * 10000.0).roundToLong() / 100.0
        } else 0.0

        return ScoreSummary(
            nilai = nilai,
            maks = 100.0,
            persen = nilai,
            skema = "persen",
            benar = benar,
            sebagian = sebagian,
            salah = salah,
            kosong = kosong,
        )
    }

    fun hitungPoin(
        ids: List<Long>,
        kunciMap: Map<String, List<String>>,
        jawaban: Map<String, String>,
        poin: PoinConfig,
    ): ScoreSummary {
        var benar = 0
        var salah = 0
        var kosong = 0

        for (id in ids) {
            val idStr = id.toString()
            val k = kunciMap[idStr].orEmpty()
                .map { it.trim().uppercase() }
                .filter { it.isNotEmpty() }
                .distinct()
                .sorted()
                .joinToString(",")
            if (k.isEmpty()) {
                continue
            }
            val p = jawaban[idStr].orEmpty()
                .split(",")
                .map { it.trim().uppercase() }
                .filter { it.isNotEmpty() }
                .distinct()
                .sorted()
                .joinToString(",")

            when {
                p.isEmpty() -> kosong++
                p == k -> benar++
                else -> salah++
            }
        }

        val gradableCount = benar + salah + kosong
        val nilai = (benar * poin.benar + salah * poin.salah + kosong * poin.kosong).toDouble()
        val maks = (gradableCount * poin.benar).toDouble()
        val persen = if (maks > 0.0) ((nilai / maks) * 10000.0).roundToLong() / 100.0 else 0.0

        return ScoreSummary(
            nilai = nilai,
            maks = maks,
            persen = persen,
            skema = "poin",
            benar = benar,
            sebagian = 0,
            salah = salah,
            kosong = kosong,
        )
    }
}
