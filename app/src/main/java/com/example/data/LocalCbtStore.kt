package com.example.data

import android.content.Context
import android.os.SystemClock
import com.example.R
import com.google.firebase.Timestamp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date
import kotlin.math.max
import kotlin.math.roundToLong

class LocalCbtStore(context: Context) {
    private val appContext = context.applicationContext
    private val stateFile = File(appContext.filesDir, "tsamaco_local_cbt_v1.json")
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val persistMutex = Mutex()
    private val initialLoadDone = CompletableDeferred<Unit>()

    private data class ExamBucket(
        val ujian: UjianDoc,
        val soalList: List<SoalDoc>,
        val wacanaMap: Map<String, String>,
        val kunciMap: Map<String, List<String>>,
        val gambarMap: Map<String, String>,
        val pesertaMap: Map<String, PesertaDoc>,
        val logsMap: Map<String, List<PelanggaranLog>>,
        val pengawasMap: Map<String, PengawasStatusDoc> = emptyMap(),
        val pesanLogsMap: Map<String, PesanAuditLogDoc> = emptyMap(),
    )

    private val bucketsFlow = MutableStateFlow<Map<String, ExamBucket>>(emptyMap())

    init {
        ioScope.launch {
            try {
                val loaded = loadOrSeedInitial()
                mutex.withLock {
                    bucketsFlow.value = if (bucketsFlow.value.isEmpty()) {
                        loaded
                    } else {
                        loaded + bucketsFlow.value
                    }
                }
            } finally {
                initialLoadDone.complete(Unit)
            }
        }
    }

    private suspend fun <T> withStoreLock(block: suspend () -> T): T {
        initialLoadDone.await()
        return mutex.withLock { block() }
    }

    val allExamsFlow: Flow<List<UjianDoc>> = bucketsFlow.map { map ->
        map.values.map { it.ujian }
            .filterNot { isLinkOrQrStubId(it.id) }
            .sortedBy { it.mapel }
    }

    val activeExamsFlow: Flow<List<UjianDoc>> = bucketsFlow.map { map ->
        map.values.map { it.ujian }
            .filter { !isLinkOrQrStubId(it.id) && it.aktif && (it.jumlahSoal > 0L || it.formUrl.isNotBlank()) }
            .sortedBy { it.mapel }
    }

    fun observeQuestions(ujianId: String): Flow<List<SoalDoc>> =
        bucketsFlow.map { it[ujianId]?.soalList.orEmpty().sortedBy { q -> q.no } }

    fun observeKeys(ujianId: String): Flow<Map<String, List<String>>> =
        bucketsFlow.map { it[ujianId]?.kunciMap.orEmpty() }

    fun observeWacana(ujianId: String): Flow<Map<String, String>> =
        bucketsFlow.map { it[ujianId]?.wacanaMap.orEmpty() }

    fun observeGambar(ujianId: String): Flow<Map<String, String>> =
        bucketsFlow.map { it[ujianId]?.gambarMap.orEmpty() }

    fun observeParticipants(ujianId: String): Flow<List<PesertaDoc>> =
        bucketsFlow.map { it[ujianId]?.pesertaMap?.values.orEmpty().sortedBy { p -> p.nama } }

    fun observeParticipant(ujianId: String, uid: String): Flow<PesertaDoc?> =
        bucketsFlow.map { it[ujianId]?.pesertaMap?.get(uid) }

    fun observeViolations(ujianId: String, uid: String): Flow<List<PelanggaranLog>> =
        bucketsFlow.map {
            it[ujianId]?.logsMap?.get(uid).orEmpty().sortedByDescending { l -> l.t?.toDate()?.time ?: 0L }
        }

    fun getViolations(ujianId: String, uid: String): List<PelanggaranLog> =
        bucketsFlow.value[ujianId]?.logsMap?.get(uid).orEmpty().sortedByDescending { l -> l.t?.toDate()?.time ?: 0L }

    fun observePengawasList(ujianId: String): Flow<List<PengawasStatusDoc>> =
        bucketsFlow.map { it[ujianId]?.pengawasMap?.values.orEmpty().toList() }

    fun observePesanLogs(ujianId: String): Flow<List<PesanAuditLogDoc>> =
        bucketsFlow.map {
            it[ujianId]?.pesanLogsMap?.values.orEmpty().sortedByDescending { m -> m.sentAtMs }
        }

    fun hasExam(ujianId: String): Boolean = bucketsFlow.value.containsKey(ujianId)

    fun getParticipant(ujianId: String, uid: String): PesertaDoc? =
        bucketsFlow.value[ujianId]?.pesertaMap?.get(uid)

    suspend fun startOrResumeExam(
        identity: StudentIdentity,
        ujian: UjianDoc,
        deviceId: String,
    ): Result<ExamSessionData> = withStoreLock {
        val bucket = bucketsFlow.value[ujian.id]
            ?: return@withStoreLock Result.failure(IllegalStateException("Ujian ${ujian.mapel} belum tersedia."))
        val latestUjian = bucket.ujian
        var peserta = bucket.pesertaMap[identity.uid]

        val isNewSession = (peserta == null)
        if (peserta != null && peserta.selesai) {
            return@withStoreLock Result.success(buildFinishedSession(latestUjian, peserta))
        }

        val nowMs = System.currentTimeMillis()
        if (peserta != null && peserta.mulai != null) {
            val sisaMs = calcRemainingMs(peserta.mulai, latestUjian.durasi, peserta.tambahMenit)
            if (sisaMs < -GRACE_MS) {
                val graded = autoGradeParticipant(latestUjian, bucket, peserta)
                updateBucket(latestUjian.id) { b ->
                    b.copy(pesertaMap = b.pesertaMap + (identity.uid to graded))
                }
                return@withStoreLock Result.success(buildFinishedSession(latestUjian, graded))
            }
        }

        if (!latestUjian.aktif && peserta == null) {
            return@withStoreLock Result.failure(IllegalStateException("Ujian ${latestUjian.mapel} belum dibuka oleh pengawas."))
        }

        val bank = bucket.soalList.sortedBy { it.no }
        val normalizedFormUrl = normalizeExamFormUrl(latestUjian.formUrl)
        val isFormOnlyExam = bank.isEmpty() && normalizedFormUrl.isNotBlank()
        if (peserta == null) {
            if (bank.isEmpty() && normalizedFormUrl.isBlank()) {
                return@withStoreLock Result.failure(IllegalStateException("Bank soal ${latestUjian.mapel} belum tersedia."))
            }
            val ids = bank.map { it.no }.let { if (latestUjian.acakSoal) it.shuffled() else it }
            val opsiOrder = bank.associate { q ->
                val keys = q.opsi.keys.sorted().let { if (latestUjian.acakOpsi) it.shuffled() else it }
                q.no.toString() to keys
            }
            peserta = PesertaDoc(
                uid = identity.uid,
                nama = identity.nama,
                asalMadrasah = identity.asalMadrasah,
                mapelLogin = identity.mapelNama,
                mapel = latestUjian.mapel.ifBlank { latestUjian.judul },
                mulai = Timestamp(Date(nowMs)),
                tambahMenit = 0L,
                urutan = mapOf("ids" to ids, "opsi" to opsiOrder),
                jawaban = emptyMap(),
                ragu = emptyMap(),
                deviceId = deviceId,
                lastSeenMs = nowMs,
                pelanggaran = 0L,
                darurat = 0L,
                selesai = false,
            )
            updateBucket(latestUjian.id) { b ->
                b.copy(pesertaMap = b.pesertaMap + (identity.uid to peserta))
            }
        } else {
            val existingDev = peserta.deviceId
            if (!existingDev.isNullOrBlank() &&
                existingDev != deviceId &&
                nowMs - peserta.lastSeenMs < STALE_MS
            ) {
                return@withStoreLock Result.failure(
                    DeviceLockedException(
                        "Sesi peserta ${identity.nama} sedang aktif di perangkat lain. Tunggu 30 detik atau gunakan Keluar Darurat."
                    )
                )
            }
            peserta = peserta.copy(deviceId = deviceId, lastSeenMs = nowMs)
            updateBucket(latestUjian.id) { b ->
                b.copy(pesertaMap = b.pesertaMap + (identity.uid to peserta))
            }
        }

        val byNo = bank.associateBy { it.no }
        val orderedIds = (peserta.urutan["ids"] as? List<*>)
            ?.mapNotNull { (it as? Number)?.toLong() }
            ?: bank.map { it.no }

        @Suppress("UNCHECKED_CAST")
        val opsiMapRaw = peserta.urutan["opsi"] as? Map<String, Any?> ?: emptyMap()

        val rendered = orderedIds.mapNotNull { qNo ->
            val q = byNo[qNo] ?: return@mapNotNull null
            val rawKeys = (opsiMapRaw[qNo.toString()] as? List<*>)
                ?.mapNotNull { it as? String }
                ?: q.opsi.keys.sorted()
            val options = rawKeys.mapNotNull { k ->
                val text = q.opsi[k] ?: return@mapNotNull null
                RenderedOption(key = k, teks = text)
            }
            RenderedQuestion(
                no = q.no,
                wacana = if (q.wacanaId.isNotBlank()) bucket.wacanaMap[q.wacanaId].orEmpty() else "",
                multi = q.multi,
                teks = q.teks,
                opsi = options,
            )
        }

        val totalMenit = (latestUjian.durasi + peserta.tambahMenit).coerceAtLeast(1L)
        val sisaDetik = if (isNewSession) {
            totalMenit * 60L
        } else {
            max(
                0L,
                (calcRemainingMs(peserta.mulai, latestUjian.durasi, peserta.tambahMenit) / 1000.0).roundToLong()
            )
        }
        val startServerMs = peserta.mulai?.toDate()?.time ?: nowMs

        Result.success(
            ExamSessionData(
                ujianId = latestUjian.id,
                uid = identity.uid,
                finished = false,
                judul = latestUjian.judul,
                mapel = latestUjian.mapel,
                mapelLogin = peserta.mapelLogin,
                nama = peserta.nama,
                asalMadrasah = peserta.asalMadrasah.ifBlank { identity.asalMadrasah },
                skema = latestUjian.skema,
                poin = latestUjian.poin,
                tampilNilai = latestUjian.tampilNilai,
                sisaDetik = sisaDetik,
                baseElapsedMs = SystemClock.elapsedRealtime(),
                durasiTotalMenit = totalMenit,
                startedAtServerMs = startServerMs,
                questions = rendered,
                gambarMap = bucket.gambarMap,
                jawaban = peserta.jawaban,
                ragu = peserta.ragu,
                antiCurang = latestUjian.antiCurang,
                batasPelanggaran = resolveMaxViolations(latestUjian.antiCurang, latestUjian.batas),
                pelanggaran = peserta.pelanggaran.toInt(),
                darurat = peserta.darurat.toInt(),
                hasEmergencyPin = latestUjian.pinDaruratHash.isNotBlank(),
                pinDaruratHash = latestUjian.pinDaruratHash,
                scoreSummary = null,
                formUrl = if (isFormOnlyExam) normalizedFormUrl else "",
                adminLocked = peserta.adminLocked,
                initialForceExitNonce = peserta.forceExitNonce,
                initialAdminMessageNonce = peserta.adminMessageNonce,
            )
        )
    }

