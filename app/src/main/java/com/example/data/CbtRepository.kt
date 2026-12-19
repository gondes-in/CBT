package com.example.data

import android.content.Context
import android.os.SystemClock
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.max
import kotlin.math.roundToLong

class CbtRepository(
    private val db: FirebaseFirestore?,
    private val auth: FirebaseAuth? = null,
) {
    constructor(context: Context) : this(
        if (FirebaseApp.getApps(context.applicationContext).isNotEmpty()) {
            runCatching {
                FirebaseFirestore.getInstance(
                    context.applicationContext.getString(R.string.firestore_database_id)
                )
            }.getOrNull()
        } else {
            null
        }
    )

    private val resolvedAuth: FirebaseAuth?
        get() = auth ?: if (db != null) runCatching { Firebase.auth }.getOrNull() else null

    val isCloudAvailable: Boolean
        get() = db != null && resolvedAuth != null

    val currentAuthUser: FirebaseUser?
        get() = resolvedAuth?.currentUser

    fun authStateFlow(): Flow<FirebaseUser?> =
        resolvedAuth?.authStateFlow() ?: flowOf(null)

    private fun cloudUnavailableException(): IllegalStateException =
        IllegalStateException("Layanan Cloud Firebase belum tersedia pada APK ini (google-services.json tidak disertakan).")

    private fun requireTeacherUid(): String {
        if (db == null) throw cloudUnavailableException()
        val user = resolvedAuth?.currentUser
            ?: throw IllegalStateException("Wajib menghubungkan akun Google Admin terlebih dahulu.")
        val email = user.email.orEmpty()
        if (!isAuthorizedCloudEmail(email)) {
            throw IllegalStateException("Akun $email tidak berwenang. Gunakan akun Google Admin resmi sekolah.")
        }
        return user.uid
    }

    private fun docIdFromNumber(no: Long): String = no.toString().padStart(4, '0')

    private fun <T> Flow<T>.unwrapFirestoreError(op: OperationType, path: String): Flow<T> =
        this.catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val toLog = fsErr ?: (error as? Exception)
            if (toLog != null) {
                handleFirestoreError(toLog, op, path)
            }
            throw error
        }

    private fun isAdminSignedIn(): Boolean {
        val email = resolvedAuth?.currentUser?.email.orEmpty()
        return resolvedAuth?.currentUser != null && isAuthorizedCloudEmail(email)
    }

    // ==================== CLOUD HUB & STUDENT OPERATIONS (NO GMAIL REQUIRED FOR READS) ====================

    fun observeCloudHubStatus(): Flow<CloudHubStatus> {
        val firestore = db ?: return flowOf(CloudHubStatus())
        return firestore.collection("cloudStatus")
            .document("pusat")
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(CloudHubStatus::class.java) ?: CloudHubStatus()
                } else {
                    CloudHubStatus()
                }
            }
            .unwrapFirestoreError(OperationType.GET, "cloudStatus/pusat")
    }

    suspend fun setCloudHubStatus(ready: Boolean): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val path = "cloudStatus/pusat"
        return try {
            requireTeacherUid()
            // Jangan simpan alamat Gmail Admin di dokumen cloudStatus publik agar privasi akun tetap terjaga.
            val email = ""
            firestore.collection("cloudStatus")
                .document("pusat")
                .set(
                    mapOf(
                        "cloudReady" to ready,
                        "adminEmail" to email,
                        "updatedAtMs" to System.currentTimeMillis(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun checkCloudSyncNow(): Result<CloudReadinessCheckState> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val path = "cloudStatus/pusat"
        return try {
            val startMs = SystemClock.elapsedRealtime()
            val hubSnap = firestore.collection("cloudStatus")
                .document("pusat")
                .get(Source.SERVER)
                .await()
            val hub = if (hubSnap.exists()) {
                hubSnap.toObject(CloudHubStatus::class.java) ?: CloudHubStatus()
            } else {
                CloudHubStatus()
            }
            val activeCount = runCatching {
                firestore.collection("ujian")
                    .whereEqualTo("aktif", true)
                    .get(Source.SERVER)
                    .await()
                    .documents
                    .count { !it.id.startsWith("qr-") && !it.id.startsWith("link-") }
            }.getOrDefault(0)
            val latency = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
            Result.success(
                CloudReadinessCheckState(
                    isChecking = false,
                    lastCheckedAtMs = System.currentTimeMillis(),
                    serverReachable = true,
                    hubCloudReady = hub.cloudReady,
                    activeCloudExamsCount = activeCount,
                    latencyMs = latency,
                    errorMessage = null,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    fun observeActiveExams(): Flow<List<UjianDoc>> {
        val firestore = db ?: return flowOf(emptyList())
        return firestore.collection("ujian")
            .whereEqualTo("aktif", true)
            .snapshots()
            .map { snap -> snap.toObjects(UjianDoc::class.java) }
            .unwrapFirestoreError(OperationType.LIST, "ujian")
    }

    fun observeStudentParticipant(ujianId: String, uid: String): Flow<PesertaDoc?> {
        val firestore = db ?: return flowOf(null)
        return firestore.collection("ujian").document(ujianId)
            .collection("peserta").document(uid)
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(PesertaDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
            }
            .unwrapFirestoreError(OperationType.GET, "ujian/$ujianId/peserta/$uid")
    }

    suspend fun fetchParticipantStatus(ujianId: String, uid: String): Result<PesertaDoc?> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val path = "ujian/$ujianId/peserta/$uid"
        return try {
            val snap = firestore.collection("ujian").document(ujianId)
                .collection("peserta").document(uid)
                .get().await()
            val p = if (snap.exists()) {
                snap.toObject(PesertaDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
            Result.success(p)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun ensureCloudLinkExamExists(ujian: UjianDoc): Result<UjianDoc> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        if (!isLinkOrQrStubId(ujian.id)) return Result.success(ujian)
        val path = "ujian/${ujian.id}"
        return try {
            val uRef = firestore.collection("ujian").document(ujian.id)
            val snap = uRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UjianDoc::class.java)
                if (existing != null) {
                    return Result.success(existing)
                }
            }
            val cleanUrl = normalizeExamFormUrl(ujian.formUrl).take(500)
            if (!cleanUrl.startsWith("http://", ignoreCase = true) && !cleanUrl.startsWith("https://", ignoreCase = true)) {
                return Result.failure(IllegalArgumentException("Tautan ujian tidak valid untuk sinkronisasi Cloud."))
            }
            val stubDoc = ujian.copy(
                bidang = "form",
                sumber = "form",
                jumlahSoal = 0L,
                skema = "persen",
                aktif = true,
                formUrl = cleanUrl,
            )
            uRef.set(ujianToMap(stubDoc)).await()
            Result.success(stubDoc)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Re-read in case another student created the exact same stub ID concurrently
            val retryExisting = runCatching {
                firestore.collection("ujian").document(ujian.id).get().await()
                    .takeIf { it.exists() }
                    ?.toObject(UjianDoc::class.java)
            }.getOrNull()
            if (retryExisting != null) {
                Result.success(retryExisting)
            } else {
                handleFirestoreError(e, OperationType.CREATE, path)
                Result.failure(e)
            }
        }
    }

    suspend fun startOrResumeExam(
        identity: StudentIdentity,
        ujian: UjianDoc,
        deviceId: String,
    ): Result<ExamSessionData> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val ujianId = ujian.id
        val uid = identity.uid
        val path = "ujian/$ujianId/peserta/$uid"
        return try {
            val uRef = firestore.collection("ujian").document(ujianId)
            val latestUjian = uRef.get().await().toObject(UjianDoc::class.java) ?: ujian
            val pRef = uRef.collection("peserta").document(uid)
            var pSnap = pRef.get().await()
            var peserta = if (pSnap.exists()) {
                pSnap.toObject(PesertaDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null

            val isNewSession = (peserta == null)
            if (peserta != null && peserta.selesai) {
                return Result.success(buildFinishedSession(latestUjian, peserta))
            }

            if (peserta != null && peserta.mulai != null) {
                val sisaMs = calcRemainingMs(peserta.mulai, latestUjian.durasi, peserta.tambahMenit)
                if (sisaMs < -GRACE_MS) {
                    return Result.success(buildFinishedSession(latestUjian, peserta))
                }
            }

            if (!latestUjian.aktif && peserta == null) {
                return Result.failure(IllegalStateException("Ujian ${latestUjian.mapel} belum dibuka oleh pengawas."))
            }

            val bank = uRef.collection("soal").get().await()
                .toObjects(SoalDoc::class.java)
                .sortedBy { it.no }

            val normalizedFormUrl = normalizeExamFormUrl(latestUjian.formUrl)
            val isFormOnlyExam = bank.isEmpty() && normalizedFormUrl.isNotBlank()

            if (peserta == null) {
                if (bank.isEmpty() && normalizedFormUrl.isBlank()) {
                    return Result.failure(IllegalStateException("Bank soal ${latestUjian.mapel} belum tersedia."))
                }
                val ids = bank.map { it.no }.let { if (latestUjian.acakSoal) it.shuffled() else it }
                val opsiOrder = bank.associate { q ->
                    val keys = q.opsi.keys.sorted().let { if (latestUjian.acakOpsi) it.shuffled() else it }
                    q.no.toString() to keys
                }
                val payload = mapOf(
                    "nama" to identity.nama,
                    "asalMadrasah" to identity.asalMadrasah,
                    "mapelLogin" to identity.mapelNama,
                    "mapel" to latestUjian.mapel.ifBlank { latestUjian.judul },
                    "mulai" to FieldValue.serverTimestamp(),
                    "tambahMenit" to 0L,
                    "urutan" to mapOf("ids" to ids, "opsi" to opsiOrder),
                    "jawaban" to emptyMap<String, String>(),
                    "ragu" to emptyMap<String, Boolean>(),
                    "deviceId" to deviceId,
                    "lastSeenMs" to System.currentTimeMillis(),
                    "pelanggaran" to 0L,
                    "darurat" to 0L,
                    "selesai" to false,
                )
                pRef.set(payload).await()
                pSnap = pRef.get().await()
                peserta = pSnap.toObject(PesertaDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Gagal membuat sesi peserta.")
            } else {
                val nowMs = System.currentTimeMillis()
                val existingDev = peserta.deviceId
                if (!existingDev.isNullOrBlank() &&
                    existingDev != deviceId &&
                    nowMs - peserta.lastSeenMs < STALE_MS
                ) {
                    return Result.failure(
                        DeviceLockedException(
                            "Sesi peserta ${identity.nama} sedang aktif di perangkat lain. Tunggu 30 detik atau gunakan Lepas Kunci oleh pengawas."
                        )
                    )
                }
                pRef.update(
                    mapOf(
                        "deviceId" to deviceId,
                        "lastSeenMs" to nowMs,
                    )
                ).await()
            }

            val wacanaMap = uRef.collection("wacana").get().await()
                .toObjects(WacanaDoc::class.java)
                .associate { it.docId to it.isi }
            val byNo = bank.associateBy { it.no }

            val orderedIds = (peserta.urutan["ids"] as? List<*>)
                ?.mapNotNull { (it as? Number)?.toLong() }
                ?: bank.map { it.no }

            @Suppress("UNCHECKED_CAST")
            val opsiMapRaw = peserta.urutan["opsi"] as? Map<String, Any?> ?: emptyMap()

            val renderedQuestions = orderedIds.mapNotNull { qNo ->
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
                    wacana = if (q.wacanaId.isNotBlank()) wacanaMap[q.wacanaId].orEmpty() else "",
                    multi = q.multi,
                    teks = q.teks,
                    opsi = options,
                )
            }

            val imageIds = extractImageIds(renderedQuestions)
            val gambarMap = mutableMapOf<String, String>()
            for (imgId in imageIds) {
                val gSnap = uRef.collection("gambar").document(imgId).get().await()
                if (gSnap.exists()) {
                    val dataUri = gSnap.getString("data")
                    if (!dataUri.isNullOrBlank()) {
                        gambarMap[imgId] = dataUri
                    }
                }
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
            val startServerMs = peserta.mulai?.toDate()?.time ?: System.currentTimeMillis()
            val maxViolations = resolveMaxViolations(latestUjian.antiCurang, latestUjian.batas)

            Result.success(
                ExamSessionData(
                    ujianId = ujianId,
                    uid = uid,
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
                    questions = renderedQuestions,
                    gambarMap = gambarMap,
                    jawaban = peserta.jawaban,
                    ragu = peserta.ragu,
                    antiCurang = latestUjian.antiCurang,
                    batasPelanggaran = maxViolations,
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
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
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

    suspend fun saveProgress(
        ujianId: String,
        uid: String,
        jawaban: Map<String, String>,
        ragu: Map<String, Boolean>,
        deviceId: String,
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val path = "ujian/$ujianId/peserta/$uid"
        return try {
            firestore.collection("ujian").document(ujianId)
                .collection("peserta").document(uid)
                .update(
                    mapOf(
                        "jawaban" to cleanJawaban(jawaban),
                        "ragu" to cleanRagu(ragu),
                        "deviceId" to deviceId,
                        "lastSeenMs" to System.currentTimeMillis(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitExam(
        ujianId: String,
        uid: String,
        jawaban: Map<String, String>,
        ragu: Map<String, Boolean>,
        deviceId: String,
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val path = "ujian/$ujianId/peserta/$uid"
        return try {
            firestore.collection("ujian").document(ujianId)
                .collection("peserta").document(uid)
                .update(
                    mapOf(
                        "jawaban" to cleanJawaban(jawaban),
                        "ragu" to cleanRagu(ragu),
                        "deviceId" to deviceId,
                        "lastSeenMs" to System.currentTimeMillis(),
                        "selesai" to true,
                        "selesaiPada" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordViolation(ujianId: String, uid: String, jenis: String, detik: Int): Result<Long> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val pRef = firestore.collection("ujian").document(ujianId).collection("peserta").document(uid)
        val logPath = "ujian/$ujianId/peserta/$uid/pelanggaran"
        return try {
            val cleanJenis = jenis.trim().ifEmpty { "Pelanggaran" }.take(80)
            val cleanDetik = detik.coerceIn(0, 86400).toLong()
            pRef.collection("pelanggaran").add(
                mapOf(
                    "jenis" to cleanJenis,
                    "detik" to cleanDetik,
                    "t" to FieldValue.serverTimestamp(),
                )
            ).await()
            pRef.update("pelanggaran", FieldValue.increment(1L)).await()
            val updated = pRef.get().await()
                .toObject(PesertaDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(updated?.pelanggaran ?: 1L)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, logPath)
            Result.failure(e)
        }
    }

    suspend fun pingHeartbeat(ujianId: String, uid: String, deviceId: String): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val path = "ujian/$ujianId/peserta/$uid"
        return try {
            firestore.collection("ujian").document(ujianId)
                .collection("peserta").document(uid)
                .update(
                    mapOf(
                        "deviceId" to deviceId,
                        "lastSeenMs" to System.currentTimeMillis(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun emergencyLogout(ujianId: String, uid: String): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val path = "ujian/$ujianId/peserta/$uid"
        return try {
            val pRef = firestore.collection("ujian").document(ujianId).collection("peserta").document(uid)
            val p = pRef.get().await()
                .toObject(PesertaDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (p != null && !p.selesai && p.darurat < 2L) {
                pRef.update(
                    mapOf(
                        "deviceId" to null,
                        "darurat" to FieldValue.increment(1L),
                        "lastSeenMs" to System.currentTimeMillis(),
                    )
                ).await()
                pRef.collection("pelanggaran").add(
                    mapOf(
                        "jenis" to "Logout darurat",
                        "detik" to 0L,
                        "t" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else if (p != null && !p.selesai) {
                return Result.failure(
                    IllegalStateException("Batas logout darurat (2x) sudah habis. Minta pengawas melepas kunci.")
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ==================== STAFF MONITORING READS (CLOUD HUB) ====================

    fun observeAllExams(): Flow<List<UjianDoc>> {
        val firestore = db ?: return flowOf(emptyList())
        return firestore.collection("ujian")
            .snapshots()
            .map { snap -> snap.toObjects(UjianDoc::class.java) }
            .unwrapFirestoreError(OperationType.LIST, "ujian")
    }

    fun observeExamQuestions(ujianId: String): Flow<List<SoalDoc>> {
        val firestore = db ?: return flowOf(emptyList())
        return firestore.collection("ujian").document(ujianId).collection("soal")
            .snapshots()
            .map { snap -> snap.toObjects(SoalDoc::class.java).sortedBy { it.no } }
            .unwrapFirestoreError(OperationType.LIST, "ujian/$ujianId/soal")
    }

    fun observeExamWacana(ujianId: String): Flow<Map<String, String>> {
        val firestore = db ?: return flowOf(emptyMap())
        return firestore.collection("ujian").document(ujianId).collection("wacana")
            .snapshots()
            .map { snap -> snap.toObjects(WacanaDoc::class.java).associate { it.docId to it.isi } }
            .unwrapFirestoreError(OperationType.LIST, "ujian/$ujianId/wacana")
    }

    fun observeExamGambar(ujianId: String): Flow<Map<String, String>> {
        val firestore = db ?: return flowOf(emptyMap())
        return firestore.collection("ujian").document(ujianId).collection("gambar")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    val data = doc.getString("data")
                    if (!data.isNullOrBlank()) doc.id to data else null
                }.toMap()
            }
            .unwrapFirestoreError(OperationType.LIST, "ujian/$ujianId/gambar")
    }

    fun observeExamKeys(ujianId: String): Flow<Map<String, List<String>>> {
        val firestore = db ?: return flowOf(emptyMap())
        requireTeacherUid()
        return firestore.collection("kunci").document(ujianId)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) emptyMap()
                else snap.toObject(KunciDoc::class.java)?.k.orEmpty()
            }
            .unwrapFirestoreError(OperationType.GET, "kunci/$ujianId")
    }

    fun observeExamParticipants(ujianId: String): Flow<List<PesertaDoc>> {
        val firestore = db ?: return flowOf(emptyList())
        return firestore.collection("ujian").document(ujianId).collection("peserta")
            .snapshots()
            .map { snap ->
                snap.toObjects(PesertaDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.nama }
            }
            .unwrapFirestoreError(OperationType.LIST, "ujian/$ujianId/peserta")
    }

    fun observeParticipantViolations(ujianId: String, uid: String): Flow<List<PelanggaranLog>> {
        val firestore = db ?: return flowOf(emptyList())
        val path = "ujian/$ujianId/peserta/$uid/pelanggaran"
        return firestore.collection("ujian").document(ujianId)
            .collection("peserta").document(uid)
            .collection("pelanggaran")
            .snapshots()
            .map { snap ->
                snap.toObjects(PelanggaranLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.t?.toDate()?.time ?: 0L }
            }
            .unwrapFirestoreError(OperationType.LIST, path)
    }

    suspend fun fetchParticipantViolations(ujianId: String, uid: String): List<PelanggaranLog> {
        val firestore = db ?: return emptyList()
        if (ujianId.isBlank() || uid.isBlank()) return emptyList()
        return try {
            firestore.collection("ujian").document(ujianId)
                .collection("peserta").document(uid)
                .collection("pelanggaran")
                .get()
                .await()
                .toObjects(PelanggaranLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.t?.toDate()?.time ?: 0L }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun prepareTwelveMapel(): Result<Int> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        return try {
            requireTeacherUid()
            val existingIds = firestore.collection("ujian").get().await().documents.map { it.id }.toSet()
            var created = 0
            for (m in DAFTAR_MAPEL + MAPEL_FORM_OPTION) {
                val ujianId = m.ujianId
                if (ujianId in existingIds) continue
                val isForm = m.bidang == "form"
                val doc = UjianDoc(
                    id = ujianId,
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
                firestore.collection("ujian").document(ujianId).set(ujianToMap(doc)).await()
                created++
            }
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "ujian")
            Result.failure(e)
        }
    }

    suspend fun uploadLocalExamToCloud(
        ujian: UjianDoc,
        soalList: List<SoalDoc>,
        wacanaMap: Map<String, String>,
        kunciMap: Map<String, List<String>>,
        gambarMap: Map<String, String>,
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val targetId = ujian.id.ifBlank { return Result.failure(IllegalArgumentException("ID ujian kosong.")) }
        return try {
            requireTeacherUid()
            val uRef = firestore.collection("ujian").document(targetId)
            val ops = mutableListOf<suspend (com.google.firebase.firestore.WriteBatch) -> Unit>()

            for ((imgId, dataUri) in gambarMap) {
                val imgRef = uRef.collection("gambar").document(imgId)
                ops.add { b -> b.set(imgRef, mapOf("data" to dataUri)) }
            }
            for ((wId, isi) in wacanaMap) {
                val wRef = uRef.collection("wacana").document(wId)
                ops.add { b -> b.set(wRef, mapOf("isi" to isi)) }
            }
            for (s in soalList) {
                val docId = s.docId.ifBlank { docIdFromNumber(s.no) }
                val sRef = uRef.collection("soal").document(docId)
                ops.add { b ->
                    b.set(
                        sRef,
                        mapOf(
                            "no" to s.no,
                            "teks" to s.teks,
                            "opsi" to s.opsi,
                            "wacanaId" to s.wacanaId,
                            "multi" to s.multi,
                        ),
                    )
                }
            }
            ops.chunked(200).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { op -> op(batch) }
                batch.commit().await()
            }
            if (kunciMap.isNotEmpty()) {
                firestore.collection("kunci").document(targetId)
                    .set(mapOf("k" to kunciMap))
                    .await()
            }
            val normalizedUjian = ujian.copy(
                jumlahSoal = soalList.size.toLong(),
            )
            uRef.set(ujianToMap(normalizedUjian), SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "ujian/$targetId")
            Result.failure(e)
        }
    }

    suspend fun saveUjianConfig(ujian: UjianDoc): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val path = "ujian/${ujian.id}"
        return try {
            if (isAdminSignedIn()) {
                if (ujian.kunciTerverifikasi) {
                    val uRef = firestore.collection("ujian").document(ujian.id)
                    val soal = uRef.collection("soal").get().await().toObjects(SoalDoc::class.java)
                    val kunci = firestore.collection("kunci").document(ujian.id).get().await()
                        .toObject(KunciDoc::class.java)?.k.orEmpty()
                    val err = validateExamKeysReadyForVerification(ujian, soal, kunci)
                    if (err != null) return Result.failure(IllegalStateException(err))
                }
                val configMap = ujianToMap(ujian).filterKeys { key ->
                    key != "staffMessageText" &&
                        key != "staffMessageSender" &&
                        key != "staffMessageAtMs" &&
                        key != "staffMessageNonce"
                }
                firestore.collection("ujian").document(ujian.id)
                    .set(configMap, SetOptions.merge())
                    .await()
            } else {
                val pengawasUpdateMap = mapOf(
                    "judul" to ujian.judul.trim().ifEmpty { "CBT TSAMACO" }.take(150),
                    "durasi" to ujian.durasi.coerceIn(1L, 300L),
                    "skema" to if (ujian.skema == "persen") "persen" else "poin",
                    "poin" to mapOf(
                        "benar" to ujian.poin.benar,
                        "salah" to ujian.poin.salah,
                        "kosong" to ujian.poin.kosong,
                    ),
                    "acakSoal" to ujian.acakSoal,
                    "acakOpsi" to ujian.acakOpsi,
                    "aktif" to ujian.aktif,
                    "antiCurang" to ujian.antiCurang,
                    "batas" to if (ujian.antiCurang) ujian.batas.coerceIn(1L, DEFAULT_MAX_VIOLATIONS.toLong()) else 0L,
                    "tampilNilai" to ujian.tampilNilai,
                    "pinDaruratHash" to ujian.pinDaruratHash.take(64),
                    "petunjuk" to ujian.petunjuk.filter { it.isNotBlank() }.take(30).ifEmpty { DEFAULT_PETUNJUK },
                )
                firestore.collection("ujian").document(ujian.id)
                    .update(pengawasUpdateMap)
                    .await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setExamActive(ujianId: String, active: Boolean): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        if (ujianId.isBlank()) return Result.failure(IllegalArgumentException("ID ujian tidak valid."))
        val path = "ujian/$ujianId"
        return try {
            firestore.collection("ujian").document(ujianId)
                .update("aktif", active)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun verifyExamKeys(ujian: UjianDoc, verified: Boolean): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val path = "ujian/${ujian.id}"
        return try {
            requireTeacherUid()
            if (verified) {
                val uRef = firestore.collection("ujian").document(ujian.id)
                val soal = uRef.collection("soal").get().await().toObjects(SoalDoc::class.java)
                val kunci = firestore.collection("kunci").document(ujian.id).get().await()
                    .toObject(KunciDoc::class.java)?.k.orEmpty()
                val err = validateExamKeysReadyForVerification(ujian, soal, kunci)
                if (err != null) return Result.failure(IllegalStateException(err))
            }
            firestore.collection("ujian").document(ujian.id)
                .update("kunciTerverifikasi", verified)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createCustomFormExam(
        judul: String,
        mapelId: String = "",
        folder: String = "",
    ): Result<String> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        return try {
            requireTeacherUid()
            val cleanTitle = judul.trim().ifEmpty { "Ujian Tambahan" }.take(120)
            val cleanFolder = folder.trim().take(80)
            val mapelOpt = (DAFTAR_MAPEL + MAPEL_FORM_OPTION).firstOrNull { it.id == mapelId.trim() }
            val resolvedMapelId = mapelOpt?.id ?: ""
            val resolvedMapelName = mapelOpt?.nama ?: cleanTitle
            val resolvedBidang = mapelOpt?.bidang ?: "form"
            val resolvedSumber = if (resolvedBidang == "form") "form" else "tsamaco"
            val slug = cleanTitle.lowercase()
                .replace(Regex("[^a-z0-9]+"), "-")
                .trim('-')
                .take(32)
                .ifEmpty { "ujian" }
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
            firestore.collection("ujian").document(ujianId).set(ujianToMap(doc)).await()
            Result.success(ujianId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "ujian")
            Result.failure(e)
        }
    }

    suspend fun saveImportedBundle(
        targetUjianId: String,
        targetMapel: MapelOption?,
        bundle: ImportedExamBundle,
        replaceAll: Boolean,
    ): Result<Int> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        return try {
            requireTeacherUid()
            val uRef = firestore.collection("ujian").document(targetUjianId)

            // Tolak simpan bila sudah ada dokumen peserta
            val existingParticipants = uRef.collection("peserta").limit(1).get().await()
            if (!existingParticipants.isEmpty) {
                return Result.failure(
                    IllegalStateException(
                        "Sudah ada peserta pada ujian ini. Ulang semua siswa dari tab Pantau terlebih dahulu sebelum menyimpan soal."
                    )
                )
            }

            if (bundle.questions.isEmpty()) {
                return Result.failure(IllegalArgumentException("Tidak ada soal untuk disimpan."))
            }
            for (q in bundle.questions) {
                if (q.opsi.size < 2) {
                    return Result.failure(IllegalArgumentException("Soal no. ${q.no} memiliki kurang dari 2 opsi."))
                }
                if (q.kunci.isEmpty()) {
                    return Result.failure(IllegalArgumentException("Soal no. ${q.no} belum memiliki kunci jawaban."))
                }
            }

            // Ensure target ujian doc exists
            val existingUjian = uRef.get().await().toObject(UjianDoc::class.java)
            val baseUjian = when {
                bundle.suggestedUjian != null && (replaceAll || existingUjian == null) -> {
                    bundle.suggestedUjian.copy(
                        id = targetUjianId,
                        aktif = existingUjian?.aktif ?: false,
                    )
                }
                existingUjian != null -> existingUjian
                targetMapel != null -> UjianDoc(
                    id = targetUjianId,
                    judul = "TSAMACO - ${targetMapel.nama}",
                    mapel = targetMapel.nama,
                    mapelId = targetMapel.id,
                    bidang = targetMapel.bidang,
                    sumber = "tsamaco",
                )
                else -> UjianDoc(id = targetUjianId, judul = bundle.title, mapel = bundle.title)
            }

            // Upload images to ujian/{ujianId}/gambar/{gid}
            for ((imgId, dataUri) in bundle.imagesDataUriById) {
                uRef.collection("gambar").document(imgId).set(mapOf("data" to dataUri)).await()
            }

            val ops = mutableListOf<suspend (com.google.firebase.firestore.WriteBatch) -> Unit>()
            val existingSoalSnaps = uRef.collection("soal").get().await()
            val existingKunciMap = firestore.collection("kunci").document(targetUjianId).get().await()
                .toObject(KunciDoc::class.java)?.k.orEmpty().toMutableMap()

            if (replaceAll) {
                for (d in existingSoalSnaps.documents) {
                    ops.add { b -> b.delete(d.reference) }
                }
                val existingWacana = uRef.collection("wacana").get().await()
                for (d in existingWacana.documents) {
                    ops.add { b -> b.delete(d.reference) }
                }
                existingKunciMap.clear()
            }

            val startNo = if (replaceAll) 0L else {
                existingSoalSnaps.toObjects(SoalDoc::class.java).maxOfOrNull { it.no } ?: 0L
            }

            // Deduplicate identical wacana passages and ALWAYS assign sequential unique numbers
            // so duplicate question numbers in imported files never overwrite one another.
            val wacanaIdByText = mutableMapOf<String, String>()
            bundle.questions.forEachIndexed { idx, item ->
                val no = startNo + idx + 1L
                val docKey = docIdFromNumber(no)
                var wid = ""
                if (item.wacanaText.isNotBlank()) {
                    wid = wacanaIdByText.getOrPut(item.wacanaText) {
                        val ref = uRef.collection("wacana").document()
                        ops.add { b -> b.set(ref, mapOf("isi" to item.wacanaText)) }
                        ref.id
                    }
                }
                val soalRef = uRef.collection("soal").document(docKey)
                val validKunci = item.kunci.filter { it in item.opsi.keys }.distinct().sorted()
                ops.add { b ->
                    b.set(
                        soalRef,
                        mapOf(
                            "no" to no,
                            "teks" to item.teks,
                            "opsi" to item.opsi,
                            "wacanaId" to wid,
                            "multi" to (validKunci.size > 1),
                        )
                    )
                }
                existingKunciMap[no.toString()] = validKunci
            }

            // Commit in batches of 200 operations
            ops.chunked(200).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { op -> op(batch) }
                batch.commit().await()
            }

            val finalTotal = existingKunciMap.size.toLong()
            firestore.collection("kunci").document(targetUjianId)
                .set(mapOf("k" to existingKunciMap))
                .await()

            val updatedUjian = baseUjian.copy(
                jumlahSoal = finalTotal,
                kunciTerverifikasi = false,
            )
            uRef.set(ujianToMap(updatedUjian), SetOptions.merge()).await()

            Result.success(if (replaceAll) finalTotal.toInt() else bundle.questions.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "ujian/$targetUjianId/soal")
            Result.failure(e)
        }
    }

    suspend fun uploadImageBase64(ujianId: String, dataUri: String): Result<String> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val path = "ujian/$ujianId/gambar"
        return try {
            requireTeacherUid()
            require(dataUri.length <= 900_000) {
                "Ukuran gambar terlalu besar (maks ±650 KB)."
            }
            val ref = firestore.collection("ujian").document(ujianId).collection("gambar").document()
            ref.set(mapOf("data" to dataUri)).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveSingleQuestion(
        ujianId: String,
        existingNo: Long?,
        teksInput: String,
        wacanaInput: String,
        opsiInput: Map<String, String>,
        kunciInput: List<String>,
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        return try {
            requireTeacherUid()
            val uRef = firestore.collection("ujian").document(ujianId)
            val teks = teksInput.trim()
            require(teks.isNotEmpty()) { "Teks pertanyaan wajib diisi." }
            val cleanOpsi = opsiInput
                .filterKeys { it in listOf("A", "B", "C", "D", "E") }
                .mapValues { it.value.trim() }
                .filterValues { it.isNotEmpty() }
            require(cleanOpsi.size in 2..5) { "Minimal harus ada 2 pilihan jawaban." }

            val cleanKunci = kunciInput
                .map { it.trim().uppercase() }
                .filter { it in cleanOpsi.keys }
                .distinct()
                .sorted()
            require(cleanKunci.isNotEmpty()) { "Pilih minimal 1 kunci jawaban." }

            val allSoal = uRef.collection("soal").get().await().toObjects(SoalDoc::class.java)
            val no = existingNo ?: ((allSoal.maxOfOrNull { it.no } ?: 0L) + 1L)
            val docKey = docIdFromNumber(no)

            val wacanaText = wacanaInput.trim()
            var wid = ""
            if (wacanaText.isNotEmpty()) {
                val wRef = uRef.collection("wacana").document()
                wRef.set(mapOf("isi" to wacanaText)).await()
                wid = wRef.id
            }

            uRef.collection("soal").document(docKey).set(
                mapOf(
                    "no" to no,
                    "teks" to teks,
                    "opsi" to cleanOpsi,
                    "wacanaId" to wid,
                    "multi" to (cleanKunci.size > 1),
                )
            ).await()

            val kunciRef = firestore.collection("kunci").document(ujianId)
            val existingKunci = kunciRef.get().await().toObject(KunciDoc::class.java)?.k.orEmpty().toMutableMap()
            existingKunci[no.toString()] = cleanKunci
            kunciRef.set(mapOf("k" to existingKunci)).await()

            val newCount = uRef.collection("soal").get().await().size().toLong()
            uRef.update(
                mapOf(
                    "jumlahSoal" to newCount,
                    "kunciTerverifikasi" to false,
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "ujian/$ujianId/soal")
            Result.failure(e)
        }
    }

    suspend fun deleteQuestion(ujianId: String, no: Long, docId: String): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        return try {
            requireTeacherUid()
            val uRef = firestore.collection("ujian").document(ujianId)
            uRef.collection("soal").document(docId).delete().await()

            val kunciRef = firestore.collection("kunci").document(ujianId)
            val existingKunci = kunciRef.get().await().toObject(KunciDoc::class.java)?.k.orEmpty().toMutableMap()
            existingKunci.remove(no.toString())
            kunciRef.set(mapOf("k" to existingKunci)).await()

            val newCount = uRef.collection("soal").get().await().size().toLong()
            uRef.update(
                mapOf(
                    "jumlahSoal" to newCount,
                    "kunciTerverifikasi" to false,
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "ujian/$ujianId/soal/$docId")
            Result.failure(e)
        }
    }

    suspend fun rekapUjian(ujian: UjianDoc, forceRecalculate: Boolean = false): Result<Int> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val ujianId = ujian.id
        return try {
            requireTeacherUid()
            val uRef = firestore.collection("ujian").document(ujianId)
            val latestUjian = uRef.get().await().toObject(UjianDoc::class.java) ?: ujian
            val participants = uRef.collection("peserta").get().await()
                .toObjects(PesertaDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val needGrading = participants.filter { p ->
                val expired = !p.selesai && calcRemainingMs(p.mulai, latestUjian.durasi, p.tambahMenit) < -GRACE_MS
                (p.selesai && (forceRecalculate || p.nilai == null)) || expired
            }
            if (needGrading.isEmpty()) return Result.success(0)

            val soalList = uRef.collection("soal").get().await().toObjects(SoalDoc::class.java).sortedBy { it.no }
            val allIds = soalList.map { it.no }
            val allIdSet = allIds.toSet()
            val kunciMap = firestore.collection("kunci").document(ujianId).get().await()
                .toObject(KunciDoc::class.java)?.k.orEmpty()

            var updatedCount = 0
            for (p in needGrading) {
                val rawOrder = (p.urutan["ids"] as? List<*>)
                    ?.mapNotNull { (it as? Number)?.toLong() }
                    .orEmpty()
                val participantIds = rawOrder
                    .filter { it in allIdSet }
                    .takeIf { it.isNotEmpty() }
                    ?: allIds
                val updateMap = mutableMapOf<String, Any>()
                var changed = !p.selesai
                if (!p.selesai) updateMap["selesai"] = true
                if (participantIds.isNotEmpty()) {
                    val summary = CbtScoringEngine.hitung(latestUjian, participantIds, kunciMap, p.jawaban)
                    val scoreChanged = p.nilai != summary.nilai ||
                        p.maks != summary.maks ||
                        p.persen != summary.persen ||
                        p.benar != summary.benar.toLong() ||
                        p.sebagian != summary.sebagian.toLong() ||
                        p.salah != summary.salah.toLong() ||
                        p.kosong != summary.kosong.toLong()
                    if (scoreChanged || !p.selesai) {
                        updateMap["nilai"] = summary.nilai
                        updateMap["maks"] = summary.maks
                        updateMap["persen"] = summary.persen
                        updateMap["benar"] = summary.benar.toLong()
                        updateMap["sebagian"] = summary.sebagian.toLong()
                        updateMap["salah"] = summary.salah.toLong()
                        updateMap["kosong"] = summary.kosong.toLong()
                        changed = true
                    }
                }
                if (p.selesaiPada == null) {
                    updateMap["selesaiPada"] = FieldValue.serverTimestamp()
                    changed = true
                }
                if (changed && updateMap.isNotEmpty()) {
                    uRef.collection("peserta").document(p.uid).update(updateMap).await()
                    updatedCount++
                }
            }
            Result.success(updatedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "ujian/$ujianId/peserta")
            Result.failure(e)
        }
    }

    suspend fun addExtraTime(ujianId: String, uid: String, minutes: Int): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val path = "ujian/$ujianId/peserta/$uid"
        return try {
            val clamped = minutes.coerceIn(1, 180).toLong()
            firestore.collection("ujian").document(ujianId)
                .collection("peserta").document(uid)
                .update("tambahMenit", FieldValue.increment(clamped))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun releaseDeviceLock(ujianId: String, uid: String): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val path = "ujian/$ujianId/peserta/$uid"
        return try {
            firestore.collection("ujian").document(ujianId)
                .collection("peserta").document(uid)
                .update(mapOf("deviceId" to null, "lastSeenMs" to 0L))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun resetParticipant(ujianId: String, uid: String): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val path = "ujian/$ujianId/peserta/$uid"
        return try {
            requireTeacherUid()
            val pRef = firestore.collection("ujian").document(ujianId).collection("peserta").document(uid)
            val logs = pRef.collection("pelanggaran").get().await()
            for (doc in logs.documents) {
                doc.reference.delete().await()
            }
            pRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun forceSubmitParticipant(ujian: UjianDoc, uid: String): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val ujianId = ujian.id
        val path = "ujian/$ujianId/peserta/$uid"
        return try {
            val uRef = firestore.collection("ujian").document(ujianId)
            val pRef = uRef.collection("peserta").document(uid)
            val pSnap = pRef.get().await()
            val p = pSnap.toObject(PesertaDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Peserta tidak ditemukan."))
            val updateMap = mutableMapOf<String, Any>("selesai" to true)
            if (isAdminSignedIn()) {
                val soalList = uRef.collection("soal").get().await().toObjects(SoalDoc::class.java).sortedBy { it.no }
                val allIds = soalList.map { it.no }
                val kunciMap = firestore.collection("kunci").document(ujianId).get().await()
                    .toObject(KunciDoc::class.java)?.k.orEmpty()
                val participantIds = (p.urutan["ids"] as? List<*>)
                    ?.mapNotNull { (it as? Number)?.toLong() }
                    ?.takeIf { it.isNotEmpty() }
                    ?: allIds
                if (participantIds.isNotEmpty()) {
                    val summary = CbtScoringEngine.hitung(ujian, participantIds, kunciMap, p.jawaban)
                    updateMap["nilai"] = summary.nilai
                    updateMap["maks"] = summary.maks
                    updateMap["persen"] = summary.persen
                    updateMap["benar"] = summary.benar.toLong()
                    updateMap["sebagian"] = summary.sebagian.toLong()
                    updateMap["salah"] = summary.salah.toLong()
                    updateMap["kosong"] = summary.kosong.toLong()
                }
            }
            if (p.selesaiPada == null) {
                updateMap["selesaiPada"] = FieldValue.serverTimestamp()
            }
            pRef.update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setParticipantAdminLocked(ujianId: String, uid: String, locked: Boolean): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val path = "ujian/$ujianId/peserta/$uid"
        return try {
            requireTeacherUid()
            firestore.collection("ujian").document(ujianId)
                .collection("peserta").document(uid)
                .update("adminLocked", locked)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun triggerParticipantForceExit(ujianId: String, uid: String): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val path = "ujian/$ujianId/peserta/$uid"
        return try {
            requireTeacherUid()
            firestore.collection("ujian").document(ujianId)
                .collection("peserta").document(uid)
                .update("forceExitNonce", FieldValue.increment(1L))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteParticipant(ujianId: String, uid: String): Result<Unit> {
        return resetParticipant(ujianId, uid)
    }

    suspend fun sendMessageToParticipant(
        ujianId: String,
        uid: String,
        text: String,
        sender: String = "Admin CBT",
        asPengawas: Boolean = false,
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val cleanText = text.trim().take(400)
        if (cleanText.isEmpty()) return Result.failure(IllegalArgumentException("Pesan tidak boleh kosong."))
        val rawSender = sender.trim().ifEmpty { if (asPengawas) "Pengawas CBT" else "Admin CBT" }
        val cleanSender = (if (asPengawas && !rawSender.startsWith("Pengawas")) "Pengawas ($rawSender)" else rawSender).take(80)
        val path = "ujian/$ujianId/peserta/$uid"
        return try {
            if (!asPengawas) requireTeacherUid()
            firestore.collection("ujian").document(ujianId)
                .collection("peserta").document(uid)
                .update(
                    mapOf(
                        "adminMessageText" to cleanText,
                        "adminMessageSender" to cleanSender,
                        "adminMessageAtMs" to System.currentTimeMillis(),
                        "adminMessageNonce" to FieldValue.increment(1L),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendMessageToAllParticipants(
        ujianId: String,
        uids: List<String>,
        text: String,
        sender: String = "Admin CBT",
        asPengawas: Boolean = false,
    ): Result<Int> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val cleanText = text.trim().take(400)
        if (cleanText.isEmpty()) return Result.failure(IllegalArgumentException("Pesan tidak boleh kosong."))
        val rawSender = sender.trim().ifEmpty { if (asPengawas) "Pengawas CBT" else "Admin CBT" }
        val cleanSender = (if (asPengawas && !rawSender.startsWith("Pengawas")) "Pengawas ($rawSender)" else rawSender).take(80)
        val distinctUids = uids.distinct().filter { it.isNotBlank() }
        if (distinctUids.isEmpty()) return Result.failure(IllegalStateException("Belum ada peserta pada ujian ini."))
        val nowMs = System.currentTimeMillis()
        return try {
            if (!asPengawas) requireTeacherUid()
            val pesertaCol = firestore.collection("ujian").document(ujianId).collection("peserta")
            distinctUids.chunked(200).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { uid ->
                    batch.update(
                        pesertaCol.document(uid),
                        mapOf(
                            "adminMessageText" to cleanText,
                            "adminMessageSender" to cleanSender,
                            "adminMessageAtMs" to nowMs,
                            "adminMessageNonce" to FieldValue.increment(1L),
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(distinctUids.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "ujian/$ujianId/peserta")
            Result.failure(e)
        }
    }

    suspend fun recordPesanAuditLog(
        ujianId: String,
        log: PesanAuditLogDoc,
        asPengawas: Boolean = false,
    ): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val cleanText = log.text.trim().take(400)
        if (cleanText.isEmpty()) return Result.success(Unit)
        val role = if (asPengawas) "Pengawas" else if (log.senderRole == "Admin") "Admin" else "Pengawas"
        val cleanLabel = log.senderLabel.trim().ifEmpty { role }.take(80)
        val cleanDev = log.senderDeviceId.trim().ifEmpty { "device" }.take(128)
        val cleanTargetType = if (log.targetType == "siaran") "siaran" else "individu"
        val cleanTargetNama = log.targetNama.trim().ifEmpty { "Peserta" }.take(120)
        val logId = log.id.takeIf { it.isNotBlank() && it.matches(Regex("^[a-zA-Z0-9_.\\-]+$")) }
            ?: "m_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(8)}"
        val path = "ujian/$ujianId/pesanLog/$logId"
        val payload = mapOf(
            "senderRole" to role,
            "senderLabel" to cleanLabel,
            "senderDeviceId" to cleanDev,
            "targetType" to cleanTargetType,
            "targetUid" to log.targetUid.trim().take(128),
            "targetNama" to cleanTargetNama,
            "text" to cleanText,
            "sentAtMs" to (if (log.sentAtMs > 0L) log.sentAtMs else System.currentTimeMillis()),
            "suspectedKeyLeak" to log.suspectedKeyLeak,
            "leakReasons" to log.leakReasons.take(10).map { it.take(160) },
            "blocked" to log.blocked,
        )
        return try {
            if (!asPengawas) requireTeacherUid()
            firestore.collection("ujian").document(ujianId)
                .collection("pesanLog").document(logId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observePesanLogs(ujianId: String): Flow<List<PesanAuditLogDoc>> = callbackFlow {
        val firestore = db
        if (firestore == null || ujianId.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = firestore.collection("ujian").document(ujianId)
            .collection("pesanLog")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(PesanAuditLogDoc::class.java)?.copy(id = doc.id)
                }.orEmpty().sortedByDescending { it.sentAtMs }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun deletePesanLog(ujianId: String, logId: String): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val path = "ujian/$ujianId/pesanLog/$logId"
        return try {
            requireTeacherUid()
            firestore.collection("ujian").document(ujianId)
                .collection("pesanLog").document(logId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteExam(ujianId: String): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val path = "ujian/$ujianId"
        return try {
            requireTeacherUid()
            val uRef = firestore.collection("ujian").document(ujianId)
            val pesertaSnaps = uRef.collection("peserta").get().await()
            for (pDoc in pesertaSnaps.documents) {
                val logs = pDoc.reference.collection("pelanggaran").get().await()
                logs.documents.chunked(200).forEach { chunk ->
                    val batch = firestore.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
                pDoc.reference.delete().await()
            }
            for (sub in listOf("soal", "wacana", "gambar", "pengawas", "pesanLog")) {
                val snaps = uRef.collection(sub).get().await()
                snaps.documents.chunked(200).forEach { chunk ->
                    val batch = firestore.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            runCatching { firestore.collection("kunci").document(ujianId).delete().await() }
            uRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteFolderExams(examIds: List<String>): Result<Int> {
        if (db == null) return Result.failure(cloudUnavailableException())
        return try {
            requireTeacherUid()
            var deleted = 0
            for (id in examIds.distinct()) {
                val res = deleteExam(id)
                if (res.isSuccess) deleted++ else return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Gagal menghapus paket $id"))
            }
            Result.success(deleted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "ujian")
            Result.failure(e)
        }
    }

    suspend fun sendMessageToPengawas(
        ujianIds: List<String>,
        text: String,
        sender: String = "Admin CBT",
    ): Result<Int> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val cleanText = text.trim().take(400)
        if (cleanText.isEmpty()) return Result.failure(IllegalArgumentException("Pesan tidak boleh kosong."))
        val cleanSender = sender.trim().ifEmpty { "Admin CBT" }.take(80)
        val targets = ujianIds.distinct().filter { it.isNotBlank() }
        if (targets.isEmpty()) return Result.failure(IllegalStateException("Belum ada mapel/ujian yang tersedia."))
        val nowMs = System.currentTimeMillis()
        return try {
            requireTeacherUid()
            val col = firestore.collection("ujian")
            targets.chunked(200).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { id ->
                    batch.update(
                        col.document(id),
                        mapOf(
                            "staffMessageText" to cleanText,
                            "staffMessageSender" to cleanSender,
                            "staffMessageAtMs" to nowMs,
                            "staffMessageNonce" to FieldValue.increment(1L),
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(targets.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "ujian")
            Result.failure(e)
        }
    }

    suspend fun upsertPengawasStatus(ujianId: String, status: PengawasStatusDoc): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        if (ujianId.isBlank() || status.sessionId.isBlank()) {
            return Result.failure(IllegalArgumentException("Data sesi pengawas tidak lengkap."))
        }
        val path = "ujian/$ujianId/pengawas/${status.sessionId}"
        val payload = mapOf(
            "deviceId" to status.deviceId.trim().ifEmpty { "unknown" }.take(128),
            "label" to status.label.trim().ifEmpty { "Pengawas" }.take(80),
            "mapelId" to status.mapelId.trim().take(64),
            "mapel" to status.mapel.trim().ifEmpty { "Umum" }.take(120),
            "status" to if (status.status == "Keluar") "Keluar" else "Aktif",
            "online" to status.online,
            "lastAction" to status.lastAction.trim().take(160),
            "loginAtMs" to status.loginAtMs,
            "lastSeenMs" to status.lastSeenMs,
        )
        return try {
            firestore.collection("ujian").document(ujianId)
                .collection("pengawas").document(status.sessionId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Best-effort heartbeat; avoid throwing noisy permission error if cloud unavailable.
            Result.failure(e)
        }
    }

    fun observePengawasList(ujianId: String): Flow<List<PengawasStatusDoc>> = callbackFlow {
        val firestore = db
        if (firestore == null || ujianId.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = firestore.collection("ujian").document(ujianId)
            .collection("pengawas")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(PengawasStatusDoc::class.java)?.copy(sessionId = doc.id)
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun deletePengawasStatus(ujianId: String, sessionId: String): Result<Unit> {
        val firestore = db ?: return Result.failure(cloudUnavailableException())
        val path = "ujian/$ujianId/pengawas/$sessionId"
        return try {
            requireTeacherUid()
            firestore.collection("ujian").document(ujianId)
                .collection("pengawas").document(sessionId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun ujianToMap(u: UjianDoc): Map<String, Any> = mapOf(
        "judul" to u.judul.trim().ifEmpty { "CBT TSAMACO" }.take(150),
        "mapel" to u.mapel.trim().ifEmpty { u.judul }.take(80),
        "mapelId" to u.mapelId.trim().take(64),
        "bidang" to u.bidang.ifBlank { "agama" },
        "sumber" to u.sumber.ifBlank { "tsamaco" },
        "folder" to u.folder.trim().take(80),
        "durasi" to u.durasi.coerceIn(1L, 300L),
        "jumlahSoal" to u.jumlahSoal.coerceAtLeast(0L),
        "skema" to if (u.skema == "persen") "persen" else "poin",
        "poin" to mapOf(
            "benar" to u.poin.benar,
            "salah" to u.poin.salah,
            "kosong" to u.poin.kosong,
        ),
        "acakSoal" to u.acakSoal,
        "acakOpsi" to u.acakOpsi,
        "aktif" to u.aktif,
        "antiCurang" to u.antiCurang,
        "batas" to if (u.antiCurang) u.batas.coerceIn(1L, DEFAULT_MAX_VIOLATIONS.toLong()) else 0L,
        "tampilNilai" to u.tampilNilai,
        "petunjuk" to u.petunjuk.filter { it.isNotBlank() }.ifEmpty { DEFAULT_PETUNJUK },
        "kunciTerverifikasi" to u.kunciTerverifikasi,
        "pinDaruratHash" to u.pinDaruratHash,
        "formUrl" to u.formUrl.trim().take(500),
        "staffMessageText" to u.staffMessageText.trim().take(400),
        "staffMessageSender" to u.staffMessageSender.trim().take(80),
        "staffMessageAtMs" to u.staffMessageAtMs,
        "staffMessageNonce" to u.staffMessageNonce.coerceAtLeast(0L),
    )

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

    private fun extractImageIds(questions: List<RenderedQuestion>): Set<String> {
        val regex = Regex("\\[gambar:([^\\]]+)\\]")
        val ids = mutableSetOf<String>()
        for (q in questions) {
            regex.findAll(q.wacana).forEach { ids.add(it.groupValues[1].trim()) }
            regex.findAll(q.teks).forEach { ids.add(it.groupValues[1].trim()) }
            q.opsi.forEach { opt ->
                regex.findAll(opt.teks).forEach { ids.add(it.groupValues[1].trim()) }
            }
        }
        return ids
    }

    companion object {
        private const val STALE_MS = 30_000L
        private const val GRACE_MS = 90_000L
    }
}
