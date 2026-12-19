package com.example

import android.app.ActivityManager
import android.content.Context
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.CbtRepository
import com.example.data.DeviceSessionStore
import com.example.data.LocalCbtStore
import com.example.data.applyOverlayDefense
import com.example.data.clearSystemClipboard
import com.example.data.exitAppCleanly
import com.example.data.isAuthorizedCloudEmail
import com.example.data.setExamDndMode
import com.example.data.triggerStaffAlertChime
import com.example.ui.components.WhatsAppAdminMessageBanner
import com.example.ui.screens.LobbyScreen
import com.example.ui.screens.StudentExamScreen
import com.example.ui.screens.StudentInstructionsScreen
import com.example.ui.screens.SubjectPickerScreen
import com.example.ui.screens.TeacherAuthScreen
import com.example.ui.screens.TeacherConsoleScreen
import com.example.ui.screens.isRunningOnEmulator
import com.example.ui.theme.CbtTsamacoTheme
import com.example.ui.theme.isThemeDark
import com.example.ui.viewmodel.CbtViewModel
import com.example.ui.viewmodel.PortalMode
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainActivity : ComponentActivity() {
    private val windowFocusFlow = MutableStateFlow(true)
    internal var isExamLockActive: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        releaseLockTaskIfActive()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )
        setContent {
            CbtAppRoot(windowFocusFlow = windowFocusFlow.asStateFlow())
        }
    }

    override fun onResume() {
        super.onResume()
        if (isRunningOnEmulator() || !isExamLockActive) {
            releaseLockTaskIfActive()
        }
    }

    private fun releaseLockTaskIfActive() {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (am != null && am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE) {
            runCatching { stopLockTask() }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        windowFocusFlow.value = hasFocus
    }
}