    suspend fun saveProgress(
        ujianId: String,
        uid: String,
        jawaban: Map<String, String>,
        ragu: Map<String, Boolean>,
        deviceId: String,
    ): Result<Unit> = withStoreLock {
        val bucket = bucketsFlow.value[ujianId] ?: return@withStoreLock Result.success(Unit)
        val p = bucket.pesertaMap[uid] ?: return@withStoreLock Result.success(Unit)
        if (p.selesai) return@withStoreLock Result.failure(IllegalStateException("Ujian sudah selesai."))
        val updated = p.copy(
            jawaban = cleanJawaban(jawaban),
            ragu = cleanRagu(ragu),
            deviceId = deviceId,
            lastSeenMs = System.currentTimeMillis(),
        )
        updateBucket(ujianId) { b -> b.copy(pesertaMap = b.pesertaMap + (uid to updated)) }
        Result.success(Unit)
    }

    suspend fun submitExam(
        ujianId: String,
        uid: String,
        jawaban: Map<String, String>,
        ragu: Map<String, Boolean>,
        deviceId: String,
    ): Result<Unit> = withStoreLock {
        val bucket = bucketsFlow.value[ujianId] ?: return@withStoreLock Result.success(Unit)
        val p = bucket.pesertaMap[uid] ?: return@withStoreLock Result.success(Unit)
        val saved = p.copy(
            jawaban = cleanJawaban(jawaban),
            ragu = cleanRagu(ragu),
            deviceId = deviceId,
            lastSeenMs = System.currentTimeMillis(),
            selesai = true,
            selesaiPada = Timestamp.now(),
        )
        val graded = autoGradeParticipant(bucket.ujian, bucket, saved)
        updateBucket(ujianId) { b -> b.copy(pesertaMap = b.pesertaMap + (uid to graded)) }
        Result.success(Unit)
    }

    suspend fun recordViolation(ujianId: String, uid: String, jenis: String, detik: Int): Result<Long> = withStoreLock {
        val bucket = bucketsFlow.value[ujianId] ?: return@withStoreLock Result.success(0L)
        val p = bucket.pesertaMap[uid] ?: return@withStoreLock Result.success(0L)
        val newCount = p.pelanggaran + 1L
        val log = PelanggaranLog(
            docId = "log_${System.currentTimeMillis()}",
            jenis = jenis.trim().ifEmpty { "Pelanggaran" }.take(80),
            detik = detik.coerceIn(0, 86400).toLong(),
            t = Timestamp.now(),
        )
        val existingLogs = bucket.logsMap[uid].orEmpty()
        updateBucket(ujianId) { b ->
            b.copy(
                pesertaMap = b.pesertaMap + (uid to p.copy(pelanggaran = newCount)),
                logsMap = b.logsMap + (uid to (existingLogs + log)),
            )
        }
        Result.success(newCount)
    }

    suspend fun pingHeartbeat(ujianId: String, uid: String, deviceId: String) = withStoreLock {
        val bucket = bucketsFlow.value[ujianId] ?: return@withStoreLock
        val p = bucket.pesertaMap[uid] ?: return@withStoreLock
        if (!p.selesai) {
            updateBucket(ujianId) { b ->
                b.copy(
                    pesertaMap = b.pesertaMap + (uid to p.copy(
                        deviceId = deviceId,
                        lastSeenMs = System.currentTimeMillis(),
                    ))
                )
            }
        }
    }

    suspend fun emergencyLogout(ujianId: String, uid: String): Result<Unit> = withStoreLock {
        val bucket = bucketsFlow.value[ujianId] ?: return@withStoreLock Result.success(Unit)
        val p = bucket.pesertaMap[uid] ?: return@withStoreLock Result.success(Unit)
        if (!p.selesai && p.darurat >= 2L) {
            return@withStoreLock Result.failure(
                IllegalStateException("Batas logout darurat (2x) sudah habis. Minta pengawas melepas kunci.")
            )
        }
        val log = PelanggaranLog(
            docId = "log_${System.currentTimeMillis()}",
            jenis = "Logout darurat",
            detik = 0L,
            t = Timestamp.now(),
        )
        val updated = p.copy(
            deviceId = null,
            darurat = p.darurat + 1L,
            lastSeenMs = System.currentTimeMillis(),
        )
        updateBucket(ujianId) { b ->
            b.copy(
                pesertaMap = b.pesertaMap + (uid to updated),
                logsMap = b.logsMap + (uid to (b.logsMap[uid].orEmpty() + log)),
            )
        }
        Result.success(Unit)
    }

    // ==================== LOCAL TEACHER ACTIONS (WHEN ENTERED WITH KODE GURU) ====================

