package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.R
import com.example.data.CbtAnalyticsEngine
import com.example.data.CbtRepository
import com.example.data.CbtScoringEngine
import com.example.data.ChatKeyLeakDetector
import com.example.data.CloudHubStatus
import com.example.data.CloudReadinessCheckState
import com.example.data.DAFTAR_MAPEL
import com.example.data.DeviceLockedException
import com.example.data.DeviceSessionStore
import com.example.data.ExamImporter
import com.example.data.ExamSessionData
import com.example.data.GoogleFormFetcher
import com.example.data.GoogleFormSubmitInfo
import com.example.data.ImportedExamBundle
import com.example.data.ItemAnalysisRow
import com.example.data.LocalCbtStore
import com.example.data.MAPEL_FORM_OPTION
import com.example.data.MadrasahRecapRow
import com.example.data.MapelOption
import com.example.data.MonitorRow
import com.example.data.PelanggaranLog
import com.example.data.PengawasMonitorRow
import com.example.data.PengawasStatusDoc
import com.example.data.PesanAuditLogDoc
import com.example.data.PesanAuditLogRow
import com.example.data.PesertaDoc
import com.example.data.RankingRow
import com.example.data.SoalDoc
import com.example.data.StaffViolationAlert
import com.example.data.StudentAdminMessage
import com.example.data.StudentIdentity
import com.example.data.TeacherRole
import com.example.data.UjianDoc
import com.example.data.authStateFlow
import com.example.data.derivePengawasSessionId
import com.example.data.deriveStudentUid
import com.example.data.findMatchingExamByUrl
import com.example.data.friendlyFirestoreMessage
import com.example.data.isAuthorizedCloudEmail
import com.example.data.isLinkOrQrStubId
import com.example.data.matchesConfiguredSecret
import com.example.data.normalizeExamFormUrl
import com.example.data.resolveMaxViolations
import com.example.data.resolveResumeQuestionIndex
import com.example.data.sha256Hex
import com.example.data.validateAndCleanExamLink
import com.example.data.validateExamKeysReadyForVerification
import com.example.data.validateStudentMadrasah
import com.example.data.validateStudentName
import com.example.data.hashSecurityPasscode
import com.example.data.verifySecurityPasscode
import com.example.ui.theme.ThemeMode
import com.google.firebase.auth.FirebaseUser
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PortalMode {
    LOBBY,
    SUBJECT_PICKER,
    STUDENT_INSTRUCTIONS,
    STUDENT_EXAM,
    TEACHER_AUTH,
    TEACHER_CONSOLE,
}

data class CbtUiState(
    val portalMode: PortalMode = PortalMode.LOBBY,
    val deviceId: String = "",
    val selectedMapelLoginId: String = "ke-nu-an",
    val studentNameInput: String = "",
    val studentMadrasahInput: String = "",
    val studentLinkUrlInput: String = "",
    val studentLinkMapelInput: String = "",
    val studentIdentity: StudentIdentity? = null,
    val selectedExam: UjianDoc? = null,
    val examSession: ExamSessionData? = null,
    val currentQuestionIndex: Int = 0,
    val jawaban: Map<String, String> = emptyMap(),
    val ragu: Map<String, Boolean> = emptyMap(),
    val sisaDetik: Long = 0L,
    val pelanggaranCount: Int = 0,
    val violationAlertNonce: Int = 0,
    val lastViolationSummary: String? = null,
    val isBusy: Boolean = false,
    val isSaving: Boolean = false,
    val syncStatusText: String = "Tersimpan",
    val snackbarMessage: String? = null,
    val warningDialogMessage: String? = null,
    val deviceLockedMessage: String? = null,
    val isTeacherCodeUnlocked: Boolean = false,
    val teacherRole: TeacherRole = TeacherRole.NONE,
    val preferredAuthLevel: Int = 0,
    val supervisedMapelId: String = "ke-nu-an",
    val pembimbingMadrasahFilter: String = "",
    val selectedTeacherUjianId: String = "tsamaco-ke-nu-an",
    val selectedParticipantUidForLogs: String? = null,
    val importPreviewBundle: ImportedExamBundle? = null,
    val appEntryPasswordHash: String = "",
    val isAppEntryUnlocked: Boolean = true,
    val exitPasswordHash: String = "",
    val resetOnExitEnabled: Boolean = true,
    val offlineModePreferred: Boolean = false,
    val securityPrefsLoaded: Boolean = false,
    val lastExamWasEncryptedQr: Boolean = false,
    val pendingAutoExitMessage: String? = null,
    val forceExitAppNonce: Int = 0,
    val activeStaffViolationAlert: StaffViolationAlert? = null,
    val staffViolationAlertNonce: Int = 0,
    val activeStudentAdminMessage: StudentAdminMessage? = null,
    val studentAdminMessageNonce: Int = 0,
    val activePengawasAdminMessage: StudentAdminMessage? = null,
    val pengawasAdminMessageNonce: Int = 0,
)

