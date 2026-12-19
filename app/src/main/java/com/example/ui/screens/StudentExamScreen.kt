package com.example.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CertificatePayload
import com.example.data.CertificatePrinter
import com.example.data.ExamSessionData
import com.example.data.RenderedQuestion
import com.example.data.clearSystemClipboard
import com.example.data.detectSplitOrFloatingWindow
import com.example.data.exitAppCleanly
import com.example.data.playViolationAlert
import com.example.data.rememberAudioPeripheralStatus
import com.example.data.rememberBatteryStatus
import com.example.data.rememberLiveClockState
import com.example.ui.components.AdminLockPadlockOverlay
import com.example.ui.components.DayNightToggleButton
import com.example.ui.components.LockedGoogleFormWebView
import com.example.ui.components.MaxViolationAutoExitDialog
import com.example.ui.components.RichExamContent
import com.example.ui.components.SecurityPasscodeDialog
import com.example.ui.theme.IbmPlexMonoFamily
import com.example.ui.viewmodel.CbtUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentExamScreen(
    uiState: CbtUiState,
    windowFocusFlow: StateFlow<Boolean>,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onSelectOption: (questionNo: Long, optionKey: String, isMulti: Boolean) -> Unit,
    onToggleRagu: (questionNo: Long) -> Unit,
    onGoToQuestion: (Int) -> Unit,
    onNextQuestion: () -> Unit,
    onPrevQuestion: () -> Unit,
    onSubmitExam: () -> Unit,
    onRecordViolation: (jenis: String, awaySeconds: Int) -> Unit,
    onEmergencyLogout: (pinInput: String, closeAppAfter: Boolean, onCloseApp: () -> Unit, onError: (String) -> Unit) -> Unit,
    onRefreshResult: () -> Unit,
    onBackToSubjectPicker: () -> Unit,
    onResetToLogin: (String?) -> Unit = {},
    onClearPendingAutoExit: () -> Unit = {},
    onDismissWarning: () -> Unit,
    onDismissSnackbar: () -> Unit,
) {
    val session = uiState.examSession ?: return
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val focusRequester = remember { FocusRequester() }

    var showNavSheet by remember { mutableStateOf(false) }
    var showFinishConfirm by remember { mutableStateOf(false) }
    var showEmergencyDialog by remember { mutableStateOf(false) }
    var pinCodeInput by remember { mutableStateOf("") }
    var emergencyError by remember { mutableStateOf<String?>(null) }
    var backgroundElapsedAt by remember { mutableLongStateOf(0L) }
    var pausedElapsedAt by remember { mutableLongStateOf(0L) }
    var reportedCurrentLeave by remember { mutableStateOf(false) }
    var lastSplitReportAt by remember { mutableLongStateOf(0L) }
    var lastViolationFiredAtMs by remember { mutableLongStateOf(0L) }
    var isScreenBlurred by remember { mutableStateOf(false) }
    var formReloadNonce by remember { mutableIntStateOf(0) }
    var formSubmittedInWebView by remember(session.ujianId, session.formUrl) { mutableStateOf(false) }
    var blockedNavMessage by remember { mutableStateOf<String?>(null) }
    val isGoogleFormExam = session.isWebViewFormMode || (session.formUrl.isNotBlank() && session.questions.isEmpty())
    val activity = remember(context) { context.findActivity() }
    val isWindowFocused by windowFocusFlow.collectAsStateWithLifecycle()
    var staffMsgGraceUntilElapsedMs by remember { mutableLongStateOf(0L) }
    var wasStaffMsgOpen by remember { mutableStateOf(false) }
    var isStaffMsgPostDismissGrace by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.activeStudentAdminMessage) {
        if (uiState.activeStudentAdminMessage != null) {
            wasStaffMsgOpen = true
            isStaffMsgPostDismissGrace = true
            isScreenBlurred = false
        } else if (wasStaffMsgOpen) {
            wasStaffMsgOpen = false
            staffMsgGraceUntilElapsedMs = SystemClock.elapsedRealtime() + 1_500L
            isStaffMsgPostDismissGrace = true
            delay(1_500L)
            if (uiState.activeStudentAdminMessage == null && SystemClock.elapsedRealtime() >= staffMsgGraceUntilElapsedMs) {
                isStaffMsgPostDismissGrace = false
            }
        }
    }
    val hasInAppDialog = showNavSheet ||
        showFinishConfirm ||
        showEmergencyDialog ||
        uiState.warningDialogMessage != null ||
        uiState.activeStudentAdminMessage != null ||
        isStaffMsgPostDismissGrace ||
        session.adminLocked
    val latestHasInAppDialog by rememberUpdatedState(hasInAppDialog)
    val latestWarningMessage by rememberUpdatedState(uiState.warningDialogMessage)
    val latestAdminLocked by rememberUpdatedState(session.adminLocked)
    val battery by rememberBatteryStatus()
    val audioStatus by rememberAudioPeripheralStatus()
    val clockAndGreeting by rememberLiveClockState()
    val liveClockText = clockAndGreeting.first
    var pendingResetOnReturn by remember { mutableStateOf(false) }
    var lastAudioAlertAtMs by remember { mutableLongStateOf(0L) }

    val fireViolation: (String, Int) -> Unit = remember(onRecordViolation) {
        { jenis, awaySec ->
            val now = SystemClock.elapsedRealtime()
            if (now - lastViolationFiredAtMs >= 6_000L) {
                lastViolationFiredAtMs = now
                onRecordViolation(jenis, awaySec)
            }
        }
    }

    BackHandler(enabled = !session.finished) {
        // Back button disabled during active exam; use Nomor Soal or Keluar Darurat button
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onDismissSnackbar()
        }
    }

    LaunchedEffect(blockedNavMessage) {
        val msg = blockedNavMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            blockedNavMessage = null
        }
    }

    LaunchedEffect(uiState.violationAlertNonce) {
        if (uiState.violationAlertNonce > 0) {
            playViolationAlert(context)
        }
    }

    val examEnteredAtElapsedMs = remember(session.ujianId, session.uid) { SystemClock.elapsedRealtime() }
    var isEmergencySubmitting by remember { mutableStateOf(false) }

    val isInPinConfirmationGrace: () -> Boolean = remember(context, examEnteredAtElapsedMs) {
        {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val isUnpinned = am == null || am.lockTaskModeState == ActivityManager.LOCK_TASK_MODE_NONE
            val elapsedSinceEntryMs = SystemClock.elapsedRealtime() - examEnteredAtElapsedMs
            isUnpinned && elapsedSinceEntryMs < 8_000L
        }
    }

    // Detect pulling down Notification Shade / Quick Settings Toggle / external overlays
    // Allow an initial grace window after entering the exam so Android's Screen Pinning dialog
    // never causes a false blur or false violation alarm, and exempt official Admin/Pengawas
    // in-app message banners/dialogs so reading messages is never flagged as a violation.
    LaunchedEffect(isWindowFocused, hasInAppDialog, session.finished, session.antiCurang) {
        if (session.finished || !session.antiCurang) {
            isScreenBlurred = false
            return@LaunchedEffect
        }
        if (activity?.isChangingConfigurations == true || activity?.isFinishing == true) {
            return@LaunchedEffect
        }
        if (!isWindowFocused && !hasInAppDialog) {
            if (isInPinConfirmationGrace()) {
                val elapsedSinceEntryMs = SystemClock.elapsedRealtime() - examEnteredAtElapsedMs
                val remainingGraceMs = (8_000L - elapsedSinceEntryMs).coerceAtLeast(300L)
                delay(remainingGraceMs)
                val inStaffMsgGraceNow = SystemClock.elapsedRealtime() < staffMsgGraceUntilElapsedMs
                if (!windowFocusFlow.value && !latestHasInAppDialog && !inStaffMsgGraceNow && !session.finished && session.antiCurang && !reportedCurrentLeave) {
                    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                    val stillPinned = am != null && am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
                    if (stillPinned) {
                        isScreenBlurred = true
                        reportedCurrentLeave = true
                        fireViolation("Membuka panel notifikasi / toggle / jendela lain", 1)
                    } else {
                        isScreenBlurred = false
                    }
                }
            } else {
                val remainingStaffGrace = staffMsgGraceUntilElapsedMs - SystemClock.elapsedRealtime()
                if (remainingStaffGrace > 0L) {
                    delay(remainingStaffGrace)
                }
                if (!windowFocusFlow.value && !latestHasInAppDialog && SystemClock.elapsedRealtime() >= staffMsgGraceUntilElapsedMs) {
                    isScreenBlurred = true
                    delay(1_000L)
                    if (!windowFocusFlow.value && !latestHasInAppDialog && SystemClock.elapsedRealtime() >= staffMsgGraceUntilElapsedMs && !session.finished && session.antiCurang && !reportedCurrentLeave) {
                        reportedCurrentLeave = true
                        fireViolation("Membuka panel notifikasi / toggle / jendela lain", 1)
                    }
                } else {
                    isScreenBlurred = false
                }
            }
        } else if ((isWindowFocused || hasInAppDialog) && uiState.warningDialogMessage == null && !session.adminLocked && backgroundElapsedAt == 0L) {
            isScreenBlurred = false
            // Do not unlock the episode while a just-fired violation may still be in-flight to Firestore
            if (isWindowFocused && SystemClock.elapsedRealtime() - lastViolationFiredAtMs >= 5_500L) {
                reportedCurrentLeave = false
            }
        }
    }

    // Detect wired headset or Bluetooth audio during active exam (#29, #30)
    LaunchedEffect(audioStatus.wiredHeadsetConnected, audioStatus.bluetoothAudioConnected, session.finished, session.antiCurang) {
        if (!session.finished && session.antiCurang && audioStatus.hasAnyHeadsetOrBtAudio) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastAudioAlertAtMs >= 12_000L) {
                lastAudioAlertAtMs = now
                val detail = when {
                    audioStatus.wiredHeadsetConnected && audioStatus.bluetoothAudioConnected ->
                        "Terdeteksi headset kabel & Bluetooth terhubung"
                    audioStatus.bluetoothAudioConnected ->
                        "Terdeteksi headset Bluetooth terhubung"
                    else ->
                        "Terdeteksi headset kabel terhubung"
                }
                fireViolation(detail, 1)
            }
        }
    }

    // Clear clipboard immediately upon entering active exam (#28)
    LaunchedEffect(session.ujianId, session.uid, session.finished) {
        if (!session.finished && session.antiCurang) {
            clearSystemClipboard(context)
        }
    }

    // Block screenshots & screen recordings on physical devices while active anti-cheat exam is running
    // Skip FLAG_SECURE on Android Emulators / Streaming previews so SurfaceFlinger does not black out the display
    val isEmulator = remember { isRunningOnEmulator() }

    // Continuously detect pre-opened Split-Screen or OEM floating/pop-up windows
    LaunchedEffect(activity, session.finished, session.antiCurang, isEmulator) {
        if (session.finished || !session.antiCurang || isEmulator) return@LaunchedEffect
        while (true) {
            val splitReason = detectSplitOrFloatingWindow(activity)
            if (splitReason != null && !isInPinConfirmationGrace() && !latestHasInAppDialog) {
                // Confirm it persists briefly (avoids single-frame resize / keyboard-close animation false positives)
                delay(700L)
                val confirmedReason = detectSplitOrFloatingWindow(activity)
                if (confirmedReason != null && !isInPinConfirmationGrace() && !latestHasInAppDialog && !session.finished) {
                    isScreenBlurred = true
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastSplitReportAt >= 15_000L) {
                        lastSplitReportAt = now
                        fireViolation("Menggunakan $confirmedReason", 1)
                    }
                }
            }
            delay(1_500L)
        }
    }
    DisposableEffect(activity, session.finished, session.antiCurang, isEmulator) {
        val window = activity?.window
        val shouldSecure = !session.finished && session.antiCurang && !isEmulator
        if (window != null && shouldSecure) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (window != null && shouldSecure) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    // Detect screenshot attempts on Android 14+ as defense-in-depth
    DisposableEffect(activity, session.finished, session.antiCurang) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            activity != null &&
            !session.finished &&
            session.antiCurang
        ) {
            @SuppressLint("MissingPermission")
            val callback = Activity.ScreenCaptureCallback {
                isScreenBlurred = true
                fireViolation("Mencoba mengambil screenshot layar", 1)
            }
            runCatching {
                activity.registerScreenCaptureCallback(activity.mainExecutor, callback)
            }
            onDispose {
                runCatching {
                    activity.unregisterScreenCaptureCallback(callback)
                }
            }
        } else {
            onDispose {}
        }
    }

    // Lifecycle anti-cheat tracking: blur immediately on screen switch & blast alert + notification,
    // except during the initial Screen Pinning confirmation prompt so accepting Pin never triggers a false alarm.
    DisposableEffect(lifecycleOwner, activity, session.finished, session.antiCurang) {
        val observer = LifecycleEventObserver { _, event ->
            if (session.finished || !session.antiCurang) return@LifecycleEventObserver
            if (activity?.isChangingConfigurations == true || activity?.isFinishing == true) {
                return@LifecycleEventObserver
            }
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    clearSystemClipboard(context)
                    if (!isInPinConfirmationGrace()) {
                        isScreenBlurred = true
                        if (backgroundElapsedAt == 0L) {
                            pausedElapsedAt = SystemClock.elapsedRealtime()
                        }
                    }
                    val pauseSplit = if (!isEmulator) detectSplitOrFloatingWindow(activity) else null
                    if (pauseSplit != null && !isInPinConfirmationGrace()) {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastSplitReportAt >= 6_000L) {
                            lastSplitReportAt = now
                            fireViolation("Menggunakan $pauseSplit", 1)
                        }
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    // Android 10 (API 29) can send ON_STOP when showing the Screen Pinning confirmation dialog.
                    // Guard ON_STOP with isInPinConfirmationGrace() so accepting Pin never triggers a false violation.
                    if (!isInPinConfirmationGrace()) {
                        isScreenBlurred = true
                        backgroundElapsedAt = SystemClock.elapsedRealtime()
                        pausedElapsedAt = 0L
                        if (!reportedCurrentLeave) {
                            reportedCurrentLeave = true
                            fireViolation("Meninggalkan layar ujian", 1)
                        }
                        if (uiState.resetOnExitEnabled && !isEmulator) {
                            pendingResetOnReturn = true
                        }
                    }
                }
                Lifecycle.Event.ON_START -> {
                    backgroundElapsedAt = 0L
                    pausedElapsedAt = 0L
                    if (pendingResetOnReturn && !session.finished && session.antiCurang) {
                        pendingResetOnReturn = false
                        onResetToLogin("Sesi di-reset otomatis karena terdeteksi keluar dari aplikasi ujian. Silakan login kembali.")
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    clearSystemClipboard(context)
                    if (pausedElapsedAt > 0L) {
                        val awaySec = ((SystemClock.elapsedRealtime() - pausedElapsedAt) / 1000L).toInt()
                        pausedElapsedAt = 0L
                        if (awaySec >= 2 && !isInPinConfirmationGrace() && !reportedCurrentLeave) {
                            isScreenBlurred = true
                            reportedCurrentLeave = true
                            fireViolation("Membuka jendela lain / berpindah fokus", awaySec)
                        } else if (latestWarningMessage == null) {
                            isScreenBlurred = false
                        }
                    } else if (latestWarningMessage == null && (windowFocusFlow.value || isInPinConfirmationGrace())) {
                        isScreenBlurred = false
                    }
                    // Reset episode lock only once the student is safely back in focus with no dialog pending
                    if (windowFocusFlow.value && latestWarningMessage == null && !latestAdminLocked) {
                        reportedCurrentLeave = false
                    }
                    val resumeSplit = if (!isEmulator) detectSplitOrFloatingWindow(activity) else null
                    if (resumeSplit != null && !isInPinConfirmationGrace() && !latestHasInAppDialog) {
                        isScreenBlurred = true
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastSplitReportAt >= 15_000L) {
                            lastSplitReportAt = now
                            fireViolation("Menggunakan $resumeSplit", 1)
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (uiState.warningDialogMessage != null) {
        AlertDialog(
            onDismissRequest = {
                isScreenBlurred = false
                onDismissWarning()
            },
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Peringatan Pengawasan") },
            text = { Text(uiState.warningDialogMessage) },
            confirmButton = {
                Button(
                    onClick = {
                        isScreenBlurred = false
                        onDismissWarning()
                    },
                ) {
                    Text("Kembali ke Ujian")
                }
            },
        )
    }

    if (showFinishConfirm) {
        val answeredCount = session.questions.count { q -> !uiState.jawaban[q.no.toString()].isNullOrBlank() }
        val remainingUnanswered = session.questions.size - answeredCount
        AlertDialog(
            onDismissRequest = { showFinishConfirm = false },
            title = { Text(if (isGoogleFormExam) "Akhiri Ujian Google Form?" else "Selesaikan Ujian?") },
            text = {
                Text(
                    when {
                        isGoogleFormExam && formSubmittedInWebView ->
                            "Formulir Google Form Anda terdeteksi telah terkirim. Akhiri sesi ujian terkunci sekarang?"
                        isGoogleFormExam ->
                            "Pastikan Anda sudah menekan tombol Kirim / Submit pada Google Form di atas sebelum mengakhiri ujian. Lanjutkan selesaikan sesi?"
                        remainingUnanswered > 0 ->
                            "Anda masih memiliki $remainingUnanswered soal yang belum terjawab. Setelah dikirim, jawaban tidak dapat diubah lagi."
                        else ->
                            "Seluruh ${session.questions.size} soal telah dijawab. Kirim hasil ujian sekarang?"
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFinishConfirm = false
                        onSubmitExam()
                    },
                    modifier = Modifier.testTag("confirm_finish_exam_button"),
                ) {
                    Text(if (isGoogleFormExam) "Ya, Akhiri Sesi" else "Ya, Kirim Ujian")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFinishConfirm = false }) {
                    Text("Periksa Lagi")
                }
            },
        )
    }

    // Zero-TextField Custom 0-9 Keypad Dialog for Emergency Logout / Close App
    if (showEmergencyDialog) {
        SecurityPasscodeDialog(
            title = "Keluar Darurat",
            badgeText = "${session.darurat}/2",
            subtitle = "Masukkan kode darurat dari Pengawas untuk keluar sesi atau menutup aplikasi saat error.",
            codeValue = pinCodeInput,
            onCodeChange = { next ->
                if (!isEmergencySubmitting) {
                    pinCodeInput = next.filter { it.isDigit() }.take(12)
                    emergencyError = null
                }
            },
            errorText = emergencyError,
            isSubmitting = isEmergencySubmitting,
            allowTextInput = false,
            secondaryActionLabel = "Keluar Sesi",
            secondaryButtonTestTag = "confirm_emergency_logout_button",
            onSecondaryAction = {
                if (isEmergencySubmitting) return@SecurityPasscodeDialog
                if (pinCodeInput.isEmpty()) {
                    emergencyError = "Masukkan kode darurat dari Pengawas."
                } else {
                    isEmergencySubmitting = true
                    onEmergencyLogout(pinCodeInput, false, {}) { err ->
                        isEmergencySubmitting = false
                        emergencyError = err
                    }
                }
            },
            primaryActionLabel = "Tutup App",
            primaryButtonTestTag = "confirm_emergency_close_app_button",
            onPrimaryAction = {
                if (isEmergencySubmitting) return@SecurityPasscodeDialog
                if (pinCodeInput.isEmpty()) {
                    emergencyError = "Masukkan kode darurat untuk menutup aplikasi."
                } else {
                    isEmergencySubmitting = true
                    onEmergencyLogout(
                        pinCodeInput,
                        true,
                        {
                            isEmergencySubmitting = false
                            showEmergencyDialog = false
                            pinCodeInput = ""
                            val act = context.findActivity()
                            exitAppCleanly(act)
                        },
                        { err ->
                            isEmergencySubmitting = false
                            emergencyError = err
                        },
                    )
                }
            },
            onDismiss = {
                if (!isEmergencySubmitting) {
                    showEmergencyDialog = false
                    pinCodeInput = ""
                    emergencyError = null
                }
            },
        )
    }

    if (session.finished) {
        Box(modifier = Modifier.fillMaxSize()) {
            StudentResultView(
                session = session,
                isBusy = uiState.isBusy,
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme,
                onRefreshResult = onRefreshResult,
                onBackToSubjects = onBackToSubjectPicker,
                onExitApp = { exitAppCleanly(activity) },
            )
            val exitMsg = uiState.pendingAutoExitMessage
            if (exitMsg != null) {
                MaxViolationAutoExitDialog(
                    message = exitMsg,
                    onFinishExit = {
                        onClearPendingAutoExit()
                        exitAppCleanly(activity)
                    },
                )
            }
        }
        return
    }

    val questions = session.questions
    val currentIdx = uiState.currentQuestionIndex.coerceIn(0, (questions.size - 1).coerceAtLeast(0))
    val currentQuestion = questions.getOrNull(currentIdx)

    if (showNavSheet && currentQuestion != null) {
        ModalBottomSheet(onDismissRequest = { showNavSheet = false }) {
            QuestionGridSheet(
                questions = questions,
                currentIndex = currentIdx,
                jawaban = uiState.jawaban,
                ragu = uiState.ragu,
                onSelectIndex = { idx ->
                    onGoToQuestion(idx)
                    showNavSheet = false
                },
                onRequestFinish = {
                    showNavSheet = false
                    showFinishConfirm = true
                },
            )
        }
    }

    val urgent = uiState.sisaDetik <= 300L
    val adminLockActive = !session.finished && session.adminLocked
    val blurActive = adminLockActive ||
        (!session.finished &&
            session.antiCurang &&
            (isScreenBlurred || uiState.warningDialogMessage != null))
    val supportsHardwareBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    LaunchedEffect(session.ujianId, session.questions.size, blurActive, hasInAppDialog) {
        if (!blurActive && !hasInAppDialog && session.questions.isNotEmpty() && !session.finished) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.then(
                if (blurActive) {
                    if (supportsHardwareBlur) Modifier.blur(26.dp) else Modifier.alpha(0f)
                } else {
                    Modifier
                }
            ),
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .focusRequester(focusRequester)
                    .focusable()
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.type != KeyEventType.KeyDown) {
                            return@onPreviewKeyEvent false
                        }
                        // Block Copy / Paste / Cut / Select-All hardware keyboard shortcuts (#27)
                        if (keyEvent.isCtrlPressed &&
                            (keyEvent.key == Key.C || keyEvent.key == Key.V || keyEvent.key == Key.X || keyEvent.key == Key.A)
                        ) {
                            clearSystemClipboard(context)
                            return@onPreviewKeyEvent true
                        }
                        if (currentQuestion == null) return@onPreviewKeyEvent false
                        when (keyEvent.key) {
                            Key.DirectionLeft -> {
                                onPrevQuestion(); true
                            }
                            Key.DirectionRight -> {
                                onNextQuestion(); true
                            }
                            Key.R -> {
                                onToggleRagu(currentQuestion.no); true
                            }
                            Key.A -> selectByDisplayPosition(currentQuestion, 0, onSelectOption)
                            Key.B -> selectByDisplayPosition(currentQuestion, 1, onSelectOption)
                            Key.C -> selectByDisplayPosition(currentQuestion, 2, onSelectOption)
                            Key.D -> selectByDisplayPosition(currentQuestion, 3, onSelectOption)
                            Key.E -> selectByDisplayPosition(currentQuestion, 4, onSelectOption)
                            else -> false
                        }
                    },
            ) {
            val watermarkIdentity = if (session.asalMadrasah.isNotBlank()) {
                "${session.nama} • ${session.asalMadrasah}"
            } else {
                session.nama
            }
            // Subtle -20 degree diagonal watermark behind transparent question cards
            ExamDiagonalWatermark(
                studentName = watermarkIdentity,
                mapelName = session.mapel,
                modifier = Modifier.fillMaxSize(),
            )

            Column(modifier = Modifier.fillMaxSize()) {
                // Slim Top Exam Bar (with Live Clock, Battery, Headset/BT status & Hidden Link Badge)
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isGoogleFormExam) {
                                        if (uiState.lastExamWasEncryptedQr) "Ujian QR Terenkripsi" else session.mapel.ifBlank { "Ujian Tautan Aman" }
                                    } else {
                                        session.mapel.ifBlank { session.judul }
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                                val madrasahPart = if (session.asalMadrasah.isNotBlank()) " (${session.asalMadrasah})" else ""
                                Text(
                                    text = "${session.nama}$madrasahPart • ${uiState.syncStatusText}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                DayNightToggleButton(
                                    isDark = isDarkTheme,
                                    onToggle = onToggleTheme,
                                    showLabel = false,
                                )

                                Surface(
                                    color = if (urgent) {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    },
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Schedule,
                                            contentDescription = "Sisa waktu",
                                            tint = if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Text(
                                            text = formatTimer(uiState.sisaDetik),
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = IbmPlexMonoFamily),
                                            fontWeight = FontWeight.Bold,
                                            color = if (urgent) {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            } else {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            },
                                            modifier = Modifier.testTag("exam_timer_text"),
                                        )
                                    }
                                }
                            }
                        }

                        // Compact Live Device Status Row: Clock, Battery, Hidden Link, BT/Headset Alerts
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = liveClockText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = IbmPlexMonoFamily),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("exam_live_clock_text"),
                                )
                                if (battery.percent >= 0) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier.testTag("exam_battery_badge"),
                                    ) {
                                        Icon(
                                            imageVector = if (battery.isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd,
                                            contentDescription = "Baterai ${battery.percent}%",
                                            tint = if (battery.percent < 20) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = "${battery.percent}%",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = IbmPlexMonoFamily),
                                            color = if (battery.percent < 20) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (isGoogleFormExam) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = "Tautan disembunyikan",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(12.dp),
                                        )
                                        Text(
                                            text = "Link Tersembunyi",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (audioStatus.wiredHeadsetConnected) {
                                    Icon(
                                        imageVector = Icons.Default.Headset,
                                        contentDescription = "Headset kabel terdeteksi",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                                if (audioStatus.bluetoothAudioConnected || audioStatus.bluetoothAdapterEnabled) {
                                    Icon(
                                        imageVector = Icons.Default.Bluetooth,
                                        contentDescription = "Bluetooth terdeteksi",
                                        tint = if (audioStatus.bluetoothAudioConnected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Body (Question + Options over transparent surface so watermark shows softly)
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    val isWideTablet = maxWidth >= 840.dp
                    if (isGoogleFormExam) {
                        LockedGoogleFormWebView(
                            formUrl = session.formUrl,
                            isHiddenForSecurity = blurActive,
                            reloadNonce = formReloadNonce,
                            onFormSubmittedDetected = { formSubmittedInWebView = true },
                            onBlockedNavigation = {
                                blockedNavMessage = "Tautan eksternal diblokir demi keamanan ujian."
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (currentQuestion == null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text("Soal ujian tidak ditemukan.")
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = onBackToSubjectPicker) {
                                Text("Kembali ke Daftar Mapel")
                            }
                        }
                    } else if (isWideTablet) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                ExamQuestionArea(
                                    question = currentQuestion,
                                    index = currentIdx,
                                    total = questions.size,
                                    gambarMap = session.gambarMap,
                                    selectedRaw = uiState.jawaban[currentQuestion.no.toString()].orEmpty(),
                                    onSelectOption = onSelectOption,
                                )
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .width(290.dp)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                QuestionGridSheet(
                                    questions = questions,
                                    currentIndex = currentIdx,
                                    jawaban = uiState.jawaban,
                                    ragu = uiState.ragu,
                                    onSelectIndex = onGoToQuestion,
                                    onRequestFinish = { showFinishConfirm = true },
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            Box(modifier = Modifier.widthIn(max = 700.dp)) {
                                ExamQuestionArea(
                                    question = currentQuestion,
                                    index = currentIdx,
                                    total = questions.size,
                                    gambarMap = session.gambarMap,
                                    selectedRaw = uiState.jawaban[currentQuestion.no.toString()].orEmpty(),
                                    onSelectOption = onSelectOption,
                                )
                            }
                        }
                    }
                }

                // Bottom Action Bar
                if (isGoogleFormExam) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedButton(
                                    onClick = { formReloadNonce++ },
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("form_reload_button"),
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Muat Ulang Form", maxLines = 1)
                                }

                                Button(
                                    onClick = { showFinishConfirm = true },
                                    shape = RoundedCornerShape(6.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondary,
                                        contentColor = MaterialTheme.colorScheme.onSecondary,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("finish_exam_button"),
                                ) {
                                    Text("Selesai Ujian", maxLines = 1)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Mode Google Form Terkunci",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                TextButton(
                                    onClick = {
                                        pinCodeInput = ""
                                        emergencyError = null
                                        showEmergencyDialog = true
                                    },
                                    modifier = Modifier.testTag("emergency_logout_button"),
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ExitToApp,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                    Spacer(Modifier.size(5.dp))
                                    Text(
                                        text = "Keluar Darurat",
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                } else if (currentQuestion != null) {
                    val isRagu = uiState.ragu[currentQuestion.no.toString()] == true
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedButton(
                                    onClick = onPrevQuestion,
                                    enabled = currentIdx > 0,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("prev_question_button"),
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Sebelumnya", maxLines = 1)
                                }

                                OutlinedButton(
                                    onClick = { onToggleRagu(currentQuestion.no) },
                                    shape = RoundedCornerShape(6.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (isRagu) MaterialTheme.colorScheme.tertiaryContainer else Color.Transparent,
                                        contentColor = if (isRagu) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface,
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("ragu_button"),
                                ) {
                                    Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Ragu")
                                }

                                if (currentIdx < questions.size - 1) {
                                    Button(
                                        onClick = onNextQuestion,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("next_question_button"),
                                    ) {
                                        Text("Berikutnya", maxLines = 1)
                                        Spacer(Modifier.size(4.dp))
                                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                } else {
                                    Button(
                                        onClick = { showFinishConfirm = true },
                                        shape = RoundedCornerShape(6.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.secondary,
                                            contentColor = MaterialTheme.colorScheme.onSecondary,
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("finish_exam_button"),
                                    ) {
                                        Text("Selesai", maxLines = 1)
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(
                                    onClick = { showNavSheet = true },
                                    modifier = Modifier.testTag("question_grid_button"),
                                ) {
                                    Icon(Icons.Default.GridView, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Nomor Soal (${currentIdx + 1}/${questions.size})")
                                }

                                TextButton(
                                    onClick = {
                                        pinCodeInput = ""
                                        emergencyError = null
                                        showEmergencyDialog = true
                                    },
                                    modifier = Modifier.testTag("emergency_logout_button"),
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ExitToApp,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                    Spacer(Modifier.size(5.dp))
                                    Text(
                                        text = "Keluar Darurat",
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }
        if (blurActive) {
            if (adminLockActive) {
                AdminLockPadlockOverlay(
                    studentName = session.nama,
                    mapel = session.mapel,
                    supportsHardwareBlur = supportsHardwareBlur,
                )
            } else {
                val blockerInteractionSource = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            MaterialTheme.colorScheme.scrim.copy(
                                alpha = if (supportsHardwareBlur) 0.88f else 0.98f
                            )
                        )
                        .clickable(
                            interactionSource = blockerInteractionSource,
                            indication = null,
                            onClick = {},
                        )
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error),
                        modifier = Modifier.widthIn(max = 420.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Peringatan Kecurangan",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(40.dp),
                            )
                            Text(
                                text = "LAYAR DIBURAMKAN — PELANGGARAN",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "Terdeteksi perpindahan layar atau aplikasi saat ujian berlangsung. Pengawas & sistem mencatat kejadian ini.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun selectByDisplayPosition(
    question: RenderedQuestion,
    pos: Int,
    onSelectOption: (questionNo: Long, optionKey: String, isMulti: Boolean) -> Unit,
): Boolean {
    val opt = question.opsi.getOrNull(pos) ?: return false
    onSelectOption(question.no, opt.key, question.multi)
    return true
}

@Composable
private fun ExamDiagonalWatermark(
    studentName: String,
    mapelName: String,
    modifier: Modifier = Modifier,
) {
    val watermarkColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.045f).toArgb()
    val label = "$studentName • $mapelName"
    val paint = remember(watermarkColor) {
        android.graphics.Paint().apply {
            color = watermarkColor
            textSize = 34f
            isAntiAlias = true
        }
    }

    Canvas(modifier = modifier) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val native = drawContext.canvas.nativeCanvas
        native.save()
        native.rotate(-20f, size.width / 2f, size.height / 2f)
        val stepX = 360f
        val stepY = 170f
        var y = -size.height
        while (y < size.height * 2f) {
            var x = -size.width
            while (x < size.width * 2f) {
                native.drawText(label, x, y, paint)
                x += stepX
            }
            y += stepY
        }
        native.restore()
    }
}

@Composable
private fun ExamQuestionArea(
    question: RenderedQuestion,
    index: Int,
    total: Int,
    gambarMap: Map<String, String>,
    selectedRaw: String,
    onSelectOption: (questionNo: Long, optionKey: String, isMulti: Boolean) -> Unit,
) {
    val selectedKeys = selectedRaw.split(",").filter { it.isNotBlank() }.toSet()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Semi-transparent Surface so subtle diagonal watermark remains softly visible
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "SOAL ${index + 1} DARI $total",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = IbmPlexMonoFamily),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (question.multi) {
                        Box(
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = "Pilih lebih dari satu",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }

                if (question.wacana.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "WACANA",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            RichExamContent(rawText = question.wacana, gambarMap = gambarMap)
                        }
                    }
                }

                RichExamContent(rawText = question.teks, gambarMap = gambarMap)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            question.opsi.forEachIndexed { displayPos, opt ->
                val isSelected = selectedKeys.contains(opt.key)
                val displayLetter = listOf("A", "B", "C", "D", "E").getOrElse(displayPos) { opt.key }
                Surface(
                    onClick = { onSelectOption(question.no, opt.key, question.multi) },
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.90f)
                    } else {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.84f)
                    },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(
                        if (isSelected) 1.5.dp else 1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("option_${question.no}_${opt.key}"),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = displayLetter,
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = IbmPlexMonoFamily),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }
                        RichExamContent(
                            rawText = opt.teks,
                            gambarMap = gambarMap,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuestionGridSheet(
    questions: List<RenderedQuestion>,
    currentIndex: Int,
    jawaban: Map<String, String>,
    ragu: Map<String, Boolean>,
    onSelectIndex: (Int) -> Unit,
    onRequestFinish: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Navigasi Nomor Soal",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            questions.forEachIndexed { idx, q ->
                val noKey = q.no.toString()
                val answered = !jawaban[noKey].isNullOrBlank()
                val isRagu = ragu[noKey] == true
                val isCurrent = idx == currentIndex

                val bg = when {
                    isRagu -> MaterialTheme.colorScheme.tertiaryContainer
                    answered -> MaterialTheme.colorScheme.secondaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                val fg = when {
                    isRagu -> MaterialTheme.colorScheme.onTertiaryContainer
                    answered -> MaterialTheme.colorScheme.onSecondaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }

                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(bg)
                        .border(
                            width = if (isCurrent) 2.dp else 1.dp,
                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            shape = RoundedCornerShape(6.dp),
                        )
                        .clickable { onSelectIndex(idx) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${idx + 1}",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = IbmPlexMonoFamily),
                        color = fg,
                    )
                }
            }
        }

        Button(
            onClick = onRequestFinish,
            shape = RoundedCornerShape(6.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Text("Selesaikan Ujian")
        }
    }
}

@Composable
private fun StudentResultView(
    session: ExamSessionData,
    isBusy: Boolean,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onRefreshResult: () -> Unit,
    onBackToSubjects: () -> Unit,
    onExitApp: () -> Unit,
) {
    val context = LocalContext.current
    val summary = session.scoreSummary
    var printError by remember { mutableStateOf<String?>(null) }
    var showExitConfirm by remember { mutableStateOf(false) }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text("Keluar Aplikasi?") },
            text = {
                Text(
                    "Ujian sudah selesai dan jawaban Anda telah tersimpan. Yakin ingin keluar dari aplikasi?",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExitConfirm = false
                        onExitApp()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("result_confirm_exit_button"),
                ) {
                    Text("Keluar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirm = false }) {
                    Text("Batal")
                }
            },
        )
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    DayNightToggleButton(isDark = isDarkTheme, onToggle = onToggleTheme)
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Ujian selesai",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(44.dp),
                        )
                        Text(
                            text = "Ujian Selesai",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${session.nama} • ${session.mapel}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        if (session.asalMadrasah.isNotBlank()) {
                            Text(
                                text = "Asal Madrasah: ${session.asalMadrasah}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }

                        if (session.antiCurang && session.batasPelanggaran > 0 && session.pelanggaran >= session.batasPelanggaran) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Ujian dihentikan karena batas pelanggaran (${session.batasPelanggaran}/${session.batasPelanggaran}) tercapai. Anda tidak dapat login untuk mengerjakan ulang tanpa reset dari Admin.",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        if (session.isWebViewFormMode || (session.formUrl.isNotBlank() && session.questions.isEmpty() && summary == null)) {
                            Text(
                                text = "Ujian Google Form / tautan telah diselesaikan di dalam pengawasan aplikasi CBT. Nilai dikelola oleh panitia melalui sumber tautan.",
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else if (summary != null) {
                            val scoreDisplay = if (summary.skema == "poin") {
                                "${summary.nilai.toInt()} / ${summary.maks.toInt()} poin (${summary.persen}%)"
                            } else {
                                "${summary.nilai} / 100"
                            }
                            Text(
                                text = if (summary.skema == "poin") "${summary.nilai.toInt()}" else "${summary.nilai}",
                                style = MaterialTheme.typography.displayMedium.copy(fontFamily = IbmPlexMonoFamily),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = scoreDisplay,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = if (summary.skema == "poin") {
                                    "Benar: ${summary.benar} • Salah: ${summary.salah} • Kosong: ${summary.kosong}"
                                } else {
                                    "Benar: ${summary.benar} • Sebagian: ${summary.sebagian} • Salah: ${summary.salah} • Kosong: ${summary.kosong}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                            )

                            Spacer(Modifier.height(4.dp))
                            OutlinedButton(
                                onClick = {
                                    printError = null
                                    val result = CertificatePrinter.printCertificate(
                                        context = context,
                                        payload = CertificatePayload(
                                            namaSiswa = session.nama,
                                            asalMadrasah = session.asalMadrasah,
                                            mapel = session.mapel,
                                            judulUjian = session.judul,
                                            predikat = "Peserta CBT TSAMACO",
                                            nilaiText = if (summary.skema == "poin") "${summary.nilai.toInt()}" else "${summary.nilai}",
                                            skemaText = if (summary.skema == "poin") "Maks ${summary.maks.toInt()} poin (${summary.persen}%)" else "Skala 100",
                                        ),
                                    )
                                    result.onFailure { err ->
                                        printError = err.message ?: "Gagal membuka layanan cetak PDF."
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("student_print_certificate_button"),
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                Text("Cetak / Simpan Sertifikat PDF")
                            }
                            if (printError != null) {
                                Text(
                                    text = printError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else if (!session.tampilNilai) {
                            Text(
                                text = "Jawaban Anda sudah tersimpan. Nilai dirahasiakan sesuai pengaturan pengawas.",
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text(
                                text = "Jawaban tersimpan. Menunggu pengawas menekan Rekap Nilai pada panel pengawas.",
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(
                                onClick = onRefreshResult,
                                enabled = !isBusy,
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Periksa Nilai")
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = { showExitConfirm = true },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("result_exit_app_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text("Keluar Aplikasi")
                }
            }
        }
    }
}

private fun formatTimer(sec: Long): String {
    val s = sec.coerceAtLeast(0L)
    val h = s / 3600L
    val m = (s % 3600L) / 60L
    val r = s % 60L
    return if (h > 0L) "%02d:%02d:%02d".format(h, m, r) else "%02d:%02d".format(m, r)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal fun isEmulatorBuild(
    fingerprint: String,
    model: String,
    manufacturer: String,
    brand: String,
    device: String,
    product: String,
    hardware: String,
    board: String,
): Boolean {
    val fp = fingerprint.lowercase()
    val md = model.lowercase()
    val mf = manufacturer.lowercase()
    val br = brand.lowercase()
    val dv = device.lowercase()
    val pr = product.lowercase()
    val hw = hardware.lowercase()
    val bd = board.lowercase()
    return fp.startsWith("generic") ||
        fp.startsWith("unknown") ||
        fp.contains("emulator") ||
        fp.contains("sdk_gphone") ||
        fp.contains("sdk_phone") ||
        fp.contains("emu64") ||
        fp.contains("cuttlefish") ||
        fp.contains("vbox") ||
        fp.contains("redroid") ||
        fp.contains("waydroid") ||
        md.contains("google_sdk") ||
        md.contains("emulator") ||
        md.contains("android sdk built for") ||
        md.contains("cuttlefish") ||
        md.contains("sdk_gphone") ||
        md.contains("sdk_phone") ||
        md.contains("bluestacks") ||
        md.contains("droid4x") ||
        md.contains("redroid") ||
        md.contains("waydroid") ||
        mf.contains("genymotion") ||
        mf.contains("bluestacks") ||
        mf.contains("bignox") ||
        mf.contains("microvirt") ||
        mf == "unknown" ||
        (br.startsWith("generic") && dv.startsWith("generic")) ||
        pr.contains("sdk_gphone") ||
        pr.contains("sdk_phone") ||
        pr.contains("google_sdk") ||
        pr.contains("emulator") ||
        pr.contains("simulator") ||
        pr.contains("vbox") ||
        pr.contains("cf_") ||
        pr.contains("aosp_cf_") ||
        pr.contains("cuttlefish") ||
        pr.contains("emu64") ||
        pr.contains("redroid") ||
        pr.contains("waydroid") ||
        dv.contains("vsoc") ||
        dv.contains("emu64") ||
        dv.contains("vbox") ||
        dv.contains("emulator") ||
        dv.contains("redroid") ||
        dv.contains("waydroid") ||
        hw.contains("goldfish") ||
        hw.contains("ranchu") ||
        hw.contains("cutf_cvm") ||
        hw.contains("vbox") ||
        hw.contains("virtio") ||
        hw.contains("nox") ||
        hw.contains("ttvm") ||
        hw.contains("redroid") ||
        hw.contains("waydroid") ||
        bd.contains("goldfish") ||
        bd.contains("ranchu") ||
        bd.contains("cuttlefish") ||
        bd.contains("vbox") ||
        bd.contains("virtio") ||
        bd.contains("emu") ||
        bd.contains("redroid") ||
        bd.contains("waydroid") ||
        bd == "unknown"
}

internal fun isRunningOnEmulator(): Boolean = isEmulatorBuild(
    fingerprint = Build.FINGERPRINT.orEmpty(),
    model = Build.MODEL.orEmpty(),
    manufacturer = Build.MANUFACTURER.orEmpty(),
    brand = Build.BRAND.orEmpty(),
    device = Build.DEVICE.orEmpty(),
    product = Build.PRODUCT.orEmpty(),
    hardware = Build.HARDWARE.orEmpty(),
    board = Build.BOARD.orEmpty(),
)