    suspend fun prepareTwelveMapel(): Result<Int> = withStoreLock {
        val current = bucketsFlow.value.toMutableMap()
        var created = 0
        for (m in DAFTAR_MAPEL + MAPEL_FORM_OPTION) {
            val id = m.ujianId
            if (current.containsKey(id)) continue
            val isForm = m.bidang == "form"
            val doc = UjianDoc(
                id = id,
                judul = if (isForm) m.nama else "TSAMACO - ${m.nama}",
                mapel = m.nama,
                mapelId = m.id,
                bidang = m.bidang,
                sumber = if (isForm) "form" else "tsamaco",
                durasi = if (isForm) 90L else 120L,
                jumlahSoal = 0L,
                skema = if (isForm) "persen" else "poin",
                poin = PoinConfig(3L, -1L, 0L),
                acakSoal = true,
                acakOpsi = true,
                aktif = false,
                antiCurang = true,
                batas = 3L,
                tampilNilai = true,
                petunjuk = DEFAULT_PETUNJUK,
                kunciTerverifikasi = isForm,
            )
            current[id] = ExamBucket(
                ujian = doc,
                soalList = emptyList(),
                wacanaMap = emptyMap(),
                kunciMap = emptyMap(),
                gambarMap = emptyMap(),
                pesertaMap = emptyMap(),
                logsMap = emptyMap(),
            )
            created++
        }
        bucketsFlow.value = current
        persistAsync(current)
        Result.success(created)
    }

    data class LocalExamSnapshot(
        val ujian: UjianDoc,
        val soalList: List<SoalDoc>,
        val wacanaMap: Map<String, String>,
        val kunciMap: Map<String, List<String>>,
        val gambarMap: Map<String, String>,
    )

    fun getLocalExamsForCloudSync(): List<LocalExamSnapshot> {
        return bucketsFlow.value.values
            .filter { b ->
                !b.ujian.id.startsWith("link-") &&
                    (b.soalList.isNotEmpty() || b.ujian.formUrl.isNotBlank() || b.ujian.aktif)
            }
            .map { b ->
                LocalExamSnapshot(
                    ujian = b.ujian,
                    soalList = b.soalList,
                    wacanaMap = b.wacanaMap,
                    kunciMap = b.kunciMap,
                    gambarMap = b.gambarMap,
                )
            }
    }

    suspend fun ensureStudentPastedLinkExam(ujian: UjianDoc) = withStoreLock {
        val current = bucketsFlow.value.toMutableMap()
        val existing = current[ujian.id]
        if (existing == null) {
            current[ujian.id] = ExamBucket(
                ujian = ujian.copy(aktif = true),
                soalList = emptyList(),
                wacanaMap = emptyMap(),
                kunciMap = emptyMap(),
                gambarMap = emptyMap(),
                pesertaMap = emptyMap(),
                logsMap = emptyMap(),
            )
            bucketsFlow.value = current
            persistAsync(current)
        }
    }

    suspend fun ensureMapelBucket(mapelId: String) = withStoreLock {
        val option = (DAFTAR_MAPEL + MAPEL_FORM_OPTION).firstOrNull { it.id == mapelId } ?: return@withStoreLock
        val ujianId = option.ujianId
        if (bucketsFlow.value.containsKey(ujianId)) return@withStoreLock
        val current = bucketsFlow.value.toMutableMap()
        val doc = UjianDoc(
            id = ujianId,
            judul = if (option.bidang == "form") option.nama else "TSAMACO - ${option.nama}",
            mapel = option.nama,
            mapelId = option.id,
            bidang = option.bidang,
            sumber = if (option.bidang == "form") "form" else "tsamaco",
            durasi = 120L,
            jumlahSoal = 0L,
            skema = "poin",
            poin = PoinConfig(3L, -1L, 0L),
            acakSoal = true,
            acakOpsi = true,
            aktif = false,
            antiCurang = true,
            batas = 3L,
            tampilNilai = true,
            petunjuk = DEFAULT_PETUNJUK,
            kunciTerverifikasi = false,
        )
        current[ujianId] = ExamBucket(
            ujian = doc,
            soalList = emptyList(),
            wacanaMap = emptyMap(),
            kunciMap = emptyMap(),
            gambarMap = emptyMap(),
            pesertaMap = emptyMap(),
            logsMap = emptyMap(),
        )
        bucketsFlow.value = current
        persistAsync(current)
    }

    suspend fun saveUjianConfig(ujian: UjianDoc): Result<Unit> = withStoreLock {
        val bucket = bucketsFlow.value[ujian.id]
            ?: return@withStoreLock Result.failure(IllegalStateException("Ujian tidak ditemukan."))
        if (ujian.kunciTerverifikasi) {
            val err = validateExamKeysReadyForVerification(ujian, bucket.soalList, bucket.kunciMap)
            if (err != null) return@withStoreLock Result.failure(IllegalStateException(err))
        }
        updateBucket(ujian.id) { b ->
            b.copy(
                ujian = ujian.copy(
                    staffMessageText = b.ujian.staffMessageText,
                    staffMessageSender = b.ujian.staffMessageSender,
                    staffMessageAtMs = b.ujian.staffMessageAtMs,
                    staffMessageNonce = b.ujian.staffMessageNonce,
                )
            )
        }
        Result.success(Unit)
    }

    suspend fun setExamActive(ujianId: String, active: Boolean): Result<Unit> = withStoreLock {
        if (!bucketsFlow.value.containsKey(ujianId)) {
            return@withStoreLock Result.failure(IllegalStateException("Ujian tidak ditemukan."))
        }
        updateBucket(ujianId) { b ->
            b.copy(ujian = b.ujian.copy(aktif = active))
        }
        Result.success(Unit)
    }

    suspend fun sendMessageToPengawas(
        ujianIds: List<String>,
        text: String,
        sender: String = "Admin CBT",
    ): Result<Int> = withStoreLock {
        val cleanText = text.trim().take(400)
        if (cleanText.isEmpty()) return@withStoreLock Result.failure(IllegalArgumentException("Pesan tidak boleh kosong."))
        val cleanSender = sender.trim().ifEmpty { "Admin CBT" }.take(80)
        val targetSet = ujianIds.distinct().filter { it.isNotBlank() }.toSet()
        if (targetSet.isEmpty()) return@withStoreLock Result.failure(IllegalStateException("Belum ada mapel/ujian yang tersedia."))
        val nowMs = System.currentTimeMillis()
        val current = bucketsFlow.value.toMutableMap()
        var count = 0
        for (id in targetSet) {
            val b = current[id] ?: continue
            current[id] = b.copy(
                ujian = b.ujian.copy(
                    staffMessageText = cleanText,
                    staffMessageSender = cleanSender,
                    staffMessageAtMs = nowMs,
                    staffMessageNonce = b.ujian.staffMessageNonce + 1L,
                )
            )
            count++
        }
        if (count > 0) {
            bucketsFlow.value = current
            persistAsync(current)
            Result.success(count)
        } else {
            Result.failure(IllegalStateException("Mapel/ujian tujuan tidak ditemukan."))
        }
    }

    suspend fun upsertPengawasStatus(ujianId: String, status: PengawasStatusDoc): Result<Unit> = withStoreLock {
        if (!bucketsFlow.value.containsKey(ujianId) || status.sessionId.isBlank()) {
            return@withStoreLock Result.failure(IllegalStateException("Ujian tidak ditemukan."))
        }
        updateBucket(ujianId) { b ->
            val updated = b.pengawasMap.toMutableMap()
            updated[status.sessionId] = status
            b.copy(pengawasMap = updated)
        }
        Result.success(Unit)
    }

    suspend fun deletePengawasStatus(ujianId: String, sessionId: String): Result<Unit> = withStoreLock {
        if (!bucketsFlow.value.containsKey(ujianId)) {
            return@withStoreLock Result.failure(IllegalStateException("Ujian tidak ditemukan."))
        }
        updateBucket(ujianId) { b ->
            val updated = b.pengawasMap.toMutableMap()
            updated.remove(sessionId)
            b.copy(pengawasMap = updated)
        }
        Result.success(Unit)
    }

    suspend fun verifyExamKeys(ujianId: String, verified: Boolean): Result<Unit> = withStoreLock {
        val bucket = bucketsFlow.value[ujianId]
            ?: return@withStoreLock Result.failure(IllegalStateException("Ujian tidak ditemukan."))
        if (verified) {
            val err = validateExamKeysReadyForVerification(bucket.ujian, bucket.soalList, bucket.kunciMap)
            if (err != null) return@withStoreLock Result.failure(IllegalStateException(err))
        }
        updateBucket(ujianId) { b -> b.copy(ujian = b.ujian.copy(kunciTerverifikasi = verified)) }
        Result.success(Unit)
    }