@OptIn(ExperimentalCoroutinesApi::class)
class CbtViewModel(
    private val repository: CbtRepository,
    private val localStore: LocalCbtStore,
    private val sessionStore: DeviceSessionStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CbtUiState())
    val uiState: StateFlow<CbtUiState> = _uiState.asStateFlow()

    private val _themeOverride = MutableStateFlow<ThemeMode?>(null)

    val themeMode: StateFlow<ThemeMode> = combine(
        sessionStore.themeModeFlow,
        _themeOverride,
    ) { persisted, override ->
        override ?: persisted
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    val currentUser: StateFlow<FirebaseUser?> = repository.authStateFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = repository.currentAuthUser,
        )

    private val isCloudTeacherFlow = currentUser
        .map { user ->
            user != null && isAuthorizedCloudEmail(user.email)
        }
        .distinctUntilChanged()

    val cloudHubStatus: StateFlow<CloudHubStatus> = repository.observeCloudHubStatus()
        .catch { err ->
            Log.w(TAG, "Error observing central cloud hub status", err)
            emit(CloudHubStatus())
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, CloudHubStatus())

    private val teacherUnlockStateFlow = combine(
        isCloudTeacherFlow,
        _uiState.map { it.isTeacherCodeUnlocked to it.supervisedMapelId }.distinctUntilChanged(),
    ) { isCloud, (isCode, supMapelId) ->
        Triple(isCloud, isCode, supMapelId)
    }

    val effectiveTeacherRole: StateFlow<TeacherRole> = combine(
        isCloudTeacherFlow,
        _uiState.map { it.teacherRole to it.isTeacherCodeUnlocked }.distinctUntilChanged(),
    ) { _, (explicitRole, isCodeUnlocked) ->
        when {
            !isCodeUnlocked -> TeacherRole.NONE
            explicitRole == TeacherRole.PENGAWAS -> TeacherRole.PENGAWAS
            explicitRole == TeacherRole.PEMBIMBING -> TeacherRole.PEMBIMBING
            explicitRole == TeacherRole.ADMIN -> TeacherRole.ADMIN
            else -> TeacherRole.PENGAWAS
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, TeacherRole.NONE)

    val isEffectiveStaffCloud: StateFlow<Boolean> = combine(
        isCloudTeacherFlow,
        cloudHubStatus,
        effectiveTeacherRole,
        _uiState.map { it.offlineModePreferred }.distinctUntilChanged(),
    ) { isAdminCloud, hubStatus, role, offlineOnly ->
        when (role) {
            TeacherRole.ADMIN -> isAdminCloud
            TeacherRole.PENGAWAS, TeacherRole.PEMBIMBING ->
                !offlineOnly && repository.isCloudAvailable && (isAdminCloud || hubStatus.cloudReady)
            TeacherRole.NONE -> false
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val teacherStreamConfigFlow = combine(
        isEffectiveStaffCloud,
        effectiveTeacherRole,
        _uiState.map { it.supervisedMapelId }.distinctUntilChanged(),
    ) { isCloud, role, supMapelId ->
        Triple(isCloud, role, supMapelId)
    }

    private val cloudActiveExams: StateFlow<List<UjianDoc>> = repository.observeActiveExams()
        .catch { err ->
            Log.w(TAG, "Error observing cloud active exams", err)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val isCloudExamsActive: StateFlow<Boolean> = cloudActiveExams
        .map { it.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    val activeCloudExamsCount: StateFlow<Int> = cloudActiveExams
        .map { list -> list.count { !isLinkOrQrStubId(it.id) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

    val isCloudSdkAvailable: Boolean
        get() = repository.isCloudAvailable

    private val _cloudReadinessCheck = MutableStateFlow(CloudReadinessCheckState())
    val cloudReadinessCheck: StateFlow<CloudReadinessCheckState> = _cloudReadinessCheck.asStateFlow()

    // Merged active exams: Offline mode forces LocalCbtStore only; Online mode prefers Cloud Firestore supplemented by LocalCbtStore
    val activeExams: StateFlow<List<UjianDoc>> = combine(
        cloudActiveExams,
        localStore.activeExamsFlow,
        _uiState.map { it.offlineModePreferred }.distinctUntilChanged(),
    ) { cloud, local, offlineOnly ->
        val byId = linkedMapOf<String, UjianDoc>()
        local.forEach { byId[it.id] = it }
        if (!offlineOnly) {
            cloud
                .filterNot { isLinkOrQrStubId(it.id) }
                .forEach { c ->
                    val existing = byId[c.id]
                    val cReady = c.jumlahSoal > 0L || c.formUrl.isNotBlank()
                    if (existing == null || cReady) {
                        byId[c.id] = c
                    }
                }
        }
        byId.values.toList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val allExams: StateFlow<List<UjianDoc>> = teacherStreamConfigFlow
        .flatMapLatest { (isCloud, role, supMapelId) ->
            if (role == TeacherRole.NONE) {
                flowOf(emptyList())
            } else {
                val baseFlow = if (isCloud) {
                    repository.observeAllExams().catch { emit(emptyList()) }
                } else {
                    localStore.allExamsFlow
                }
                if (role == TeacherRole.PENGAWAS || (role == TeacherRole.PEMBIMBING && supMapelId != "all")) {
                    val targetUjianId = if (supMapelId == "form") "form" else "tsamaco-$supMapelId"
                    baseFlow.map { exams ->
                        exams.filter { exam ->
                            exam.id == targetUjianId ||
                                exam.mapelId == supMapelId ||
                                (supMapelId == "form" && exam.bidang == "form")
                        }
                    }
                } else {
                    baseFlow
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    private val pengawasClockFlow: Flow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(10_000L)
        }
    }

    val pengawasRows: StateFlow<List<PengawasMonitorRow>> = combine(
        allExams,
        isCloudTeacherFlow,
        effectiveTeacherRole,
        pengawasClockFlow,
    ) { exams, isCloud, role, nowMs ->
        Triple(exams, isCloud to role, nowMs)
    }.flatMapLatest { (exams, cloudRole, nowMs) ->
        val (isCloud, role) = cloudRole
        if (role != TeacherRole.ADMIN || exams.isEmpty()) {
            flowOf(emptyList())
        } else {
            val perExamFlows: List<Flow<List<PengawasMonitorRow>>> = exams.map { exam ->
                val src = if (isCloud) {
                    repository.observePengawasList(exam.id).catch { emit(emptyList()) }
                } else {
                    localStore.observePengawasList(exam.id)
                }
                src.map { docs ->
                    docs.map { d ->
                        val onlineNow = d.online && d.status == "Aktif" && (nowMs - d.lastSeenMs) < 45_000L
                        PengawasMonitorRow(
                            ujianId = exam.id,
                            sessionId = d.sessionId,
                            deviceId = d.deviceId,
                            label = d.label.ifBlank { "Pengawas" },
                            mapelId = d.mapelId.ifBlank { exam.mapelId },
                            mapel = d.mapel.ifBlank { exam.mapel.ifBlank { exam.judul } },
                            examJudul = exam.judul,
                            status = d.status.ifBlank { "Aktif" },
                            isOnline = onlineNow,
                            lastAction = d.lastAction.ifBlank { if (onlineNow) "Memantau ujian" else "Tidak aktif" },
                            loginAtMs = d.loginAtMs,
                            lastSeenMs = d.lastSeenMs,
                        )
                    }
                }
            }
            combine(perExamFlows) { arrays ->
                arrays.flatMap { it }
                    .sortedWith(
                        compareByDescending<PengawasMonitorRow> { it.isOnline }
                            .thenByDescending { it.lastSeenMs }
                    )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val pesanAuditLogs: StateFlow<List<PesanAuditLogRow>> = combine(
        allExams,
        isCloudTeacherFlow,
        effectiveTeacherRole,
    ) { exams, isCloud, role ->
        Triple(exams, isCloud, role)
    }.flatMapLatest { (exams, isCloud, role) ->
        if (role != TeacherRole.ADMIN || exams.isEmpty()) {
            flowOf(emptyList())
        } else {
            val perExamFlows: List<Flow<List<PesanAuditLogRow>>> = exams.map { exam ->
                val mapelLabel = exam.mapel.ifBlank { exam.judul }.ifBlank { exam.id }
                val src = if (isCloud) {
                    repository.observePesanLogs(exam.id).catch { emit(emptyList()) }
                } else {
                    localStore.observePesanLogs(exam.id)
                }
                src.map { docs ->
                    docs.map { d ->
                        PesanAuditLogRow(
                            ujianId = exam.id,
                            mapel = mapelLabel,
                            id = d.id,
                            senderRole = d.senderRole.ifBlank { "Pengawas" },
                            senderLabel = d.senderLabel.ifBlank { d.senderRole.ifBlank { "Pengawas" } },
                            senderDeviceId = d.senderDeviceId,
                            targetType = d.targetType.ifBlank { "individu" },
                            targetUid = d.targetUid,
                            targetNama = d.targetNama.ifBlank { "Peserta" },
                            text = d.text,
                            sentAtMs = d.sentAtMs,
                            suspectedKeyLeak = d.suspectedKeyLeak,
                            leakReasons = d.leakReasons,
                            blocked = d.blocked,
                        )
                    }
                }
            }
            combine(perExamFlows) { arrays ->
                arrays.flatMap { it }.sortedByDescending { it.sentAtMs }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val allExamKeysForAdmin: StateFlow<Map<String, Map<String, List<String>>>> = combine(
        allExams,
        isCloudTeacherFlow,
        effectiveTeacherRole,
    ) { exams, isCloud, role ->
        Triple(exams, isCloud, role)
    }.flatMapLatest { (exams, isCloud, role) ->
        if (role != TeacherRole.ADMIN || exams.isEmpty()) {
            flowOf(emptyMap())
        } else {
            val perExamKeyFlows: List<Flow<Pair<String, Map<String, List<String>>>>> = exams.map { exam ->
                val src = if (isCloud) {
                    repository.observeExamKeys(exam.id).catch { emit(emptyMap()) }
                } else {
                    localStore.observeKeys(exam.id)
                }
                src.map { keys -> exam.id to keys }
            }
            combine(perExamKeyFlows) { pairs ->
                pairs.toMap()
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    private val selectedTeacherUjianIdFlow = _uiState
        .map { it.selectedTeacherUjianId }
        .distinctUntilChanged()

    val selectedTeacherExam: StateFlow<UjianDoc?> = combine(
        allExams,
        selectedTeacherUjianIdFlow,
    ) { exams, selectedId ->
        exams.firstOrNull { it.id == selectedId } ?: exams.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private val teacherDataSourceFlow = combine(
        isCloudTeacherFlow,
        isEffectiveStaffCloud,
        effectiveTeacherRole,
        selectedTeacherExam.map { (it?.id.orEmpty()) to (it?.aktif ?: false) }.distinctUntilChanged(),
    ) { isAdminCloud, isStaffCloud, role, (examId, examAktif) ->
        listOf(isAdminCloud, isStaffCloud, role, examId, examAktif)
    }

    val teacherQuestions: StateFlow<List<SoalDoc>> = teacherDataSourceFlow
        .flatMapLatest { values ->
            val isAdminCloud = values[0] as Boolean
            val isStaffCloud = values[1] as Boolean
            val role = values[2] as TeacherRole
            val examId = values[3] as String
            val examAktif = values[4] as Boolean
            when {
                role == TeacherRole.NONE || examId.isBlank() -> flowOf(emptyList())
                role == TeacherRole.ADMIN && isAdminCloud ->
                    repository.observeExamQuestions(examId).catch { emit(emptyList()) }
                isStaffCloud ->
                    if (examAktif) repository.observeExamQuestions(examId).catch { emit(emptyList()) } else flowOf(emptyList())
                else -> localStore.observeQuestions(examId)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val teacherKeys: StateFlow<Map<String, List<String>>> = combine(
        isCloudTeacherFlow,
        isEffectiveStaffCloud,
        effectiveTeacherRole,
        selectedTeacherExam.map { it?.id.orEmpty() }.distinctUntilChanged(),
    ) { isAdminCloud, isStaffCloud, role, examId -> listOf(isAdminCloud, isStaffCloud, role, examId) }
        .flatMapLatest { values ->
            val isAdminCloud = values[0] as Boolean
            val isStaffCloud = values[1] as Boolean
            val role = values[2] as TeacherRole
            val examId = values[3] as String
            when {
                role != TeacherRole.ADMIN || examId.isBlank() -> flowOf(emptyMap())
                isAdminCloud -> repository.observeExamKeys(examId).catch { emit(emptyMap()) }
                !isStaffCloud -> localStore.observeKeys(examId)
                else -> flowOf(emptyMap())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    val teacherWacana: StateFlow<Map<String, String>> = teacherDataSourceFlow
        .flatMapLatest { values ->
            val isAdminCloud = values[0] as Boolean
            val isStaffCloud = values[1] as Boolean
            val role = values[2] as TeacherRole
            val examId = values[3] as String
            val examAktif = values[4] as Boolean
            when {
                role == TeacherRole.NONE || examId.isBlank() -> flowOf(emptyMap())
                role == TeacherRole.ADMIN && isAdminCloud ->
                    repository.observeExamWacana(examId).catch { emit(emptyMap()) }
                isStaffCloud ->
                    if (examAktif) repository.observeExamWacana(examId).catch { emit(emptyMap()) } else flowOf(emptyMap())
                else -> localStore.observeWacana(examId)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    val teacherGambarMap: StateFlow<Map<String, String>> = teacherDataSourceFlow
        .flatMapLatest { values ->
            val isAdminCloud = values[0] as Boolean
            val isStaffCloud = values[1] as Boolean
            val role = values[2] as TeacherRole
            val examId = values[3] as String
            val examAktif = values[4] as Boolean
            when {
                role == TeacherRole.NONE || examId.isBlank() -> flowOf(emptyMap())
                role == TeacherRole.ADMIN && isAdminCloud ->
                    repository.observeExamGambar(examId).catch { emit(emptyMap()) }
                isStaffCloud ->
                    if (examAktif) repository.observeExamGambar(examId).catch { emit(emptyMap()) } else flowOf(emptyMap())
                else -> localStore.observeGambar(examId)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    private val teacherParticipants: StateFlow<List<PesertaDoc>> = teacherDataSourceFlow
        .flatMapLatest { values ->
            val isStaffCloud = values[1] as Boolean
            val role = values[2] as TeacherRole
            val examId = values[3] as String
            when {
                role == TeacherRole.NONE || examId.isBlank() -> flowOf(emptyList())
                isStaffCloud -> repository.observeExamParticipants(examId).catch { emit(emptyList()) }
                else -> localStore.observeParticipants(examId)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val monitorRows: StateFlow<List<MonitorRow>> = combine(
        teacherParticipants,
        selectedTeacherExam,
        effectiveTeacherRole,
        _uiState.map { it.pembimbingMadrasahFilter }.distinctUntilChanged(),
    ) { participants, ujian, role, madrasahFilter ->
        val cleanFilter = madrasahFilter.trim()
        val scopedParticipants = if (role == TeacherRole.PEMBIMBING && cleanFilter.isNotEmpty()) {
            participants.filter { it.asalMadrasah.contains(cleanFilter, ignoreCase = true) }
        } else {
            participants
        }
        val durasiBase = ujian?.durasi ?: 120L
        val nowMs = System.currentTimeMillis()
        scopedParticipants.map { p ->
            val orderedIds = (p.urutan["ids"] as? List<*>)
                ?.mapNotNull { (it as? Number)?.toLong() }
                .orEmpty()
            val totalSoal = if (orderedIds.isNotEmpty()) orderedIds.size else (ujian?.jumlahSoal?.toInt() ?: 0)
            val totalMinutes = durasiBase + p.tambahMenit
            val startMs = p.mulai?.toDate()?.time
            val endMs = p.selesaiPada?.toDate()?.time
            val sisa = if (!p.selesai) {
                val baseStart = startMs ?: nowMs
                ((totalMinutes * 60_000L - (nowMs - baseStart)) / 1000L).coerceAtLeast(0L)
            } else null
            val raguCount = p.ragu.count { it.value }
            val terjawabCount = p.jawaban.count { it.value.isNotBlank() }
            val belumTerjawab = (totalSoal - terjawabCount).coerceAtLeast(0)
            MonitorRow(
                uid = p.uid,
                nama = p.nama,
                asalMadrasah = p.asalMadrasah,
                mapelLogin = p.mapelLogin,
                mapel = p.mapel,
                status = if (p.selesai) "Selesai" else "Mengerjakan",
                isOnline = !p.selesai && (nowMs - p.lastSeenMs) < 45_000L,
                terjawab = terjawabCount,
                total = totalSoal,
                raguCount = raguCount,
                belumTerjawab = belumTerjawab,
                sisaDetik = sisa,
                tambahMenit = p.tambahMenit,
                pelanggaran = p.pelanggaran,
                darurat = p.darurat,
                deviceId = p.deviceId,
                mulaiMs = startMs,
                selesaiPadaMs = endMs,
                lastSeenMs = p.lastSeenMs,
                nilai = p.nilai,
                maks = p.maks,
                persen = p.persen,
                benar = p.benar,
                sebagian = p.sebagian,
                salah = p.salah,
                kosong = p.kosong,
                orderedIds = orderedIds,
                jawaban = p.jawaban,
                ragu = p.ragu,
                adminLocked = p.adminLocked,
                forceExitNonce = p.forceExitNonce,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val rankingRows: StateFlow<List<RankingRow>> = monitorRows
        .map { CbtAnalyticsEngine.buildRankingRows(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val madrasahRecapRows: StateFlow<List<MadrasahRecapRow>> = combine(
        monitorRows,
        rankingRows,
    ) { rows, ranks -> CbtAnalyticsEngine.buildMadrasahRecap(rows, ranks) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val itemAnalysisRows: StateFlow<List<ItemAnalysisRow>> = combine(
        teacherQuestions,
        teacherKeys,
        monitorRows,
    ) { qs, keys, rows -> CbtAnalyticsEngine.buildItemAnalysis(qs, keys, rows) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val selectedParticipantViolations: StateFlow<List<PelanggaranLog>> = combine(
        isEffectiveStaffCloud,
        effectiveTeacherRole,
        selectedTeacherExam.map { it?.id.orEmpty() }.distinctUntilChanged(),
        _uiState.map { it.selectedParticipantUidForLogs }.distinctUntilChanged(),
    ) { isCloud, role, examId, uid -> listOf(isCloud, role, examId, uid) }
        .flatMapLatest { values ->
            val isCloud = values[0] as Boolean
            val role = values[1] as TeacherRole
            val examId = values[2] as String
            val uid = values[3] as String?
            when {
                role == TeacherRole.NONE || examId.isBlank() || uid.isNullOrBlank() -> flowOf(emptyList())
                isCloud -> repository.observeParticipantViolations(examId, uid).catch { emit(emptyList()) }
                else -> localStore.observeViolations(examId, uid)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    private val _participantViolationLogsMap = MutableStateFlow<Map<String, List<PelanggaranLog>>>(emptyMap())
    val participantViolationLogsMap: StateFlow<Map<String, List<PelanggaranLog>>> = _participantViolationLogsMap.asStateFlow()

    private var timerJob: Job? = null
    private var pingJob: Job? = null
    private var autoSaveJob: Job? = null
    private var studentParticipantJob: Job? = null
    private var pengawasHeartbeatJob: Job? = null
    private var currentPengawasLoginAtMs: Long = 0L
    private var currentPengawasTargetUjianId: String = ""
    private var currentPengawasTargetMapelId: String = ""
    private var currentPengawasTargetMapelNama: String = ""
    private var lastAutoRekapMs: Long = 0L
    private var lastViolationRecordedElapsedMs: Long = 0L
    private var violationRecordInFlight: Boolean = false
    private var activePengawasMessageKey: String? = null
    private val inMemorySeenStaffMsgKeys = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            isCloudTeacherFlow.collect { isAdminSignedIn ->
                if (isAdminSignedIn) {
                    runCatching { repository.setCloudHubStatus(true) }
                }
            }
        }
        viewModelScope.launch {
            val devId = sessionStore.getOrCreateDeviceId()
            val saved = sessionStore.getLastIdentity()
            val savedSupMapel = sessionStore.getSupervisedMapelId()
            val savedPembimbingMadrasah = sessionStore.getPembimbingMadrasah()
            val validMapelId = (DAFTAR_MAPEL + MAPEL_FORM_OPTION)
                .firstOrNull { it.id == saved.mapelId }?.id ?: "ke-nu-an"
            val validSupId = if (savedSupMapel == "all") {
                "all"
            } else {
                (DAFTAR_MAPEL + MAPEL_FORM_OPTION)
                    .firstOrNull { it.id == savedSupMapel }?.id ?: "ke-nu-an"
            }
            val secPrefs = sessionStore.getSecurityPrefs()
            _uiState.update {
                it.copy(
                    deviceId = devId,
                    studentNameInput = it.studentNameInput.ifBlank { saved.nama },
                    studentMadrasahInput = it.studentMadrasahInput.ifBlank { saved.asalMadrasah },
                    selectedMapelLoginId = validMapelId,
                    supervisedMapelId = validSupId,
                    pembimbingMadrasahFilter = savedPembimbingMadrasah,
                    appEntryPasswordHash = secPrefs.appEntryPasswordHash,
                    isAppEntryUnlocked = secPrefs.appEntryPasswordHash.isBlank(),
                    exitPasswordHash = secPrefs.exitPasswordHash,
                    resetOnExitEnabled = secPrefs.resetOnExitEnabled,
                    offlineModePreferred = secPrefs.offlineModePreferred,
                    securityPrefsLoaded = true,
                )
            }
        }
        viewModelScope.launch {
            var seededExamId = ""
            val seenCounts = mutableMapOf<String, Long>()
            val seenEmergencyCounts = mutableMapOf<String, Long>()
            combine(
                monitorRows,
                selectedTeacherExam,
                effectiveTeacherRole,
                isEffectiveStaffCloud,
            ) { rows, exam, role, isCloud -> listOf(rows, exam, role, isCloud) }
                .collect { tuple ->
                    @Suppress("UNCHECKED_CAST")
                    val rows = tuple[0] as List<MonitorRow>
                    val exam = tuple[1] as UjianDoc?
                    val role = tuple[2] as TeacherRole
                    val isCloud = tuple[3] as Boolean
                    if (role != TeacherRole.ADMIN && role != TeacherRole.PENGAWAS && role != TeacherRole.PEMBIMBING) {
                        seededExamId = ""
                        seenCounts.clear()
                        seenEmergencyCounts.clear()
                        _participantViolationLogsMap.value = emptyMap()
                        return@collect
                    }
                    val examId = exam?.id.orEmpty()
                    if (examId.isBlank()) return@collect

                    val isNewExam = examId != seededExamId
                    if (isNewExam) {
                        seededExamId = examId
                        seenCounts.clear()
                        seenEmergencyCounts.clear()
                        _participantViolationLogsMap.value = emptyMap()
                    }

                    val maxLimit = resolveMaxViolations(exam?.antiCurang ?: true, exam?.batas ?: 3L)
                    val flaggedRows = rows.filter { it.pelanggaran > 0L || it.darurat > 0L }
                    val updatedMap = if (isNewExam) mutableMapOf() else _participantViolationLogsMap.value.toMutableMap()

                    // Clean removed participants
                    val activeUids = rows.map { it.uid }.toSet()
                    updatedMap.keys.retainAll(activeUids)

                    for (row in flaggedRows) {
                        val prevCount = seenCounts[row.uid]
                        val prevDarurat = seenEmergencyCounts[row.uid]
                        val needsFetch = isNewExam ||
                            !updatedMap.containsKey(row.uid) ||
                            (prevCount != null && row.pelanggaran != prevCount) ||
                            (prevDarurat != null && row.darurat != prevDarurat)
                        if (needsFetch) {
                            val fetched = if (isCloud) {
                                repository.fetchParticipantViolations(examId, row.uid)
                            } else {
                                localStore.getViolations(examId, row.uid)
                            }
                            updatedMap[row.uid] = fetched
                        }
                    }
                    _participantViolationLogsMap.value = updatedMap

                    // Emit live WhatsApp-style alert only for new violations after initial seed
                    if (!isNewExam && (role == TeacherRole.ADMIN || role == TeacherRole.PENGAWAS)) {
                        for (row in rows) {
                            val prev = seenCounts[row.uid]
                            if (prev != null && row.pelanggaran > prev) {
                                val latestLog = updatedMap[row.uid]?.firstOrNull()
                                val detailText = if (latestLog != null && latestLog.jenis.isNotBlank()) {
                                    "${latestLog.jenis} (${latestLog.detik} dtk)"
                                } else {
                                    "Terdeteksi melakukan pelanggaran #${row.pelanggaran}"
                                }
                                val nowMs = System.currentTimeMillis()
                                val alert = StaffViolationAlert(
                                    id = nowMs,
                                    ujianId = examId,
                                    uid = row.uid,
                                    studentName = row.nama,
                                    asalMadrasah = row.asalMadrasah,
                                    mapel = row.mapel.ifBlank { exam?.mapel.orEmpty() },
                                    violationText = detailText,
                                    count = row.pelanggaran.toInt(),
                                    maxLimit = maxLimit,
                                    timestampMs = nowMs,
                                )
                                _uiState.update {
                                    it.copy(
                                        activeStaffViolationAlert = alert,
                                        staffViolationAlertNonce = it.staffViolationAlertNonce + 1,
                                    )
                                }
                            }
                        }
                    }

                    seenCounts.clear()
                    seenEmergencyCounts.clear()
                    rows.forEach {
                        seenCounts[it.uid] = it.pelanggaran
                        seenEmergencyCounts[it.uid] = it.darurat
                    }
                }
        }
        viewModelScope.launch {
            var loadedPrefs = false
            combine(
                allExams,
                effectiveTeacherRole,
            ) { exams, role -> exams to role }
                .collect { (exams, role) ->
                    if (role != TeacherRole.PENGAWAS) {
                        return@collect
                    }
                    if (!loadedPrefs) {
                        loadedPrefs = true
                        inMemorySeenStaffMsgKeys.addAll(sessionStore.getSeenStaffMessageKeys())
                    }
                    val unreadExam = exams
                        .filter { it.staffMessageNonce > 0L && it.staffMessageText.isNotBlank() }
                        .filter { exam ->
                            val key = "${exam.id}:${exam.staffMessageNonce}:${exam.staffMessageAtMs}"
                            key !in inMemorySeenStaffMsgKeys
                        }
                        .maxByOrNull { it.staffMessageAtMs }
                        ?: return@collect

                    val msgKey = "${unreadExam.id}:${unreadExam.staffMessageNonce}:${unreadExam.staffMessageAtMs}"
                    if (activePengawasMessageKey == msgKey) {
                        return@collect
                    }
                    val msgAt = if (unreadExam.staffMessageAtMs > 0L) unreadExam.staffMessageAtMs else System.currentTimeMillis()
                    val incoming = StudentAdminMessage(
                        id = msgAt,
                        sender = unreadExam.staffMessageSender.ifBlank { "Admin CBT" },
                        text = unreadExam.staffMessageText,
                        timestampMs = msgAt,
                    )
                    activePengawasMessageKey = msgKey
                    _uiState.update {
                        it.copy(
                            activePengawasAdminMessage = incoming,
                            pengawasAdminMessageNonce = it.pengawasAdminMessageNonce + 1,
                        )
                    }
                }
        }
        viewModelScope.launch {
            combine(
                effectiveTeacherRole,
                selectedTeacherExam,
                allExams,
                _uiState.map { it.deviceId to it.supervisedMapelId }.distinctUntilChanged(),
            ) { role, selExam, exams, devSup ->
                listOf(role, selExam, exams, devSup)
            }.collect { tuple ->
                @Suppress("UNCHECKED_CAST")
                val role = tuple[0] as TeacherRole
                val selExam = tuple[1] as UjianDoc?
                @Suppress("UNCHECKED_CAST")
                val exams = tuple[2] as List<UjianDoc>
                @Suppress("UNCHECKED_CAST")
                val (devId, supMapelId) = tuple[3] as Pair<String, String>
                if (role != TeacherRole.PENGAWAS) {
                    pengawasHeartbeatJob?.cancel()
                    pengawasHeartbeatJob = null
                    return@collect
                }
                val targetExam = selExam ?: exams.firstOrNull() ?: return@collect
                val cleanDev = devId.ifBlank { "device" }
                val effectiveMapelId = targetExam.mapelId.ifBlank { supMapelId }.ifBlank { "umum" }
                val effectiveMapelNama = targetExam.mapel.ifBlank { targetExam.judul }.ifBlank { "Umum" }
                if (currentPengawasTargetUjianId != targetExam.id || currentPengawasLoginAtMs == 0L) {
                    currentPengawasLoginAtMs = System.currentTimeMillis()
                }
                currentPengawasTargetUjianId = targetExam.id
                currentPengawasTargetMapelId = effectiveMapelId
                currentPengawasTargetMapelNama = effectiveMapelNama
                val sessionId = derivePengawasSessionId(effectiveMapelId, cleanDev)
                val deviceLabel = "Pengawas (${cleanDev.takeLast(4).uppercase()})"
                pengawasHeartbeatJob?.cancel()
                pengawasHeartbeatJob = viewModelScope.launch {
                    while (true) {
                        val now = System.currentTimeMillis()
                        val status = PengawasStatusDoc(
                            sessionId = sessionId,
                            deviceId = cleanDev,
                            label = deviceLabel,
                            mapelId = effectiveMapelId,
                            mapel = effectiveMapelNama,
                            status = "Aktif",
                            online = true,
                            lastAction = "Memantau ujian",
                            loginAtMs = currentPengawasLoginAtMs,
                            lastSeenMs = now,
                        )
                        runCatching { localStore.upsertPengawasStatus(targetExam.id, status) }
                        if (!_uiState.value.offlineModePreferred && repository.isCloudAvailable) {
                            runCatching { repository.upsertPengawasStatus(targetExam.id, status) }
                        }
                        delay(15_000L)
                    }
                }
            }
        }
    }

    private fun isCloudTeacherActive(): Boolean {
        val user = repository.currentAuthUser
        return user != null && isAuthorizedCloudEmail(user.email)
    }

    private fun shouldUseCloudForStaffAction(): Boolean {
        if (isAdminRoleActive()) return isCloudTeacherActive()
        val offlineOnly = _uiState.value.offlineModePreferred
        return !offlineOnly && repository.isCloudAvailable && (isCloudTeacherActive() || cloudHubStatus.value.cloudReady)
    }

    private fun isAdminRoleActive(): Boolean {
        return effectiveTeacherRole.value == TeacherRole.ADMIN
    }

    private fun isExamOnCloud(ujianId: String): Boolean {
        return cloudActiveExams.value.any {
            it.id == ujianId && (it.jumlahSoal > 0L || it.formUrl.isNotBlank())
        }
    }

    fun verifyEmergencyPinCode(pinInput: String, customPinHash: String = ""): Boolean {
        val globalExitHash = _uiState.value.exitPasswordHash
        return matchesConfiguredSecret(pinInput, BuildConfig.EMERGENCY_CODE_SHA256) ||
            matchesConfiguredSecret(pinInput, customPinHash) ||
            (globalExitHash.isNotBlank() && verifySecurityPasscode(pinInput, globalExitHash, "exit_app"))
    }

    fun verifyAppEntryPassword(input: String): Boolean {
        val savedHash = _uiState.value.appEntryPasswordHash
        val ok = verifySecurityPasscode(input, savedHash, "entry_app") ||
            matchesConfiguredSecret(input, BuildConfig.ADMIN_CODE_SHA256)
        if (ok) {
            _uiState.update { it.copy(isAppEntryUnlocked = true) }
        }
        return ok
    }

    fun setOfflineModePreferred(offline: Boolean) {
        _uiState.update {
            it.copy(
                offlineModePreferred = offline,
                snackbarMessage = if (offline) {
                    "Mode Ujian OFFLINE aktif (menggunakan bank soal lokal perangkat)."
                } else {
                    "Mode Ujian ONLINE aktif (sinkron Cloud Firestore + lokal)."
                },
            )
        }
        viewModelScope.launch {
            sessionStore.setOfflineModePreferred(offline)
        }
    }

    fun updateAppSecuritySettings(
        appEntryPasswordPlain: String?,
        clearEntryPassword: Boolean,
        exitPasswordPlain: String?,
        clearExitPassword: Boolean,
        resetOnExit: Boolean,
    ) {
        val current = _uiState.value
        val nextEntryHash = when {
            clearEntryPassword -> ""
            !appEntryPasswordPlain.isNullOrBlank() -> hashSecurityPasscode(appEntryPasswordPlain, "entry_app")
            else -> current.appEntryPasswordHash
        }
        val nextExitHash = when {
            clearExitPassword -> ""
            !exitPasswordPlain.isNullOrBlank() -> hashSecurityPasscode(exitPasswordPlain, "exit_app")
            else -> current.exitPasswordHash
        }
        _uiState.update {
            it.copy(
                appEntryPasswordHash = nextEntryHash,
                exitPasswordHash = nextExitHash,
                resetOnExitEnabled = resetOnExit,
                snackbarMessage = "Pengaturan keamanan aplikasi tersimpan.",
            )
        }
        viewModelScope.launch {
            sessionStore.saveSecurityPrefs(
                appEntryPasswordHash = nextEntryHash,
                exitPasswordHash = nextExitHash,
                resetOnExitEnabled = resetOnExit,
            )
        }
    }

    fun resetSessionAndReturnToLogin(message: String? = null) {
        stopExamLoops()
        _uiState.update {
            it.copy(
                portalMode = PortalMode.LOBBY,
                studentIdentity = null,
                selectedExam = null,
                examSession = null,
                currentQuestionIndex = 0,
                jawaban = emptyMap(),
                ragu = emptyMap(),
                warningDialogMessage = null,
                snackbarMessage = message,
            )
        }
    }

    fun openExamFromDecodedQr(url: String, wasEncrypted: Boolean) {
        val validation = validateAndCleanExamLink(url)
        if (!validation.isValid) {
            showMessage(validation.errorMessage ?: "QR tidak berisi tautan ujian yang valid.")
            return
        }
        val st = _uiState.value
        val nameErr = validateStudentName(st.studentNameInput)
        if (nameErr != null) {
            showMessage(nameErr)
            return
        }
        val madrasahErr = validateStudentMadrasah(st.studentMadrasahInput)
        if (madrasahErr != null) {
            showMessage(madrasahErr)
            return
        }
        val cleanName = st.studentNameInput.trim().replace(Regex("\\s+"), " ")
        val cleanMadrasah = st.studentMadrasahInput.trim().replace(Regex("\\s+"), " ")
        val uid = deriveStudentUid(MAPEL_FORM_OPTION.id, cleanName, cleanMadrasah)
        val identity = StudentIdentity(
            uid = uid,
            nama = cleanName,
            asalMadrasah = cleanMadrasah,
            mapelId = MAPEL_FORM_OPTION.id,
            mapelNama = MAPEL_FORM_OPTION.nama,
        )
        viewModelScope.launch {
            sessionStore.saveLastIdentity(cleanName, cleanMadrasah, MAPEL_FORM_OPTION.id)
        }
        val normalized = validation.normalizedUrl
        val matchedCloudExam = if (!_uiState.value.offlineModePreferred) {
            findMatchingExamByUrl(cloudActiveExams.value, normalized)
        } else {
            null
        }
        val linkExam = matchedCloudExam ?: UjianDoc(
            id = "qr-${sha256Hex(normalized).take(10)}",
            judul = if (wasEncrypted) "Ujian QR Terenkripsi" else "Ujian QR Code",
            mapel = "Ujian QR",
            mapelId = MAPEL_FORM_OPTION.id,
            bidang = "form",
            sumber = "form",
            folder = "QR Ujian",
            durasi = 90L,
            jumlahSoal = 0L,
            skema = "persen",
            acakSoal = true,
            acakOpsi = true,
            aktif = true,
            antiCurang = true,
            batas = 3L,
            tampilNilai = true,
            kunciTerverifikasi = true,
            formUrl = normalized,
        )
        _uiState.update {
            it.copy(
                studentIdentity = identity,
                studentLinkUrlInput = "", // Keep decoded URL hidden from student input box
                lastExamWasEncryptedQr = wasEncrypted,
            )
        }
        selectSubjectExam(linkExam)
    }

    fun toggleDayNight(currentlyDark: Boolean) {
        val activeMode = _themeOverride.value ?: themeMode.value
        val resolvedDark = when (activeMode) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> currentlyDark
        }
        val next = if (resolvedDark) ThemeMode.LIGHT else ThemeMode.DARK
        _themeOverride.value = next
        viewModelScope.launch {
            runCatching { sessionStore.setThemeMode(next) }
        }
    }

    fun updateStudentLoginForm(
        mapelId: String? = null,
        nama: String? = null,
        asalMadrasah: String? = null,
        linkUrl: String? = null,
    ) {
        _uiState.update {
            it.copy(
                selectedMapelLoginId = mapelId ?: it.selectedMapelLoginId,
                studentNameInput = nama ?: it.studentNameInput,
                studentMadrasahInput = asalMadrasah ?: it.studentMadrasahInput,
                studentLinkUrlInput = linkUrl ?: it.studentLinkUrlInput,
            )
        }
    }

    fun updateStudentLinkUrl(linkUrl: String) {
        _uiState.update { it.copy(studentLinkUrlInput = linkUrl) }
    }

    fun updateStudentLinkMapel(mapel: String) {
        _uiState.update { it.copy(studentLinkMapelInput = mapel.take(60)) }
    }

    fun updateSupervisedMapel(mapelId: String) {
        _uiState.update { it.copy(supervisedMapelId = mapelId) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun dismissWarningDialog() {
        _uiState.update { it.copy(warningDialogMessage = null, lastViolationSummary = null) }
    }

    fun dismissDeviceLockedDialog() {
        _uiState.update { it.copy(deviceLockedMessage = null) }
    }

    fun clearPendingAutoExit() {
        _uiState.update { it.copy(pendingAutoExitMessage = null) }
    }

    fun dismissStaffViolationAlert() {
        _uiState.update { it.copy(activeStaffViolationAlert = null) }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun enterStudentPortal() {
        val st = _uiState.value
        val nameErr = validateStudentName(st.studentNameInput)
        if (nameErr != null) {
            showMessage(nameErr)
            return
        }
        val madrasahErr = validateStudentMadrasah(st.studentMadrasahInput)
        if (madrasahErr != null) {
            showMessage(madrasahErr)
            return
        }
        val cleanName = st.studentNameInput.trim().replace(Regex("\\s+"), " ")
        val cleanMadrasah = st.studentMadrasahInput.trim().replace(Regex("\\s+"), " ")
        val mapelOption = (DAFTAR_MAPEL + MAPEL_FORM_OPTION)
            .firstOrNull { it.id == st.selectedMapelLoginId } ?: DAFTAR_MAPEL.first()
        val isLinkMode = mapelOption.id == MAPEL_FORM_OPTION.id
        val pendingLink = if (isLinkMode) st.studentLinkUrlInput.trim() else ""
        val validatedLink = if (pendingLink.isNotBlank()) validateAndCleanExamLink(pendingLink) else null
        if (validatedLink != null && !validatedLink.isValid) {
            showMessage(validatedLink.errorMessage ?: "Masukkan tautan soal yang valid.")
            return
        }
        val cleanLinkMapel = if (validatedLink != null && validatedLink.isValid) {
            st.studentLinkMapelInput.trim().replace(Regex("\\s+"), " ")
        } else {
            ""
        }
        if (validatedLink != null && validatedLink.isValid && cleanLinkMapel.length < 2) {
            showMessage("Pilih atau isi mata pelajaran untuk soal link terlebih dahulu.")
            return
        }

        val uid = deriveStudentUid(mapelOption.id, cleanName, cleanMadrasah)
        val identity = StudentIdentity(
            uid = uid,
            nama = cleanName,
            asalMadrasah = cleanMadrasah,
            mapelId = mapelOption.id,
            mapelNama = if (cleanLinkMapel.isNotBlank()) "$cleanLinkMapel (Link)" else mapelOption.nama,
        )
        viewModelScope.launch {
            sessionStore.saveLastIdentity(cleanName, cleanMadrasah, mapelOption.id)
        }
        _uiState.update {
            it.copy(
                studentIdentity = identity,
                studentLinkUrlInput = validatedLink?.normalizedUrl ?: it.studentLinkUrlInput,
                portalMode = PortalMode.SUBJECT_PICKER,
            )
        }
        if (validatedLink != null && validatedLink.isValid) {
            openStudentPastedLinkExam(validatedLink.normalizedUrl, cleanLinkMapel)
        }
    }

    fun openStudentPastedLinkExam(rawUrl: String, mapelInput: String = _uiState.value.studentLinkMapelInput) {
        val validation = validateAndCleanExamLink(rawUrl)
        if (!validation.isValid) {
            showMessage(validation.errorMessage ?: "Masukkan tautan soal yang valid (contoh: https://docs.google.com/forms/...).")
            return
        }
        val cleanLinkMapel = mapelInput.trim().replace(Regex("\\s+"), " ").take(60)
        if (cleanLinkMapel.length < 2) {
            showMessage("Pilih atau isi mata pelajaran untuk soal link terlebih dahulu.")
            return
        }
        val matchedMapelOpt = DAFTAR_MAPEL.firstOrNull {
            it.nama.equals(cleanLinkMapel, ignoreCase = true) ||
                it.id.equals(cleanLinkMapel, ignoreCase = true)
        }
        val resolvedMapelName = matchedMapelOpt?.nama ?: cleanLinkMapel
        val resolvedMapelId = matchedMapelOpt?.id ?: MAPEL_FORM_OPTION.id
        val mapelLabel = "$resolvedMapelName (Link)"

        val normalized = validation.normalizedUrl
        val shortHost = validation.host.ifBlank { "Link" }
        _uiState.update { st ->
            st.copy(
                studentLinkUrlInput = normalized,
                studentLinkMapelInput = resolvedMapelName,
                studentIdentity = st.studentIdentity?.copy(mapelNama = mapelLabel),
            )
        }
        val matchedCloudExam = if (!_uiState.value.offlineModePreferred) {
            findMatchingExamByUrl(cloudActiveExams.value, normalized)
        } else {
            null
        }
        val linkExam = matchedCloudExam ?: UjianDoc(
            id = "link-${sha256Hex(normalized).take(10)}",
            judul = "$resolvedMapelName • ${validation.sourceLabel} ($shortHost)".take(150),
            mapel = mapelLabel.take(80),
            mapelId = resolvedMapelId,
            bidang = "form",
            sumber = "form",
            folder = "Soal Link",
            durasi = 90L,
            jumlahSoal = 0L,
            skema = "persen",
            acakSoal = true,
            acakOpsi = true,
            aktif = true,
            antiCurang = true,
            batas = 3L,
            tampilNilai = true,
            kunciTerverifikasi = true,
            formUrl = normalized,
        )
        selectSubjectExam(linkExam)
    }

    fun selectSubjectExam(ujian: UjianDoc) {
        val identity = _uiState.value.studentIdentity ?: return
        val isStubLinkOrQr = isLinkOrQrStubId(ujian.id)
        val alreadyOnCloud = isExamOnCloud(ujian.id)
        val offlineOnly = _uiState.value.offlineModePreferred
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, deviceLockedMessage = null) }
            var resolvedUjian = ujian
            var useCloud = !offlineOnly && repository.isCloudAvailable && alreadyOnCloud
            if (!offlineOnly && repository.isCloudAvailable && isStubLinkOrQr && !alreadyOnCloud) {
                val ensured = repository.ensureCloudLinkExamExists(ujian)
                if (ensured.isSuccess) {
                    resolvedUjian = ensured.getOrThrow()
                    useCloud = true
                }
            }
            if (!useCloud && isStubLinkOrQr) {
                localStore.ensureStudentPastedLinkExam(resolvedUjian)
            }
            val existing = if (useCloud) {
                repository.fetchParticipantStatus(resolvedUjian.id, identity.uid).getOrNull()
            } else {
                localStore.getParticipant(resolvedUjian.id, identity.uid)
            }
            if (existing != null && existing.selesai) {
                val res = if (useCloud) {
                    repository.startOrResumeExam(identity, resolvedUjian, _uiState.value.deviceId)
                } else {
                    localStore.startOrResumeExam(identity, resolvedUjian, _uiState.value.deviceId)
                }
                res.onSuccess { session ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            selectedExam = resolvedUjian,
                            examSession = session.copy(isLocal = !useCloud),
                            portalMode = PortalMode.STUDENT_EXAM,
                        )
                    }
                }.onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, snackbarMessage = err.message ?: friendlyFirestoreMessage(err)) }
                }
                return@launch
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    selectedExam = resolvedUjian,
                    pelanggaranCount = (existing?.pelanggaran ?: 0L).toInt(),
                    portalMode = PortalMode.STUDENT_INSTRUCTIONS,
                )
            }
        }
    }

    fun startSelectedExam() {
        val identity = _uiState.value.studentIdentity ?: return
        val ujian = _uiState.value.selectedExam ?: return
        val devId = _uiState.value.deviceId
        val isStubLinkOrQr = isLinkOrQrStubId(ujian.id)
        val alreadyOnCloud = isExamOnCloud(ujian.id)
        val offlineOnly = _uiState.value.offlineModePreferred

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, deviceLockedMessage = null) }
            var resolvedUjian = ujian
            var useCloud = !offlineOnly && repository.isCloudAvailable && alreadyOnCloud
            if (!offlineOnly && repository.isCloudAvailable && isStubLinkOrQr && !alreadyOnCloud) {
                val ensured = repository.ensureCloudLinkExamExists(ujian)
                if (ensured.isSuccess) {
                    resolvedUjian = ensured.getOrThrow()
                    useCloud = true
                }
            }
            if (!useCloud && isStubLinkOrQr) {
                localStore.ensureStudentPastedLinkExam(resolvedUjian)
            }
            var result = if (useCloud) {
                repository.startOrResumeExam(identity, resolvedUjian, devId).map { it.copy(isLocal = false) }
            } else {
                localStore.startOrResumeExam(identity, resolvedUjian, devId).map { it.copy(isLocal = true) }
            }
            if (useCloud && result.isFailure && result.exceptionOrNull() !is DeviceLockedException) {
                if (isStubLinkOrQr) {
                    localStore.ensureStudentPastedLinkExam(resolvedUjian)
                }
                if (localStore.hasExam(resolvedUjian.id)) {
                    val localFallback = localStore.startOrResumeExam(identity, resolvedUjian, devId).map { it.copy(isLocal = true) }
                    if (localFallback.isSuccess) {
                        result = localFallback
                        useCloud = false
                    }
                }
            }
            result
                .onSuccess { rawSession ->
                    var finalSession = rawSession
                    var linkInfoNotice: String? = null
                    if (!rawSession.finished && rawSession.formUrl.isNotBlank() && rawSession.questions.isEmpty()) {
                        val fetchRes = GoogleFormFetcher.fetchFormAsExam(rawSession.formUrl)
                        fetchRes.onSuccess { parsed ->
                            if (!parsed.requiresSignIn && parsed.questions.isNotEmpty()) {
                                val studentSeed = (rawSession.uid + ":" + rawSession.ujianId).hashCode()
                                val rng = Random(studentSeed)
                                val withOptionShuffle = if (ujian.acakOpsi) {
                                    parsed.questions.map { q -> q.copy(opsi = q.opsi.shuffled(rng)) }
                                } else {
                                    parsed.questions
                                }
                                val finalQuestions = if (ujian.acakSoal) {
                                    withOptionShuffle.shuffled(rng)
                                } else {
                                    withOptionShuffle
                                }
                                val submitInfo = if (parsed.responseUrl.isNotBlank() && parsed.bindings.isNotEmpty()) {
                                    GoogleFormSubmitInfo(
                                        responseUrl = parsed.responseUrl,
                                        fbzx = parsed.fbzx,
                                        pageHistory = parsed.pageHistory,
                                        questionBindings = parsed.bindings,
                                        autoFillTextEntries = GoogleFormFetcher.buildAutoFillTextEntries(
                                            parsed.textEntries,
                                            identity,
                                        ),
                                    )
                                } else {
                                    null
                                }
                                val localKeys = parsed.importedItems
                                    .filter { it.kunci.isNotEmpty() }
                                    .associate { it.no.toString() to it.kunci }
                                finalSession = rawSession.copy(
                                    questions = finalQuestions,
                                    gambarMap = rawSession.gambarMap + parsed.gambarMap,
                                    formSubmitInfo = submitInfo,
                                    linkLocalKeys = localKeys,
                                    isWebViewFormMode = false,
                                )
                            } else if (parsed.requiresSignIn) {
                                finalSession = rawSession.copy(isWebViewFormMode = true)
                                linkInfoNotice = "${parsed.title.ifBlank { "Tautan soal" }} mewajibkan login Google, dibuka dalam tampilan terkunci."
                            } else if (parsed.warnings.isNotEmpty()) {
                                finalSession = rawSession.copy(isWebViewFormMode = true)
                                linkInfoNotice = "${parsed.warnings.first()} Dibuka dalam tampilan terkunci."
                            } else {
                                finalSession = rawSession.copy(isWebViewFormMode = true)
                                linkInfoNotice = "Format soal belum bisa dibaca native, dibuka dalam tampilan terkunci."
                            }
                        }.onFailure { err ->
                            Log.w("CbtViewModel", "Gagal menarik soal dari link, fallback WebView terkunci: ${err.message}")
                            finalSession = rawSession.copy(isWebViewFormMode = true)
                            val reason = err.message?.takeIf { it.isNotBlank() && it.length <= 140 }
                            linkInfoNotice = if (reason != null) {
                                "$reason Dibuka dalam tampilan terkunci."
                            } else {
                                "Menampilkan tautan soal langsung (tampilan terkunci)."
                            }
                        }
                    } else if (!rawSession.finished && rawSession.formUrl.isNotBlank() && rawSession.questions.isEmpty()) {
                        finalSession = rawSession.copy(isWebViewFormMode = true)
                    }

                    val resumeIndex = if (!finalSession.finished && finalSession.jawaban.isNotEmpty() && finalSession.questions.isNotEmpty()) {
                        resolveResumeQuestionIndex(finalSession.questions, finalSession.jawaban)
                    } else {
                        0
                    }
                    val resumeNotice = if (!finalSession.finished && finalSession.jawaban.isNotEmpty() && finalSession.questions.isNotEmpty()) {
                        val answeredCount = finalSession.questions.count { q ->
                            !finalSession.jawaban[q.no.toString()].isNullOrBlank()
                        }
                        if (answeredCount > 0) {
                            "Melanjutkan ujian: $answeredCount/${finalSession.questions.size} jawaban tersimpan."
                        } else null
                    } else null

                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            selectedExam = resolvedUjian,
                            examSession = finalSession,
                            portalMode = PortalMode.STUDENT_EXAM,
                            currentQuestionIndex = resumeIndex,
                            jawaban = finalSession.jawaban,
                            ragu = finalSession.ragu,
                            sisaDetik = finalSession.sisaDetik,
                            pelanggaranCount = finalSession.pelanggaran,
                            syncStatusText = "Tersimpan",
                            snackbarMessage = linkInfoNotice ?: resumeNotice ?: it.snackbarMessage,
                        )
                    }
                    if (!finalSession.finished) {
                        startExamLoops(resolvedUjian, finalSession, devId)
                    }
                }
                .onFailure { err ->
                    if (err is DeviceLockedException) {
                        _uiState.update { it.copy(isBusy = false, deviceLockedMessage = err.message) }
                    } else {
                        _uiState.update {
                            it.copy(isBusy = false, snackbarMessage = err.message ?: friendlyFirestoreMessage(err))
                        }
                    }
                }
        }
    }

    fun selectOption(questionNo: Long, optionKey: String, isMulti: Boolean) {
        val qKey = questionNo.toString()
        val currentMap = _uiState.value.jawaban.toMutableMap()
        if (!isMulti) {
            currentMap[qKey] = optionKey
        } else {
            val currentSet = currentMap[qKey].orEmpty()
                .split(",")
                .filter { it.isNotBlank() }
                .toMutableSet()
            if (currentSet.contains(optionKey)) currentSet.remove(optionKey) else currentSet.add(optionKey)
            if (currentSet.isEmpty()) currentMap.remove(qKey) else currentMap[qKey] = currentSet.sorted().joinToString(",")
        }
        _uiState.update { it.copy(jawaban = currentMap, syncStatusText = "Menyimpan...") }
        scheduleAutoSave()
    }

    fun toggleRagu(questionNo: Long) {
        val qKey = questionNo.toString()
        val currentRagu = _uiState.value.ragu.toMutableMap()
        if (currentRagu[qKey] == true) currentRagu.remove(qKey) else currentRagu[qKey] = true
        _uiState.update { it.copy(ragu = currentRagu, syncStatusText = "Menyimpan...") }
        scheduleAutoSave()
    }

    fun goToQuestion(index: Int) {
        val total = _uiState.value.examSession?.questions?.size ?: return
        if (index in 0 until total) {
            _uiState.update { it.copy(currentQuestionIndex = index) }
        }
    }

    fun nextQuestion() {
        val total = _uiState.value.examSession?.questions?.size ?: return
        _uiState.update { it.copy(currentQuestionIndex = (it.currentQuestionIndex + 1).coerceAtMost(total - 1)) }
    }

    fun prevQuestion() {
        _uiState.update { it.copy(currentQuestionIndex = (it.currentQuestionIndex - 1).coerceAtLeast(0)) }
    }

    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(650L)
            flushSave()
        }
    }

    private suspend fun flushSave() {
        val st = _uiState.value
        val session = st.examSession ?: return
        if (session.finished) return
        _uiState.update { it.copy(isSaving = true) }
        val res = if (session.isLocal) {
            localStore.saveProgress(session.ujianId, session.uid, st.jawaban, st.ragu, st.deviceId)
        } else {
            repository.saveProgress(session.ujianId, session.uid, st.jawaban, st.ragu, st.deviceId)
        }
        res.onSuccess {
            _uiState.update { it.copy(isSaving = false, syncStatusText = "Tersimpan") }
        }.onFailure { err ->
            val remoteStatus = if (!session.isLocal) {
                repository.fetchParticipantStatus(session.ujianId, session.uid).getOrNull()
            } else null
            if (remoteStatus?.selesai == true || st.sisaDetik <= 0L) {
                submitExam("Batas waktu atau sesi berakhir. Mengirim jawaban terakhir...")
            } else {
                Log.w(TAG, "Auto-save tertunda (tetap lanjut ujian): ${err.message}")
                _uiState.update { it.copy(isSaving = false, syncStatusText = "Offline") }
            }
        }
    }

    private fun computeLinkFallbackScore(
        ujian: UjianDoc?,
        session: ExamSessionData,
        jawaban: Map<String, String>,
    ): com.example.data.ScoreSummary? {
        if (ujian == null || !ujian.tampilNilai || session.questions.isEmpty() || session.linkLocalKeys.isEmpty()) {
            return null
        }
        return CbtScoringEngine.hitung(
            ujian = ujian,
            orderedIds = session.questions.map { it.no },
            kunciMap = session.linkLocalKeys,
            jawaban = jawaban,
        )
    }

    private fun mergeFinishedSession(
        session: ExamSessionData,
        refreshed: ExamSessionData?,
        ujian: UjianDoc?,
        jawaban: Map<String, String>,
        ragu: Map<String, Boolean>,
    ): ExamSessionData {
        if (refreshed == null) {
            return session.copy(
                finished = true,
                sisaDetik = 0L,
                jawaban = jawaban,
                ragu = ragu,
                scoreSummary = session.scoreSummary ?: computeLinkFallbackScore(ujian, session, jawaban),
            )
        }
        return refreshed.copy(
            finished = true,
            questions = refreshed.questions.ifEmpty { session.questions },
            gambarMap = refreshed.gambarMap.ifEmpty { session.gambarMap },
            formUrl = refreshed.formUrl.ifBlank { session.formUrl },
            linkLocalKeys = session.linkLocalKeys,
            isWebViewFormMode = session.isWebViewFormMode,
            scoreSummary = refreshed.scoreSummary ?: computeLinkFallbackScore(ujian, session, jawaban),
        )
    }

    fun submitExam(reasonNotice: String? = null, autoExitAfterFinish: Boolean = false) {
        val st = _uiState.value
        val session = st.examSession ?: return
        if (session.finished) return

        stopExamLoops()
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, syncStatusText = "Mengirim...") }
            var formSubmitNotice: String? = null
            val formInfo = session.formSubmitInfo
            if (formInfo != null) {
                val formRes = GoogleFormFetcher.submitGoogleFormResponses(formInfo, st.jawaban)
                if (formRes.isFailure) {
                    formSubmitNotice = "Jawaban tersimpan di CBT, namun gagal kirim ke Google Form: ${formRes.exceptionOrNull()?.message ?: "cek koneksi"}."
                }
            }
            val res = if (session.isLocal) {
                localStore.submitExam(session.ujianId, session.uid, st.jawaban, st.ragu, st.deviceId)
            } else {
                repository.submitExam(session.ujianId, session.uid, st.jawaban, st.ragu, st.deviceId)
            }
            val ujian = st.selectedExam
            val identity = st.studentIdentity
            val exitMsg = if (autoExitAfterFinish) {
                reasonNotice ?: "Batas pelanggaran tercapai. Ujian dihentikan dan aplikasi akan keluar otomatis."
            } else null
            res.onSuccess {
                val refreshed = if (ujian != null && identity != null) {
                    if (session.isLocal) {
                        localStore.startOrResumeExam(identity, ujian, st.deviceId).getOrNull()?.copy(isLocal = true)
                    } else {
                        repository.startOrResumeExam(identity, ujian, st.deviceId).getOrNull()?.copy(isLocal = false)
                    }
                } else null
                val merged = mergeFinishedSession(session, refreshed, ujian, st.jawaban, st.ragu)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        examSession = merged,
                        pendingAutoExitMessage = exitMsg,
                        snackbarMessage = formSubmitNotice ?: reasonNotice ?: "Ujian berhasil dikirim.",
                    )
                }
            }.onFailure { err ->
                val friendlyErr = friendlyFirestoreMessage(err)
                val remoteStatus = if (!session.isLocal) {
                    repository.fetchParticipantStatus(session.ujianId, session.uid).getOrNull()
                } else null
                val graceOrClosed = autoExitAfterFinish ||
                    remoteStatus?.selesai == true ||
                    st.sisaDetik <= 0L
                if (graceOrClosed) {
                    val refreshed = if (ujian != null && identity != null && !session.isLocal) {
                        repository.startOrResumeExam(identity, ujian, st.deviceId).getOrNull()?.copy(isLocal = false)
                    } else null
                    val merged = mergeFinishedSession(session, refreshed, ujian, st.jawaban, st.ragu)
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            examSession = merged,
                            pendingAutoExitMessage = exitMsg,
                            snackbarMessage = formSubmitNotice ?: reasonNotice ?: "Waktu ujian berakhir. Sesi ditutup dan jawaban terakhir tercatat.",
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(isBusy = false, snackbarMessage = formSubmitNotice ?: friendlyErr)
                    }
                }
            }
        }
    }

    fun recordLifecycleViolation(jenis: String, awaySeconds: Int) {
        val st = _uiState.value
        val session = st.examSession ?: return
        if (st.portalMode != PortalMode.STUDENT_EXAM || session.finished || !session.antiCurang) return

        val nowElapsed = SystemClock.elapsedRealtime()
        if (violationRecordInFlight || (lastViolationRecordedElapsedMs > 0L && nowElapsed - lastViolationRecordedElapsedMs < 5_000L)) {
            return
        }
        violationRecordInFlight = true
        lastViolationRecordedElapsedMs = nowElapsed

        // Trigger audible alert tone, vibration, and system notification immediately
        val summary = "Peserta ${session.nama}: $jenis terdeteksi saat ujian ${session.mapel}."
        _uiState.update {
            it.copy(
                violationAlertNonce = it.violationAlertNonce + 1,
                lastViolationSummary = summary,
            )
        }

        val limit = resolveMaxViolations(session.antiCurang, session.batasPelanggaran.toLong())
        viewModelScope.launch {
            try {
                val res = if (session.isLocal) {
                    localStore.recordViolation(session.ujianId, session.uid, jenis, awaySeconds)
                } else {
                    repository.recordViolation(session.ujianId, session.uid, jenis, awaySeconds)
                }
                res.onSuccess { newCount ->
                    val countInt = newCount.toInt()
                    _uiState.update { it.copy(pelanggaranCount = countInt) }
                    if (limit > 0 && countInt >= limit) {
                        submitExam(
                            reasonNotice = "Batas pelanggaran ($limit/$limit) tercapai. Ujian dianggap selesai dan aplikasi akan keluar otomatis.",
                            autoExitAfterFinish = true,
                        )
                    } else {
                        val infoLimit = if (limit > 0) " ($countInt/$limit)" else " ($countInt)"
                        _uiState.update {
                            it.copy(
                                warningDialogMessage = "Peringatan Pengawasan$infoLimit: $jenis selama $awaySeconds detik. Tetap berada di layar ujian.",
                            )
                        }
                    }
                }.onFailure {
                    val fallbackCount = _uiState.value.pelanggaranCount + 1
                    _uiState.update { it.copy(pelanggaranCount = fallbackCount) }
                    if (limit > 0 && fallbackCount >= limit) {
                        submitExam(
                            reasonNotice = "Batas pelanggaran ($limit/$limit) tercapai. Ujian dianggap selesai dan aplikasi akan keluar otomatis.",
                            autoExitAfterFinish = true,
                        )
                    } else {
                        val infoLimit = if (limit > 0) " ($fallbackCount/$limit)" else " ($fallbackCount)"
                        _uiState.update {
                            it.copy(
                                warningDialogMessage = "Peringatan Pengawasan$infoLimit: $jenis selama $awaySeconds detik. Tetap berada di layar ujian.",
                            )
                        }
                    }
                }
            } finally {
                violationRecordInFlight = false
            }
        }
    }

    fun verifyAndEmergencyLogout(
        pinInput: String,
        closeAppAfter: Boolean = false,
        onCloseApp: () -> Unit = {},
        onError: (String) -> Unit,
    ) {
        val session = _uiState.value.examSession
        if (session == null) {
            if (!verifyEmergencyPinCode(pinInput)) {
                onError("Kode darurat salah.")
                return
            }
            onCloseApp()
            return
        }

        if (!verifyEmergencyPinCode(pinInput, session.pinDaruratHash)) {
            onError("Kode darurat salah.")
            return
        }

        stopExamLoops()
        viewModelScope.launch {
            val res = if (session.isLocal) {
                localStore.emergencyLogout(session.ujianId, session.uid)
            } else {
                repository.emergencyLogout(session.ujianId, session.uid)
            }
            res.onSuccess {
                if (closeAppAfter) {
                    onCloseApp()
                } else {
                    _uiState.update {
                        it.copy(
                            portalMode = PortalMode.SUBJECT_PICKER,
                            examSession = null,
                            snackbarMessage = "Logout darurat berhasil. Jawaban tersimpan dan kunci perangkat dilepas.",
                        )
                    }
                }
            }.onFailure { err ->
                if (closeAppAfter) {
                    onCloseApp()
                } else {
                    onError(err.message ?: friendlyFirestoreMessage(err))
                }
            }
        }
    }

    fun refreshStudentResult() {
        val st = _uiState.value
        val identity = st.studentIdentity ?: return
        val ujian = st.selectedExam ?: return
        val isLocal = st.examSession?.isLocal ?: !isExamOnCloud(ujian.id)
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = if (isLocal) {
                localStore.startOrResumeExam(identity, ujian, st.deviceId).map { it.copy(isLocal = true) }
            } else {
                repository.startOrResumeExam(identity, ujian, st.deviceId).map { it.copy(isLocal = false) }
            }
            res.onSuccess { refreshed ->
                _uiState.update { it.copy(isBusy = false, examSession = refreshed) }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, snackbarMessage = friendlyFirestoreMessage(err)) }
            }
        }
    }

    fun backToSubjectPicker() {
        stopExamLoops()
        _uiState.update {
            it.copy(
                portalMode = PortalMode.SUBJECT_PICKER,
                examSession = null,
                selectedExam = null,
            )
        }
    }

    fun signOutStudentToLobby() {
        stopExamLoops()
        _uiState.update {
            it.copy(
                portalMode = PortalMode.LOBBY,
                studentIdentity = null,
                examSession = null,
                selectedExam = null,
            )
        }
    }

    private fun startExamLoops(ujian: UjianDoc, initialSession: ExamSessionData, deviceId: String) {
        stopExamLoops()

        studentParticipantJob = viewModelScope.launch {
            var seenAdminMessageNonce = initialSession.initialAdminMessageNonce
            val flow = if (initialSession.isLocal) {
                localStore.observeParticipant(ujian.id, initialSession.uid)
            } else {
                repository.observeStudentParticipant(ujian.id, initialSession.uid)
            }
            flow.catch { /* keep resilient */ }
                .collect { peserta ->
                    if (peserta == null) return@collect
                    if (peserta.adminMessageNonce > seenAdminMessageNonce && peserta.adminMessageText.isNotBlank()) {
                        seenAdminMessageNonce = peserta.adminMessageNonce
                        val msgAt = if (peserta.adminMessageAtMs > 0L) peserta.adminMessageAtMs else System.currentTimeMillis()
                        val incoming = StudentAdminMessage(
                            id = msgAt,
                            sender = peserta.adminMessageSender.ifBlank { "Admin CBT" },
                            text = peserta.adminMessageText,
                            timestampMs = msgAt,
                        )
                        _uiState.update {
                            it.copy(
                                activeStudentAdminMessage = incoming,
                                studentAdminMessageNonce = it.studentAdminMessageNonce + 1,
                            )
                        }
                    }
                    if (peserta.forceExitNonce > initialSession.initialForceExitNonce) {
                        stopExamLoops()
                        _uiState.update {
                            it.copy(
                                forceExitAppNonce = it.forceExitAppNonce + 1,
                                snackbarMessage = "Aplikasi ditutup oleh Admin.",
                            )
                        }
                    } else if (!peserta.deviceId.isNullOrBlank() && peserta.deviceId != deviceId) {
                        stopExamLoops()
                        _uiState.update {
                            it.copy(
                                portalMode = PortalMode.SUBJECT_PICKER,
                                examSession = null,
                                deviceLockedMessage = "Sesi ujian dibuka di perangkat lain.",
                            )
                        }
                    } else if (peserta.deviceId.isNullOrBlank() &&
                        peserta.lastSeenMs == 0L &&
                        _uiState.value.examSession?.finished != true
                    ) {
                        stopExamLoops()
                        _uiState.update {
                            it.copy(
                                portalMode = PortalMode.SUBJECT_PICKER,
                                examSession = null,
                                deviceLockedMessage = "Kunci perangkat dilepas oleh pengawas. Silakan masuk kembali.",
                            )
                        }
                    } else if (peserta.selesai && _uiState.value.examSession?.finished != true) {
                        stopExamLoops()
                        _uiState.update { st ->
                            val cur = st.examSession ?: return@update st
                            val pesertaSummary = if (cur.tampilNilai && peserta.nilai != null) {
                                com.example.data.ScoreSummary(
                                    nilai = peserta.nilai,
                                    maks = peserta.maks ?: 100.0,
                                    persen = peserta.persen ?: peserta.nilai,
                                    skema = cur.skema,
                                    benar = (peserta.benar ?: 0L).toInt(),
                                    sebagian = (peserta.sebagian ?: 0L).toInt(),
                                    salah = (peserta.salah ?: 0L).toInt(),
                                    kosong = (peserta.kosong ?: 0L).toInt(),
                                )
                            } else null
                            st.copy(
                                examSession = cur.copy(
                                    finished = true,
                                    sisaDetik = 0L,
                                    adminLocked = false,
                                    scoreSummary = pesertaSummary ?: computeLinkFallbackScore(st.selectedExam, cur, st.jawaban),
                                )
                            )
                        }
                    } else {
                        val totalMenit = ujian.durasi + peserta.tambahMenit
                        _uiState.update { st ->
                            val cur = st.examSession ?: return@update st
                            if (totalMenit != cur.durasiTotalMenit || peserta.adminLocked != cur.adminLocked) {
                                st.copy(
                                    examSession = cur.copy(
                                        durasiTotalMenit = totalMenit,
                                        adminLocked = peserta.adminLocked,
                                    )
                                )
                            } else st
                        }
                    }
                }
        }

        timerJob = viewModelScope.launch {
            while (true) {
                val ses = _uiState.value.examSession ?: break
                if (ses.finished) break
                val elapsedSinceBaseSec = (SystemClock.elapsedRealtime() - ses.baseElapsedMs) / 1000L
                val bonusSec = (ses.durasiTotalMenit - initialSession.durasiTotalMenit) * 60L
                val remaining = (initialSession.sisaDetik + bonusSec - elapsedSinceBaseSec).coerceAtLeast(0L)
                _uiState.update { it.copy(sisaDetik = remaining) }
                if (remaining <= 0L) {
                    submitExam("Waktu ujian habis. Jawaban otomatis dikirim.")
                    break
                }
                delay(1000L)
            }
        }

        pingJob = viewModelScope.launch {
            while (true) {
                delay(20_000L)
                if (initialSession.isLocal) {
                    localStore.pingHeartbeat(ujian.id, initialSession.uid, deviceId)
                } else {
                    repository.pingHeartbeat(ujian.id, initialSession.uid, deviceId)
                }
            }
        }
    }

    fun stopExamLoops() {
        timerJob?.cancel()
        pingJob?.cancel()
        autoSaveJob?.cancel()
        studentParticipantJob?.cancel()
    }

    // ==================== STAFF ACTIONS (KODE PENGAWAS OR CLOUD ADMIN EMAIL) ====================

    fun openTeacherEntry(preferredLevel: Int = 0) {
        val targetLevel = preferredLevel.coerceIn(0, 2)
        val currentLevel = when (effectiveTeacherRole.value) {
            TeacherRole.PENGAWAS -> 0
            TeacherRole.PEMBIMBING -> 1
            TeacherRole.ADMIN -> 2
            TeacherRole.NONE -> -1
        }
        val unlockedForTarget = _uiState.value.isTeacherCodeUnlocked && currentLevel == targetLevel
        _uiState.update {
            it.copy(
                preferredAuthLevel = targetLevel,
                portalMode = if (unlockedForTarget) PortalMode.TEACHER_CONSOLE else PortalMode.TEACHER_AUTH,
            )
        }
    }

    fun openTeacherCloudAuth() {
        _uiState.update {
            it.copy(
                preferredAuthLevel = 2,
                portalMode = PortalMode.TEACHER_AUTH,
            )
        }
    }

    fun updatePembimbingMadrasahFilter(madrasahFilter: String) {
        val clean = madrasahFilter.replace(Regex("\\s+"), " ")
        _uiState.update { it.copy(pembimbingMadrasahFilter = clean) }
        if (effectiveTeacherRole.value == TeacherRole.PEMBIMBING) {
            viewModelScope.launch {
                sessionStore.savePembimbingMadrasah(clean.trim())
            }
        }
    }

    fun preValidateTeacherCode(mapelId: String, codeInput: String): String? {
        (DAFTAR_MAPEL + MAPEL_FORM_OPTION).firstOrNull { it.id == mapelId }
            ?: return "Pilih mata pelajaran yang akan diawasi terlebih dahulu."
        val trimmed = codeInput.trim()
        if (trimmed.isEmpty()) {
            return "Masukkan kode pengawas."
        }
        val ok = matchesConfiguredSecret(trimmed, BuildConfig.TEACHER_CODE_SHA256)
        if (!ok) {
            return "Kode pengawas salah."
        }
        return null
    }

    fun verifyTeacherCode(mapelId: String, codeInput: String, onError: (String) -> Unit) {
        val validationErr = preValidateTeacherCode(mapelId, codeInput)
        if (validationErr != null) {
            onError(validationErr)
            return
        }
        val mapelOpt = (DAFTAR_MAPEL + MAPEL_FORM_OPTION).first { it.id == mapelId }
        viewModelScope.launch {
            localStore.ensureMapelBucket(mapelOpt.id)
            sessionStore.saveSupervisedMapelId(mapelOpt.id)
        }
        val cloudConnected = repository.isCloudAvailable && !_uiState.value.offlineModePreferred &&
            (isCloudTeacherActive() || cloudHubStatus.value.cloudReady)
        val offlinePreferred = _uiState.value.offlineModePreferred
        _uiState.update {
            it.copy(
                isTeacherCodeUnlocked = true,
                teacherRole = TeacherRole.PENGAWAS,
                supervisedMapelId = mapelOpt.id,
                selectedTeacherUjianId = mapelOpt.ujianId,
                portalMode = PortalMode.TEACHER_CONSOLE,
                snackbarMessage = when {
                    cloudConnected -> "Masuk Pengawas (${mapelOpt.nama}) • Cloud Pusat Aktif (Realtime)."
                    offlinePreferred -> "Masuk Pengawas (${mapelOpt.nama}) • Mode Offline dipilih di Lobby."
                    else -> "Masuk Pengawas (${mapelOpt.nama}) • Menunggu Admin menghubungkan Cloud Pusat."
                },
            )
        }
    }

    fun preValidatePembimbingCode(mapelId: String, madrasahFilter: String, codeInput: String): String? {
        if (mapelId != "all" && (DAFTAR_MAPEL + MAPEL_FORM_OPTION).none { it.id == mapelId }) {
            return "Pilih mata pelajaran bimbingan yang valid."
        }
        val trimmedCode = codeInput.trim()
        if (trimmedCode.isEmpty()) {
            return "Masukkan kode pembimbing."
        }
        val cleanMadrasah = madrasahFilter.trim()
        if (cleanMadrasah.length > 80) {
            return "Nama madrasah binaan maksimal 80 karakter."
        }
        if (!matchesConfiguredSecret(trimmedCode, BuildConfig.PEMBIMBING_CODE_SHA256)) {
            return "Kode pembimbing salah."
        }
        return null
    }

    fun verifyPembimbingCode(
        mapelId: String,
        madrasahFilter: String,
        codeInput: String,
        onError: (String) -> Unit,
    ) {
        val validationErr = preValidatePembimbingCode(mapelId, madrasahFilter, codeInput)
        if (validationErr != null) {
            onError(validationErr)
            return
        }
        val cleanMadrasah = madrasahFilter.trim().replace(Regex("\\s+"), " ")
        val mapelOpt = if (mapelId == "all") null else (DAFTAR_MAPEL + MAPEL_FORM_OPTION).firstOrNull { it.id == mapelId }
        val resolvedMapelId = mapelOpt?.id ?: "all"
        val resolvedUjianId = mapelOpt?.ujianId ?: "tsamaco-ke-nu-an"
        viewModelScope.launch {
            if (mapelOpt != null) {
                localStore.ensureMapelBucket(mapelOpt.id)
            }
            sessionStore.saveSupervisedMapelId(resolvedMapelId)
            sessionStore.savePembimbingMadrasah(cleanMadrasah)
        }
        val cloudConnected = repository.isCloudAvailable && !_uiState.value.offlineModePreferred &&
            (isCloudTeacherActive() || cloudHubStatus.value.cloudReady)
        val offlinePreferred = _uiState.value.offlineModePreferred
        val scopeLabel = if (cleanMadrasah.isNotBlank()) cleanMadrasah else "Semua Madrasah"
        _uiState.update {
            it.copy(
                isTeacherCodeUnlocked = true,
                teacherRole = TeacherRole.PEMBIMBING,
                supervisedMapelId = resolvedMapelId,
                pembimbingMadrasahFilter = cleanMadrasah,
                selectedTeacherUjianId = resolvedUjianId,
                portalMode = PortalMode.TEACHER_CONSOLE,
                snackbarMessage = when {
                    cloudConnected -> "Masuk Pembimbing ($scopeLabel) • Cloud Pusat Aktif (Realtime)."
                    offlinePreferred -> "Masuk Pembimbing ($scopeLabel) • Mode Offline dipilih di Lobby."
                    else -> "Masuk Pembimbing ($scopeLabel) • Menunggu Admin menghubungkan Cloud Pusat."
                },
            )
        }
    }

    fun preValidateAdminCredentials(userInput: String, codeInput: String): String? {
        val cleanUser = userInput.trim()
        val cleanCode = codeInput.trim()
        if (cleanUser.isEmpty()) {
            return "Masukkan User Admin."
        }
        if (cleanCode.isEmpty()) {
            return "Masukkan Kode Admin."
        }
        val userOk = matchesConfiguredSecret(cleanUser, BuildConfig.ADMIN_USER_SHA256)
        val codeOk = matchesConfiguredSecret(cleanCode, BuildConfig.ADMIN_CODE_SHA256)
        if (!userOk || !codeOk) {
            return "User atau Kode Admin salah."
        }
        return null
    }

    fun verifyAdminCredentials(userInput: String, codeInput: String, onError: (String) -> Unit) {
        val validationErr = preValidateAdminCredentials(userInput, codeInput)
        if (validationErr != null) {
            onError(validationErr)
            return
        }
        viewModelScope.launch {
            localStore.prepareTwelveMapel()
        }
        val cloudConnected = isCloudTeacherActive()
        _uiState.update {
            it.copy(
                isTeacherCodeUnlocked = true,
                teacherRole = TeacherRole.ADMIN,
                portalMode = PortalMode.TEACHER_CONSOLE,
                snackbarMessage = if (cloudConnected) {
                    "Masuk sebagai Admin Utama (Cloud Aktif)."
                } else {
                    "Masuk sebagai Admin Utama (Mode Lokal) — hubungkan Google jika ingin sinkronisasi Cloud."
                },
            )
        }
    }

    fun onTeacherGoogleAuthSuccess() {
        if (isCloudTeacherActive()) {
            viewModelScope.launch {
                runCatching { repository.setCloudHubStatus(true) }
            }
            _uiState.update {
                it.copy(
                    isTeacherCodeUnlocked = true,
                    teacherRole = TeacherRole.ADMIN,
                    portalMode = PortalMode.TEACHER_CONSOLE,
                    snackbarMessage = "Terhubung sebagai Admin Utama & Cloud Pusat diaktifkan.",
                )
            }
        }
    }

    suspend fun markCloudHubDisconnectedBeforeSignOut() {
        if (isCloudTeacherActive()) {
            runCatching { repository.setCloudHubStatus(false) }
        }
    }

    fun lockAndExitTeacherToLobby(
        reason: String? = null,
        statusAction: String = "Keluar manual",
    ) {
        val prevRole = effectiveTeacherRole.value
        val prevUjianId = currentPengawasTargetUjianId
        val prevMapelId = currentPengawasTargetMapelId
        val prevMapelNama = currentPengawasTargetMapelNama
        val prevLoginAtMs = currentPengawasLoginAtMs
        val devId = _uiState.value.deviceId.ifBlank { "device" }
        pengawasHeartbeatJob?.cancel()
        pengawasHeartbeatJob = null
        currentPengawasLoginAtMs = 0L
        currentPengawasTargetUjianId = ""
        currentPengawasTargetMapelId = ""
        currentPengawasTargetMapelNama = ""
        if (prevRole == TeacherRole.PENGAWAS && prevUjianId.isNotBlank()) {
            val sessionId = derivePengawasSessionId(prevMapelId, devId)
            val exitStatus = PengawasStatusDoc(
                sessionId = sessionId,
                deviceId = devId,
                label = "Pengawas (${devId.takeLast(4).uppercase()})",
                mapelId = prevMapelId,
                mapel = prevMapelNama.ifBlank { "Umum" },
                status = "Keluar",
                online = false,
                lastAction = statusAction,
                loginAtMs = if (prevLoginAtMs > 0L) prevLoginAtMs else System.currentTimeMillis(),
                lastSeenMs = System.currentTimeMillis(),
            )
            viewModelScope.launch {
                runCatching { localStore.upsertPengawasStatus(prevUjianId, exitStatus) }
                if (!_uiState.value.offlineModePreferred && repository.isCloudAvailable) {
                    runCatching { repository.upsertPengawasStatus(prevUjianId, exitStatus) }
                }
            }
        }
        _uiState.update {
            it.copy(
                isTeacherCodeUnlocked = false,
                teacherRole = TeacherRole.NONE,
                preferredAuthLevel = 0,
                portalMode = PortalMode.LOBBY,
                snackbarMessage = reason ?: it.snackbarMessage,
            )
        }
    }

    fun returnToLobby() {
        stopExamLoops()
        _uiState.update { it.copy(portalMode = PortalMode.LOBBY) }
    }

    fun checkCloudSyncNow() {
        if (_uiState.value.offlineModePreferred) {
            _cloudReadinessCheck.value = CloudReadinessCheckState(
                isChecking = false,
                lastCheckedAtMs = System.currentTimeMillis(),
                serverReachable = false,
                hubCloudReady = cloudHubStatus.value.cloudReady,
                activeCloudExamsCount = activeCloudExamsCount.value,
                errorMessage = "Perangkat sedang berada di Mode Offline.",
            )
            return
        }
        if (!repository.isCloudAvailable) {
            _cloudReadinessCheck.value = CloudReadinessCheckState(
                isChecking = false,
                lastCheckedAtMs = System.currentTimeMillis(),
                serverReachable = false,
                hubCloudReady = false,
                activeCloudExamsCount = 0,
                errorMessage = "Layanan Cloud belum tersedia pada build aplikasi ini.",
            )
            return
        }
        _cloudReadinessCheck.update { it.copy(isChecking = true, errorMessage = null) }
        viewModelScope.launch {
            val result = withTimeoutOrNull(8_000L) {
                repository.checkCloudSyncNow()
            }
            when {
                result == null -> {
                    _cloudReadinessCheck.value = CloudReadinessCheckState(
                        isChecking = false,
                        lastCheckedAtMs = System.currentTimeMillis(),
                        serverReachable = false,
                        hubCloudReady = cloudHubStatus.value.cloudReady,
                        activeCloudExamsCount = activeCloudExamsCount.value,
                        errorMessage = "Waktu koneksi ke server Cloud habis (periksa internet perangkat).",
                    )
                }
                result.isSuccess -> {
                    _cloudReadinessCheck.value = result.getOrThrow()
                }
                else -> {
                    val err = result.exceptionOrNull()?.localizedMessage?.take(120)
                        ?: "Tidak dapat menjangkau server Cloud."
                    _cloudReadinessCheck.value = CloudReadinessCheckState(
                        isChecking = false,
                        lastCheckedAtMs = System.currentTimeMillis(),
                        serverReachable = false,
                        hubCloudReady = cloudHubStatus.value.cloudReady,
                        activeCloudExamsCount = activeCloudExamsCount.value,
                        errorMessage = err,
                    )
                }
            }
        }
    }

    fun selectTeacherExam(ujianId: String) {
        val role = effectiveTeacherRole.value
        val supMapelId = _uiState.value.supervisedMapelId
        val canSwitchAny = role == TeacherRole.ADMIN || (role == TeacherRole.PEMBIMBING && supMapelId == "all")
        if (!canSwitchAny) {
            val allowedId = if (supMapelId == "form") "form" else "tsamaco-$supMapelId"
            if (ujianId != allowedId && !(supMapelId == "form" && ujianId.startsWith("form"))) {
                showMessage("Akun ini hanya dapat melihat mapel yang dipilih saat masuk.")
                return
            }
        }
        _uiState.update { it.copy(selectedTeacherUjianId = ujianId) }
    }

    fun prepareTwelveMapel() {
        if (!isAdminRoleActive()) {
            showMessage("Pembuatan massal 12 mapel hanya tersedia untuk Admin.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = if (isCloudTeacherActive()) {
                repository.prepareTwelveMapel()
            } else {
                localStore.prepareTwelveMapel()
            }
            res.onSuccess { count ->
                val msg = if (count > 0) "$count mapel TSAMACO disiapkan." else "Semua 12 mapel sudah tersedia."
                _uiState.update { it.copy(isBusy = false, snackbarMessage = msg) }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, snackbarMessage = err.message ?: friendlyFirestoreMessage(err)) }
            }
        }
    }

    fun loadSeedKeNuAn(context: Context) {
        if (!isAdminRoleActive()) {
            showMessage("Pembuatan & impor soal hanya tersedia di menu Admin.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = context.resources.openRawResource(R.raw.ke_nu_an_seed)
                        .bufferedReader().use { it.readText() }
                    ExamImporter.parseSeedJson(raw, "ke-nu-an.seed.json")
                }
            }
            result.onSuccess { bundle ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        selectedTeacherUjianId = bundle.suggestedUjian?.id ?: "tsamaco-ke-nu-an",
                        importPreviewBundle = bundle,
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, snackbarMessage = err.message ?: "Gagal memuat data uji.") }
            }
        }
    }

    fun importFileForPreview(context: Context, uri: Uri, fileName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val lower = fileName.lowercase()
                    val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
                    when {
                        lower.endsWith(".json") || mime.contains("json") -> {
                            val raw = context.contentResolver.openInputStream(uri)
                                ?.bufferedReader()?.use { it.readText() }
                                ?: throw IllegalArgumentException("Gagal membaca file JSON.")
                            ExamImporter.parseSeedJson(raw, fileName)
                        }
                        lower.endsWith(".xlsx") || mime.contains("spreadsheetml") -> {
                            ExamImporter.parseXlsxUri(context, uri, fileName)
                        }
                        lower.endsWith(".csv") || mime.contains("csv") || mime.contains("comma-separated") -> {
                            ExamImporter.parseCsvUri(context, uri, fileName)
                        }
                        lower.endsWith(".docx") || mime.contains("wordprocessingml") -> {
                            ExamImporter.parseDocxUri(context, uri, fileName)
                        }
                        lower.endsWith(".xls") || lower.endsWith(".doc") -> {
                            throw IllegalArgumentException(
                                "Format lama (.doc / .xls) tidak didukung. Simpan ulang dokumen sebagai .docx, .xlsx, atau .csv."
                            )
                        }
                        else -> {
                            // Auto-detect ZIP contents (.docx vs .xlsx) or plain CSV/JSON text
                            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                                ?: throw IllegalArgumentException("Gagal membuka file.")
                            if (bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
                                runCatching { ExamImporter.parseDocxBytes(bytes, fileName) }
                                    .getOrElse { ExamImporter.parseXlsxBytes(bytes, fileName) }
                            } else {
                                val text = bytes.toString(Charsets.UTF_8).trimStart()
                                if (text.startsWith("{")) {
                                    ExamImporter.parseSeedJson(text, fileName)
                                } else {
                                    ExamImporter.parseCsvText(text, fileName)
                                }
                            }
                        }
                    }
                }
            }
            result.onSuccess { bundle ->
                _uiState.update { it.copy(isBusy = false, importPreviewBundle = bundle) }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, snackbarMessage = err.message ?: "Gagal mengurai file impor.") }
            }
        }
    }

    fun importFromGoogleFormUrl(rawUrl: String) {
        if (!isAdminRoleActive()) {
            showMessage("Menarik soal dari tautan ke bank soal hanya tersedia di menu Admin.")
            return
        }
        val normalized = normalizeExamFormUrl(rawUrl)
        if (normalized.isBlank()) {
            showMessage("Masukkan tautan Google Form / Google Sheets / Google Docs terlebih dahulu.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val result = GoogleFormFetcher.fetchFormAsExam(normalized)
            result.onSuccess { parsed ->
                if (parsed.requiresSignIn) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            snackbarMessage = "Formulir ini mewajibkan login Google sehingga soal tidak dapat ditarik otomatis.",
                        )
                    }
                    return@onSuccess
                }
                if (parsed.importedItems.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            snackbarMessage = parsed.warnings.firstOrNull()
                                ?: "Tidak ditemukan soal pilihan ganda pada tautan tersebut.",
                        )
                    }
                    return@onSuccess
                }
                val bundle = ImportedExamBundle(
                    title = parsed.title,
                    sourceLabel = normalized,
                    suggestedUjian = null,
                    questions = parsed.importedItems,
                    imagesDataUriById = parsed.gambarMap,
                    globalWarnings = (parsed.warnings + "Soal ditarik dari tautan; periksa & pilih kunci jawaban di bawah sebelum menyimpan ke bank soal.").distinct(),
                )
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        importPreviewBundle = bundle,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        snackbarMessage = err.message ?: "Gagal menarik soal dari tautan.",
                    )
                }
            }
        }
    }

    fun attachExamFormLink(rawUrl: String) {
        if (!isAdminRoleActive()) {
            showMessage("Menautkan link soal hanya tersedia di menu Admin.")
            return
        }
        val ujian = selectedTeacherExam.value ?: return
        val normalized = if (rawUrl.isBlank()) "" else normalizeExamFormUrl(rawUrl)
        if (rawUrl.isNotBlank() && normalized.isBlank()) {
            showMessage("Masukkan tautan Google Form / Sheets / Docs yang valid.")
            return
        }
        val updated = ujian.copy(
            formUrl = normalized,
            kunciTerverifikasi = if (normalized.isNotBlank() && ujian.jumlahSoal == 0L) true else ujian.kunciTerverifikasi,
        )
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = if (isCloudTeacherActive()) {
                repository.saveUjianConfig(updated)
            } else {
                localStore.saveUjianConfig(updated)
            }
            res.onSuccess {
                val msg = if (normalized.isBlank()) {
                    "Tautan soal untuk ${ujian.mapel} dihapus."
                } else {
                    "Tautan soal ditautkan ke ${ujian.mapel}. Pastikan tombol Buka Akses Ujian aktif di Pengaturan."
                }
                _uiState.update { it.copy(isBusy = false, snackbarMessage = msg) }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, snackbarMessage = err.message ?: friendlyFirestoreMessage(err)) }
            }
        }
    }

    fun syncLocalExamsToCloud() {
        if (!isAdminRoleActive()) {
            showMessage("Sinkronisasi Cloud hanya tersedia untuk Admin.")
            return
        }
        if (!isCloudTeacherActive()) {
            showMessage("Hubungkan akun Google Admin resmi terlebih dahulu.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val snapshots = localStore.getLocalExamsForCloudSync()
            if (snapshots.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        snackbarMessage = "Tidak ada bank soal atau tautan lokal yang perlu disinkronkan ke Cloud.",
                    )
                }
                return@launch
            }
            var syncedCount = 0
            var lastError: Throwable? = null
            for (snap in snapshots) {
                val res = repository.uploadLocalExamToCloud(
                    ujian = snap.ujian,
                    soalList = snap.soalList,
                    wacanaMap = snap.wacanaMap,
                    kunciMap = snap.kunciMap,
                    gambarMap = snap.gambarMap,
                )
                if (res.isSuccess) {
                    syncedCount++
                } else {
                    lastError = res.exceptionOrNull()
                }
            }
            val msg = when {
                syncedCount == snapshots.size -> "$syncedCount ujian lokal berhasil disinkronkan ke Database Online (Cloud)."
                syncedCount > 0 -> "$syncedCount/${snapshots.size} ujian tersinkron ke Cloud. Sebagian gagal: ${lastError?.message ?: "-"}"
                else -> lastError?.message ?: friendlyFirestoreMessage(lastError ?: IllegalStateException("Gagal sinkronisasi."))
            }
            _uiState.update { it.copy(isBusy = false, snackbarMessage = msg) }
        }
    }

    fun updatePreviewQuestionKey(questionNo: Long, newKeys: List<String>) {
        val bundle = _uiState.value.importPreviewBundle ?: return
        val updated = bundle.questions.map { q ->
            if (q.no == questionNo) {
                val filtered = newKeys.filter { it in q.opsi.keys }.distinct().sorted()
                val newWarnings = q.warnings.filterNot { it == "Kunci kosong" } +
                    if (filtered.isEmpty()) listOf("Kunci kosong") else emptyList()
                q.copy(kunci = filtered, warnings = newWarnings)
            } else q
        }
        _uiState.update { it.copy(importPreviewBundle = bundle.copy(questions = updated)) }
    }

    fun dismissImportPreview() {
        _uiState.update { it.copy(importPreviewBundle = null) }
    }

    fun commitImportPreview(targetMapel: MapelOption?, targetUjianId: String, replaceAll: Boolean) {
        if (!isAdminRoleActive()) {
            showMessage("Impor & pembuatan soal hanya tersedia di menu Admin.")
            return
        }
        val bundle = _uiState.value.importPreviewBundle ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = if (isCloudTeacherActive()) {
                repository.saveImportedBundle(targetUjianId, targetMapel, bundle, replaceAll)
            } else {
                localStore.saveImportedBundle(targetUjianId, targetMapel, bundle, replaceAll)
            }
            res.onSuccess { count ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        importPreviewBundle = null,
                        selectedTeacherUjianId = targetUjianId,
                        snackbarMessage = "$count soal berhasil disimpan ke $targetUjianId.",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, snackbarMessage = err.message ?: friendlyFirestoreMessage(err))
                }
            }
        }
    }

    fun verifyExamKeys(verified: Boolean) {
        val ujian = selectedTeacherExam.value ?: return
        if (!isAdminRoleActive()) {
            showMessage("Hanya Admin yang berwenang memverifikasi kunci jawaban.")
            return
        }
        val questions = teacherQuestions.value
        val keysMap = teacherKeys.value
        if (verified) {
            val validationError = validateExamKeysReadyForVerification(ujian, questions, keysMap)
            if (validationError != null) {
                showMessage(validationError)
                return
            }
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = if (isCloudTeacherActive()) {
                repository.verifyExamKeys(ujian, verified)
            } else {
                localStore.verifyExamKeys(ujian.id, verified)
            }
            res.onSuccess {
                val msg = if (verified) {
                    "Kunci jawaban ${ujian.mapel} telah diverifikasi Admin."
                } else {
                    "Status verifikasi kunci ${ujian.mapel} dibatalkan."
                }
                _uiState.update { it.copy(isBusy = false, snackbarMessage = msg) }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, snackbarMessage = err.message ?: friendlyFirestoreMessage(err)) }
            }
        }
    }

    fun createCustomFormExam(
        judul: String,
        mapelId: String = "",
        folder: String = "",
    ) {
        if (!isAdminRoleActive()) {
            showMessage("Membuat paket soal baru hanya tersedia untuk Admin.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = if (isCloudTeacherActive()) {
                repository.createCustomFormExam(judul, mapelId, folder)
            } else {
                localStore.createCustomFormExam(judul, mapelId, folder)
            }
            res.onSuccess { newId ->
                val folderSuffix = if (folder.isNotBlank()) " (Folder: ${folder.trim()})" else ""
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        selectedTeacherUjianId = newId,
                        snackbarMessage = "Paket soal '$judul'$folderSuffix dibuat.",
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, snackbarMessage = friendlyFirestoreMessage(err)) }
            }
        }
    }

    fun saveUjianConfig(ujian: UjianDoc) {
        if (effectiveTeacherRole.value == TeacherRole.PEMBIMBING) {
            showMessage("Mode Pembimbing bersifat lihat-saja dan tidak dapat mengubah pengaturan ujian.")
            return
        }
        val isAdmin = isAdminRoleActive()
        val useCloud = shouldUseCloudForStaffAction()
        val current = selectedTeacherExam.value
        val questions = teacherQuestions.value
        val keysMap = teacherKeys.value

        if (!isAdmin) {
            if (current != null && ujian.kunciTerverifikasi != current.kunciTerverifikasi) {
                showMessage("Hanya Admin yang dapat mengubah verifikasi kunci.")
                return
            }
            if (ujian.aktif && current != null && current.jumlahSoal == 0L && ujian.formUrl.isBlank()) {
                showMessage("Tidak dapat membuka ujian yang masih memiliki 0 soal.")
                return
            }
        } else if (ujian.kunciTerverifikasi) {
            val validationError = validateExamKeysReadyForVerification(ujian, questions, keysMap)
            if (validationError != null) {
                showMessage(validationError)
                return
            }
        }

        val clampedBase = ujian.copy(
            batas = if (ujian.antiCurang) ujian.batas.coerceIn(1L, 3L) else 0L,
        )
        val sanitizedUjian = if (!isAdmin && current != null) {
            clampedBase.copy(kunciTerverifikasi = current.kunciTerverifikasi)
        } else {
            clampedBase
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = if (useCloud) {
                repository.saveUjianConfig(sanitizedUjian)
            } else {
                localStore.saveUjianConfig(sanitizedUjian)
            }
            res.onSuccess {
                _uiState.update { it.copy(isBusy = false, snackbarMessage = "Pengaturan ${sanitizedUjian.mapel} disimpan.") }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, snackbarMessage = err.message ?: friendlyFirestoreMessage(err)) }
            }
        }
    }

    fun setExamActive(ujianId: String, active: Boolean) {
        if (effectiveTeacherRole.value == TeacherRole.PEMBIMBING) {
            showMessage("Mode Pembimbing bersifat lihat-saja dan tidak dapat mengubah status ujian.")
            return
        }
        val target = allExams.value.firstOrNull { it.id == ujianId } ?: selectedTeacherExam.value
        if (target == null) {
            showMessage("Pilih mapel terlebih dahulu.")
            return
        }
        if (active && target.jumlahSoal == 0L && target.formUrl.isBlank()) {
            showMessage("Tidak dapat mengaktifkan ujian yang masih memiliki 0 soal.")
            return
        }
        val useCloud = shouldUseCloudForStaffAction()
        viewModelScope.launch {
            val res = if (useCloud) {
                repository.setExamActive(target.id, active)
            } else {
                localStore.setExamActive(target.id, active)
            }
            res.onSuccess {
                val label = target.mapel.ifBlank { target.judul }
                val statusText = if (active) "diaktifkan (dibuka untuk siswa)" else "dinonaktifkan (ditutup dari siswa)"
                showMessage("Ujian $label berhasil $statusText.")
            }.onFailure { err ->
                showMessage(err.message ?: friendlyFirestoreMessage(err))
            }
        }
    }

    fun rekapUjianNow(autoTriggered: Boolean = false) {
        if (effectiveTeacherRole.value == TeacherRole.PEMBIMBING) {
            if (!autoTriggered) {
                showMessage("Mode Pembimbing bersifat lihat-saja.")
            }
            return
        }
        val useCloud = shouldUseCloudForStaffAction()
        if (useCloud && !isAdminRoleActive()) {
            if (!autoTriggered) {
                showMessage("Rekap & hitung nilai Cloud hanya tersedia untuk Admin Utama agar kunci jawaban tetap aman.")
            }
            return
        }
        val ujian = selectedTeacherExam.value ?: return
        if (autoTriggered) {
            val now = System.currentTimeMillis()
            if (now - lastAutoRekapMs < 60_000L) return
            lastAutoRekapMs = now
        }
        viewModelScope.launch {
            if (!autoTriggered) _uiState.update { it.copy(isBusy = true) }
            val forceRecalc = !autoTriggered
            val res = if (isCloudTeacherActive()) {
                repository.rekapUjian(ujian, forceRecalculate = forceRecalc)
            } else {
                localStore.rekapUjian(ujian, forceRecalculate = forceRecalc)
            }
            res.onSuccess { graded ->
                if (!autoTriggered) {
                    val msg = if (graded > 0) "$graded peserta berhasil dihitung ulang & direkap." else "Seluruh nilai peserta sudah sesuai rumus dan kunci terbaru."
                    _uiState.update { it.copy(isBusy = false, snackbarMessage = msg) }
                }
            }.onFailure { err ->
                if (!autoTriggered) {
                    _uiState.update { it.copy(isBusy = false, snackbarMessage = friendlyFirestoreMessage(err)) }
                }
            }
        }
    }

    fun addExtraTime(uid: String, minutes: Int) {
        if (effectiveTeacherRole.value == TeacherRole.PEMBIMBING) {
            showMessage("Mode Pembimbing bersifat lihat-saja dan tidak dapat menambah waktu peserta.")
            return
        }
        val ujianId = selectedTeacherExam.value?.id ?: return
        viewModelScope.launch {
            val res = if (shouldUseCloudForStaffAction()) {
                repository.addExtraTime(ujianId, uid, minutes)
            } else {
                localStore.addExtraTime(ujianId, uid, minutes)
            }
            res.onSuccess { showMessage("Waktu ditambah $minutes menit.") }
                .onFailure { showMessage(friendlyFirestoreMessage(it)) }
        }
    }

    fun releaseDeviceLock(uid: String) {
        if (effectiveTeacherRole.value == TeacherRole.PEMBIMBING) {
            showMessage("Mode Pembimbing bersifat lihat-saja dan tidak dapat melepas kunci perangkat.")
            return
        }
        val ujianId = selectedTeacherExam.value?.id ?: return
        viewModelScope.launch {
            val useCloud = shouldUseCloudForStaffAction()
            val res = if (useCloud) {
                repository.releaseDeviceLock(ujianId, uid)
            } else {
                localStore.releaseDeviceLock(ujianId, uid)
            }
            res.onSuccess {
                if (useCloud) {
                    runCatching { localStore.releaseDeviceLock(ujianId, uid) }
                }
                showMessage("Kunci perangkat dilepas.")
            }.onFailure { showMessage(friendlyFirestoreMessage(it)) }
        }
    }

    fun resetParticipant(uid: String) {
        if (!isAdminRoleActive()) {
            showMessage("Reset peserta dari awal hanya tersedia untuk Admin.")
            return
        }
        val ujianId = selectedTeacherExam.value?.id ?: return
        viewModelScope.launch {
            val res = if (isCloudTeacherActive()) {
                repository.resetParticipant(ujianId, uid)
            } else {
                localStore.resetParticipant(ujianId, uid)
            }
            res.onSuccess { showMessage("Peserta diulang dari awal.") }
                .onFailure { showMessage(friendlyFirestoreMessage(it)) }
        }
    }

    fun deleteParticipant(uid: String) {
        if (!isAdminRoleActive()) {
            showMessage("Menghapus peserta hanya tersedia untuk Admin.")
            return
        }
        val ujianId = selectedTeacherExam.value?.id ?: return
        viewModelScope.launch {
            val res = if (isCloudTeacherActive()) {
                repository.deleteParticipant(ujianId, uid)
            } else {
                localStore.deleteParticipant(ujianId, uid)
            }
            res.onSuccess { showMessage("Peserta berhasil dihapus permanen.") }
                .onFailure { showMessage(friendlyFirestoreMessage(it)) }
        }
    }

    fun dismissStudentAdminMessage() {
        _uiState.update { it.copy(activeStudentAdminMessage = null) }
    }

    fun sendMessageToParticipant(uid: String, text: String) {
        val role = effectiveTeacherRole.value
        if (role != TeacherRole.ADMIN && role != TeacherRole.PENGAWAS) {
            showMessage("Mengirim pesan ke peserta hanya tersedia untuk Admin dan Pengawas.")
            return
        }
        val exam = selectedTeacherExam.value ?: return
        val ujianId = exam.id
        val cleanText = text.trim().take(400)
        if (cleanText.isEmpty()) {
            showMessage("Pesan tidak boleh kosong.")
            return
        }
        val isPengawasSender = role == TeacherRole.PENGAWAS
        val mapelLabel = exam.mapel.ifBlank { exam.judul }.ifBlank { "CBT" }
        val targetNama = monitorRows.value.firstOrNull { it.uid == uid }?.nama?.ifBlank { "Peserta" } ?: "Peserta"
        val analysis = ChatKeyLeakDetector.analyze(cleanText)
        viewModelScope.launch {
            val devId = sessionStore.getOrCreateDeviceId()
            val nowMs = System.currentTimeMillis()
            val senderBannerName = if (isPengawasSender) "Pengawas ($mapelLabel)" else "Admin CBT"
            val senderAuditLabel = if (isPengawasSender) {
                "Pengawas (${devId.takeLast(4).uppercase()}) • $mapelLabel"
            } else {
                "Admin CBT"
            }
            val useCloud = shouldUseCloudForStaffAction()

            if (isPengawasSender && analysis.suspectedKeyLeak) {
                val blockedLog = PesanAuditLogDoc(
                    senderRole = "Pengawas",
                    senderLabel = senderAuditLabel,
                    senderDeviceId = devId,
                    targetType = "individu",
                    targetUid = uid,
                    targetNama = targetNama,
                    text = cleanText,
                    sentAtMs = nowMs,
                    suspectedKeyLeak = true,
                    leakReasons = analysis.reasons,
                    blocked = true,
                )
                runCatching { localStore.recordPesanAuditLog(ujianId, blockedLog) }
                if (useCloud) {
                    runCatching { repository.recordPesanAuditLog(ujianId, blockedLog, asPengawas = true) }
                    reportPengawasMessageAction(exam, devId, "Diblokir: terdeteksi pola kunci jawaban")
                }
                showMessage("Pesan ditahan sistem: terdeteksi pola mirip kunci jawaban. Percobaan ini dicatat untuk Admin.")
                return@launch
            }

            val res = if (useCloud) {
                repository.sendMessageToParticipant(
                    ujianId = ujianId,
                    uid = uid,
                    text = cleanText,
                    sender = senderBannerName,
                    asPengawas = isPengawasSender,
                )
            } else {
                localStore.sendMessageToParticipant(
                    ujianId = ujianId,
                    uid = uid,
                    text = cleanText,
                    sender = senderBannerName,
                )
            }
            res.onSuccess {
                val logDoc = PesanAuditLogDoc(
                    senderRole = if (isPengawasSender) "Pengawas" else "Admin",
                    senderLabel = senderAuditLabel,
                    senderDeviceId = devId,
                    targetType = "individu",
                    targetUid = uid,
                    targetNama = targetNama,
                    text = cleanText,
                    sentAtMs = nowMs,
                    suspectedKeyLeak = analysis.suspectedKeyLeak,
                    leakReasons = analysis.reasons,
                    blocked = false,
                )
                runCatching { localStore.recordPesanAuditLog(ujianId, logDoc) }
                if (useCloud) {
                    runCatching { repository.recordPesanAuditLog(ujianId, logDoc, asPengawas = isPengawasSender) }
                    if (isPengawasSender) {
                        reportPengawasMessageAction(exam, devId, "Kirim pesan ke $targetNama")
                    }
                }
                showMessage("Pesan berhasil dikirim ke peserta.")
            }.onFailure { showMessage(friendlyFirestoreMessage(it)) }
        }
    }

    fun sendMessageToAllParticipants(text: String) {
        val role = effectiveTeacherRole.value
        if (role != TeacherRole.ADMIN && role != TeacherRole.PENGAWAS) {
            showMessage("Mengirim pesan siaran hanya tersedia untuk Admin dan Pengawas.")
            return
        }
        val exam = selectedTeacherExam.value ?: return
        val ujianId = exam.id
        val uids = monitorRows.value.map { it.uid }
        if (uids.isEmpty()) {
            showMessage("Belum ada peserta pada ujian ini.")
            return
        }
        val cleanText = text.trim().take(400)
        if (cleanText.isEmpty()) {
            showMessage("Pesan tidak boleh kosong.")
            return
        }
        val isPengawasSender = role == TeacherRole.PENGAWAS
        val mapelLabel = exam.mapel.ifBlank { exam.judul }.ifBlank { "CBT" }
        val targetNama = "Semua Peserta (${uids.size} orang)"
        val analysis = ChatKeyLeakDetector.analyze(cleanText)
        viewModelScope.launch {
            val devId = sessionStore.getOrCreateDeviceId()
            val nowMs = System.currentTimeMillis()
            val senderBannerName = if (isPengawasSender) "Pengawas ($mapelLabel)" else "Admin CBT"
            val senderAuditLabel = if (isPengawasSender) {
                "Pengawas (${devId.takeLast(4).uppercase()}) • $mapelLabel"
            } else {
                "Admin CBT"
            }
            val useCloud = shouldUseCloudForStaffAction()

            if (isPengawasSender && analysis.suspectedKeyLeak) {
                val blockedLog = PesanAuditLogDoc(
                    senderRole = "Pengawas",
                    senderLabel = senderAuditLabel,
                    senderDeviceId = devId,
                    targetType = "siaran",
                    targetUid = "",
                    targetNama = targetNama,
                    text = cleanText,
                    sentAtMs = nowMs,
                    suspectedKeyLeak = true,
                    leakReasons = analysis.reasons,
                    blocked = true,
                )
                runCatching { localStore.recordPesanAuditLog(ujianId, blockedLog) }
                if (useCloud) {
                    runCatching { repository.recordPesanAuditLog(ujianId, blockedLog, asPengawas = true) }
                    reportPengawasMessageAction(exam, devId, "Diblokir: siaran pola kunci jawaban")
                }
                showMessage("Pesan siaran ditahan sistem: terdeteksi pola mirip kunci jawaban. Percobaan ini dicatat untuk Admin.")
                return@launch
            }

            val res = if (useCloud) {
                repository.sendMessageToAllParticipants(
                    ujianId = ujianId,
                    uids = uids,
                    text = cleanText,
                    sender = senderBannerName,
                    asPengawas = isPengawasSender,
                )
            } else {
                localStore.sendMessageToAllParticipants(
                    ujianId = ujianId,
                    uids = uids,
                    text = cleanText,
                    sender = senderBannerName,
                )
            }
            res.onSuccess { count ->
                val logDoc = PesanAuditLogDoc(
                    senderRole = if (isPengawasSender) "Pengawas" else "Admin",
                    senderLabel = senderAuditLabel,
                    senderDeviceId = devId,
                    targetType = "siaran",
                    targetUid = "",
                    targetNama = "Semua Peserta ($count orang)",
                    text = cleanText,
                    sentAtMs = nowMs,
                    suspectedKeyLeak = analysis.suspectedKeyLeak,
                    leakReasons = analysis.reasons,
                    blocked = false,
                )
                runCatching { localStore.recordPesanAuditLog(ujianId, logDoc) }
                if (useCloud) {
                    runCatching { repository.recordPesanAuditLog(ujianId, logDoc, asPengawas = isPengawasSender) }
                    if (isPengawasSender) {
                        reportPengawasMessageAction(exam, devId, "Kirim siaran ke $count peserta")
                    }
                }
                showMessage("Pesan berhasil dikirim ke $count peserta.")
            }.onFailure { showMessage(friendlyFirestoreMessage(it)) }
        }
    }

    private suspend fun reportPengawasMessageAction(exam: UjianDoc, devId: String, actionText: String) {
        val effectiveMapelId = exam.mapelId.ifBlank { currentPengawasTargetMapelId }.ifBlank { "umum" }
        val effectiveMapelNama = exam.mapel.ifBlank { exam.judul }.ifBlank { "Umum" }
        val sessionId = derivePengawasSessionId(effectiveMapelId, devId)
        val now = System.currentTimeMillis()
        val status = PengawasStatusDoc(
            sessionId = sessionId,
            deviceId = devId,
            label = "Pengawas (${devId.takeLast(4).uppercase()})",
            mapelId = effectiveMapelId,
            mapel = effectiveMapelNama,
            status = "Aktif",
            online = true,
            lastAction = actionText.take(160),
            loginAtMs = if (currentPengawasLoginAtMs > 0L) currentPengawasLoginAtMs else now,
            lastSeenMs = now,
        )
        runCatching { localStore.upsertPengawasStatus(exam.id, status) }
        if (!_uiState.value.offlineModePreferred && repository.isCloudAvailable) {
            runCatching { repository.upsertPengawasStatus(exam.id, status) }
        }
    }

    fun deletePesanAuditLog(ujianId: String, logId: String) {
        if (!isAdminRoleActive()) {
            showMessage("Menghapus log pesan hanya tersedia untuk Admin.")
            return
        }
        viewModelScope.launch {
            runCatching { localStore.deletePesanLog(ujianId, logId) }
            if (isCloudTeacherActive()) {
                repository.deletePesanLog(ujianId, logId)
                    .onSuccess { showMessage("Log pesan berhasil dihapus.") }
                    .onFailure { showMessage(friendlyFirestoreMessage(it)) }
            } else {
                showMessage("Log pesan dihapus.")
            }
        }
    }

    fun dismissPengawasAdminMessage() {
        val key = activePengawasMessageKey
        activePengawasMessageKey = null
        if (!key.isNullOrBlank()) {
            inMemorySeenStaffMsgKeys.add(key)
            viewModelScope.launch {
                sessionStore.markStaffMessageSeen(key)
            }
        }
        _uiState.update { it.copy(activePengawasAdminMessage = null) }
    }

    fun sendMessageToPengawas(targetAll: Boolean, text: String) {
        if (!isAdminRoleActive()) {
            showMessage("Mengirim pesan ke Pengawas hanya tersedia untuk Admin.")
            return
        }
        val targetIds = if (targetAll) {
            allExams.value.map { it.id }
        } else {
            listOfNotNull(selectedTeacherExam.value?.id)
        }
        if (targetIds.isEmpty()) {
            showMessage("Belum ada mapel/ujian yang dipilih.")
            return
        }
        viewModelScope.launch {
            val res = if (isCloudTeacherActive()) {
                repository.sendMessageToPengawas(targetIds, text, "Admin CBT")
            } else {
                localStore.sendMessageToPengawas(targetIds, text, "Admin CBT")
            }
            res.onSuccess { count ->
                val label = if (targetAll) "Pengawas di $count mapel" else "Pengawas mapel ini"
                showMessage("Pesan berhasil dikirim ke $label.")
            }.onFailure { showMessage(friendlyFirestoreMessage(it)) }
        }
    }

    fun sendMessageToPengawasExam(ujianId: String, text: String) {
        if (!isAdminRoleActive()) {
            showMessage("Mengirim pesan ke Pengawas hanya tersedia untuk Admin.")
            return
        }
        if (ujianId.isBlank()) {
            showMessage("Mapel/ujian pengawas tidak ditemukan.")
            return
        }
        viewModelScope.launch {
            val res = if (isCloudTeacherActive()) {
                repository.sendMessageToPengawas(listOf(ujianId), text, "Admin CBT")
            } else {
                localStore.sendMessageToPengawas(listOf(ujianId), text, "Admin CBT")
            }
            res.onSuccess {
                showMessage("Pesan berhasil dikirim ke Pengawas.")
            }.onFailure { showMessage(friendlyFirestoreMessage(it)) }
        }
    }

    fun deletePengawasLog(ujianId: String, sessionId: String) {
        if (!isAdminRoleActive()) {
            showMessage("Menghapus log Pengawas hanya tersedia untuk Admin.")
            return
        }
        viewModelScope.launch {
            val res = if (isCloudTeacherActive()) {
                repository.deletePengawasStatus(ujianId, sessionId)
            } else {
                localStore.deletePengawasStatus(ujianId, sessionId)
            }
            res.onSuccess {
                runCatching { localStore.deletePengawasStatus(ujianId, sessionId) }
                showMessage("Log monitoring Pengawas berhasil dihapus.")
            }.onFailure { showMessage(friendlyFirestoreMessage(it)) }
        }
    }

    fun forceSubmitParticipant(uid: String) {
        if (effectiveTeacherRole.value == TeacherRole.PEMBIMBING) {
            showMessage("Mode Pembimbing bersifat lihat-saja dan tidak dapat memaksa selesai ujian.")
            return
        }
        val ujian = selectedTeacherExam.value ?: return
        viewModelScope.launch {
            val res = if (shouldUseCloudForStaffAction()) {
                repository.forceSubmitParticipant(ujian, uid)
            } else {
                localStore.forceSubmitParticipant(ujian.id, uid)
            }
            res.onSuccess {
                val msg = if (shouldUseCloudForStaffAction() && !isCloudTeacherActive()) {
                    "Ujian peserta diselesaikan. Nilai otomatis dihitung saat Admin merekap."
                } else {
                    "Ujian peserta diselesaikan & dinilai."
                }
                showMessage(msg)
            }.onFailure { showMessage(friendlyFirestoreMessage(it)) }
        }
    }

    fun setParticipantAdminLocked(uid: String, locked: Boolean) {
        if (!isAdminRoleActive()) {
            showMessage("Fitur kunci layar peserta hanya tersedia untuk Admin.")
            return
        }
        val ujianId = selectedTeacherExam.value?.id ?: return
        viewModelScope.launch {
            val res = if (isCloudTeacherActive()) {
                repository.setParticipantAdminLocked(ujianId, uid, locked)
            } else {
                localStore.setParticipantAdminLocked(ujianId, uid, locked)
            }
            res.onSuccess {
                showMessage(if (locked) "Layar peserta dikunci (blur & gembok aktif)." else "Kunci layar peserta dibuka.")
            }.onFailure { showMessage(friendlyFirestoreMessage(it)) }
        }
    }

    fun triggerParticipantForceExit(uid: String) {
        if (!isAdminRoleActive()) {
            showMessage("Fitur keluarkan aplikasi peserta hanya tersedia untuk Admin.")
            return
        }
        val ujianId = selectedTeacherExam.value?.id ?: return
        viewModelScope.launch {
            val res = if (isCloudTeacherActive()) {
                repository.triggerParticipantForceExit(ujianId, uid)
            } else {
                localStore.triggerParticipantForceExit(ujianId, uid)
            }
            res.onSuccess { showMessage("Perintah keluar aplikasi dikirim ke perangkat peserta.") }
                .onFailure { showMessage(friendlyFirestoreMessage(it)) }
        }
    }

    fun deleteExam(ujianId: String) {
        if (!isAdminRoleActive()) {
            showMessage("Menghapus paket soal atau link soal hanya tersedia untuk Admin.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = if (isCloudTeacherActive()) {
                repository.deleteExam(ujianId)
            } else {
                localStore.deleteExam(ujianId)
            }
            res.onSuccess {
                _uiState.update { st ->
                    val nextId = if (st.selectedTeacherUjianId == ujianId) {
                        allExams.value.firstOrNull { it.id != ujianId }?.id.orEmpty()
                    } else st.selectedTeacherUjianId
                    st.copy(
                        isBusy = false,
                        selectedTeacherUjianId = nextId,
                        snackbarMessage = "Paket / link soal berhasil dihapus.",
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, snackbarMessage = friendlyFirestoreMessage(err)) }
            }
        }
    }

    fun deleteFolderExams(folderName: String, examIds: List<String>) {
        if (!isAdminRoleActive()) {
            showMessage("Menghapus folder soal hanya tersedia untuk Admin.")
            return
        }
        if (examIds.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = if (isCloudTeacherActive()) {
                repository.deleteFolderExams(examIds)
            } else {
                localStore.deleteFolderExams(examIds)
            }
            res.onSuccess { count ->
                _uiState.update { st ->
                    val deletedSet = examIds.toSet()
                    val nextId = if (st.selectedTeacherUjianId in deletedSet) {
                        allExams.value.firstOrNull { it.id !in deletedSet }?.id.orEmpty()
                    } else st.selectedTeacherUjianId
                    st.copy(
                        isBusy = false,
                        selectedTeacherUjianId = nextId,
                        snackbarMessage = "Folder '$folderName' ($count paket) berhasil dihapus.",
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, snackbarMessage = friendlyFirestoreMessage(err)) }
            }
        }
    }

    fun selectParticipantForLogs(uid: String?) {
        _uiState.update { it.copy(selectedParticipantUidForLogs = uid) }
    }

    fun saveSingleQuestion(
        existingNo: Long?,
        teks: String,
        wacana: String,
        opsi: Map<String, String>,
        kunci: List<String>,
        onSuccess: () -> Unit,
    ) {
        if (!isAdminRoleActive()) {
            showMessage("Pembuatan & perubahan soal hanya tersedia di menu Admin.")
            return
        }
        val ujianId = selectedTeacherExam.value?.id ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = if (isCloudTeacherActive()) {
                repository.saveSingleQuestion(ujianId, existingNo, teks, wacana, opsi, kunci)
            } else {
                localStore.saveSingleQuestion(ujianId, existingNo, teks, wacana, opsi, kunci)
            }
            res.onSuccess {
                _uiState.update { it.copy(isBusy = false, snackbarMessage = "Soal disimpan.") }
                onSuccess()
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, snackbarMessage = err.message ?: friendlyFirestoreMessage(err)) }
            }
        }
    }

    fun uploadQuestionImage(dataUri: String, onImageTagReady: (String) -> Unit) {
        if (!isAdminRoleActive()) {
            showMessage("Unggah media soal hanya tersedia di menu Admin.")
            return
        }
        val ujianId = selectedTeacherExam.value?.id ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = if (isCloudTeacherActive()) {
                repository.uploadImageBase64(ujianId, dataUri)
            } else {
                localStore.uploadImageBase64(ujianId, dataUri)
            }
            res.onSuccess { id ->
                _uiState.update { it.copy(isBusy = false, snackbarMessage = "Gambar disisipkan: [gambar:$id]") }
                onImageTagReady("[gambar:$id]")
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, snackbarMessage = err.message ?: friendlyFirestoreMessage(err)) }
            }
        }
    }

    fun deleteQuestion(no: Long, docId: String) {
        if (!isAdminRoleActive()) {
            showMessage("Penghapusan butir soal hanya tersedia untuk Admin.")
            return
        }
        val ujianId = selectedTeacherExam.value?.id ?: return
        viewModelScope.launch {
            val res = if (isCloudTeacherActive()) {
                repository.deleteQuestion(ujianId, no, docId)
            } else {
                localStore.deleteQuestion(ujianId, no)
            }
            res.onSuccess { showMessage("Soal dihapus & status verifikasi kunci direset.") }
                .onFailure { showMessage(friendlyFirestoreMessage(it)) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopExamLoops()
    }

    private companion object {
        const val TAG = "CbtViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
