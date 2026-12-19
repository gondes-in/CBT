package com.example.data

data class KeyLeakAnalysis(
    val suspectedKeyLeak: Boolean,
    val reasons: List<String>,
    val extractedPairs: List<Pair<String, String>>,
)

/**
 * Dual-layer chat detector for CBT TSAMACO:
 * 1) Heuristic content analyzer (`analyze`) runs without access to secret answer keys
 *    so Pengawas devices (zero-trust, no read on `kunci/{ujianId}`) still catch and block
 *    answer-key leaks before sending.
 * 2) Admin verifier (`matchAgainstAnswerKeys`) cross-checks logged messages against the actual
 *    `kunci/{ujianId}` map when viewing tracking logs in the Admin console.
 */
object ChatKeyLeakDetector {
    private val explicitNoOptionRegex = Regex(
        """(?i)\b(?:no\.?|nomor|soal|nmr)\s*#?\s*(\d{1,3})\s*(?:adalah|yaitu|jawab(?:an(?:nya)?)?|jwb|opsi|huruf|pilih|[.:=)\->\s]+)\s*([a-e])\b"""
    )
    private val punctuatedNoOptionRegex = Regex(
        """(?i)(?:^|[\s,;(/])#?(\d{1,3})\s*[.:=)\->]+\s*([a-e])(?=$|[\s,;.!)/])"""
    )
    private val compactNoOptionRegex = Regex(
        """(?i)(?:^|[\s,;])(\d{1,3})\s*([a-e])(?=$|[\s,;])"""
    )
    private val separatedLetterRunRegex = Regex(
        """(?i)(?<![a-z0-9])([a-e](?:\s*[,;.\-/ ]\s*[a-e]){2,})(?![a-z0-9])"""
    )
    private val compactUpperLetterRunRegex = Regex(
        """\b([A-E]{4,})\b"""
    )
    private val cheatKeywordRegex = Regex(
        """(?i)\b(kunci(?:nya)?|bocoran|contekan|jawaban(?:nya)?|jawab(?:nya)?|pilihlah|pilih\s+opsi|pilih\s+huruf|klik\s+opsi|klik\s+huruf|centang\s+opsi|yang\s+benar)\b"""
    )
    private val standaloneOptionLetterRegex = Regex(
        """(?i)(?<![a-z0-9])([a-e])(?![a-z0-9])"""
    )
    private val ordinalPositionHintRegex = Regex(
        """(?i)\b(pilihan\s+(?:pertama|kedua|ketiga|keempat|kelima)|opsi\s+(?:pertama|kedua|ketiga|keempat|kelima)|paling\s+(?:atas|bawah))\b"""
    )
    private val nonQuestionContextPrefixRegex = Regex(
        """(?i)\b(?:kelas|kls|ruang|rg|sesi|gelombang|kloter|rombel|paket|hal(?:aman)?)\s*$"""
    )

    private val blockedCompactWords = setOf(
        "ada", "baca", "beda", "abad", "babe", "bebek", "cabe", "dada", "baad", "cece",
    )