    suspend fun createCustomFormExam(
        judul: String,
        mapelId: String = "",
        folder: String = "",
    ): Result<String> = withStoreLock {
        val cleanTitle = judul.trim().ifEmpty { "Ujian Tambahan" }.take(120)
        val cleanFolder = folder.trim().take(80)
        val mapelOpt = (DAFTAR_MAPEL + MAPEL_FORM_OPTION).firstOrNull { it.id == mapelId.trim() }
        val resolvedMapelId = mapelOpt?.id ?: ""
        val resolvedMapelName = mapelOpt?.nama ?: cleanTitle
        val resolvedBidang = mapelOpt?.bidang ?: "form"
        val resolvedSumber = if (resolvedBidang == "form") "form" else "tsamaco"
        val slug = cleanTitle.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(32).ifEmpty { "ujian" }
        val prefix = if (resolvedMapelId.isNotBlank()) resolvedMapelId else "form"
        val ujianId = "$prefix-$slug-${System.currentTimeMillis().toString().takeLast(4)}"
        val doc = UjianDoc(
            id = ujianId,
            judul = cleanTitle,
            mapel = resolvedMapelName,
            mapelId = resolvedMapelId,
            bidang = resolvedBidang,
            sumber = resolvedSumber,
            folder = cleanFolder,
            durasi = if (resolvedBidang == "form") 90L else 120L,
            jumlahSoal = 0L,
            skema = if (resolvedBidang == "form") "persen" else "poin",
            poin = PoinConfig(3L, -1L, 0L),
            acakSoal = true,
            acakOpsi = true,
            aktif = false,
            antiCurang = true,
            batas = 3L,
            tampilNilai = true,
            petunjuk = DEFAULT_PETUNJUK,
            kunciTerverifikasi = resolvedBidang == "form",
        )
        val current = bucketsFlow.value.toMutableMap()
        current[ujianId] = ExamBucket(
            ujian = doc,
            soalList = emptyList(),
            wacanaMap = emptyMap(),
            kunciMap = emptyMap(),
            gambarMap = emptyMap(),
            pesertaMap = emptyMap(),
            logsMap = emptyMap(),
        )
        bucketsFlow.value = current
        persistAsync(current)
        Result.success(ujianId)
    }

    suspend fun saveImportedBundle(
        targetUjianId: String,
        targetMapel: MapelOption?,
        bundle: ImportedExamBundle,
        replaceAll: Boolean,
    ): Result<Int> = withStoreLock {
        val existing = bucketsFlow.value[targetUjianId]
        if (existing != null && existing.pesertaMap.isNotEmpty()) {
            return@withStoreLock Result.failure(
                IllegalStateException("Sudah ada peserta pada ujian ini. Ulang semua siswa dari tab Pantau terlebih dahulu.")
            )
        }
        for (q in bundle.questions) {
            if (q.opsi.size < 2) return@withStoreLock Result.failure(IllegalArgumentException("Soal no. ${q.no} memiliki kurang dari 2 opsi."))
            if (q.kunci.isEmpty()) return@withStoreLock Result.failure(IllegalArgumentException("Soal no. ${q.no} belum memiliki kunci jawaban."))
        }

        val baseUjian = when {
            bundle.suggestedUjian != null && (replaceAll || existing == null) -> {
                bundle.suggestedUjian.copy(id = targetUjianId, aktif = existing?.ujian?.aktif ?: true)
            }
            existing != null -> existing.ujian
            targetMapel != null -> UjianDoc(
                id = targetUjianId,
                judul = "TSAMACO - ${targetMapel.nama}",
                mapel = targetMapel.nama,
                mapelId = targetMapel.id,
                bidang = targetMapel.bidang,
                sumber = "tsamaco",
                aktif = true,
            )
            else -> UjianDoc(id = targetUjianId, judul = bundle.title, mapel = bundle.title, aktif = true)
        }

        val prevSoal = if (replaceAll) emptyList() else existing?.soalList.orEmpty()
        val prevWacana = if (replaceAll) emptyMap() else existing?.wacanaMap.orEmpty()
        val prevKunci = if (replaceAll) emptyMap() else existing?.kunciMap.orEmpty()
        val prevGambar = existing?.gambarMap.orEmpty() + bundle.imagesDataUriById

        val startNo = if (replaceAll) 0L else (prevSoal.maxOfOrNull { it.no } ?: 0L)
        val wacanaOut = prevWacana.toMutableMap()
        val wacanaIdByText = mutableMapOf<String, String>()
        prevWacana.forEach { (id, txt) -> wacanaIdByText[txt] = id }

        val newSoal = prevSoal.toMutableList()
        val newKunci = prevKunci.toMutableMap()

        bundle.questions.forEachIndexed { idx, item ->
            val no = startNo + idx + 1L
            val docId = no.toString().padStart(4, '0')
            var wid = ""
            if (item.wacanaText.isNotBlank()) {
                wid = wacanaIdByText.getOrPut(item.wacanaText) {
                    val newWId = "w_${wacanaOut.size + 1}"
                    wacanaOut[newWId] = item.wacanaText
                    newWId
                }
            }
            val validKunci = item.kunci.filter { it in item.opsi.keys }.distinct().sorted()
            newSoal.removeAll { it.no == no }
            newSoal.add(
                SoalDoc(
                    docId = docId,
                    no = no,
                    teks = item.teks,
                    opsi = item.opsi,
                    wacanaId = wid,
                    multi = validKunci.size > 1,
                )
            )
            newKunci[no.toString()] = validKunci
        }

        val finalBucket = ExamBucket(
            ujian = baseUjian.copy(
                jumlahSoal = newSoal.size.toLong(),
                kunciTerverifikasi = false,
            ),
            soalList = newSoal.sortedBy { it.no },
            wacanaMap = wacanaOut,
            kunciMap = newKunci,
            gambarMap = prevGambar,
            pesertaMap = existing?.pesertaMap.orEmpty(),
            logsMap = existing?.logsMap.orEmpty(),
        )
        val current = bucketsFlow.value.toMutableMap()
        current[targetUjianId] = finalBucket
        bucketsFlow.value = current
        persistAsync(current)
        Result.success(if (replaceAll) newSoal.size else bundle.questions.size)
    }

    suspend fun uploadImageBase64(ujianId: String, dataUri: String): Result<String> = withStoreLock {
        val imgId = "img_${System.currentTimeMillis()}"
        updateBucket(ujianId) { b -> b.copy(gambarMap = b.gambarMap + (imgId to dataUri)) }
        Result.success(imgId)
    }

    suspend fun saveSingleQuestion(
        ujianId: String,
        existingNo: Long?,
        teksInput: String,
        wacanaInput: String,
        opsiInput: Map<String, String>,
        kunciInput: List<String>,
    ): Result<Unit> = withStoreLock {
        val bucket = bucketsFlow.value[ujianId]
            ?: return@withStoreLock Result.failure(IllegalStateException("Ujian tidak ditemukan."))
        val teks = teksInput.trim()
        if (teks.isEmpty()) return@withStoreLock Result.failure(IllegalArgumentException("Teks pertanyaan wajib diisi."))
        val cleanOpsi = opsiInput.filterKeys { it in listOf("A", "B", "C", "D", "E") }
            .mapValues { it.value.trim() }
            .filterValues { it.isNotEmpty() }
        if (cleanOpsi.size < 2) return@withStoreLock Result.failure(IllegalArgumentException("Minimal harus ada 2 pilihan jawaban."))
        val cleanKunci = kunciInput.map { it.trim().uppercase() }.filter { it in cleanOpsi.keys }.distinct().sorted()
        if (cleanKunci.isEmpty()) return@withStoreLock Result.failure(IllegalArgumentException("Pilih minimal 1 kunci jawaban."))

        val no = existingNo ?: ((bucket.soalList.maxOfOrNull { it.no } ?: 0L) + 1L)
        val docId = no.toString().padStart(4, '0')
        val wacanaMap = bucket.wacanaMap.toMutableMap()
        var wid = ""
        if (wacanaInput.trim().isNotEmpty()) {
            wid = "w_$no"
            wacanaMap[wid] = wacanaInput.trim()
        }

        val updatedList = bucket.soalList.filterNot { it.no == no } + SoalDoc(
            docId = docId,
            no = no,
            teks = teks,
            opsi = cleanOpsi,
            wacanaId = wid,
            multi = cleanKunci.size > 1,
        )
        val updatedKeys = bucket.kunciMap + (no.toString() to cleanKunci)
        updateBucket(ujianId) { b ->
            b.copy(
                ujian = b.ujian.copy(
                    jumlahSoal = updatedList.size.toLong(),
                    kunciTerverifikasi = false,
                ),
                soalList = updatedList.sortedBy { it.no },
                wacanaMap = wacanaMap,
                kunciMap = updatedKeys,
            )
        }
        Result.success(Unit)
    }