@Composable
fun CbtAppRoot(windowFocusFlow: StateFlow<Boolean>) {
    val context = LocalContext.current

    val viewModel: CbtViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = if (FirebaseApp.getApps(app).isNotEmpty()) {
                    runCatching {
                        val databaseId = app.getString(R.string.firestore_database_id)
                        FirebaseFirestore.getInstance(databaseId)
                    }.getOrNull()
                } else {
                    null
                }
                CbtViewModel(
                    repository = CbtRepository(db),
                    localStore = LocalCbtStore(app),
                    sessionStore = DeviceSessionStore(app),
                )
            }
        },
    )

    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val isDark = isThemeDark(themeMode)

    val hostActivity = context as? ComponentActivity
    DisposableEffect(hostActivity, isDark) {
        val window = hostActivity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
        onDispose {}
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val activeExams by viewModel.activeExams.collectAsStateWithLifecycle()
    val allExams by viewModel.allExams.collectAsStateWithLifecycle()
    val selectedTeacherExam by viewModel.selectedTeacherExam.collectAsStateWithLifecycle()
    val questions by viewModel.teacherQuestions.collectAsStateWithLifecycle()
    val keysMap by viewModel.teacherKeys.collectAsStateWithLifecycle()
    val wacanaMap by viewModel.teacherWacana.collectAsStateWithLifecycle()
    val gambarMap by viewModel.teacherGambarMap.collectAsStateWithLifecycle()
    val monitorRows by viewModel.monitorRows.collectAsStateWithLifecycle()
    val rankingRows by viewModel.rankingRows.collectAsStateWithLifecycle()
    val madrasahRecapRows by viewModel.madrasahRecapRows.collectAsStateWithLifecycle()
    val itemAnalysisRows by viewModel.itemAnalysisRows.collectAsStateWithLifecycle()
    val pengawasRows by viewModel.pengawasRows.collectAsStateWithLifecycle()
    val pesanAuditLogs by viewModel.pesanAuditLogs.collectAsStateWithLifecycle()
    val allExamKeysForAdmin by viewModel.allExamKeysForAdmin.collectAsStateWithLifecycle()
    val participantViolationLogsMap by viewModel.participantViolationLogsMap.collectAsStateWithLifecycle()
    val selectedViolations by viewModel.selectedParticipantViolations.collectAsStateWithLifecycle()
    val effectiveTeacherRole by viewModel.effectiveTeacherRole.collectAsStateWithLifecycle()
    val cloudHubStatus by viewModel.cloudHubStatus.collectAsStateWithLifecycle()
    val cloudReadinessCheck by viewModel.cloudReadinessCheck.collectAsStateWithLifecycle()
    val activeCloudExamsCount by viewModel.activeCloudExamsCount.collectAsStateWithLifecycle()
    val isEffectiveStaffCloud by viewModel.isEffectiveStaffCloud.collectAsStateWithLifecycle()

    val signedInEmail = currentUser?.email
    val isCloudAdmin = currentUser != null && isAuthorizedCloudEmail(signedInEmail)
    val isCloudExamsActive by viewModel.isCloudExamsActive.collectAsStateWithLifecycle()
    val isTeacherUnlocked = uiState.isTeacherCodeUnlocked &&
        effectiveTeacherRole != com.example.data.TeacherRole.NONE

    val shouldLockStudentDevice =
        uiState.portalMode == PortalMode.SUBJECT_PICKER ||
            uiState.portalMode == PortalMode.STUDENT_INSTRUCTIONS ||
            (uiState.portalMode == PortalMode.STUDENT_EXAM &&
                uiState.examSession?.finished != true &&
                uiState.examSession?.antiCurang == true)

    val keepScreenAwake =
        uiState.portalMode == PortalMode.SUBJECT_PICKER ||
            uiState.portalMode == PortalMode.STUDENT_INSTRUCTIONS ||
            (uiState.portalMode == PortalMode.STUDENT_EXAM &&
                uiState.examSession?.finished != true) ||
            (uiState.portalMode == PortalMode.TEACHER_CONSOLE &&
                isTeacherUnlocked &&
                (effectiveTeacherRole == com.example.data.TeacherRole.ADMIN ||
                    effectiveTeacherRole == com.example.data.TeacherRole.PENGAWAS))

    val isEmulator = isRunningOnEmulator()

    DisposableEffect(hostActivity, keepScreenAwake) {
        val window = hostActivity?.window
        if (window != null && keepScreenAwake) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (window != null && keepScreenAwake) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    LaunchedEffect(uiState.forceExitAppNonce) {
        if (uiState.forceExitAppNonce > 0) {
            exitAppCleanly(hostActivity)
        }
    }

    LaunchedEffect(uiState.studentAdminMessageNonce) {
        val msg = uiState.activeStudentAdminMessage
        if (uiState.studentAdminMessageNonce > 0 && msg != null) {
            triggerStaffAlertChime(context)
        }
    }

    LaunchedEffect(uiState.pengawasAdminMessageNonce) {
        val msg = uiState.activePengawasAdminMessage
        if (effectiveTeacherRole == com.example.data.TeacherRole.PENGAWAS &&
            uiState.pengawasAdminMessageNonce > 0 &&
            msg != null
        ) {
            triggerStaffAlertChime(context)
        }
    }

    // Restore system bars immediately whenever leaving an active locked exam.
    // On physical devices, wait until Screen Pinning is actually confirmed before hiding system bars
    // so Android's "App is pinned / Got it" dialog never gets stuck or loses touch input.
    // On emulators / streaming previews, skip startLockTask() to prevent SystemUI overlay lockups.
    DisposableEffect(hostActivity, shouldLockStudentDevice) {
        val window = hostActivity?.window
        applyOverlayDefense(hostActivity, shouldLockStudentDevice)
        if (shouldLockStudentDevice) {
            clearSystemClipboard(context)
            setExamDndMode(context, true)
        } else {
            setExamDndMode(context, false)
        }
        if (hostActivity != null && window != null && !shouldLockStudentDevice) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (shouldLockStudentDevice) {
                applyOverlayDefense(hostActivity, false)
                setExamDndMode(context, false)
            }
        }
    }

    LaunchedEffect(hostActivity, shouldLockStudentDevice, isEmulator) {
        if (hostActivity == null) return@LaunchedEffect
        (hostActivity as? MainActivity)?.isExamLockActive = shouldLockStudentDevice && !isEmulator
        val am = hostActivity.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (shouldLockStudentDevice) {
            if (isEmulator) {
                if (am != null && am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE) {
                    runCatching { hostActivity.stopLockTask() }
                }
                return@LaunchedEffect
            }
            delay(500L)
            if (!hostActivity.isFinishing && !hostActivity.isDestroyed &&
                am != null && am.lockTaskModeState == ActivityManager.LOCK_TASK_MODE_NONE
            ) {
                runCatching { hostActivity.startLockTask() }
            }
            // Only hide system bars AFTER the user confirms "Got it" and LockTask is active,
            // so the system Pin dialog remains interactive and dismissible.
            var waitedMs = 0L
            while (waitedMs < 15_000L && !hostActivity.isFinishing && !hostActivity.isDestroyed) {
                val pinned = am != null && am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
                if (pinned) {
                    val controller = WindowCompat.getInsetsController(
                        hostActivity.window,
                        hostActivity.window.decorView,
                    )
                    controller.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                    break
                }
                delay(400L)
                waitedMs += 400L
            }
        } else {
            if (am != null && am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE) {
                runCatching { hostActivity.stopLockTask() }
            }
        }
    }

    CbtTsamacoTheme(themeMode = themeMode) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (uiState.portalMode) {
            PortalMode.LOBBY -> {
                LobbyScreen(
                    uiState = uiState,
                    signedInEmail = signedInEmail,
                    cloudHubStatus = cloudHubStatus,
                    isCloudSdkAvailable = viewModel.isCloudSdkAvailable,
                    activeCloudExamsCount = activeCloudExamsCount,
                    cloudReadinessCheck = cloudReadinessCheck,
                    isDarkTheme = isDark,
                    onToggleTheme = { viewModel.toggleDayNight(isDark) },
                    onUpdateStudentLoginForm = viewModel::updateStudentLoginForm,
                    onUpdateStudentLinkMapel = viewModel::updateStudentLinkMapel,
                    onEnterStudentPortal = viewModel::enterStudentPortal,
                    onOpenTeacherEntryForLevel = viewModel::openTeacherEntry,
                    onOpenExamFromQr = viewModel::openExamFromDecodedQr,
                    onSetOfflineMode = viewModel::setOfflineModePreferred,
                    onCheckCloudSync = viewModel::checkCloudSyncNow,
                    onVerifyEntryPassword = viewModel::verifyAppEntryPassword,
                    onVerifyExitPassword = { pin -> viewModel.verifyEmergencyPinCode(pin) },
                    onDismissMessage = viewModel::clearSnackbar,
                    onDismissDeviceLocked = viewModel::dismissDeviceLockedDialog,
                )
            }

            PortalMode.SUBJECT_PICKER -> {
                val identity = uiState.studentIdentity
                if (identity == null) {
                    LaunchedEffect(Unit) {
                        viewModel.signOutStudentToLobby()
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    SubjectPickerScreen(
                        uiState = uiState,
                        identity = identity,
                        activeExams = activeExams,
                        isCloudExamsActive = isCloudExamsActive,
                        isDarkTheme = isDark,
                        onToggleTheme = { viewModel.toggleDayNight(isDark) },
                        onSelectExam = viewModel::selectSubjectExam,
                        onUpdateStudentLinkUrl = viewModel::updateStudentLinkUrl,
                        onUpdateStudentLinkMapel = viewModel::updateStudentLinkMapel,
                        onOpenPastedLinkExam = { url -> viewModel.openStudentPastedLinkExam(url) },
                        onLogoutToLobby = viewModel::signOutStudentToLobby,
                        onDismissMessage = viewModel::clearSnackbar,
                        onDismissDeviceLocked = viewModel::dismissDeviceLockedDialog,
                    )
                }
            }

            PortalMode.STUDENT_INSTRUCTIONS -> {
                val identity = uiState.studentIdentity
                val selectedExam = uiState.selectedExam
                if (identity == null || selectedExam == null) {
                    LaunchedEffect(Unit) {
                        viewModel.backToSubjectPicker()
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    StudentInstructionsScreen(
                        uiState = uiState,
                        identity = identity,
                        ujian = selectedExam,
                        isDarkTheme = isDark,
                        onToggleTheme = { viewModel.toggleDayNight(isDark) },
                        onStartExam = viewModel::startSelectedExam,
                        onBack = viewModel::backToSubjectPicker,
                        onDismissMessage = viewModel::clearSnackbar,
                        onDismissDeviceLocked = viewModel::dismissDeviceLockedDialog,
                    )
                }
            }

            PortalMode.STUDENT_EXAM -> {
                if (uiState.examSession == null) {
                    LaunchedEffect(Unit) {
                        viewModel.backToSubjectPicker()
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    StudentExamScreen(
                        uiState = uiState,
                        windowFocusFlow = windowFocusFlow,
                        isDarkTheme = isDark,
                        onToggleTheme = { viewModel.toggleDayNight(isDark) },
                        onSelectOption = viewModel::selectOption,
                        onToggleRagu = viewModel::toggleRagu,
                        onGoToQuestion = viewModel::goToQuestion,
                        onNextQuestion = viewModel::nextQuestion,
                        onPrevQuestion = viewModel::prevQuestion,
                        onSubmitExam = { viewModel.submitExam() },
                        onRecordViolation = viewModel::recordLifecycleViolation,
                        onEmergencyLogout = viewModel::verifyAndEmergencyLogout,
                        onRefreshResult = viewModel::refreshStudentResult,
                        onBackToSubjectPicker = viewModel::backToSubjectPicker,
                        onResetToLogin = viewModel::resetSessionAndReturnToLogin,
                        onClearPendingAutoExit = viewModel::clearPendingAutoExit,
                        onDismissWarning = viewModel::dismissWarningDialog,
                        onDismissSnackbar = viewModel::clearSnackbar,
                    )
                }
            }

            PortalMode.TEACHER_AUTH -> {
                TeacherAuthScreen(
                    uiState = uiState,
                    signedInEmail = signedInEmail,
                    cloudHubStatus = cloudHubStatus,
                    isDarkTheme = isDark,
                    onToggleTheme = { viewModel.toggleDayNight(isDark) },
                    onSelectSupervisedMapel = viewModel::updateSupervisedMapel,
                    onPreValidateTeacherCode = viewModel::preValidateTeacherCode,
                    onSubmitTeacherCode = viewModel::verifyTeacherCode,
                    onPreValidatePembimbingCode = viewModel::preValidatePembimbingCode,
                    onSubmitPembimbingCode = viewModel::verifyPembimbingCode,
                    onPreValidateAdminCredentials = viewModel::preValidateAdminCredentials,
                    onSubmitAdminCredentials = viewModel::verifyAdminCredentials,
                    onAuthorizedTeacherSignedIn = viewModel::onTeacherGoogleAuthSuccess,
                    onBeforeCloudSignOut = viewModel::markCloudHubDisconnectedBeforeSignOut,
                    onBackToStudentLobby = viewModel::returnToLobby,
                )
            }

            PortalMode.TEACHER_CONSOLE -> {
                if (!isTeacherUnlocked) {
                    TeacherAuthScreen(
                        uiState = uiState,
                        signedInEmail = signedInEmail,
                        cloudHubStatus = cloudHubStatus,
                        isDarkTheme = isDark,
                        onToggleTheme = { viewModel.toggleDayNight(isDark) },
                        onSelectSupervisedMapel = viewModel::updateSupervisedMapel,
                        onPreValidateTeacherCode = viewModel::preValidateTeacherCode,
                        onSubmitTeacherCode = viewModel::verifyTeacherCode,
                        onPreValidatePembimbingCode = viewModel::preValidatePembimbingCode,
                        onSubmitPembimbingCode = viewModel::verifyPembimbingCode,
                        onPreValidateAdminCredentials = viewModel::preValidateAdminCredentials,
                        onSubmitAdminCredentials = viewModel::verifyAdminCredentials,
                        onAuthorizedTeacherSignedIn = viewModel::onTeacherGoogleAuthSuccess,
                        onBeforeCloudSignOut = viewModel::markCloudHubDisconnectedBeforeSignOut,
                        onBackToStudentLobby = viewModel::returnToLobby,
                    )
                } else {
                    key(currentUser?.uid ?: "kode_pengawas_local") {
                        TeacherConsoleScreen(
                            uiState = uiState,
                            teacherRole = effectiveTeacherRole,
                            isCloudConnected = isEffectiveStaffCloud,
                            signedInEmail = signedInEmail,
                            cloudHubStatus = cloudHubStatus,
                            allExams = allExams,
                            selectedExam = selectedTeacherExam,
                            questions = questions,
                            keysMap = keysMap,
                            wacanaMap = wacanaMap,
                            gambarMap = gambarMap,
                            monitorRows = monitorRows,
                            rankingRows = rankingRows,
                            madrasahRecapRows = madrasahRecapRows,
                            itemAnalysisRows = itemAnalysisRows,
                            pengawasRows = pengawasRows,
                            pesanAuditLogs = pesanAuditLogs,
                            allExamKeysForAdmin = allExamKeysForAdmin,
                            participantViolationLogsMap = participantViolationLogsMap,
                            selectedViolations = selectedViolations,
                            isDarkTheme = isDark,
                            onToggleTheme = { viewModel.toggleDayNight(isDark) },
                            onConnectCloudAdmin = viewModel::openTeacherCloudAuth,
                            onSignOutTeacher = {
                                viewModel.lockAndExitTeacherToLobby()
                            },
                            onAutoLogoutOnMinimize = {
                                viewModel.lockAndExitTeacherToLobby(
                                    reason = "Sesi staf otomatis keluar karena aplikasi diminimalisasi.",
                                    statusAction = "Keluar otomatis (minimalize)",
                                )
                            },
                            onSelectExam = viewModel::selectTeacherExam,
                            onUpdatePembimbingMadrasahFilter = viewModel::updatePembimbingMadrasahFilter,
                            onPrepareTwelveMapel = viewModel::prepareTwelveMapel,
                            onLoadSeedKeNuAn = { viewModel.loadSeedKeNuAn(context) },
                            onImportFileForPreview = { uri, fileName ->
                                viewModel.importFileForPreview(context, uri, fileName)
                            },
                            onUpdatePreviewKey = viewModel::updatePreviewQuestionKey,
                            onCommitImportPreview = viewModel::commitImportPreview,
                            onDismissImportPreview = viewModel::dismissImportPreview,
                            onCreateCustomExam = viewModel::createCustomFormExam,
                            onImportFromFormUrl = viewModel::importFromGoogleFormUrl,
                            onAttachFormLink = viewModel::attachExamFormLink,
                            onSyncLocalToCloud = viewModel::syncLocalExamsToCloud,
                            onVerifyKeys = viewModel::verifyExamKeys,
                            onSaveUjianConfig = viewModel::saveUjianConfig,
                            onToggleExamActive = viewModel::setExamActive,
                            onRekapNow = viewModel::rekapUjianNow,
                            onAddExtraTime = viewModel::addExtraTime,
                            onReleaseDeviceLock = viewModel::releaseDeviceLock,
                            onForceSubmitParticipant = viewModel::forceSubmitParticipant,
                            onResetParticipant = viewModel::resetParticipant,
                            onDeleteParticipant = viewModel::deleteParticipant,
                            onSendMessageToParticipant = viewModel::sendMessageToParticipant,
                            onBroadcastMessage = viewModel::sendMessageToAllParticipants,
                            onSendMessageToPengawas = viewModel::sendMessageToPengawas,
                            onSendMessageToPengawasExam = viewModel::sendMessageToPengawasExam,
                            onDeletePengawasLog = viewModel::deletePengawasLog,
                            onDeletePesanAuditLog = viewModel::deletePesanAuditLog,
                            onDismissPengawasMessage = viewModel::dismissPengawasAdminMessage,
                            onToggleLockParticipant = viewModel::setParticipantAdminLocked,
                            onForceExitParticipant = viewModel::triggerParticipantForceExit,
                            onDeleteExam = viewModel::deleteExam,
                            onDeleteFolderExams = viewModel::deleteFolderExams,
                            onDismissStaffAlert = viewModel::dismissStaffViolationAlert,
                            onSelectParticipantForLogs = viewModel::selectParticipantForLogs,
                            onSaveSingleQuestion = viewModel::saveSingleQuestion,
                            onUploadQuestionImage = viewModel::uploadQuestionImage,
                            onDeleteQuestion = viewModel::deleteQuestion,
                            onUpdateAppSecuritySettings = viewModel::updateAppSecuritySettings,
                            onDismissMessage = viewModel::clearSnackbar,
                        )
                    }
                }
            }
            }

            // WhatsApp-style incoming Admin message banner for participants
            val activeAdminMsg = uiState.activeStudentAdminMessage
            val showStudentMsgBanner = activeAdminMsg != null && (
                uiState.portalMode == PortalMode.STUDENT_EXAM ||
                    uiState.portalMode == PortalMode.STUDENT_INSTRUCTIONS
                )
            AnimatedVisibility(
                visible = showStudentMsgBanner,
                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(20f)
                    .safeDrawingPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .fillMaxWidth(),
            ) {
                if (activeAdminMsg != null) {
                    WhatsAppAdminMessageBanner(
                        message = activeAdminMsg,
                        onDismiss = viewModel::dismissStudentAdminMessage,
                    )
                }
            }

            // WhatsApp-style incoming Admin message banner for Pengawas (identical overlay level to Peserta)
            val activePengawasMsg = uiState.activePengawasAdminMessage
            val showPengawasMsgBanner = activePengawasMsg != null &&
                uiState.portalMode == PortalMode.TEACHER_CONSOLE &&
                effectiveTeacherRole == com.example.data.TeacherRole.PENGAWAS
            AnimatedVisibility(
                visible = showPengawasMsgBanner,
                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(21f)
                    .safeDrawingPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .fillMaxWidth(),
            ) {
                if (activePengawasMsg != null) {
                    WhatsAppAdminMessageBanner(
                        message = activePengawasMsg,
                        onDismiss = viewModel::dismissPengawasAdminMessage,
                    )
                }
            }
        }
    }
}