    fun analyze(rawText: String): KeyLeakAnalysis {
        val text = rawText.trim()
        if (text.isEmpty()) {
            return KeyLeakAnalysis(false, emptyList(), emptyList())
        }

        val reasons = linkedSetOf<String>()
        val pairs = linkedMapOf<String, String>()

        explicitNoOptionRegex.findAll(text).forEach { m ->
            val qNo = m.groupValues[1]
            val opt = m.groupValues[2].uppercase()
            val prefixWindow = text.substring((m.range.first - 16).coerceAtLeast(0), m.range.first)
            if (!nonQuestionContextPrefixRegex.containsMatchIn(prefixWindow)) {
                pairs[qNo] = opt
            }
        }
        val explicitMatches = pairs.entries.map { it.key to it.value }
        if (explicitMatches.isNotEmpty()) {
            val preview = explicitMatches.take(3).joinToString(", ") { "No.${it.first}=${it.second}" }
            reasons += "Pola nomor soal & huruf jawaban ($preview)"
        }

        val punctuatedPairs = mutableListOf<Pair<String, String>>()
        punctuatedNoOptionRegex.findAll(text).forEach { m ->
            val qNo = m.groupValues[1]
            val opt = m.groupValues[2].uppercase()
            val prefixWindow = text.substring((m.range.first - 16).coerceAtLeast(0), m.range.first)
            if (!nonQuestionContextPrefixRegex.containsMatchIn(prefixWindow)) {
                punctuatedPairs += qNo to opt
                pairs[qNo] = opt
            }
        }
        if (punctuatedPairs.isNotEmpty() && explicitMatches.isEmpty()) {
            val preview = punctuatedPairs.take(3).joinToString(", ") { "${it.first}.${it.second}" }
            reasons += "Format kunci bernomor ($preview)"
        }

        val compactPairs = mutableListOf<Pair<String, String>>()
        compactNoOptionRegex.findAll(text).forEach { m ->
            val qNo = m.groupValues[1]
            val opt = m.groupValues[2].uppercase()
            val prefixWindow = text.substring((m.range.first - 16).coerceAtLeast(0), m.range.first)
            if (!nonQuestionContextPrefixRegex.containsMatchIn(prefixWindow)) {
                compactPairs += qNo to opt
            }
        }
        if (compactPairs.size >= 2) {
            compactPairs.forEach { (qNo, opt) -> pairs[qNo] = opt }
            val preview = compactPairs.take(3).joinToString(", ") { "${it.first}${it.second}" }
            reasons += "Beberapa pasangan angka & opsi berulang ($preview)"
        }

        val sepRuns = separatedLetterRunRegex.findAll(text).map { it.groupValues[1].trim() }.toList()
        if (sepRuns.isNotEmpty()) {
            reasons += "Deretan huruf opsi kunci (${sepRuns.first().take(24)})"
        }

        val upperRuns = compactUpperLetterRunRegex.findAll(text)
            .map { it.groupValues[1] }
            .filter { it.lowercase() !in blockedCompactWords }
            .toList()
        if (upperRuns.isNotEmpty()) {
            reasons += "Rangkaian huruf opsi (${upperRuns.first().take(20)})"
        }

        val hasCheatKeyword = cheatKeywordRegex.containsMatchIn(text)
        if (hasCheatKeyword) {
            val hasStandaloneOption = standaloneOptionLetterRegex.containsMatchIn(text)
            val hasOrdinalHint = ordinalPositionHintRegex.containsMatchIn(text)
            val hasShortCompactRun = Regex("""(?i)\b([a-e]{3,})\b""")
                .findAll(text)
                .any { it.groupValues[1].lowercase() !in blockedCompactWords }
            if (hasStandaloneOption) {
                reasons += "Kata kunci jawaban disertai huruf opsi (A-E)"
            } else if (hasOrdinalHint) {
                reasons += "Kata kunci jawaban disertai petunjuk posisi opsi"
            } else if (hasShortCompactRun) {
                reasons += "Kata kunci jawaban disertai rangkaian huruf opsi"
            }
        }

        return KeyLeakAnalysis(
            suspectedKeyLeak = reasons.isNotEmpty(),
            reasons = reasons.take(10),
            extractedPairs = pairs.entries.map { it.key to it.value },
        )
    }

    /**
     * Cross-checks extracted `(questionNo, option)` pairs against the secret `keysMap`
     * available exclusively on the Admin console.
     */
    fun matchAgainstAnswerKeys(
        rawText: String,
        keysMap: Map<String, List<String>>,
    ): List<String> {
        if (keysMap.isEmpty() || rawText.isBlank()) return emptyList()
        val analysis = analyze(rawText)
        val candidates = linkedMapOf<String, String>()
        analysis.extractedPairs.forEach { (q, opt) -> candidates[q] = opt }
        compactNoOptionRegex.findAll(rawText).forEach { m ->
            val qNo = m.groupValues[1]
            val opt = m.groupValues[2].uppercase()
            val prefixWindow = rawText.substring((m.range.first - 16).coerceAtLeast(0), m.range.first)
            if (!nonQuestionContextPrefixRegex.containsMatchIn(prefixWindow)) {
                candidates.putIfAbsent(qNo, opt)
            }
        }
        val hits = mutableListOf<String>()
        for ((qNo, opt) in candidates) {
            val actual = keysMap[qNo]?.map { it.trim().uppercase() }.orEmpty()
            if (opt in actual) {
                hits += "Soal #$qNo: opsi $opt cocok dengan kunci asli (${actual.joinToString("/")})"
            }
        }
        return hits
    }
}