    suspend fun deleteQuestion(ujianId: String, no: Long): Result<Unit> = withStoreLock {
        val bucket = bucketsFlow.value[ujianId] ?: return@withStoreLock Result.success(Unit)
        val updatedList = bucket.soalList.filterNot { it.no == no }
        val updatedKeys = bucket.kunciMap - no.toString()
        updateBucket(ujianId) { b ->
            b.copy(
                ujian = b.ujian.copy(
                    jumlahSoal = updatedList.size.toLong(),
                    kunciTerverifikasi = false,
                ),
                soalList = updatedList,
                kunciMap = updatedKeys,
            )
        }
        Result.success(Unit)
    }

    suspend fun rekapUjian(ujian: UjianDoc, forceRecalculate: Boolean = false): Result<Int> = withStoreLock {
        val bucket = bucketsFlow.value[ujian.id] ?: return@withStoreLock Result.success(0)
        val updatedMap = bucket.pesertaMap.toMutableMap()
        var gradedCount = 0
        for ((uid, p) in bucket.pesertaMap) {
            val expired = !p.selesai && calcRemainingMs(p.mulai, bucket.ujian.durasi, p.tambahMenit) < -GRACE_MS
            if ((p.selesai && (forceRecalculate || p.nilai == null)) || expired) {
                val next = autoGradeParticipant(bucket.ujian, bucket, p.copy(selesai = true))
                val changed = !p.selesai ||
                    p.nilai != next.nilai ||
                    p.maks != next.maks ||
                    p.persen != next.persen ||
                    p.benar != next.benar ||
                    p.sebagian != next.sebagian ||
                    p.salah != next.salah ||
                    p.kosong != next.kosong
                if (changed) {
                    updatedMap[uid] = next
                    gradedCount++
                }
            }
        }
        if (gradedCount > 0) {
            updateBucket(ujian.id) { b -> b.copy(pesertaMap = updatedMap) }
        }
        Result.success(gradedCount)
    }

    suspend fun addExtraTime(ujianId: String, uid: String, minutes: Int): Result<Unit> = withStoreLock {
        updateBucket(ujianId) { b ->
            val p = b.pesertaMap[uid] ?: return@updateBucket b
            b.copy(pesertaMap = b.pesertaMap + (uid to p.copy(tambahMenit = p.tambahMenit + minutes.coerceIn(1, 180))))
        }
        Result.success(Unit)
    }

    suspend fun releaseDeviceLock(ujianId: String, uid: String): Result<Unit> = withStoreLock {
        updateBucket(ujianId) { b ->
            val p = b.pesertaMap[uid] ?: return@updateBucket b
            b.copy(pesertaMap = b.pesertaMap + (uid to p.copy(deviceId = null, lastSeenMs = 0L)))
        }
        Result.success(Unit)
    }

    suspend fun resetParticipant(ujianId: String, uid: String): Result<Unit> = withStoreLock {
        updateBucket(ujianId) { b ->
            b.copy(
                pesertaMap = b.pesertaMap - uid,
                logsMap = b.logsMap - uid,
            )
        }
        Result.success(Unit)
    }

    suspend fun forceSubmitParticipant(ujianId: String, uid: String): Result<Unit> = withStoreLock {
        val bucket = bucketsFlow.value[ujianId]
            ?: return@withStoreLock Result.failure(IllegalStateException("Ujian tidak ditemukan."))
        val p = bucket.pesertaMap[uid]
            ?: return@withStoreLock Result.failure(IllegalStateException("Peserta tidak ditemukan."))
        val graded = autoGradeParticipant(bucket.ujian, bucket, p.copy(selesai = true))
        updateBucket(ujianId) { b -> b.copy(pesertaMap = b.pesertaMap + (uid to graded)) }
        Result.success(Unit)
    }

    suspend fun setParticipantAdminLocked(ujianId: String, uid: String, locked: Boolean): Result<Unit> = withStoreLock {
        updateBucket(ujianId) { b ->
            val p = b.pesertaMap[uid] ?: return@updateBucket b
            b.copy(pesertaMap = b.pesertaMap + (uid to p.copy(adminLocked = locked)))
        }
        Result.success(Unit)
    }

    suspend fun triggerParticipantForceExit(ujianId: String, uid: String): Result<Unit> = withStoreLock {
        updateBucket(ujianId) { b ->
            val p = b.pesertaMap[uid] ?: return@updateBucket b
            b.copy(pesertaMap = b.pesertaMap + (uid to p.copy(forceExitNonce = p.forceExitNonce + 1L)))
        }
        Result.success(Unit)
    }

    suspend fun deleteParticipant(ujianId: String, uid: String): Result<Unit> {
        return resetParticipant(ujianId, uid)
    }

    suspend fun sendMessageToParticipant(
        ujianId: String,
        uid: String,
        text: String,
        sender: String = "Admin CBT",
    ): Result<Unit> = withStoreLock {
        val cleanText = text.trim().take(400)
        if (cleanText.isEmpty()) return@withStoreLock Result.failure(IllegalArgumentException("Pesan tidak boleh kosong."))
        val cleanSender = sender.trim().ifEmpty { "Admin CBT" }.take(80)
        val nowMs = System.currentTimeMillis()
        updateBucket(ujianId) { b ->
            val p = b.pesertaMap[uid] ?: return@updateBucket b
            b.copy(
                pesertaMap = b.pesertaMap + (
                    uid to p.copy(
                        adminMessageText = cleanText,
                        adminMessageSender = cleanSender,
                        adminMessageAtMs = nowMs,
                        adminMessageNonce = p.adminMessageNonce + 1L,
                    )
                )
            )
        }
        Result.success(Unit)
    }

    suspend fun sendMessageToAllParticipants(
        ujianId: String,
        uids: List<String>,
        text: String,
        sender: String = "Admin CBT",
    ): Result<Int> = withStoreLock {
        val cleanText = text.trim().take(400)
        if (cleanText.isEmpty()) return@withStoreLock Result.failure(IllegalArgumentException("Pesan tidak boleh kosong."))
        val cleanSender = sender.trim().ifEmpty { "Admin CBT" }.take(80)
        val targetSet = uids.toSet()
        val nowMs = System.currentTimeMillis()
        var sentCount = 0
        updateBucket(ujianId) { b ->
            val nextPeserta = b.pesertaMap.mapValues { (uid, p) ->
                if (targetSet.isEmpty() || uid in targetSet) {
                    sentCount++
                    p.copy(
                        adminMessageText = cleanText,
                        adminMessageSender = cleanSender,
                        adminMessageAtMs = nowMs,
                        adminMessageNonce = p.adminMessageNonce + 1L,
                    )
                } else {
                    p
                }
            }
            b.copy(pesertaMap = nextPeserta)
        }
        if (sentCount == 0) {
            Result.failure(IllegalStateException("Belum ada peserta pada ujian ini."))
        } else {
            Result.success(sentCount)
        }
    }

    suspend fun recordPesanAuditLog(ujianId: String, log: PesanAuditLogDoc): Result<Unit> = withStoreLock {
        val logId = log.id.ifBlank {
            "m_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(8)}"
        }
        val cleanLog = log.copy(
            id = logId,
            sentAtMs = if (log.sentAtMs > 0L) log.sentAtMs else System.currentTimeMillis(),
        )
        updateBucket(ujianId) { b ->
            b.copy(pesanLogsMap = b.pesanLogsMap + (logId to cleanLog))
        }
        Result.success(Unit)
    }

    suspend fun deletePesanLog(ujianId: String, logId: String): Result<Unit> = withStoreLock {
        updateBucket(ujianId) { b ->
            b.copy(pesanLogsMap = b.pesanLogsMap - logId)
        }
        Result.success(Unit)
    }

    suspend fun deleteExam(ujianId: String): Result<Unit> = withStoreLock {
        val current = bucketsFlow.value.toMutableMap()
        if (current.remove(ujianId) != null) {
            bucketsFlow.value = current
            persistAsync(current)
        }
        Result.success(Unit)
    }

    suspend fun deleteFolderExams(examIds: List<String>): Result<Int> = withStoreLock {
        val current = bucketsFlow.value.toMutableMap()
        var deleted = 0
        for (id in examIds.distinct()) {
            if (current.remove(id) != null) deleted++
        }
        if (deleted > 0) {
            bucketsFlow.value = current
            persistAsync(current)
        }
        Result.success(deleted)
    }

    // ==================== INTERNALS & PERSISTENCE ====================

    private fun autoGradeParticipant(ujian: UjianDoc, bucket: ExamBucket, p: PesertaDoc): PesertaDoc {
        val allIds = bucket.soalList.map { it.no }
        val allIdSet = allIds.toSet()
        val rawOrder = (p.urutan["ids"] as? List<*>)
            ?.mapNotNull { (it as? Number)?.toLong() }
            .orEmpty()
        val participantIds = rawOrder
            .filter { it in allIdSet }
            .takeIf { it.isNotEmpty() }
            ?: allIds
        if (participantIds.isEmpty()) {
            return p.copy(
                selesai = true,
                selesaiPada = p.selesaiPada ?: Timestamp.now(),
            )
        }
        val summary = CbtScoringEngine.hitung(ujian, participantIds, bucket.kunciMap, p.jawaban)
        return p.copy(
            selesai = true,
            nilai = summary.nilai,
            maks = summary.maks,
            persen = summary.persen,
            benar = summary.benar.toLong(),
            sebagian = summary.sebagian.toLong(),
            salah = summary.salah.toLong(),
            kosong = summary.kosong.toLong(),
            selesaiPada = p.selesaiPada ?: Timestamp.now(),
        )
    }

    private fun buildFinishedSession(ujian: UjianDoc, peserta: PesertaDoc): ExamSessionData {
        val summary = if (ujian.tampilNilai && peserta.nilai != null) {
            ScoreSummary(
                nilai = peserta.nilai,
                maks = peserta.maks ?: 100.0,
                persen = peserta.persen ?: peserta.nilai,
                skema = ujian.skema,
                benar = (peserta.benar ?: 0L).toInt(),
                sebagian = (peserta.sebagian ?: 0L).toInt(),
                salah = (peserta.salah ?: 0L).toInt(),
                kosong = (peserta.kosong ?: 0L).toInt(),
            )
        } else null

        return ExamSessionData(
            ujianId = ujian.id,
            uid = peserta.uid,
            finished = true,
            judul = ujian.judul,
            mapel = peserta.mapel.ifBlank { ujian.mapel },
            mapelLogin = peserta.mapelLogin,
            nama = peserta.nama,
            asalMadrasah = peserta.asalMadrasah,
            skema = ujian.skema,
            poin = ujian.poin,
            tampilNilai = ujian.tampilNilai,
            sisaDetik = 0L,
            baseElapsedMs = SystemClock.elapsedRealtime(),
            durasiTotalMenit = ujian.durasi + peserta.tambahMenit,
            startedAtServerMs = peserta.mulai?.toDate()?.time ?: 0L,
            questions = emptyList(),
            gambarMap = emptyMap(),
            jawaban = peserta.jawaban,
            ragu = peserta.ragu,
            antiCurang = ujian.antiCurang,
            batasPelanggaran = resolveMaxViolations(ujian.antiCurang, ujian.batas),
            pelanggaran = peserta.pelanggaran.toInt(),
            darurat = peserta.darurat.toInt(),
            hasEmergencyPin = ujian.pinDaruratHash.isNotBlank(),
            pinDaruratHash = ujian.pinDaruratHash,
            scoreSummary = summary,
            formUrl = if (ujian.jumlahSoal == 0L) normalizeExamFormUrl(ujian.formUrl) else "",
            adminLocked = peserta.adminLocked,
            initialForceExitNonce = peserta.forceExitNonce,
            initialAdminMessageNonce = peserta.adminMessageNonce,
        )
    }

    private fun updateBucket(ujianId: String, transform: (ExamBucket) -> ExamBucket) {
        val current = bucketsFlow.value.toMutableMap()
        val existing = current[ujianId] ?: return
        current[ujianId] = transform(existing)
        bucketsFlow.value = current
        persistAsync(current)
    }

    private fun persistAsync(map: Map<String, ExamBucket>) {
        val snapshot = map.toMap()
        ioScope.launch {
            persistMutex.withLock {
                runCatching {
                    val root = JSONObject()
                    val examsArr = JSONArray()
                    for ((_, b) in snapshot) {
                        examsArr.put(bucketToJson(b))
                    }
                    root.put("seeded", true)
                    root.put("buckets", examsArr)
                    stateFile.writeText(root.toString())
                }
            }
        }
    }

    private fun loadOrSeedInitial(): Map<String, ExamBucket> {
        var isAlreadySeeded = false
        val fromDisk = runCatching {
            if (!stateFile.exists()) return@runCatching null
            val root = JSONObject(stateFile.readText())
            isAlreadySeeded = root.optBoolean("seeded", false)
            val arr = root.optJSONArray("buckets") ?: return@runCatching null
            val out = linkedMapOf<String, ExamBucket>()
            for (i in 0 until arr.length()) {
                val b = jsonToBucket(arr.getJSONObject(i))
                out[b.ujian.id] = b
            }
            if (isAlreadySeeded) out else if (out.isEmpty()) null else out
        }.getOrNull()

        val seeded = loadBundledKeNuAnMap()
        if (fromDisk != null) {
            if (isAlreadySeeded) return fromDisk
            val existingSeed = fromDisk["tsamaco-ke-nu-an"]
            return if (existingSeed == null || (existingSeed.soalList.isEmpty() && existingSeed.pesertaMap.isEmpty())) {
                seeded + fromDisk.filterKeys { it != "tsamaco-ke-nu-an" || existingSeed != null && existingSeed.soalList.isNotEmpty() }
            } else {
                fromDisk
            }
        }
        return seeded
    }

    private fun loadBundledKeNuAnMap(): Map<String, ExamBucket> {
        return runCatching {
            val raw = appContext.resources.openRawResource(R.raw.ke_nu_an_seed)
                .bufferedReader().use { it.readText() }
            val bundle = ExamImporter.parseSeedJson(raw, "ke-nu-an.seed.json")
            val ujian = (bundle.suggestedUjian ?: UjianDoc(
                id = "tsamaco-ke-nu-an",
                judul = "TSAMACO V 2026 - Ke-NU-an [UJI]",
                mapel = "Ke-NU-an",
                mapelId = "ke-nu-an",
                bidang = "agama",
                sumber = "tsamaco",
            )).copy(
                id = "tsamaco-ke-nu-an",
                aktif = true,
                jumlahSoal = bundle.questions.size.toLong(),
            )
            val soalList = bundle.questions.map { item ->
                SoalDoc(
                    docId = item.no.toString().padStart(4, '0'),
                    no = item.no,
                    teks = item.teks,
                    opsi = item.opsi,
                    wacanaId = "",
                    multi = item.kunci.size > 1,
                )
            }
            val kunciMap = bundle.questions.associate { it.no.toString() to it.kunci }
            linkedMapOf(
                ujian.id to ExamBucket(
                    ujian = ujian,
                    soalList = soalList,
                    wacanaMap = emptyMap(),
                    kunciMap = kunciMap,
                    gambarMap = emptyMap(),
                    pesertaMap = emptyMap(),
                    logsMap = emptyMap(),
                )
            )
        }.getOrElse { emptyMap() }
    }

    private fun bucketToJson(b: ExamBucket): JSONObject {
        val o = JSONObject()
        val u = b.ujian
        o.put(
            "ujian",
            JSONObject().apply {
                put("id", u.id)
                put("judul", u.judul)
                put("mapel", u.mapel)
                put("mapelId", u.mapelId)
                put("bidang", u.bidang)
                put("sumber", u.sumber)
                put("folder", u.folder)
                put("durasi", u.durasi)
                put("jumlahSoal", u.jumlahSoal)
                put("skema", u.skema)
                put("poinBenar", u.poin.benar)
                put("poinSalah", u.poin.salah)
                put("poinKosong", u.poin.kosong)
                put("acakSoal", u.acakSoal)
                put("acakOpsi", u.acakOpsi)
                put("aktif", u.aktif)
                put("antiCurang", u.antiCurang)
                put("batas", u.batas)
                put("tampilNilai", u.tampilNilai)
                put("kunciTerverifikasi", u.kunciTerverifikasi)
                put("pinDaruratHash", u.pinDaruratHash)
                put("formUrl", u.formUrl)
                put("staffMessageText", u.staffMessageText)
                put("staffMessageSender", u.staffMessageSender)
                put("staffMessageAtMs", u.staffMessageAtMs)
                put("staffMessageNonce", u.staffMessageNonce)
                put("petunjuk", JSONArray(u.petunjuk))
            }
        )
        o.put(
            "soal",
            JSONArray().apply {
                b.soalList.forEach { s ->
                    put(
                        JSONObject().apply {
                            put("docId", s.docId)
                            put("no", s.no)
                            put("teks", s.teks)
                            put("wacanaId", s.wacanaId)
                            put("multi", s.multi)
                            put("opsi", JSONObject(s.opsi))
                        }
                    )
                }
            }
        )
        o.put("wacana", JSONObject(b.wacanaMap))
        o.put(
            "kunci",
            JSONObject().apply {
                b.kunciMap.forEach { (k, v) -> put(k, JSONArray(v)) }
            }
        )
        o.put("gambar", JSONObject(b.gambarMap))
        o.put(
            "peserta",
            JSONArray().apply {
                b.pesertaMap.values.forEach { p ->
                    put(
                        JSONObject().apply {
                            put("uid", p.uid)
                            put("nama", p.nama)
                            put("asalMadrasah", p.asalMadrasah)
                            put("mapelLogin", p.mapelLogin)
                            put("mapel", p.mapel)
                            put("mulaiMs", p.mulai?.toDate()?.time ?: 0L)
                            put("tambahMenit", p.tambahMenit)
                            put("jawaban", JSONObject(p.jawaban))
                            put("ragu", JSONObject(p.ragu))
                            put("deviceId", p.deviceId ?: JSONObject.NULL)
                            put("lastSeenMs", p.lastSeenMs)
                            put("pelanggaran", p.pelanggaran)
                            put("darurat", p.darurat)
                            put("selesai", p.selesai)
                            put("adminLocked", p.adminLocked)
                            put("forceExitNonce", p.forceExitNonce)
                            put("adminMessageText", p.adminMessageText)
                            put("adminMessageSender", p.adminMessageSender)
                            put("adminMessageAtMs", p.adminMessageAtMs)
                            put("adminMessageNonce", p.adminMessageNonce)
                            p.nilai?.let { put("nilai", it) }
                            p.maks?.let { put("maks", it) }
                            p.persen?.let { put("persen", it) }
                            p.benar?.let { put("benar", it) }
                            p.sebagian?.let { put("sebagian", it) }
                            p.salah?.let { put("salah", it) }
                            p.kosong?.let { put("kosong", it) }
                            @Suppress("UNCHECKED_CAST")
                            val ids = (p.urutan["ids"] as? List<Number>)?.map { it.toLong() }.orEmpty()
                            put("urutanIds", JSONArray(ids))
                            val opsiObj = JSONObject()
                            @Suppress("UNCHECKED_CAST")
                            val oMap = p.urutan["opsi"] as? Map<String, List<String>> ?: emptyMap()
                            oMap.forEach { (k, v) -> opsiObj.put(k, JSONArray(v)) }
                            put("urutanOpsi", opsiObj)
                        }
                    )
                }
            }
        )
        o.put(
            "logs",
            JSONObject().apply {
                b.logsMap.forEach { (uid, list) ->
                    val arr = JSONArray()
                    list.forEach { l ->
                        arr.put(
                            JSONObject().apply {
                                put("docId", l.docId)
                                put("jenis", l.jenis)
                                put("detik", l.detik)
                                put("tMs", l.t?.toDate()?.time ?: 0L)
                            }
                        )
                    }
                    put(uid, arr)
                }
            }
        )
        o.put(
            "pengawas",
            JSONArray().apply {
                b.pengawasMap.values.forEach { pw ->
                    put(
                        JSONObject().apply {
                            put("sessionId", pw.sessionId)
                            put("deviceId", pw.deviceId)
                            put("label", pw.label)
                            put("mapelId", pw.mapelId)
                            put("mapel", pw.mapel)
                            put("status", pw.status)
                            put("online", pw.online)
                            put("lastAction", pw.lastAction)
                            put("loginAtMs", pw.loginAtMs)
                            put("lastSeenMs", pw.lastSeenMs)
                        }
                    )
                }
            }
        )
        o.put(
            "pesanLogs",
            JSONArray().apply {
                b.pesanLogsMap.values.forEach { m ->
                    put(
                        JSONObject().apply {
                            put("id", m.id)
                            put("senderRole", m.senderRole)
                            put("senderLabel", m.senderLabel)
                            put("senderDeviceId", m.senderDeviceId)
                            put("targetType", m.targetType)
                            put("targetUid", m.targetUid)
                            put("targetNama", m.targetNama)
                            put("text", m.text)
                            put("sentAtMs", m.sentAtMs)
                            put("suspectedKeyLeak", m.suspectedKeyLeak)
                            put("leakReasons", JSONArray(m.leakReasons))
                            put("blocked", m.blocked)
                        }
                    )
                }
            }
        )
        return o
    }

    private fun jsonToBucket(o: JSONObject): ExamBucket {
        val uObj = o.getJSONObject("ujian")
        val petunjukArr = uObj.optJSONArray("petunjuk")
        val petunjuk = buildList {
            if (petunjukArr != null) {
                for (i in 0 until petunjukArr.length()) add(petunjukArr.optString(i))
            }
        }
        val ujian = UjianDoc(
            id = uObj.getString("id"),
            judul = uObj.optString("judul", "CBT TSAMACO"),
            mapel = uObj.optString("mapel", ""),
            mapelId = uObj.optString("mapelId", ""),
            bidang = uObj.optString("bidang", "agama"),
            sumber = uObj.optString("sumber", "tsamaco"),
            folder = uObj.optString("folder", ""),
            durasi = uObj.optLong("durasi", 120L),
            jumlahSoal = uObj.optLong("jumlahSoal", 0L),
            skema = uObj.optString("skema", "poin"),
            poin = PoinConfig(
                benar = uObj.optLong("poinBenar", 3L),
                salah = uObj.optLong("poinSalah", -1L),
                kosong = uObj.optLong("poinKosong", 0L),
            ),
            acakSoal = uObj.optBoolean("acakSoal", true),
            acakOpsi = uObj.optBoolean("acakOpsi", true),
            aktif = uObj.optBoolean("aktif", false),
            antiCurang = uObj.optBoolean("antiCurang", true),
            batas = uObj.optLong("batas", 3L),
            tampilNilai = uObj.optBoolean("tampilNilai", true),
            petunjuk = petunjuk.ifEmpty { DEFAULT_PETUNJUK },
            kunciTerverifikasi = uObj.optBoolean("kunciTerverifikasi", false),
            pinDaruratHash = uObj.optString("pinDaruratHash", ""),
            formUrl = uObj.optString("formUrl", ""),
            staffMessageText = uObj.optString("staffMessageText", ""),
            staffMessageSender = uObj.optString("staffMessageSender", ""),
            staffMessageAtMs = uObj.optLong("staffMessageAtMs", 0L),
            staffMessageNonce = uObj.optLong("staffMessageNonce", 0L),
        )

        val soalArr = o.optJSONArray("soal") ?: JSONArray()
        val soalList = buildList {
            for (i in 0 until soalArr.length()) {
                val s = soalArr.getJSONObject(i)
                val oJson = s.optJSONObject("opsi") ?: JSONObject()
                val opsiMap = linkedMapOf<String, String>()
                val keys = oJson.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    opsiMap[k] = oJson.optString(k)
                }
                add(
                    SoalDoc(
                        docId = s.optString("docId"),
                        no = s.optLong("no"),
                        teks = s.optString("teks"),
                        opsi = opsiMap,
                        wacanaId = s.optString("wacanaId", ""),
                        multi = s.optBoolean("multi", false),
                    )
                )
            }
        }

        val wObj = o.optJSONObject("wacana") ?: JSONObject()
        val wMap = mutableMapOf<String, String>()
        wObj.keys().forEachRemaining { k -> wMap[k] = wObj.optString(k) }

        val kObj = o.optJSONObject("kunci") ?: JSONObject()
        val kMap = mutableMapOf<String, List<String>>()
        kObj.keys().forEachRemaining { k ->
            val arr = kObj.optJSONArray(k) ?: JSONArray()
            kMap[k] = (0 until arr.length()).map { idx -> arr.optString(idx) }
        }

        val gObj = o.optJSONObject("gambar") ?: JSONObject()
        val gMap = mutableMapOf<String, String>()
        gObj.keys().forEachRemaining { k -> gMap[k] = gObj.optString(k) }

        val pArr = o.optJSONArray("peserta") ?: JSONArray()
        val pMap = mutableMapOf<String, PesertaDoc>()
        for (i in 0 until pArr.length()) {
            val po = pArr.getJSONObject(i)
            val uid = po.getString("uid")
            val jObj = po.optJSONObject("jawaban") ?: JSONObject()
            val jMap = mutableMapOf<String, String>()
            jObj.keys().forEachRemaining { k -> jMap[k] = jObj.optString(k) }

            val rObj = po.optJSONObject("ragu") ?: JSONObject()
            val rMap = mutableMapOf<String, Boolean>()
            rObj.keys().forEachRemaining { k -> rMap[k] = rObj.optBoolean(k) }

            val uIdsArr = po.optJSONArray("urutanIds") ?: JSONArray()
            val uIds = (0 until uIdsArr.length()).map { idx -> uIdsArr.optLong(idx) }
            val uOpsiObj = po.optJSONObject("urutanOpsi") ?: JSONObject()
            val uOpsiMap = mutableMapOf<String, List<String>>()
            uOpsiObj.keys().forEachRemaining { k ->
                val ka = uOpsiObj.optJSONArray(k) ?: JSONArray()
                uOpsiMap[k] = (0 until ka.length()).map { idx -> ka.optString(idx) }
            }

            pMap[uid] = PesertaDoc(
                uid = uid,
                nama = po.optString("nama"),
                asalMadrasah = po.optString("asalMadrasah", ""),
                mapelLogin = po.optString("mapelLogin"),
                mapel = po.optString("mapel"),
                mulai = Timestamp(Date(po.optLong("mulaiMs", System.currentTimeMillis()))),
                tambahMenit = po.optLong("tambahMenit", 0L),
                urutan = mapOf("ids" to uIds, "opsi" to uOpsiMap),
                jawaban = jMap,
                ragu = rMap,
                deviceId = if (po.isNull("deviceId")) null else po.optString("deviceId"),
                lastSeenMs = po.optLong("lastSeenMs", 0L),
                pelanggaran = po.optLong("pelanggaran", 0L),
                darurat = po.optLong("darurat", 0L),
                selesai = po.optBoolean("selesai", false),
                adminLocked = po.optBoolean("adminLocked", false),
                forceExitNonce = po.optLong("forceExitNonce", 0L),
                adminMessageText = po.optString("adminMessageText", ""),
                adminMessageSender = po.optString("adminMessageSender", ""),
                adminMessageAtMs = po.optLong("adminMessageAtMs", 0L),
                adminMessageNonce = po.optLong("adminMessageNonce", 0L),
                nilai = if (po.has("nilai")) po.optDouble("nilai") else null,
                maks = if (po.has("maks")) po.optDouble("maks") else null,
                persen = if (po.has("persen")) po.optDouble("persen") else null,
                benar = if (po.has("benar")) po.optLong("benar") else null,
                sebagian = if (po.has("sebagian")) po.optLong("sebagian") else null,
                salah = if (po.has("salah")) po.optLong("salah") else null,
                kosong = if (po.has("kosong")) po.optLong("kosong") else null,
            )
        }

        val logsObj = o.optJSONObject("logs") ?: JSONObject()
        val logsMap = mutableMapOf<String, List<PelanggaranLog>>()
        logsObj.keys().forEachRemaining { uid ->
            val arr = logsObj.optJSONArray(uid) ?: JSONArray()
            logsMap[uid] = (0 until arr.length()).map { idx ->
                val lo = arr.getJSONObject(idx)
                val tMs = lo.optLong("tMs", 0L)
                PelanggaranLog(
                    docId = lo.optString("docId"),
                    jenis = lo.optString("jenis"),
                    detik = lo.optLong("detik", 0L),
                    t = if (tMs > 0L) Timestamp(Date(tMs)) else null,
                )
            }
        }

        val pengawasArr = o.optJSONArray("pengawas") ?: JSONArray()
        val pengawasMap = mutableMapOf<String, PengawasStatusDoc>()
        for (i in 0 until pengawasArr.length()) {
            val pw = pengawasArr.getJSONObject(i)
            val sid = pw.optString("sessionId")
            if (sid.isNotBlank()) {
                pengawasMap[sid] = PengawasStatusDoc(
                    sessionId = sid,
                    deviceId = pw.optString("deviceId"),
                    label = pw.optString("label", "Pengawas"),
                    mapelId = pw.optString("mapelId"),
                    mapel = pw.optString("mapel"),
                    status = pw.optString("status", "Aktif"),
                    online = pw.optBoolean("online", false),
                    lastAction = pw.optString("lastAction"),
                    loginAtMs = pw.optLong("loginAtMs", 0L),
                    lastSeenMs = pw.optLong("lastSeenMs", 0L),
                )
            }
        }

        val pesanLogsArr = o.optJSONArray("pesanLogs") ?: JSONArray()
        val pesanLogsMap = mutableMapOf<String, PesanAuditLogDoc>()
        for (i in 0 until pesanLogsArr.length()) {
            val mo = pesanLogsArr.getJSONObject(i)
            val mid = mo.optString("id")
            if (mid.isNotBlank()) {
                val rArr = mo.optJSONArray("leakReasons") ?: JSONArray()
                val reasons = (0 until rArr.length()).map { idx -> rArr.optString(idx) }.filter { it.isNotBlank() }
                pesanLogsMap[mid] = PesanAuditLogDoc(
                    id = mid,
                    senderRole = mo.optString("senderRole", "Pengawas"),
                    senderLabel = mo.optString("senderLabel"),
                    senderDeviceId = mo.optString("senderDeviceId"),
                    targetType = mo.optString("targetType", "individu"),
                    targetUid = mo.optString("targetUid"),
                    targetNama = mo.optString("targetNama"),
                    text = mo.optString("text"),
                    sentAtMs = mo.optLong("sentAtMs", 0L),
                    suspectedKeyLeak = mo.optBoolean("suspectedKeyLeak", false),
                    leakReasons = reasons,
                    blocked = mo.optBoolean("blocked", false),
                )
            }
        }

        return ExamBucket(
            ujian = ujian,
            soalList = soalList,
            wacanaMap = wMap,
            kunciMap = kMap,
            gambarMap = gMap,
            pesertaMap = pMap,
            logsMap = logsMap,
            pengawasMap = pengawasMap,
            pesanLogsMap = pesanLogsMap,
        )
    }

    private fun calcRemainingMs(mulai: Timestamp?, durasiMenit: Long, tambahMenit: Long): Long {
        val startMs = mulai?.toDate()?.time ?: System.currentTimeMillis()
        val totalMs = (durasiMenit + tambahMenit).coerceAtLeast(1L) * 60_000L
        return totalMs - (System.currentTimeMillis() - startMs)
    }

    private fun cleanJawaban(input: Map<String, String>): Map<String, String> {
        val out = mutableMapOf<String, String>()
        for ((k, v) in input) {
            val cleanV = v.trim().uppercase()
            if (k.matches(Regex("^\\d+$")) && cleanV.matches(Regex("^[A-E](,[A-E])*$"))) {
                out[k] = cleanV
            }
        }
        return out
    }

    private fun cleanRagu(input: Map<String, Boolean>): Map<String, Boolean> {
        val out = mutableMapOf<String, Boolean>()
        for ((k, v) in input) {
            if (v && k.matches(Regex("^\\d+$"))) {
                out[k] = true
            }
        }
        return out
    }

    companion object {
        private const val STALE_MS = 30_000L
        private const val GRACE_MS = 90_000L
    }
}
