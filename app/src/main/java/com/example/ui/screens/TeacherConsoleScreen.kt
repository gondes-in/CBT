package com.example.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SupervisorAccount
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.credentials.CredentialManager
import com.example.data.CertificatePayload
import com.example.data.CertificatePrinter
import com.example.data.ChatKeyLeakDetector
import com.example.data.CloudHubStatus
import com.example.data.DEFAULT_MAX_VIOLATIONS
import com.example.data.ExamImporter
import com.example.data.ExamTemplateExporter
import com.example.data.FOLDER_SUGGESTIONS
import com.example.data.ItemAnalysisRow
import com.example.data.MadrasahRecapRow
import com.example.data.MapelOption
import com.example.data.MonitorRow
import com.example.data.PelanggaranLog
import com.example.data.PengawasMonitorRow
import com.example.data.PesanAuditLogRow
import com.example.data.PoinConfig
import com.example.data.RankingRow
import com.example.data.SoalDoc
import com.example.data.StaffExternalIntentGuard
import com.example.data.TeacherRole
import com.example.data.TemplateFormat
import com.example.data.UjianDoc
import com.example.data.isAuthorizedCloudEmail
import com.example.data.onGoogleSignInClicked
import com.example.data.performSignOut
import com.example.data.resolveExamFolderName
import com.example.data.resolveMaxViolations
import com.example.data.sha256Hex
import com.example.data.triggerStaffAlertChime
import com.example.ui.components.DayNightToggleButton
import com.example.ui.components.QrGeneratorDialog
import com.example.ui.components.RichExamContent
import com.example.ui.components.TsamacoLogoMark
import com.example.ui.theme.IbmPlexMonoFamily
import com.example.ui.viewmodel.CbtUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class ConsoleTab {
    HOME,
    PANTAU,
    PENGAWAS,
    RANKING,
    MADRASAH,
    ANALISIS,
    SOAL,
    PENGATURAN,
}

@Composable
fun TeacherConsoleScreen(
    uiState: CbtUiState,
    teacherRole: TeacherRole,
    isCloudConnected: Boolean,
    signedInEmail: String? = null,
    cloudHubStatus: CloudHubStatus = CloudHubStatus(),
    allExams: List<UjianDoc>,
    selectedExam: UjianDoc?,
    questions: List<SoalDoc>,
    keysMap: Map<String, List<String>>,
    wacanaMap: Map<String, String>,
    gambarMap: Map<String, String> = emptyMap(),
    monitorRows: List<MonitorRow>,
    rankingRows: List<RankingRow>,
    madrasahRecapRows: List<MadrasahRecapRow>,
    itemAnalysisRows: List<ItemAnalysisRow>,
    pengawasRows: List<PengawasMonitorRow> = emptyList(),
    pesanAuditLogs: List<PesanAuditLogRow> = emptyList(),
    allExamKeysForAdmin: Map<String, Map<String, List<String>>> = emptyMap(),
    participantViolationLogsMap: Map<String, List<PelanggaranLog>> = emptyMap(),
    selectedViolations: List<PelanggaranLog>,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onConnectCloudAdmin: () -> Unit,
    onSignOutTeacher: () -> Unit,
    onAutoLogoutOnMinimize: () -> Unit = {},
    onSelectExam: (String) -> Unit,
    onUpdatePembimbingMadrasahFilter: (String) -> Unit,
    onPrepareTwelveMapel: () -> Unit,
    onLoadSeedKeNuAn: () -> Unit,
    onImportFileForPreview: (uri: Uri, fileName: String) -> Unit,
    onUpdatePreviewKey: (no: Long, keys: List<String>) -> Unit,
    onCommitImportPreview: (targetMapel: MapelOption?, targetUjianId: String, replaceAll: Boolean) -> Unit,
    onDismissImportPreview: () -> Unit,
    onCreateCustomExam: (judul: String, mapelId: String, folder: String) -> Unit,
    onImportFromFormUrl: (String) -> Unit,
    onAttachFormLink: (String) -> Unit = {},
    onSyncLocalToCloud: () -> Unit = {},
    onVerifyKeys: (Boolean) -> Unit,
    onSaveUjianConfig: (UjianDoc) -> Unit,
    onToggleExamActive: (ujianId: String, active: Boolean) -> Unit = { _, _ -> },
    onRekapNow: (autoTriggered: Boolean) -> Unit,
    onAddExtraTime: (uid: String, minutes: Int) -> Unit,
    onReleaseDeviceLock: (uid: String) -> Unit,
    onForceSubmitParticipant: (uid: String) -> Unit,
    onResetParticipant: (uid: String) -> Unit,
    onSelectParticipantForLogs: (String?) -> Unit,
    onSaveSingleQuestion: (
        existingNo: Long?,
        teks: String,
        wacana: String,
        opsi: Map<String, String>,
        kunci: List<String>,
        onSuccess: () -> Unit,
    ) -> Unit,
    onUploadQuestionImage: (dataUri: String, onImageTagReady: (String) -> Unit) -> Unit,
    onDeleteQuestion: (no: Long, docId: String) -> Unit,
    onDeleteParticipant: (uid: String) -> Unit = {},
    onSendMessageToParticipant: (uid: String, text: String) -> Unit = { _, _ -> },
    onBroadcastMessage: (text: String) -> Unit = {},
    onSendMessageToPengawas: (targetAll: Boolean, text: String) -> Unit = { _, _ -> },
    onSendMessageToPengawasExam: (ujianId: String, text: String) -> Unit = { _, _ -> },
    onDeletePengawasLog: (ujianId: String, sessionId: String) -> Unit = { _, _ -> },
    onDeletePesanAuditLog: (ujianId: String, logId: String) -> Unit = { _, _ -> },
    onDismissPengawasMessage: () -> Unit = {},
    onToggleLockParticipant: (uid: String, locked: Boolean) -> Unit = { _, _ -> },
    onForceExitParticipant: (uid: String) -> Unit = {},
    onDeleteExam: (ujianId: String) -> Unit = {},
    onDeleteFolderExams: (folderName: String, examIds: List<String>) -> Unit = { _, _ -> },
    onDismissStaffAlert: () -> Unit = {},
    onUpdateAppSecuritySettings: (
        appEntryPasswordPlain: String?,
        clearEntryPassword: Boolean,
        exitPasswordPlain: String?,
        clearExitPassword: Boolean,
        resetOnExit: Boolean,
    ) -> Unit = { _, _, _, _, _ -> },
    onDismissMessage: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    val isAdmin = teacherRole == TeacherRole.ADMIN
    val isPengawas = teacherRole == TeacherRole.PENGAWAS
    val isPembimbing = teacherRole == TeacherRole.PEMBIMBING
    val visibleTabs = remember(teacherRole) {
        when (teacherRole) {
            TeacherRole.ADMIN -> listOf(
                ConsoleTab.HOME,
                ConsoleTab.PANTAU,
                ConsoleTab.PENGAWAS,
                ConsoleTab.RANKING,
                ConsoleTab.MADRASAH,
                ConsoleTab.ANALISIS,
                ConsoleTab.SOAL,
                ConsoleTab.PENGATURAN,
            )
            TeacherRole.PENGAWAS -> listOf(
                ConsoleTab.HOME,
                ConsoleTab.PANTAU,
                ConsoleTab.RANKING,
                ConsoleTab.PENGATURAN,
            )
            TeacherRole.PEMBIMBING -> listOf(
                ConsoleTab.HOME,
                ConsoleTab.PANTAU,
                ConsoleTab.RANKING,
                ConsoleTab.MADRASAH,
            )
            TeacherRole.NONE -> listOf(ConsoleTab.HOME, ConsoleTab.PANTAU)
        }
    }
    var selectedTabType by remember(teacherRole) { mutableStateOf(ConsoleTab.HOME) }
    var examDropdownOpen by remember { mutableStateOf(false) }
    var editingQuestion by remember { mutableStateOf<SoalDoc?>(null) }
    var showCreateNewQuestion by remember { mutableStateOf(false) }
    var showCreateCustomExam by remember { mutableStateOf(false) }
    var showImportGuide by remember { mutableStateOf(false) }
    var showExportTemplates by remember { mutableStateOf(false) }
    var showStorageInfo by remember { mutableStateOf(false) }
    var participantActionRow by remember { mutableStateOf<MonitorRow?>(null) }
    var confirmDeleteSelectedExam by remember { mutableStateOf(false) }
    var showDeleteMapelDialog by remember { mutableStateOf(false) }
    var showDeleteFolderDialog by remember { mutableStateOf(false) }
    var pendingDeleteFolder by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    var showBroadcastDialog by remember { mutableStateOf(false) }
    var showMessageRecipientPicker by remember { mutableStateOf(false) }
    var sendPengawasTargetAll by remember { mutableStateOf<Boolean?>(null) }
    var messageTargetPengawasRow by remember { mutableStateOf<PengawasMonitorRow?>(null) }
    var confirmDeletePengawasRow by remember { mutableStateOf<PengawasMonitorRow?>(null) }
    var confirmDeletePesanLog by remember { mutableStateOf<PesanAuditLogRow?>(null) }
    var messageTargetRow by remember { mutableStateOf<MonitorRow?>(null) }
    var showConfirmExitStaff by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val latestAutoLogout by rememberUpdatedState(onAutoLogoutOnMinimize)
    DisposableEffect(lifecycleOwner, teacherRole) {
        if (teacherRole == TeacherRole.NONE) {
            onDispose { }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> {
                        StaffExternalIntentGuard.clear()
                    }
                    Lifecycle.Event.ON_STOP -> {
                        val activity = context as? Activity
                        val isChangingConfig = activity?.isChangingConfigurations == true
                        val isFinishing = activity?.isFinishing == true
                        if (!isChangingConfig && !isFinishing && !StaffExternalIntentGuard.consumeIfActive()) {
                            latestAutoLogout()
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
    }

    LaunchedEffect(visibleTabs) {
        if (selectedTabType !in visibleTabs) {
            selectedTabType = ConsoleTab.HOME
        }
    }

    BackHandler {
        if (selectedTabType != ConsoleTab.HOME) {
            selectedTabType = ConsoleTab.HOME
        } else {
            showConfirmExitStaff = true
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onDismissMessage()
        }
    }

    LaunchedEffect(uiState.staffViolationAlertNonce) {
        val alert = uiState.activeStaffViolationAlert
        if (uiState.staffViolationAlertNonce > 0 && alert != null) {
            triggerStaffAlertChime(context)
            delay(7_000L)
            onDismissStaffAlert()
        }
    }

    // Auto-rekap when any finished or expired participant hasn't been graded yet (Admin or local-only session)
    LaunchedEffect(monitorRows, selectedExam?.id, selectedExam?.jumlahSoal, isAdmin, isPembimbing, isCloudConnected) {
        if ((isAdmin || (!isPembimbing && !isCloudConnected)) && selectedExam != null && selectedExam.jumlahSoal > 0L) {
            val hasPendingGrade = monitorRows.any { r ->
                (r.status == "Selesai" && r.nilai == null) ||
                    (r.sisaDetik != null && r.sisaDetik == 0L && r.nilai == null)
            }
            if (hasPendingGrade) {
                onRekapNow(true)
            }
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            val fileName = resolveFileName(context, uri)
            onImportFileForPreview(uri, fileName)
        }
    }

    val launchWordImport = {
        StaffExternalIntentGuard.markLaunchingExternal()
        documentPickerLauncher.launch(
            arrayOf(
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/msword",
                "*/*",
            )
        )
    }

    val launchExcelImport = {
        StaffExternalIntentGuard.markLaunchingExternal()
        documentPickerLauncher.launch(
            arrayOf(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/vnd.ms-excel",
                "text/csv",
                "text/comma-separated-values",
                "*/*",
            )
        )
    }

    val launchJsonOrAllImport = {
        StaffExternalIntentGuard.markLaunchingExternal()
        documentPickerLauncher.launch(
            arrayOf(
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "text/csv",
                "application/json",
                "*/*",
            )
        )
    }

    val saveDocxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(TemplateFormat.DOCX.mimeType),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    ExamTemplateExporter.writeTemplateToUri(context, uri, TemplateFormat.DOCX)
                }
                snackbarHostState.showSnackbar(
                    res.fold(
                        onSuccess = { "Template Word (.docx) berhasil disimpan." },
                        onFailure = { it.message ?: "Gagal menyimpan template Word." },
                    )
                )
            }
        }
    }

    val saveXlsxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(TemplateFormat.XLSX.mimeType),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    ExamTemplateExporter.writeTemplateToUri(context, uri, TemplateFormat.XLSX)
                }
                snackbarHostState.showSnackbar(
                    res.fold(
                        onSuccess = { "Template Excel (.xlsx) berhasil disimpan." },
                        onFailure = { it.message ?: "Gagal menyimpan template Excel." },
                    )
                )
            }
        }
    }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(TemplateFormat.CSV.mimeType),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    ExamTemplateExporter.writeTemplateToUri(context, uri, TemplateFormat.CSV)
                }
                snackbarHostState.showSnackbar(
                    res.fold(
                        onSuccess = { "Template CSV (.csv) berhasil disimpan." },
                        onFailure = { it.message ?: "Gagal menyimpan template CSV." },
                    )
                )
            }
        }
    }

    val saveJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(TemplateFormat.JSON.mimeType),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    ExamTemplateExporter.writeTemplateToUri(context, uri, TemplateFormat.JSON)
                }
                snackbarHostState.showSnackbar(
                    res.fold(
                        onSuccess = { "Template JSON (.json) berhasil disimpan." },
                        onFailure = { it.message ?: "Gagal menyimpan template JSON." },
                    )
                )
            }
        }
    }

    if (uiState.importPreviewBundle != null) {
        ImportPreviewDialog(
            bundle = uiState.importPreviewBundle,
            allExams = allExams,
            currentSelectedUjianId = selectedExam?.id ?: uiState.selectedTeacherUjianId,
            isBusy = uiState.isBusy,
            hasExistingParticipants = { targetId ->
                targetId == selectedExam?.id && monitorRows.isNotEmpty()
            },
            onUpdatePreviewKey = onUpdatePreviewKey,
            onCommitImport = onCommitImportPreview,
            onDismiss = onDismissImportPreview,
        )
    }

    if (showImportGuide) {
        val copyToClipboard: (String, String) -> Unit = { label, content ->
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText(label, content))
            scope.launch {
                snackbarHostState.showSnackbar("$label disalin ke clipboard.")
            }
        }
        ImportFormatGuideDialog(
            onCopyWordSample = {
                copyToClipboard("Contoh format Word", ExamImporter.WORD_TEMPLATE_EXAMPLE)
            },
            onCopyExcelCsvTemplate = {
                copyToClipboard("Template CSV Excel", ExamImporter.EXCEL_CSV_TEMPLATE)
            },
            onShareExcelCsvTemplate = {
                ExamTemplateExporter.shareTemplateViaIntent(context, TemplateFormat.CSV)
                    .onFailure { err ->
                        scope.launch { snackbarHostState.showSnackbar(err.message ?: "Gagal membagikan template CSV.") }
                    }
            },
            onOpenExportTemplates = { showExportTemplates = true },
            onDismiss = { showImportGuide = false },
        )
    }

    if (showExportTemplates) {
        ExportTemplateDialog(
            onShareFormat = { format ->
                StaffExternalIntentGuard.markLaunchingExternal()
                ExamTemplateExporter.shareTemplateViaIntent(context, format)
                    .onFailure { err ->
                        scope.launch {
                            snackbarHostState.showSnackbar(err.message ?: "Gagal membagikan template ${format.label}.")
                        }
                    }
            },
            onSaveFormat = { format ->
                StaffExternalIntentGuard.markLaunchingExternal()
                when (format) {
                    TemplateFormat.DOCX -> saveDocxLauncher.launch(format.fileName)
                    TemplateFormat.XLSX -> saveXlsxLauncher.launch(format.fileName)
                    TemplateFormat.CSV -> saveCsvLauncher.launch(format.fileName)
                    TemplateFormat.JSON -> saveJsonLauncher.launch(format.fileName)
                }
            },
            onDismiss = { showExportTemplates = false },
        )
    }

    if (showCreateNewQuestion || editingQuestion != null) {
        val q = editingQuestion
        val initialWacana = if (q != null && q.wacanaId.isNotBlank()) wacanaMap[q.wacanaId].orEmpty() else ""
        val initialKeys = if (q != null) keysMap[q.no.toString()].orEmpty() else listOf("A")
        QuestionEditorDialog(
            initialSoal = q,
            initialWacana = initialWacana,
            initialKeys = initialKeys,
            onUploadImage = onUploadQuestionImage,
            onSave = onSaveSingleQuestion,
            onDismiss = {
                editingQuestion = null
                showCreateNewQuestion = false
            },
        )
    }

    if (showCreateCustomExam) {
        CreateCustomExamDialog(
            defaultMapelId = selectedExam?.mapelId?.ifBlank { uiState.supervisedMapelId } ?: uiState.supervisedMapelId,
            onCreate = onCreateCustomExam,
            onDismiss = { showCreateCustomExam = false },
        )
    }

    if (showStorageInfo) {
        StorageInfoDialog(
            isCloudConnected = isCloudConnected,
            teacherRole = teacherRole,
            cloudHubStatus = cloudHubStatus,
            offlineModePreferred = uiState.offlineModePreferred,
            onDismiss = { showStorageInfo = false },
        )
    }

    if (isAdmin && confirmDeleteSelectedExam && selectedExam != null) {
        val isLinkExam = selectedExam.bidang == "form" || selectedExam.formUrl.isNotBlank()
        AlertDialog(
            onDismissRequest = { confirmDeleteSelectedExam = false },
            icon = {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = {
                Text(if (isLinkExam) "Hapus Tautan / Paket Soal?" else "Hapus Paket Soal?")
            },
            text = {
                Text(
                    "Paket \"${selectedExam.judul.ifBlank { selectedExam.mapel }}\" beserta seluruh soal dan data peserta di dalamnya akan dihapus permanen. Lanjutkan?",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val idToDelete = selectedExam.id
                        confirmDeleteSelectedExam = false
                        onDeleteExam(idToDelete)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_delete_exam_button"),
                ) {
                    Text("Ya, Hapus Permanen")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteSelectedExam = false }) {
                    Text("Batal")
                }
            },
        )
    }

    if (isAdmin && showDeleteFolderDialog) {
        val groupedFolders = remember(allExams) {
            allExams.groupBy { resolveExamFolderName(it) }
                .toSortedMap(String.CASE_INSENSITIVE_ORDER)
        }
        AlertDialog(
            onDismissRequest = {
                showDeleteFolderDialog = false
                pendingDeleteFolder = null
            },
            icon = {
                Icon(
                    Icons.Default.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text("Hapus Folder Soal") },
            text = {
                val pending = pendingDeleteFolder
                if (pending != null) {
                    Text(
                        "Seluruh isi folder \"${pending.first}\" (${pending.second.size} paket/tautan soal beserta data pesertanya) akan dihapus permanen. Lanjutkan?",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else if (groupedFolders.isEmpty()) {
                    Text(
                        "Belum ada folder soal yang tersimpan.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "Pilih folder yang ingin dihapus beserta seluruh paket/link di dalamnya:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        groupedFolders.forEach { (folderName, examsInFolder) ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = folderName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "${examsInFolder.size} paket / tautan soal",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            pendingDeleteFolder = folderName to examsInFolder.map { it.id }
                                        },
                                        modifier = Modifier.testTag("select_delete_folder_$folderName"),
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Hapus folder $folderName",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                val pending = pendingDeleteFolder
                if (pending != null) {
                    Button(
                        onClick = {
                            onDeleteFolderExams(pending.first, pending.second)
                            pendingDeleteFolder = null
                            showDeleteFolderDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        modifier = Modifier.testTag("confirm_delete_folder_button"),
                    ) {
                        Text("Ya, Hapus Folder")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        if (pendingDeleteFolder != null) {
                            pendingDeleteFolder = null
                        } else {
                            showDeleteFolderDialog = false
                        }
                    },
                ) {
                    Text(if (pendingDeleteFolder != null) "Kembali" else "Tutup")
                }
            },
        )
    }

    val printCertificateForRow: (MonitorRow, String) -> Unit = { row, predikat ->
        val examObj = selectedExam
        val nilaiText = if (examObj?.skema == "poin") {
            "${row.nilai?.toInt() ?: 0}"
        } else {
            "${row.nilai ?: 0.0}"
        }
        val skemaText = if (examObj?.skema == "poin") {
            "Maks ${row.maks?.toInt() ?: 0} poin (${row.persen ?: 0.0}%)"
        } else {
            "Skala 100"
        }
        StaffExternalIntentGuard.markLaunchingExternal()
        CertificatePrinter.printCertificate(
            context = context,
            payload = CertificatePayload(
                namaSiswa = row.nama,
                asalMadrasah = row.asalMadrasah,
                mapel = examObj?.mapel?.ifBlank { row.mapel } ?: row.mapel,
                judulUjian = examObj?.judul ?: "CBT TSAMACO",
                predikat = predikat,
                nilaiText = nilaiText,
                skemaText = skemaText,
            ),
        ).onFailure { err ->
            scope.launch {
                snackbarHostState.showSnackbar(err.message ?: "Gagal membuka cetak PDF sertifikat.")
            }
        }
    }

    if (isAdmin && showDeleteMapelDialog) {
        DeleteMapelDialog(
            allExams = allExams,
            onDeleteExam = onDeleteExam,
            onDismiss = { showDeleteMapelDialog = false },
        )
    }

    if (showConfirmExitStaff) {
        val roleTitle = when (teacherRole) {
            TeacherRole.ADMIN -> "Keluar dari Panel Admin?"
            TeacherRole.PEMBIMBING -> "Keluar dari Panel Pembimbing?"
            else -> "Keluar dari Panel Pengawas?"
        }
        val roleDesc = when (teacherRole) {
            TeacherRole.ADMIN -> "Apakah Anda yakin ingin keluar dari akun Admin dan kembali ke halaman utama?"
            TeacherRole.PEMBIMBING -> "Apakah Anda yakin ingin keluar dari akun Pembimbing dan kembali ke halaman utama?"
            else -> "Apakah Anda yakin ingin keluar dari akun Pengawas dan kembali ke halaman utama?"
        }
        AlertDialog(
            onDismissRequest = { showConfirmExitStaff = false },
            icon = {
                Icon(
                    Icons.AutoMirrored.Filled.ExitToApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text(roleTitle) },
            text = { Text(roleDesc, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmExitStaff = false
                        onSignOutTeacher()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_staff_sign_out_button"),
                ) {
                    Text("Ya, Keluar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmExitStaff = false }) {
                    Text("Batal")
                }
            },
        )
    }

    if (isAdmin && showMessageRecipientPicker) {
        AlertDialog(
            onDismissRequest = { showMessageRecipientPicker = false },
            icon = {
                Icon(
                    Icons.Default.Send,
                    contentDescription = null,
                    tint = Color(0xFF00897B),
                )
            },
            title = { Text("Pilih Tujuan Pesan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Pesan akan muncul sebagai notifikasi masuk seperti WhatsApp di perangkat penerima.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            showMessageRecipientPicker = false
                            showBroadcastDialog = true
                        },
                        enabled = monitorRows.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF00897B),
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pick_msg_all_students"),
                    ) {
                        Text("Semua Peserta (${monitorRows.size})")
                    }
                    OutlinedButton(
                        onClick = {
                            showMessageRecipientPicker = false
                            sendPengawasTargetAll = false
                        },
                        enabled = selectedExam != null,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pick_msg_selected_pengawas"),
                    ) {
                        Text("Pengawas Mapel Ini (${selectedExam?.mapel?.ifBlank { selectedExam.judul } ?: "-"})")
                    }
                    OutlinedButton(
                        onClick = {
                            showMessageRecipientPicker = false
                            sendPengawasTargetAll = true
                        },
                        enabled = allExams.isNotEmpty(),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pick_msg_all_pengawas"),
                    ) {
                        Text("Semua Pengawas (${allExams.size} Mapel)")
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showMessageRecipientPicker = false }) {
                    Text("Batal")
                }
            },
        )
    }

    val pengawasTargetAll = sendPengawasTargetAll
    if (isAdmin && pengawasTargetAll != null) {
        val label = if (pengawasTargetAll) {
            "Semua Pengawas (${allExams.size} mapel/paket)"
        } else {
            "Pengawas ${selectedExam?.mapel?.ifBlank { selectedExam.judul } ?: "mapel ini"}"
        }
        SendAdminMessageDialog(
            targetLabel = label,
            titleText = "Kirim Pesan ke Pengawas",
            subtitleText = "Pesan akan muncul sebagai notifikasi masuk seperti WhatsApp pada panel Pengawas.",
            presetsList = listOf(
                "Mohon segera buka akses ujian untuk peserta.",
                "Pastikan semua peserta sudah masuk ruangan.",
                "Periksa peserta yang terdeteksi melakukan pelanggaran.",
                "Segera lakukan rekap nilai setelah ujian selesai.",
            ),
            onSend = { text -> onSendMessageToPengawas(pengawasTargetAll, text) },
            onDismiss = { sendPengawasTargetAll = null },
        )
    }

    val directPengawasTarget = messageTargetPengawasRow
    if (isAdmin && directPengawasTarget != null) {
        SendAdminMessageDialog(
            targetLabel = "${directPengawasTarget.label} • ${directPengawasTarget.mapel}",
            titleText = "Kirim Pesan ke Pengawas",
            subtitleText = "Pesan akan muncul sebagai notifikasi masuk seperti WhatsApp pada panel Pengawas.",
            presetsList = listOf(
                "Mohon segera buka akses ujian untuk peserta.",
                "Pastikan semua peserta sudah masuk ruangan.",
                "Periksa peserta yang terdeteksi melakukan pelanggaran.",
                "Segera lakukan rekap nilai setelah ujian selesai.",
            ),
            onSend = { text -> onSendMessageToPengawasExam(directPengawasTarget.ujianId, text) },
            onDismiss = { messageTargetPengawasRow = null },
        )
    }

    val pendingDeletePengawas = confirmDeletePengawasRow
    if (isAdmin && pendingDeletePengawas != null) {
        AlertDialog(
            onDismissRequest = { confirmDeletePengawasRow = null },
            title = { Text("Hapus Log Pengawas?") },
            text = {
                Text(
                    "Catatan sesi \"${pendingDeletePengawas.label}\" untuk mapel ${pendingDeletePengawas.mapel} akan dihapus dari daftar monitoring."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = pendingDeletePengawas
                        confirmDeletePengawasRow = null
                        onDeletePengawasLog(target.ujianId, target.sessionId)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Hapus Log")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeletePengawasRow = null }) {
                    Text("Batal")
                }
            },
        )
    }

    val pendingDeletePesan = confirmDeletePesanLog
    if (isAdmin && pendingDeletePesan != null) {
        AlertDialog(
            onDismissRequest = { confirmDeletePesanLog = null },
            title = { Text("Hapus Log Pesan?") },
            text = {
                Text(
                    "Catatan pesan dari \"${pendingDeletePesan.senderLabel}\" kepada \"${pendingDeletePesan.targetNama}\" akan dihapus permanen."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = pendingDeletePesan
                        confirmDeletePesanLog = null
                        onDeletePesanAuditLog(target.ujianId, target.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Hapus Log")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeletePesanLog = null }) {
                    Text("Batal")
                }
            },
        )
    }

    if ((isAdmin || isPengawas) && showBroadcastDialog) {
        val label = "${monitorRows.size} peserta pada ${selectedExam?.mapel?.ifBlank { selectedExam.judul } ?: "ujian ini"}"
        SendAdminMessageDialog(
            targetLabel = label,
            subtitleText = if (isPengawas) {
                "Pesan resmi akan muncul di layar peserta (aman dibuka, tidak dihitung pelanggaran). Semua pesan Pengawas dicatat untuk dipantau Admin."
            } else {
                "Pesan akan muncul sebagai notifikasi masuk seperti WhatsApp di layar peserta (aman dibuka, tidak dihitung pelanggaran)."
            },
            warnKeyLeak = isPengawas,
            onSend = { text -> onBroadcastMessage(text) },
            onDismiss = { showBroadcastDialog = false },
        )
    }

    val pendingMsgTarget = messageTargetRow
    if ((isAdmin || isPengawas) && pendingMsgTarget != null) {
        SendAdminMessageDialog(
            targetLabel = "${pendingMsgTarget.nama}${if (pendingMsgTarget.asalMadrasah.isNotBlank()) " (${pendingMsgTarget.asalMadrasah})" else ""}",
            subtitleText = if (isPengawas) {
                "Pesan resmi akan muncul di layar peserta (aman dibuka, tidak dihitung pelanggaran). Semua pesan Pengawas dicatat untuk dipantau Admin."
            } else {
                "Pesan akan muncul sebagai notifikasi masuk seperti WhatsApp di layar peserta (aman dibuka, tidak dihitung pelanggaran)."
            },
            warnKeyLeak = isPengawas,
            onSend = { text -> onSendMessageToParticipant(pendingMsgTarget.uid, text) },
            onDismiss = { messageTargetRow = null },
        )
    }

    val activeParticipantAction = participantActionRow?.let { sel ->
        monitorRows.firstOrNull { it.uid == sel.uid } ?: sel
    }
    if (activeParticipantAction != null) {
        val rankEntry = rankingRows.firstOrNull { it.row.uid == activeParticipantAction.uid }
        ParticipantActionDialog(
            row = activeParticipantAction,
            exam = selectedExam,
            questions = questions,
            keysMap = keysMap,
            logs = selectedViolations.ifEmpty { participantViolationLogsMap[activeParticipantAction.uid].orEmpty() },
            canResetParticipant = isAdmin,
            canManageParticipant = isAdmin || isPengawas,
            canViewAnswerDetail = isAdmin,
            canRemoteControl = isAdmin,
            canMessageParticipant = isAdmin || isPengawas,
            onAddExtraTime = { mins -> onAddExtraTime(activeParticipantAction.uid, mins) },
            onReleaseDeviceLock = { onReleaseDeviceLock(activeParticipantAction.uid) },
            onForceSubmit = { onForceSubmitParticipant(activeParticipantAction.uid) },
            onResetParticipant = { onResetParticipant(activeParticipantAction.uid) },
            onDeleteParticipant = { onDeleteParticipant(activeParticipantAction.uid) },
            onSendMessage = { messageTargetRow = activeParticipantAction },
            onToggleAdminLock = { locked -> onToggleLockParticipant(activeParticipantAction.uid, locked) },
            onForceExitApp = { onForceExitParticipant(activeParticipantAction.uid) },
            onPrintCertificate = {
                printCertificateForRow(
                    activeParticipantAction,
                    rankEntry?.predikat ?: "Peserta CBT TSAMACO",
                )
            },
            onDismiss = {
                participantActionRow = null
                onSelectParticipantForLogs(null)
            },
        )
    }

    val launchCloudSignIn: () -> Unit = {
        val launchSignIn = {
            StaffExternalIntentGuard.markLaunchingExternal()
            onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onAuthError = { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                },
                scope = scope,
            )
        }
        val wrongAccount = !signedInEmail.isNullOrBlank() &&
            !isAuthorizedCloudEmail(signedInEmail)
        if (wrongAccount) {
            performSignOut(credentialManager, scope) { launchSignIn() }
        } else {
            launchSignIn()
        }
    }

    val bottomNavTabs = remember(teacherRole) {
        when (teacherRole) {
            TeacherRole.ADMIN -> listOf(
                ConsoleTab.HOME,
                ConsoleTab.PANTAU,
                ConsoleTab.PENGAWAS,
                ConsoleTab.SOAL,
                ConsoleTab.PENGATURAN,
            )
            TeacherRole.PENGAWAS -> listOf(
                ConsoleTab.HOME,
                ConsoleTab.PANTAU,
                ConsoleTab.RANKING,
                ConsoleTab.PENGATURAN,
            )
            TeacherRole.PEMBIMBING -> listOf(
                ConsoleTab.HOME,
                ConsoleTab.PANTAU,
                ConsoleTab.RANKING,
                ConsoleTab.MADRASAH,
            )
            TeacherRole.NONE -> listOf(ConsoleTab.HOME, ConsoleTab.PANTAU)
        }
    }

    val onlinePengawasCount = remember(pengawasRows) { pengawasRows.count { it.isOnline } }
    val suspiciousPesanCount = remember(pesanAuditLogs, allExamKeysForAdmin) {
        pesanAuditLogs.count { log ->
            log.suspectedKeyLeak || log.blocked ||
                ChatKeyLeakDetector.matchAgainstAnswerKeys(
                    log.text,
                    allExamKeysForAdmin[log.ujianId].orEmpty(),
                ).isNotEmpty()
        }
    }
    val violationParticipantCount = remember(monitorRows) { monitorRows.count { it.pelanggaran > 0L || it.darurat > 0L } }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
            ) {
                bottomNavTabs.forEach { tab ->
                    val (label, icon, badgeCount) = when (tab) {
                        ConsoleTab.HOME -> Triple("Menu", Icons.Default.Dashboard, 0)
                        ConsoleTab.PANTAU -> Triple("Pantau", Icons.Default.Visibility, violationParticipantCount)
                        ConsoleTab.PENGAWAS -> Triple("Pengawas", Icons.Default.SupervisorAccount, if (suspiciousPesanCount > 0) suspiciousPesanCount else onlinePengawasCount)
                        ConsoleTab.RANKING -> Triple("Ranking", Icons.Default.EmojiEvents, 0)
                        ConsoleTab.MADRASAH -> Triple("Madrasah", Icons.Default.School, 0)
                        ConsoleTab.ANALISIS -> Triple("Analisis", Icons.Default.Analytics, 0)
                        ConsoleTab.SOAL -> Triple("Soal", Icons.Default.Quiz, 0)
                        ConsoleTab.PENGATURAN -> Triple("Atur", Icons.Default.Settings, 0)
                    }
                    NavigationBarItem(
                        selected = selectedTabType == tab,
                        onClick = { selectedTabType = tab },
                        icon = {
                            if (badgeCount > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge(
                                            containerColor = if (tab == ConsoleTab.PANTAU) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                Color(0xFF16A34A)
                                            },
                                        ) {
                                            Text("$badgeCount")
                                        }
                                    }
                                ) {
                                    Icon(icon, contentDescription = label)
                                }
                            } else {
                                Icon(icon, contentDescription = label)
                            }
                        },
                        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("bottom_nav_${tab.name.lowercase()}"),
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 920.dp)
                    .fillMaxSize(),
            ) {
                // Sleek Compact Role Header
                val roleAccent = when (teacherRole) {
                    TeacherRole.ADMIN -> MaterialTheme.colorScheme.primary
                    TeacherRole.PEMBIMBING -> Color(0xFF0284C7)
                    else -> Color(0xFF0D9488)
                }
                val headerBrush = Brush.horizontalGradient(
                    colors = listOf(
                        roleAccent.copy(alpha = if (isDarkTheme) 0.24f else 0.12f),
                        MaterialTheme.colorScheme.surface,
                    )
                )
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .background(headerBrush)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                if (selectedTabType != ConsoleTab.HOME) {
                                    IconButton(
                                        onClick = { selectedTabType = ConsoleTab.HOME },
                                        modifier = Modifier.testTag("back_to_icon_menu_button"),
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Kembali ke Menu Utama",
                                            tint = roleAccent,
                                        )
                                    }
                                } else {
                                    TsamacoLogoMark(size = 34.dp)
                                }
                                Column {
                                    val headerTitle = when {
                                        selectedTabType == ConsoleTab.HOME && teacherRole == TeacherRole.ADMIN -> "Admin CBT"
                                        selectedTabType == ConsoleTab.HOME && teacherRole == TeacherRole.PEMBIMBING -> "Pembimbing"
                                        selectedTabType == ConsoleTab.HOME -> "Pengawas"
                                        selectedTabType == ConsoleTab.PANTAU -> "Pantau Peserta"
                                        selectedTabType == ConsoleTab.PENGAWAS -> "Monitor Pengawas"
                                        selectedTabType == ConsoleTab.RANKING -> "Ranking Nilai"
                                        selectedTabType == ConsoleTab.MADRASAH -> "Rekap Madrasah"
                                        selectedTabType == ConsoleTab.ANALISIS -> "Analisis Soal"
                                        selectedTabType == ConsoleTab.SOAL -> "Bank & Buat Soal"
                                        else -> "Pengaturan Ujian"
                                    }
                                    Text(
                                        text = headerTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(if (isCloudConnected) Color(0xFF16A34A) else Color(0xFFD97706))
                                        )
                                        Text(
                                            text = when {
                                                isCloudConnected && isAdmin -> "Cloud Online"
                                                isCloudConnected -> "Cloud Pusat Aktif • Realtime"
                                                !isAdmin && uiState.offlineModePreferred -> "Mode Offline (Lobby)"
                                                !isAdmin -> "Menunggu Cloud Pusat"
                                                else -> "Mode Lokal"
                                            } + (if (selectedTabType != ConsoleTab.HOME && selectedExam != null) " • ${selectedExam.mapel.ifBlank { selectedExam.judul }}" else ""),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = IbmPlexMonoFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (isAdmin) {
                                    IconButton(
                                        onClick = {
                                            if (isCloudConnected) {
                                                onSyncLocalToCloud()
                                            } else {
                                                launchCloudSignIn()
                                            }
                                        },
                                        enabled = !uiState.isBusy,
                                        modifier = Modifier.testTag(if (isCloudConnected) "sync_local_to_cloud_button" else "connect_cloud_database_button"),
                                    ) {
                                        Icon(
                                            if (isCloudConnected) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                            contentDescription = if (isCloudConnected) "Sinkron Lokal ke Cloud" else "Hubungkan Cloud",
                                            tint = if (isCloudConnected) Color(0xFF16A34A) else Color(0xFFD97706),
                                        )
                                    }
                                    IconButton(
                                        onClick = { showStorageInfo = true },
                                        modifier = Modifier.testTag("storage_info_button"),
                                    ) {
                                        Icon(
                                            Icons.Default.Storage,
                                            contentDescription = "Info Penyimpanan Lokal dan Cloud",
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                DayNightToggleButton(
                                    isDark = isDarkTheme,
                                    onToggle = onToggleTheme,
                                    showLabel = false,
                                )
                                IconButton(
                                    onClick = { showConfirmExitStaff = true },
                                    modifier = Modifier.testTag("teacher_sign_out_button"),
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ExitToApp,
                                        contentDescription = "Keluar akun staf",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }

                        // Compact Exam Selector (shown on Hub and data screens where switching matters)
                        val canSwitchExams = isAdmin || (isPembimbing && uiState.supervisedMapelId == "all")
                        if (selectedTabType != ConsoleTab.PENGAWAS) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    Surface(
                                        onClick = { if (canSwitchExams) examDropdownOpen = true },
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("teacher_exam_selector"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                Icons.Default.Folder,
                                                contentDescription = null,
                                                tint = roleAccent,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            val labelPrefix = selectedExam?.let {
                                                val suffixCount = if (it.jumlahSoal == 0L && it.formUrl.isNotBlank()) "Link" else "${it.jumlahSoal} soal"
                                                val folderTag = resolveExamFolderName(it)
                                                "[$folderTag] ${it.judul.ifBlank { it.mapel }} • $suffixCount"
                                            } ?: if (allExams.isEmpty()) "Belum ada ujian" else "Pilih Ujian"
                                            Text(
                                                text = labelPrefix,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (selectedExam != null) {
                                                Surface(
                                                    color = if (selectedExam.aktif) Color(0xFFDCFCE7) else MaterialTheme.colorScheme.surfaceVariant,
                                                    shape = RoundedCornerShape(6.dp),
                                                ) {
                                                    Text(
                                                        text = if (selectedExam.aktif) "BUKA" else "TUTUP",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (selectedExam.aktif) Color(0xFF166534) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    )
                                                }
                                            }
                                            if (canSwitchExams) {
                                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }

                                    if (canSwitchExams) {
                                        DropdownMenu(
                                            expanded = examDropdownOpen,
                                            onDismissRequest = { examDropdownOpen = false },
                                        ) {
                                            allExams.forEach { exam ->
                                                DropdownMenuItem(
                                                    text = {
                                                        val countLabel = if (exam.jumlahSoal == 0L && exam.formUrl.isNotBlank()) {
                                                            "Tautan Soal"
                                                        } else {
                                                            "${exam.jumlahSoal} soal"
                                                        }
                                                        val folderTag = resolveExamFolderName(exam)
                                                        Text(
                                                            "[$folderTag] ${exam.judul.ifBlank { exam.mapel }} ($countLabel)${if (exam.aktif) " [BUKA]" else ""}"
                                                        )
                                                    },
                                                    onClick = {
                                                        onSelectExam(exam.id)
                                                        examDropdownOpen = false
                                                    },
                                                )
                                            }
                                            if (isAdmin) {
                                                HorizontalDivider()
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null) },
                                                    text = { Text("Buat Paket / Folder Soal Baru") },
                                                    onClick = {
                                                        examDropdownOpen = false
                                                        showCreateCustomExam = true
                                                    },
                                                )
                                                if (allExams.isNotEmpty()) {
                                                    DropdownMenuItem(
                                                        leadingIcon = {
                                                            Icon(
                                                                Icons.Default.Delete,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.error,
                                                            )
                                                        },
                                                        text = {
                                                            Text(
                                                                "Hapus Mapel / Paket...",
                                                                color = MaterialTheme.colorScheme.error,
                                                            )
                                                        },
                                                        onClick = {
                                                            examDropdownOpen = false
                                                            showDeleteMapelDialog = true
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        leadingIcon = {
                                                            Icon(
                                                                Icons.Default.Folder,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.error,
                                                            )
                                                        },
                                                        text = {
                                                            Text(
                                                                "Hapus Folder Soal...",
                                                                color = MaterialTheme.colorScheme.error,
                                                            )
                                                        },
                                                        onClick = {
                                                            examDropdownOpen = false
                                                            showDeleteFolderDialog = true
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (isAdmin && selectedExam != null) {
                                    IconButton(
                                        onClick = { confirmDeleteSelectedExam = true },
                                        enabled = !uiState.isBusy,
                                        modifier = Modifier.testTag("delete_selected_exam_button"),
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Hapus paket atau tautan soal terpilih",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }

                        if (isPembimbing && selectedTabType == ConsoleTab.HOME) {
                            OutlinedTextField(
                                value = uiState.pembimbingMadrasahFilter,
                                onValueChange = onUpdatePembimbingMadrasahFilter,
                                placeholder = { Text("Filter Asal Madrasah Binaan (kosong = semua)", style = MaterialTheme.typography.bodySmall) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                trailingIcon = {
                                    if (uiState.pembimbingMadrasahFilter.isNotEmpty()) {
                                        IconButton(onClick = { onUpdatePembimbingMadrasahFilter("") }) {
                                            Icon(Icons.Default.Close, contentDescription = "Tampilkan semua madrasah", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pembimbing_console_madrasah_filter"),
                            )
                        }
                    }
                }

                if (uiState.isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                val shareCsv: (String, String, String) -> Unit = { subject, chooserTitle, csvContent ->
                    StaffExternalIntentGuard.markLaunchingExternal()
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/csv"
                        putExtra(Intent.EXTRA_SUBJECT, subject)
                        putExtra(Intent.EXTRA_TEXT, csvContent)
                    }
                    context.startActivity(Intent.createChooser(sendIntent, chooserTitle))
                }

                when (selectedTabType) {
                    ConsoleTab.HOME -> TeacherIconMenuHub(
                        teacherRole = teacherRole,
                        isCloudConnected = isCloudConnected,
                        signedInEmail = signedInEmail,
                        cloudHubStatus = cloudHubStatus,
                        offlineModePreferred = uiState.offlineModePreferred,
                        selectedExam = selectedExam,
                        allExamsCount = allExams.size,
                        monitorRows = monitorRows,
                        pengawasRows = pengawasRows,
                        rankingCount = rankingRows.size,
                        madrasahCount = madrasahRecapRows.size,
                        analysisCount = itemAnalysisRows.size,
                        questionCount = if (isAdmin || selectedExam?.aktif == true) questions.size else (selectedExam?.jumlahSoal?.toInt() ?: 0),
                        isBusy = uiState.isBusy,
                        onOpenTab = { selectedTabType = it },
                        onConnectCloud = launchCloudSignIn,
                        onSyncLocalToCloud = onSyncLocalToCloud,
                        onVerifyKeys = {
                            if (isAdmin) onVerifyKeys(true) else onConnectCloudAdmin()
                        },
                        onPrepareTwelveMapel = onPrepareTwelveMapel,
                        onLoadSeedKeNuAn = onLoadSeedKeNuAn,
                        onImportWordExcel = launchJsonOrAllImport,
                        onOpenMessagePicker = { showMessageRecipientPicker = true },
                        onOpenDeleteMapel = { showDeleteMapelDialog = true },
                        onOpenDeleteFolder = { showDeleteFolderDialog = true },
                        onOpenCreatePackage = { showCreateCustomExam = true },
                        onOpenStorageInfo = { showStorageInfo = true },
                    )

                    ConsoleTab.PANTAU -> TeacherMonitorTab(
                        selectedExam = selectedExam,
                        rows = monitorRows,
                        violationLogsByUid = participantViolationLogsMap,
                        isReadOnly = isPembimbing,
                        canRekap = isAdmin || !isCloudConnected,
                        canBroadcast = isAdmin || isPengawas,
                        onBroadcastClick = { showBroadcastDialog = true },
                        onRekapNow = { onRekapNow(false) },
                        onExportCsv = {
                            if (selectedExam != null) {
                                shareCsv(
                                    "Rekap Nilai ${selectedExam.mapel}",
                                    "Bagikan Rekap Nilai CSV",
                                    ExamImporter.buildCsvScoreReport(selectedExam, monitorRows),
                                )
                            }
                        },
                        onInspectRow = { row ->
                            onSelectParticipantForLogs(row.uid)
                            participantActionRow = row
                        },
                    )

                    ConsoleTab.PENGAWAS -> TeacherPengawasTab(
                        selectedExam = selectedExam,
                        pengawasRows = pengawasRows,
                        pesanAuditLogs = pesanAuditLogs,
                        allExamKeysForAdmin = allExamKeysForAdmin,
                        onMessagePengawas = { row -> messageTargetPengawasRow = row },
                        onDeleteLog = { row -> confirmDeletePengawasRow = row },
                        onDeletePesanLog = { row -> confirmDeletePesanLog = row },
                    )

                    ConsoleTab.RANKING -> TeacherRankingTab(
                        selectedExam = selectedExam,
                        rankingRows = rankingRows,
                        canRekap = isAdmin || !isCloudConnected,
                        onRekapNow = { onRekapNow(false) },
                        onExportRankingCsv = {
                            if (selectedExam != null) {
                                shareCsv(
                                    "Ranking ${selectedExam.mapel}",
                                    "Bagikan Ranking CSV",
                                    ExamImporter.buildRankingCsv(selectedExam, rankingRows),
                                )
                            }
                        },
                        onPrintCertificate = { rankRow ->
                            printCertificateForRow(rankRow.row, rankRow.predikat)
                        },
                    )

                    ConsoleTab.MADRASAH -> TeacherMadrasahTab(
                        selectedExam = selectedExam,
                        madrasahRows = madrasahRecapRows,
                        onExportMadrasahCsv = {
                            if (selectedExam != null) {
                                shareCsv(
                                    "Rekap Madrasah ${selectedExam.mapel}",
                                    "Bagikan Rekap Madrasah CSV",
                                    ExamImporter.buildMadrasahRecapCsv(selectedExam, madrasahRecapRows),
                                )
                            }
                        },
                    )

                    ConsoleTab.ANALISIS -> TeacherItemAnalysisTab(
                        selectedExam = selectedExam,
                        analysisRows = itemAnalysisRows,
                        onExportAnalysisCsv = {
                            if (selectedExam != null) {
                                shareCsv(
                                    "Analisis Butir Soal ${selectedExam.mapel}",
                                    "Bagikan Analisis Soal CSV",
                                    ExamImporter.buildItemAnalysisCsv(selectedExam, itemAnalysisRows),
                                )
                            }
                        },
                    )

                    ConsoleTab.SOAL -> TeacherBankTab(
                        selectedExam = selectedExam,
                        isAdmin = isAdmin,
                        questions = questions,
                        keysMap = keysMap,
                        wacanaMap = wacanaMap,
                        gambarMap = gambarMap,
                        isBusy = uiState.isBusy,
                        onOpenWordImport = launchWordImport,
                        onOpenExcelImport = launchExcelImport,
                        onOpenJsonImport = launchJsonOrAllImport,
                        onLoadSeedKeNuAn = onLoadSeedKeNuAn,
                        onImportFromFormUrl = onImportFromFormUrl,
                        onAttachFormLink = onAttachFormLink,
                        onOpenImportGuide = { showImportGuide = true },
                        onOpenExportTemplates = { showExportTemplates = true },
                        onCreatePackageClick = { showCreateCustomExam = true },
                        onAddQuestion = { showCreateNewQuestion = true },
                        onEditQuestion = { editingQuestion = it },
                        onDeleteQuestion = onDeleteQuestion,
                    )

                    ConsoleTab.PENGATURAN -> TeacherSettingsTab(
                        exam = selectedExam,
                        isAdmin = isAdmin,
                        isBusy = uiState.isBusy,
                        hasEntryPassword = uiState.appEntryPasswordHash.isNotBlank(),
                        hasExitPassword = uiState.exitPasswordHash.isNotBlank(),
                        resetOnExitEnabled = uiState.resetOnExitEnabled,
                        onImportFromFormUrl = onImportFromFormUrl,
                        onVerifyKeys = onVerifyKeys,
                        onValidationError = { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        },
                        onSaveConfig = onSaveUjianConfig,
                        onToggleExamActive = onToggleExamActive,
                        onUpdateAppSecuritySettings = onUpdateAppSecuritySettings,
                    )
                }
            }

            // WhatsApp-style floating incoming violation alert banner for Pengawas & Admin
            val activeAlert = uiState.activeStaffViolationAlert
            AnimatedVisibility(
                visible = activeAlert != null && !isPembimbing,
                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(10f)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .widthIn(max = 520.dp)
                    .fillMaxWidth(),
            ) {
                if (activeAlert != null) {
                    val initials = remember(activeAlert.studentName) {
                        activeAlert.studentName
                            .trim()
                            .split(Regex("\\s+"))
                            .filter { it.isNotBlank() }
                            .take(2)
                            .joinToString("") { it.first().uppercaseChar().toString() }
                            .ifEmpty { "PS" }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                        shape = RoundedCornerShape(16.dp),
                        shadowElevation = 10.dp,
                        border = BorderStroke(1.5.dp, Color(0xFF00897B)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("staff_violation_wa_banner"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF00897B)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = initials,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        Icons.Default.NotificationsActive,
                                        contentDescription = null,
                                        tint = Color(0xFF4DB6AC),
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "Peringatan Pelanggaran (${activeAlert.count}/${activeAlert.maxLimit})",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF80CBC4),
                                        maxLines = 1,
                                    )
                                }
                                Text(
                                    text = activeAlert.studentName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val detailNote = activeAlert.violationText +
                                    if (activeAlert.maxLimit > 0 && activeAlert.count >= activeAlert.maxLimit) {
                                        " — Ujian selesai & keluar otomatis"
                                    } else {
                                        ""
                                    }
                                Text(
                                    text = "${activeAlert.mapel}${if (activeAlert.asalMadrasah.isNotBlank()) " • ${activeAlert.asalMadrasah}" else ""} — $detailNote",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.85f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                TextButton(
                                    onClick = {
                                        val matchRow = monitorRows.firstOrNull { it.uid == activeAlert.uid }
                                        onDismissStaffAlert()
                                        if (matchRow != null) {
                                            onSelectParticipantForLogs(matchRow.uid)
                                            participantActionRow = matchRow
                                        }
                                    },
                                    modifier = Modifier.testTag("staff_wa_banner_view_button"),
                                ) {
                                    Text(
                                        text = "Lihat",
                                        color = Color(0xFF80CBC4),
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                TextButton(
                                    onClick = onDismissStaffAlert,
                                    modifier = Modifier.testTag("staff_wa_banner_dismiss_button"),
                                ) {
                                    Text(
                                        text = "Tutup",
                                        color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.75f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class MonitorFilter(val label: String) {
    SEMUA("Semua"),
    MENGERJAKAN("Mengerjakan"),
    SELESAI("Selesai"),
    ONLINE("Online"),
    TERKUNCI("Terkunci"),
    PELANGGARAN("Pelanggaran"),
}

@Composable
private fun TeacherMonitorTab(
    selectedExam: UjianDoc?,
    rows: List<MonitorRow>,
    violationLogsByUid: Map<String, List<PelanggaranLog>> = emptyMap(),
    isReadOnly: Boolean = false,
    canRekap: Boolean = !isReadOnly,
    canBroadcast: Boolean = false,
    onBroadcastClick: () -> Unit = {},
    onRekapNow: () -> Unit,
    onExportCsv: () -> Unit,
    onInspectRow: (MonitorRow) -> Unit,
) {
    val activeCount = rows.count { it.status == "Mengerjakan" }
    val onlineCount = rows.count { it.isOnline }
    val finishedCount = rows.count { it.status == "Selesai" }
    val totalPelanggaran = rows.sumOf { it.pelanggaran }
    val gradedRows = rows.mapNotNull { it.nilai }
    val avgNilai = if (gradedRows.isNotEmpty()) gradedRows.average() else null

    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(MonitorFilter.SEMUA) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID")) }
    val timeSecFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.forLanguageTag("id-ID")) }

    val lockedCount = rows.count { !it.deviceId.isNullOrBlank() || it.adminLocked }
    val filteredRows = remember(rows, searchQuery, filter) {
        val q = searchQuery.trim().lowercase()
        rows.filter { row ->
            val matchesQuery = q.isEmpty() ||
                row.nama.lowercase().contains(q) ||
                row.asalMadrasah.lowercase().contains(q) ||
                row.mapelLogin.lowercase().contains(q)
            val matchesFilter = when (filter) {
                MonitorFilter.SEMUA -> true
                MonitorFilter.MENGERJAKAN -> row.status == "Mengerjakan"
                MonitorFilter.SELESAI -> row.status == "Selesai"
                MonitorFilter.ONLINE -> row.isOnline
                MonitorFilter.TERKUNCI -> !row.deviceId.isNullOrBlank() || row.adminLocked
                MonitorFilter.PELANGGARAN -> row.pelanggaran > 0 || row.darurat > 0
            }
            matchesQuery && matchesFilter
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (selectedExam == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (isReadOnly) {
                        "Belum ada ujian aktif yang tersedia untuk dipantau."
                    } else {
                        "Tekan '12 Mapel' atau 'Data Uji Ke-NU-an' di atas untuk mulai menyiapkan ujian."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return
        }

        if (isReadOnly) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Mode Pembimbing (lihat-saja): ketuk kartu peserta untuk membuka Kartu Detail (progres, nilai, sertifikat PDF, dan log pelanggaran).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(10.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SummaryMetricBox("Peserta", "${rows.size}", Modifier.weight(1f))
            SummaryMetricBox("Online", "$onlineCount/$activeCount", Modifier.weight(1f))
            SummaryMetricBox("Selesai", "$finishedCount", Modifier.weight(1f))
            SummaryMetricBox("Pelanggaran", "$totalPelanggaran", Modifier.weight(1f))
        }

        if (avgNilai != null) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Rata-rata Nilai (${gradedRows.size} ternilai)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "%.1f".format(avgNilai) + if (selectedExam.skema == "poin") " pts" else " / 100",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = IbmPlexMonoFamily),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!isReadOnly && canRekap) {
                Button(
                    onClick = onRekapNow,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("rekap_sekarang_button"),
                ) {
                    Text("Rekap Sekarang")
                }
            }
            OutlinedButton(
                onClick = onExportCsv,
                enabled = rows.isNotEmpty(),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("export_csv_button"),
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("Ekspor CSV")
            }
        }
        if (canBroadcast && rows.isNotEmpty()) {
            Button(
                onClick = onBroadcastClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF00897B),
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("monitor_broadcast_message_button"),
            ) {
                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("Kirim Pesan ke Semua Peserta (${rows.size})")
            }
        }

        if (rows.isNotEmpty()) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Cari nama siswa / madrasah...", style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Hapus pencarian", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("monitor_search_input"),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MonitorFilter.entries.forEach { item ->
                    val count = when (item) {
                        MonitorFilter.SEMUA -> rows.size
                        MonitorFilter.MENGERJAKAN -> activeCount
                        MonitorFilter.SELESAI -> finishedCount
                        MonitorFilter.ONLINE -> onlineCount
                        MonitorFilter.TERKUNCI -> lockedCount
                        MonitorFilter.PELANGGARAN -> rows.count { it.pelanggaran > 0 || it.darurat > 0 }
                    }
                    FilterChip(
                        selected = filter == item,
                        onClick = { filter = item },
                        label = { Text("${item.label} ($count)") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }

        if (rows.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Belum ada peserta pada ${selectedExam.mapel.ifBlank { selectedExam.judul }}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else if (filteredRows.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Tidak ada peserta yang sesuai filter.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filteredRows, key = { it.uid }) { row ->
                    val progressRatio = if (row.total > 0) {
                        (row.terjawab.toFloat() / row.total.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val completionPct = if (row.total > 0) ((row.terjawab * 100) / row.total).coerceIn(0, 100) else 0
                    val hasAlert = row.pelanggaran > 0 || row.darurat > 0
                    val borderColor = if (hasAlert && row.status != "Selesai") {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                    val initials = row.nama.trim()
                        .split(Regex("\\s+"))
                        .filter { it.isNotBlank() }
                        .take(2)
                        .joinToString("") { it.first().uppercaseChar().toString() }
                        .ifBlank { "P" }

                    Surface(
                        onClick = { onInspectRow(row) },
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        tonalElevation = 1.dp,
                        border = BorderStroke(1.dp, borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("monitor_card_${row.uid}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (row.status == "Selesai") {
                                                MaterialTheme.colorScheme.primary
                                            } else if (row.isOnline) {
                                                MaterialTheme.colorScheme.secondary
                                            } else {
                                                MaterialTheme.colorScheme.outline
                                            }
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = initials,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = row.nama,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val madrasahLabel = row.asalMadrasah.ifBlank { "Madrasah belum diisi" }
                                    val mapelDisplay = row.mapelLogin.ifBlank { row.mapel.ifBlank { selectedExam.mapel } }
                                    val isFromLink = selectedExam.bidang == "form" ||
                                        selectedExam.formUrl.isNotBlank() ||
                                        mapelDisplay.contains("link", ignoreCase = true)
                                    val sourceNote = if (isFromLink && !mapelDisplay.contains("(Link)", ignoreCase = true)) {
                                        "$mapelDisplay (Link)"
                                    } else {
                                        mapelDisplay
                                    }
                                    Text(
                                        text = if (sourceNote.isNotBlank()) "$madrasahLabel • $sourceNote" else madrasahLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Surface(
                                            color = if (row.isOnline) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                            shape = RoundedCornerShape(4.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (row.isOnline) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
                                                        ),
                                                )
                                                Text(
                                                    text = if (row.isOnline) "Online" else "Offline",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (row.isOnline) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        Surface(
                                            color = if (row.status == "Selesai") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                                            shape = RoundedCornerShape(4.dp),
                                        ) {
                                            Text(
                                                text = row.status,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (row.status == "Selesai") MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                        if (!row.deviceId.isNullOrBlank()) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                shape = RoundedCornerShape(4.dp),
                                            ) {
                                                Text(
                                                    text = "Terkunci",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                        if (row.adminLocked) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.errorContainer,
                                                shape = RoundedCornerShape(4.dp),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Default.Lock,
                                                        contentDescription = "Layar dikunci Admin",
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(11.dp),
                                                    )
                                                    Text(
                                                        text = "Blur",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.error,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (row.nilai != null) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(8.dp),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            horizontalAlignment = Alignment.End,
                                        ) {
                                            Text(
                                                text = if (selectedExam.skema == "poin") {
                                                    "${row.nilai.toInt()} pts"
                                                } else {
                                                    "${row.nilai}"
                                                },
                                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = IbmPlexMonoFamily),
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            )
                                            if (row.persen != null) {
                                                Text(
                                                    text = "${row.persen}%",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LinearProgressIndicator(
                                    progress = { progressRatio },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "$completionPct% • Jawab ${row.terjawab}/${row.total} • Ragu ${row.raguCount} • Kosong ${row.belumTerjawab}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = IbmPlexMonoFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (row.sisaDetik != null) {
                                        Text(
                                            text = "%02d:%02d (+%dm)".format(row.sisaDetik / 60L, row.sisaDetik % 60L, row.tambahMenit),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = IbmPlexMonoFamily),
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }

                            val maxViolationLimit = resolveMaxViolations(selectedExam.antiCurang, selectedExam.batas)
                            val pelanggaranLabel = if (maxViolationLimit > 0) {
                                "Pelanggaran: ${row.pelanggaran}/$maxViolationLimit • Darurat: ${row.darurat}/2"
                            } else {
                                "Pelanggaran: ${row.pelanggaran} • Darurat: ${row.darurat}/2"
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = pelanggaranLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (hasAlert) FontWeight.Bold else FontWeight.Normal,
                                    color = if (hasAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (row.benar != null) {
                                    Text(
                                        text = "B:${row.benar} • Seb:${row.sebagian ?: 0} • S:${row.salah ?: 0}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = IbmPlexMonoFamily),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }

                            val startText = row.mulaiMs?.let { "Mulai ${timeFmt.format(Date(it))}" } ?: "Belum mulai"
                            val seenText = if (row.lastSeenMs > 0L) "Aktif ${timeFmt.format(Date(row.lastSeenMs))}" else "-"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "$startText • $seenText",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = "Kartu Detail",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Icon(
                                            Icons.Default.ChevronRight,
                                            contentDescription = "Buka kartu detail ${row.nama}",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }

                            val cardLogs = violationLogsByUid[row.uid].orEmpty()
                            if (hasAlert && cardLogs.isNotEmpty()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text(
                                            text = "Detail Pelanggaran (ketuk kartu untuk riwayat lengkap):",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                        val chronological = cardLogs.sortedBy { it.t?.toDate()?.time ?: 0L }
                                        val visibleLogs = if (chronological.size > 3) chronological.takeLast(3) else chronological
                                        val startIdx = (chronological.size - visibleLogs.size) + 1
                                        visibleLogs.forEachIndexed { offset, log ->
                                            val logTime = log.t?.toDate()?.let { timeSecFmt.format(it) } ?: "-"
                                            Text(
                                                text = "#${startIdx + offset} ${log.jenis} (${log.detik} dtk) • $logTime",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = IbmPlexMonoFamily),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TeacherBankTab(
    selectedExam: UjianDoc?,
    isAdmin: Boolean,
    questions: List<SoalDoc>,
    keysMap: Map<String, List<String>>,
    wacanaMap: Map<String, String>,
    gambarMap: Map<String, String>,
    isBusy: Boolean,
    onOpenWordImport: () -> Unit,
    onOpenExcelImport: () -> Unit,
    onOpenJsonImport: () -> Unit,
    onLoadSeedKeNuAn: () -> Unit,
    onImportFromFormUrl: (String) -> Unit,
    onAttachFormLink: (String) -> Unit,
    onOpenImportGuide: () -> Unit,
    onOpenExportTemplates: () -> Unit,
    onCreatePackageClick: () -> Unit,
    onAddQuestion: () -> Unit,
    onEditQuestion: (SoalDoc) -> Unit,
    onDeleteQuestion: (no: Long, docId: String) -> Unit,
) {
    if (selectedExam == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Pilih atau siapkan mapel terlebih dahulu.")
        }
        return
    }

    var showImportPanel by remember(selectedExam.id) { mutableStateOf(questions.isEmpty()) }
    var showLinkPanel by remember(selectedExam.id) { mutableStateOf(questions.isEmpty() && selectedExam.formUrl.isNotBlank()) }
    var linkUrlInput by remember(selectedExam.id, selectedExam.formUrl) {
        mutableStateOf(selectedExam.formUrl)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "bank_header_actions") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${questions.size} soal tersimpan",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    if (isAdmin) {
                        Button(
                            onClick = onAddQuestion,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.testTag("add_question_button"),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Tambah Soal")
                        }
                    }
                }

                if (!isAdmin) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Mode Pengawas: Anda dapat meninjau bank soal pada mapel ini. Penambahan/penghapusan soal, impor Word/Excel, dan verifikasi kunci hanya tersedia untuk Admin.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { showImportPanel = !showImportPanel },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (showImportPanel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .testTag("toggle_import_panel_button"),
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Impor File", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            Spacer(Modifier.size(2.dp))
                            Icon(
                                if (showImportPanel) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        OutlinedButton(
                            onClick = { showLinkPanel = !showLinkPanel },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (showLinkPanel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .testTag("toggle_link_panel_button"),
                        ) {
                            Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Dari Link", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            Spacer(Modifier.size(2.dp))
                            Icon(
                                if (showLinkPanel) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    AnimatedVisibility(visible = showImportPanel) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "Impor Bank Soal (Word, Excel & JSON)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = "Mendukung .docx (tag atau nomor 1. A-E), Excel .xlsx/.csv, dan .json",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    TextButton(
                                        onClick = onOpenImportGuide,
                                        modifier = Modifier.testTag("import_format_guide_button"),
                                    ) {
                                        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Panduan")
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Button(
                                        onClick = onOpenWordImport,
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp)
                                            .testTag("import_word_button"),
                                    ) {
                                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("Impor Word (.docx)", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedButton(
                                        onClick = onOpenExcelImport,
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp)
                                            .testTag("import_excel_button"),
                                    ) {
                                        Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("Impor Excel (.xlsx/.csv)", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = onOpenJsonImport,
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                            .testTag("import_json_button"),
                                    ) {
                                        Text("Impor JSON", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = onLoadSeedKeNuAn,
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp),
                                    ) {
                                        Text("Muat Data Uji", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = onOpenExportTemplates,
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .testTag("open_export_templates_button"),
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.size(5.dp))
                                        Text("Ekspor Template", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = onCreatePackageClick,
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .testTag("create_package_folder_button"),
                                    ) {
                                        Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.size(5.dp))
                                        Text("Buat Folder/Paket", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = showLinkPanel) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Link,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "Soal dari Link (Google Form / Sheets / Docs / PDF)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                OutlinedTextField(
                                    value = linkUrlInput,
                                    onValueChange = { linkUrlInput = it },
                                    label = { Text("Tempel Link Google Form / Sheets / Docs / PDF") },
                                    placeholder = { Text("https://docs.google.com/forms/...") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("bank_form_url_input"),
                                )
                                Text(
                                    text = "Tarik butir soal publik ke database CBT atau tautkan link langsung.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Button(
                                        onClick = { onImportFromFormUrl(linkUrlInput) },
                                        enabled = linkUrlInput.isNotBlank() && !isBusy,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .testTag("bank_pull_from_link_button"),
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Tarik ke Bank Soal", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { onAttachFormLink(linkUrlInput) },
                                        enabled = linkUrlInput.isNotBlank() && !isBusy,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .testTag("bank_attach_link_button"),
                                    ) {
                                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Tautkan Link", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                }
                                if (selectedExam.formUrl.isNotBlank()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Tautan aktif terpasang pada mapel ini.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(
                                            onClick = {
                                                linkUrlInput = ""
                                                onAttachFormLink("")
                                            },
                                            enabled = !isBusy,
                                        ) {
                                            Text("Hapus Tautan", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (questions.isEmpty()) {
            item(key = "empty_bank_notice") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = when {
                            selectedExam.formUrl.isNotBlank() ->
                                "Tautan soal terhubung: ${selectedExam.formUrl}. Siswa dapat langsung mengerjakannya di tampilan CBT terkunci, atau gunakan 'Tarik ke Bank Soal' di panel 'Dari Link'."
                            isAdmin ->
                                "Belum ada soal di ${selectedExam.mapel.ifBlank { selectedExam.judul }}. Gunakan Impor File, Dari Link, atau '+ Tambah Soal'."
                            else ->
                                "Belum ada soal tersimpan pada ${selectedExam.mapel.ifBlank { selectedExam.judul }}."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(questions, key = { it.docId }) { soal ->
                val keyList = keysMap[soal.no.toString()].orEmpty()
                val wacanaText = if (soal.wacanaId.isNotBlank()) wacanaMap[soal.wacanaId].orEmpty() else ""

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Soal #${soal.no} • Kunci: ${keyList.joinToString(",").ifEmpty { "-" }}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = IbmPlexMonoFamily),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (isAdmin) {
                                Row {
                                    IconButton(onClick = { onEditQuestion(soal) }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit soal ${soal.no}")
                                    }
                                    IconButton(onClick = { onDeleteQuestion(soal.no, soal.docId) }) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Hapus soal ${soal.no}",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }

                        if (wacanaText.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    text = "Wacana: ${wacanaText.take(120)}${if (wacanaText.length > 120) "..." else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(8.dp),
                                )
                            }
                        }

                        RichExamContent(rawText = soal.teks, gambarMap = gambarMap)

                        soal.opsi.forEach { (k, v) ->
                            val isK = keyList.contains(k)
                            Text(
                                text = "$k. $v",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (isK) FontWeight.Bold else FontWeight.Normal,
                                color = if (isK) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TeacherSettingsTab(
    exam: UjianDoc?,
    isAdmin: Boolean,
    isBusy: Boolean,
    hasEntryPassword: Boolean,
    hasExitPassword: Boolean,
    resetOnExitEnabled: Boolean,
    onImportFromFormUrl: (String) -> Unit,
    onVerifyKeys: (Boolean) -> Unit,
    onValidationError: (String) -> Unit,
    onSaveConfig: (UjianDoc) -> Unit,
    onToggleExamActive: (ujianId: String, active: Boolean) -> Unit = { _, _ -> },
    onUpdateAppSecuritySettings: (
        appEntryPasswordPlain: String?,
        clearEntryPassword: Boolean,
        exitPasswordPlain: String?,
        clearExitPassword: Boolean,
        resetOnExit: Boolean,
    ) -> Unit,
) {
    if (exam == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Pilih mapel terlebih dahulu.")
        }
        return
    }
    var showQrGenerator by remember { mutableStateOf(false) }
    var appEntryPassInput by remember { mutableStateOf("") }
    var clearEntryPass by remember { mutableStateOf(false) }
    var appExitPassInput by remember { mutableStateOf("") }
    var clearExitPass by remember { mutableStateOf(false) }
    var resetOnExit by remember(resetOnExitEnabled) { mutableStateOf(resetOnExitEnabled) }

    if (showQrGenerator) {
        QrGeneratorDialog(
            initialUrl = exam.formUrl,
            onDismiss = { showQrGenerator = false },
            onFeedback = onValidationError,
        )
    }

    var judul by remember(exam.id, exam.judul) { mutableStateOf(exam.judul) }
    var folder by remember(exam.id, exam.folder) { mutableStateOf(exam.folder) }
    var durasiStr by remember(exam.id, exam.durasi) { mutableStateOf(exam.durasi.toString()) }
    var formUrl by remember(exam.id, exam.formUrl) { mutableStateOf(exam.formUrl) }
    var skema by remember(exam.id, exam.skema) { mutableStateOf(exam.skema) }
    var benarStr by remember(exam.id, exam.poin.benar) { mutableStateOf(exam.poin.benar.toString()) }
    var salahStr by remember(exam.id, exam.poin.salah) { mutableStateOf(exam.poin.salah.toString()) }
    var kosongStr by remember(exam.id, exam.poin.kosong) { mutableStateOf(exam.poin.kosong.toString()) }
    var aktif by remember(exam.id, exam.aktif, exam.kunciTerverifikasi) { mutableStateOf(exam.aktif) }
    var acakSoal by remember(exam.id, exam.acakSoal) { mutableStateOf(exam.acakSoal) }
    var acakOpsi by remember(exam.id, exam.acakOpsi) { mutableStateOf(exam.acakOpsi) }
    var tampilNilai by remember(exam.id, exam.tampilNilai) { mutableStateOf(exam.tampilNilai) }
    var antiCurang by remember(exam.id, exam.antiCurang) { mutableStateOf(exam.antiCurang) }
    var batasStr by remember(exam.id, exam.batas) {
        mutableStateOf(resolveMaxViolations(antiCurang = true, rawBatas = exam.batas).toString())
    }
    var pinDaruratBaru by remember(exam.id) { mutableStateOf("") }
    var hapusPin by remember(exam.id) { mutableStateOf(false) }
    var petunjukText by remember(exam.id, exam.petunjuk) { mutableStateOf(exam.petunjuk.joinToString("\n")) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Buka Akses Ujian Untuk Siswa", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (aktif) {
                                "Status saat ini: AKTIF (muncul di daftar ujian siswa)"
                            } else {
                                "Status saat ini: NONAKTIF (disembunyikan dari siswa)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (aktif) Color(0xFF166534) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = aktif,
                        onCheckedChange = { wantActive ->
                            if (wantActive && exam.jumlahSoal == 0L && formUrl.isBlank()) {
                                onValidationError("Tidak dapat mengaktifkan ujian yang masih memiliki 0 soal.")
                                aktif = false
                            } else {
                                aktif = wantActive
                                onToggleExamActive(exam.id, wantActive)
                            }
                        },
                        modifier = Modifier.testTag("toggle_exam_active"),
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                OutlinedTextField(
                    value = judul,
                    onValueChange = { judul = it },
                    label = { Text("Judul Ujian") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (isAdmin) {
                    OutlinedTextField(
                        value = folder,
                        onValueChange = { folder = it },
                        label = { Text("Folder Kelompok Soal") },
                        placeholder = { Text("Otomatis: ${resolveExamFolderName(exam.copy(folder = "", judul = judul))}") },
                        leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_folder_input"),
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FOLDER_SUGGESTIONS.forEach { suggestion ->
                            FilterChip(
                                selected = folder.equals(suggestion, ignoreCase = true),
                                onClick = { folder = suggestion },
                                label = { Text(suggestion, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                }

                if (isAdmin || exam.bidang == "form" || exam.formUrl.isNotBlank()) {
                    OutlinedTextField(
                        value = formUrl,
                        onValueChange = { formUrl = it },
                        label = { Text("Link Soal (Google Form / Sheets / Docs / JSON)") },
                        supportingText = {
                            Text("Tempel tautan publik Google Form, Google Sheets (Siapa saja yang memiliki link dapat melihat / Publish CSV), atau Google Docs (format [SOAL] atau 1. A-D). Soal ditampilkan di antarmuka CBT terkunci.")
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_form_url_input"),
                    )
                    if (isAdmin) {
                        OutlinedButton(
                            onClick = { onImportFromFormUrl(formUrl) },
                            enabled = formUrl.isNotBlank() && !isBusy,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("import_from_form_url_button"),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Tarik Soal dari Link (Form / Sheets / Docs)")
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = durasiStr,
                        onValueChange = { durasiStr = it.filter { c -> c.isDigit() } },
                        label = { Text("Durasi (menit)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = batasStr,
                        onValueChange = { raw ->
                            val digits = raw.filter { c -> c.isDigit() }.take(1)
                            batasStr = if (digits.isEmpty()) "" else digits.toIntOrNull()?.coerceIn(1, DEFAULT_MAX_VIOLATIONS)?.toString().orEmpty()
                        },
                        label = { Text("Batas Pelanggaran") },
                        supportingText = { Text("Maks ${DEFAULT_MAX_VIOLATIONS}x (otomatis selesai & keluar)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                Text("Skema Penilaian", style = MaterialTheme.typography.labelLarge)
                val previewBenar = benarStr.trim().replace('−', '-').replace('–', '-').toLongOrNull() ?: exam.poin.benar
                val previewSalah = salahStr.trim().replace('−', '-').replace('–', '-').toLongOrNull() ?: exam.poin.salah
                val previewKosong = kosongStr.trim().replace('−', '-').replace('–', '-').toLongOrNull() ?: exam.poin.kosong
                val poinBadge = "${if (previewBenar >= 0) "+$previewBenar" else "$previewBenar"}/$previewSalah/$previewKosong"
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { skema = "poin" },
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (skema == "poin") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        ),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Skema Poin ($poinBadge)", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = { skema = "persen" },
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (skema == "persen") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        ),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Skema Persen (0-100)", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (skema == "poin") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = benarStr,
                            onValueChange = { benarStr = it },
                            label = { Text("Benar") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = salahStr,
                            onValueChange = { salahStr = it },
                            label = { Text("Salah") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = kosongStr,
                            onValueChange = { kosongStr = it },
                            label = { Text("Kosong") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        text = "Rumus: (Benar × $previewBenar) + (Salah × $previewSalah) + (Kosong × $previewKosong). Setelah mengubah skema/kunci, tekan Rekap Nilai di tab Pantau.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "Rumus: Rata-rata skor tiap soal × 100 (mendukung kredit sebagian untuk pilihan ganda kompleks). Setelah mengubah skema/kunci, tekan Rekap Nilai di tab Pantau.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                SettingSwitchRow(
                    label = "Kunci Jawaban Terverifikasi",
                    checked = exam.kunciTerverifikasi,
                    enabled = isAdmin,
                    subtitle = if (isAdmin) {
                        "Wajib seluruh soal memiliki kunci jawaban sebelum diaktifkan"
                    } else {
                        "Khusus wewenang Admin"
                    },
                    onCheckedChange = { onVerifyKeys(it) },
                    switchTag = "toggle_kunci_terverifikasi",
                )
                SettingSwitchRow("Acak Urutan Soal", acakSoal) { acakSoal = it }
                SettingSwitchRow("Acak Pilihan Jawaban", acakOpsi) { acakOpsi = it }
                SettingSwitchRow("Tampilkan Nilai Setelah Selesai", tampilNilai) { tampilNilai = it }
                SettingSwitchRow("Anti-Curang (Blokir Screenshot, Nada & Deteksi Keluar)", antiCurang) { antiCurang = it }

                OutlinedTextField(
                    value = pinDaruratBaru,
                    onValueChange = {
                        pinDaruratBaru = it.filter { c -> c.isDigit() }.take(8)
                        if (pinDaruratBaru.isNotEmpty()) hapusPin = false
                    },
                    label = {
                        Text(
                            if (exam.pinDaruratHash.isNotBlank() && !hapusPin) {
                                "Ganti PIN Logout Darurat (angka, kosongkan jika tetap)"
                            } else {
                                "Atur PIN Logout Darurat (angka, opsional)"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (exam.pinDaruratHash.isNotBlank()) {
                    SettingSwitchRow("Hapus PIN Logout Darurat", hapusPin) {
                        hapusPin = it
                        if (it) pinDaruratBaru = ""
                    }
                }

                OutlinedTextField(
                    value = petunjukText,
                    onValueChange = { petunjukText = it },
                    label = { Text("Petunjuk Ujian (1 baris = 1 poin)") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )

                Button(
                    onClick = {
                        val nextPinHash = when {
                            hapusPin -> ""
                            pinDaruratBaru.isNotBlank() -> sha256Hex(pinDaruratBaru)
                            else -> exam.pinDaruratHash
                        }
                        onSaveConfig(
                            exam.copy(
                                judul = judul.trim().ifEmpty { exam.judul },
                                folder = if (isAdmin) folder.trim().take(80) else exam.folder,
                                formUrl = formUrl.trim(),
                                durasi = durasiStr.toLongOrNull()?.coerceIn(1L, 300L) ?: exam.durasi,
                                skema = skema,
                                poin = PoinConfig(
                                    benar = benarStr.trim().replace('−', '-').replace('–', '-').toLongOrNull() ?: exam.poin.benar,
                                    salah = salahStr.trim().replace('−', '-').replace('–', '-').toLongOrNull() ?: exam.poin.salah,
                                    kosong = kosongStr.trim().replace('−', '-').replace('–', '-').toLongOrNull() ?: exam.poin.kosong,
                                ),
                                aktif = aktif,
                                acakSoal = acakSoal,
                                acakOpsi = acakOpsi,
                                tampilNilai = tampilNilai,
                                antiCurang = antiCurang,
                                batas = batasStr.toLongOrNull()?.coerceIn(1L, DEFAULT_MAX_VIOLATIONS.toLong()) ?: DEFAULT_MAX_VIOLATIONS.toLong(),
                                kunciTerverifikasi = exam.kunciTerverifikasi,
                                pinDaruratHash = nextPinHash,
                                petunjuk = petunjukText.lines().map { it.trim() }.filter { it.isNotEmpty() },
                            )
                        )
                        pinDaruratBaru = ""
                        hapusPin = false
                    },
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_ujian_settings_button"),
                ) {
                    Text("Simpan Pengaturan Ujian")
                }
            }
        }

        // Security Controls & Encrypted QR Generator Card
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Keamanan ExamBrowser & QR Enkripsi",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = "Buat kode QR terenkripsi (CBTE1 AES-256) agar tautan ujian tidak terlihat siswa, serta atur password masuk/keluar aplikasi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { showQrGenerator = true },
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("open_qr_generator_button"),
                ) {
                    Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Buat & Bagikan QR Terenkripsi")
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                SettingSwitchRow(
                    label = "Reset & Kembali ke Login saat Keluar Aplikasi",
                    subtitle = "Saat siswa meninggalkan aplikasi selama ujian aktif, sesi di-reset ke layar login.",
                    checked = resetOnExit,
                    onCheckedChange = { resetOnExit = it },
                )

                OutlinedTextField(
                    value = appEntryPassInput,
                    onValueChange = {
                        appEntryPassInput = it
                        if (it.isNotEmpty()) clearEntryPass = false
                    },
                    label = {
                        Text(
                            if (hasEntryPassword && !clearEntryPass) {
                                "Ganti Password Masuk Aplikasi (kosongkan jika tetap)"
                            } else {
                                "Atur Password Masuk Aplikasi (opsional)"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (hasEntryPassword) {
                    SettingSwitchRow("Nonaktifkan Password Masuk Aplikasi", clearEntryPass) {
                        clearEntryPass = it
                        if (it) appEntryPassInput = ""
                    }
                }

                OutlinedTextField(
                    value = appExitPassInput,
                    onValueChange = {
                        appExitPassInput = it
                        if (it.isNotEmpty()) clearExitPass = false
                    },
                    label = {
                        Text(
                            if (hasExitPassword && !clearExitPass) {
                                "Ganti Password Keluar Aplikasi (kosongkan jika tetap)"
                            } else {
                                "Atur Password Keluar Aplikasi (opsional)"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (hasExitPassword) {
                    SettingSwitchRow("Gunakan Kembali PIN Default Keluar", clearExitPass) {
                        clearExitPass = it
                        if (it) appExitPassInput = ""
                    }
                }

                Button(
                    onClick = {
                        onUpdateAppSecuritySettings(
                            appEntryPassInput.takeIf { it.isNotBlank() },
                            clearEntryPass,
                            appExitPassInput.takeIf { it.isNotBlank() },
                            clearExitPass,
                            resetOnExit,
                        )
                        appEntryPassInput = ""
                        appExitPassInput = ""
                        clearEntryPass = false
                        clearExitPass = false
                    },
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_app_security_settings_button"),
                ) {
                    Text("Simpan Pengaturan Keamanan")
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    subtitle: String? = null,
    switchTag: String? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = if (switchTag != null) Modifier.testTag(switchTag) else Modifier,
        )
    }
}

private fun resolveFileName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) return cursor.getString(idx).orEmpty()
        }
    }
    return uri.lastPathSegment.orEmpty()
}

private enum class PesanAuditFilter(val label: String) {
    SEMUA("Semua"),
    MENCURIGAKAN("Curiga Kunci"),
    DIBLOKIR("Diblokir"),
    PENGAWAS("Dari Pengawas"),
}

@Composable
private fun TeacherPengawasTab(
    selectedExam: UjianDoc?,
    pengawasRows: List<PengawasMonitorRow>,
    pesanAuditLogs: List<PesanAuditLogRow> = emptyList(),
    allExamKeysForAdmin: Map<String, Map<String, List<String>>> = emptyMap(),
    onMessagePengawas: (PengawasMonitorRow) -> Unit,
    onDeleteLog: (PengawasMonitorRow) -> Unit,
    onDeletePesanLog: (PesanAuditLogRow) -> Unit = {},
) {
    var activeSection by remember { mutableIntStateOf(0) } // 0 = Sesi, 1 = Tracking Pesan
    var filterThisExamOnly by remember { mutableStateOf(false) }
    var pesanFilter by remember { mutableStateOf(PesanAuditFilter.SEMUA) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val timeSecFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val dateTimeFmt = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale.forLanguageTag("id-ID")) }

    val filteredRows = remember(pengawasRows, filterThisExamOnly, selectedExam?.id) {
        if (filterThisExamOnly && selectedExam != null) {
            pengawasRows.filter { it.ujianId == selectedExam.id }
        } else {
            pengawasRows
        }
    }
    val onlineCount = filteredRows.count { it.isOnline }
    val offlineCount = filteredRows.size - onlineCount

    val enrichedPesanLogs = remember(pesanAuditLogs, allExamKeysForAdmin, filterThisExamOnly, selectedExam?.id) {
        val base = if (filterThisExamOnly && selectedExam != null) {
            pesanAuditLogs.filter { it.ujianId == selectedExam.id }
        } else {
            pesanAuditLogs
        }
        base.map { log ->
            val keyHits = ChatKeyLeakDetector.matchAgainstAnswerKeys(
                log.text,
                allExamKeysForAdmin[log.ujianId].orEmpty(),
            )
            log to keyHits
        }
    }
    val totalSuspiciousCount = remember(enrichedPesanLogs) {
        enrichedPesanLogs.count { (log, keyHits) -> log.suspectedKeyLeak || log.blocked || keyHits.isNotEmpty() }
    }
    val totalBlockedCount = remember(enrichedPesanLogs) {
        enrichedPesanLogs.count { (log, _) -> log.blocked }
    }
    val filteredPesanLogs = remember(enrichedPesanLogs, pesanFilter) {
        when (pesanFilter) {
            PesanAuditFilter.SEMUA -> enrichedPesanLogs
            PesanAuditFilter.MENCURIGAKAN -> enrichedPesanLogs.filter { (log, hits) ->
                log.suspectedKeyLeak || log.blocked || hits.isNotEmpty()
            }
            PesanAuditFilter.DIBLOKIR -> enrichedPesanLogs.filter { (log, _) -> log.blocked }
            PesanAuditFilter.PENGAWAS -> enrichedPesanLogs.filter { (log, _) -> log.senderRole == "Pengawas" }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = activeSection == 0,
                    onClick = { activeSection = 0 },
                    label = { Text("Sesi Pengawas (${pengawasRows.size})") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pengawas_section_sessions"),
                )
                FilterChip(
                    selected = activeSection == 1,
                    onClick = { activeSection = 1 },
                    label = {
                        val suffix = if (totalSuspiciousCount > 0) " ($totalSuspiciousCount!)" else " (${pesanAuditLogs.size})"
                        Text("Tracking Pesan$suffix", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pengawas_section_messages"),
                )
            }
        }

        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = !filterThisExamOnly,
                    onClick = { filterThisExamOnly = false },
                    label = { Text("Semua Mapel") },
                    modifier = Modifier.testTag("pengawas_filter_all"),
                )
                FilterChip(
                    selected = filterThisExamOnly,
                    onClick = { filterThisExamOnly = true },
                    label = { Text("Mapel Ini") },
                    enabled = selectedExam != null,
                    modifier = Modifier.testTag("pengawas_filter_current"),
                )
            }
        }

        if (activeSection == 0) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "${filteredRows.size}",
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = IbmPlexMonoFamily),
                                fontWeight = FontWeight.Bold,
                            )
                            Text("Total Sesi", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFDCFCE7),
                        border = BorderStroke(1.dp, Color(0xFF16A34A)),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "$onlineCount",
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = IbmPlexMonoFamily),
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF166534),
                            )
                            Text("Online", style = MaterialTheme.typography.labelSmall, color = Color(0xFF166534))
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "$offlineCount",
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = IbmPlexMonoFamily),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text("Offline", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }

            if (filteredRows.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Default.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp),
                            )
                            Text(
                                text = "Belum ada aktivitas Pengawas",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Pengawas yang masuk memantau ujian akan otomatis tampil di sini beserta status online, waktu login, dan aktivitas terakhirnya.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(
                    items = filteredRows,
                    key = { "${it.ujianId}::${it.sessionId}" },
                ) { row ->
                    val dotColor = if (row.isOnline) Color(0xFF16A34A) else Color(0xFF9CA3AF)
                    val badgeBg = if (row.isOnline) Color(0xFFDCFCE7) else MaterialTheme.colorScheme.surfaceVariant
                    val badgeFg = if (row.isOnline) Color(0xFF166534) else MaterialTheme.colorScheme.onSurfaceVariant
                    val loginStr = if (row.loginAtMs > 0L) timeFmt.format(Date(row.loginAtMs)) else "-"
                    val lastSeenStr = if (row.lastSeenMs > 0L) timeSecFmt.format(Date(row.lastSeenMs)) else "-"

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (row.isOnline) Color(0xFF16A34A).copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Text(
                                        text = row.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = badgeBg,
                                ) {
                                    Text(
                                        text = if (row.isOnline) "Online" else row.status,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = badgeFg,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }

                            Text(
                                text = "Mapel: ${row.mapel}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "Masuk $loginStr • Aktif $lastSeenStr",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = IbmPlexMonoFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "Aktivitas: ${row.lastAction}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedButton(
                                    onClick = { onMessagePengawas(row) },
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("pengawas_send_msg_${row.sessionId}"),
                                ) {
                                    Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Kirim Pesan", maxLines = 1)
                                }
                                IconButton(
                                    onClick = { onDeleteLog(row) },
                                    modifier = Modifier.testTag("pengawas_delete_log_${row.sessionId}"),
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Hapus log pengawas",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "${enrichedPesanLogs.size}",
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = IbmPlexMonoFamily),
                                fontWeight = FontWeight.Bold,
                            )
                            Text("Total Pesan", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (totalSuspiciousCount > 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (totalSuspiciousCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "$totalSuspiciousCount",
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = IbmPlexMonoFamily),
                                fontWeight = FontWeight.Bold,
                                color = if (totalSuspiciousCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "Curiga Kunci",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (totalSuspiciousCount > 0) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (totalBlockedCount > 0) Color(0xFFFEE2E2) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (totalBlockedCount > 0) Color(0xFFDC2626) else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "$totalBlockedCount",
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = IbmPlexMonoFamily),
                                fontWeight = FontWeight.Bold,
                                color = if (totalBlockedCount > 0) Color(0xFF991B1B) else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "Diblokir",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (totalBlockedCount > 0) Color(0xFF991B1B) else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PesanAuditFilter.entries.forEach { f ->
                        FilterChip(
                            selected = pesanFilter == f,
                            onClick = { pesanFilter = f },
                            label = { Text(f.label) },
                            modifier = Modifier.testTag("pesan_audit_filter_${f.name.lowercase()}"),
                        )
                    }
                }
            }

            if (filteredPesanLogs.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Default.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp),
                            )
                            Text(
                                text = "Belum ada log pesan pada filter ini",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Setiap pesan yang dikirim Pengawas atau Admin ke peserta tercatat otomatis di sini lengkap dengan deteksi pola kunci jawaban dan pencocokan kunci asli.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(
                    items = filteredPesanLogs,
                    key = { "${it.first.ujianId}::${it.first.id}" },
                ) { (log, keyHits) ->
                    val isFlagged = log.suspectedKeyLeak || log.blocked || keyHits.isNotEmpty()
                    val badgeText = when {
                        log.blocked -> "DIBLOKIR"
                        keyHits.isNotEmpty() -> "COCOK KUNCI"
                        log.suspectedKeyLeak -> "CURIGA KUNCI"
                        else -> "AMAN"
                    }
                    val badgeBg = when {
                        log.blocked || keyHits.isNotEmpty() -> MaterialTheme.colorScheme.error
                        log.suspectedKeyLeak -> Color(0xFFD97706)
                        else -> Color(0xFF16A34A)
                    }
                    val borderCol = when {
                        log.blocked || keyHits.isNotEmpty() -> MaterialTheme.colorScheme.error
                        log.suspectedKeyLeak -> Color(0xFFD97706)
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                    val timeLabel = if (log.sentAtMs > 0L) dateTimeFmt.format(Date(log.sentAtMs)) else "-"
                    val roleTag = if (log.senderRole == "Admin") "ADMIN" else "PENGAWAS"

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isFlagged) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(if (isFlagged) 1.5.dp else 1.dp, borderCol),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = if (log.senderRole == "Admin") Color(0xFF00897B) else MaterialTheme.colorScheme.primary,
                                    ) {
                                        Text(
                                            text = roleTag,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                    Text(
                                        text = log.senderLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = badgeBg,
                                ) {
                                    Text(
                                        text = badgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }

                            Text(
                                text = "Ke: ${log.targetNama} • ${log.mapel} • $timeLabel",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = IbmPlexMonoFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "\"${log.text}\"",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }

                            if (log.leakReasons.isNotEmpty() || keyHits.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                Icons.Default.Warning,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = if (log.blocked) "Pesan Diblokir Sistem Sebelum Terkirim:" else "Indikasi Kebocoran Kunci Jawaban:",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                            )
                                        }
                                        log.leakReasons.forEach { reason ->
                                            Text(
                                                text = "• $reason",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                            )
                                        }
                                        keyHits.forEach { hit ->
                                            Text(
                                                text = "• COCOK KUNCI ASLI: $hit",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                IconButton(
                                    onClick = { onDeletePesanLog(log) },
                                    modifier = Modifier.testTag("pesan_audit_delete_${log.id}"),
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Hapus log pesan",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

private data class IconMenuItemData(
    val title: String,
    val icon: ImageVector,
    val accent: Color,
    val badgeText: String? = null,
    val isAlertBadge: Boolean = false,
    val enabled: Boolean = true,
    val testTag: String,
    val onClick: () -> Unit,
)

@Composable
private fun TeacherIconMenuHub(
    teacherRole: TeacherRole,
    isCloudConnected: Boolean,
    signedInEmail: String?,
    cloudHubStatus: CloudHubStatus = CloudHubStatus(),
    offlineModePreferred: Boolean = false,
    selectedExam: UjianDoc?,
    allExamsCount: Int,
    monitorRows: List<MonitorRow>,
    pengawasRows: List<PengawasMonitorRow>,
    rankingCount: Int,
    madrasahCount: Int,
    analysisCount: Int,
    questionCount: Int,
    isBusy: Boolean,
    onOpenTab: (ConsoleTab) -> Unit,
    onConnectCloud: () -> Unit,
    onSyncLocalToCloud: () -> Unit,
    onVerifyKeys: () -> Unit,
    onPrepareTwelveMapel: () -> Unit,
    onLoadSeedKeNuAn: () -> Unit,
    onImportWordExcel: () -> Unit,
    onOpenMessagePicker: () -> Unit,
    onOpenDeleteMapel: () -> Unit,
    onOpenDeleteFolder: () -> Unit,
    onOpenCreatePackage: () -> Unit,
    onOpenStorageInfo: () -> Unit,
) {
    val isAdmin = teacherRole == TeacherRole.ADMIN
    val isPembimbing = teacherRole == TeacherRole.PEMBIMBING
    val onlineStudents = monitorRows.count { it.isOnline }
    val violationCount = monitorRows.count { it.pelanggaran > 0L || it.darurat > 0L }
    val finishedCount = monitorRows.count { it.status == "Selesai" }
    val onlinePengawas = pengawasRows.count { it.isOnline }

    val primaryMenus = buildList {
        add(
            IconMenuItemData(
                title = "Pantau",
                icon = Icons.Default.Visibility,
                accent = Color(0xFF0284C7),
                badgeText = if (violationCount > 0) "$violationCount!" else "${monitorRows.size}",
                isAlertBadge = violationCount > 0,
                testTag = "menu_tile_pantau",
                onClick = { onOpenTab(ConsoleTab.PANTAU) },
            )
        )
        if (isAdmin) {
            add(
                IconMenuItemData(
                    title = "Pengawas",
                    icon = Icons.Default.SupervisorAccount,
                    accent = Color(0xFF16A34A),
                    badgeText = if (onlinePengawas > 0) "$onlinePengawas" else "${pengawasRows.size}",
                    testTag = "menu_tile_pengawas",
                    onClick = { onOpenTab(ConsoleTab.PENGAWAS) },
                )
            )
        }
        add(
            IconMenuItemData(
                title = "Ranking",
                icon = Icons.Default.EmojiEvents,
                accent = Color(0xFFD97706),
                badgeText = if (rankingCount > 0) "$rankingCount" else null,
                testTag = "menu_tile_ranking",
                onClick = { onOpenTab(ConsoleTab.RANKING) },
            )
        )
        if (isAdmin || isPembimbing) {
            add(
                IconMenuItemData(
                    title = "Madrasah",
                    icon = Icons.Default.School,
                    accent = Color(0xFF7C3AED),
                    badgeText = if (madrasahCount > 0) "$madrasahCount" else null,
                    testTag = "menu_tile_madrasah",
                    onClick = { onOpenTab(ConsoleTab.MADRASAH) },
                )
            )
        }
        if (isAdmin) {
            add(
                IconMenuItemData(
                    title = "Analisis",
                    icon = Icons.Default.Analytics,
                    accent = Color(0xFF0D9488),
                    badgeText = if (analysisCount > 0) "$analysisCount" else null,
                    testTag = "menu_tile_analisis",
                    onClick = { onOpenTab(ConsoleTab.ANALISIS) },
                )
            )
            add(
                IconMenuItemData(
                    title = "Buat Soal",
                    icon = Icons.Default.Quiz,
                    accent = Color(0xFF2563EB),
                    badgeText = "$questionCount",
                    testTag = "menu_tile_soal",
                    onClick = { onOpenTab(ConsoleTab.SOAL) },
                )
            )
        }
        if (!isPembimbing) {
            add(
                IconMenuItemData(
                    title = "Pengaturan",
                    icon = Icons.Default.Settings,
                    accent = Color(0xFF475569),
                    testTag = "menu_tile_pengaturan",
                    onClick = { onOpenTab(ConsoleTab.PENGATURAN) },
                )
            )
        }
    }

    val adminQuickActions = if (isAdmin) {
        listOf(
            IconMenuItemData(
                title = "Pesan",
                icon = Icons.Default.Send,
                accent = Color(0xFF00897B),
                enabled = !isBusy && allExamsCount > 0,
                testTag = "open_broadcast_message_button",
                onClick = onOpenMessagePicker,
            ),
            IconMenuItemData(
                title = "Impor File",
                icon = Icons.Default.UploadFile,
                accent = Color(0xFF2563EB),
                enabled = !isBusy,
                testTag = "import_file_button",
                onClick = onImportWordExcel,
            ),
            IconMenuItemData(
                title = "Paket Baru",
                icon = Icons.Default.CreateNewFolder,
                accent = Color(0xFF0284C7),
                enabled = !isBusy,
                testTag = "create_package_tile_button",
                onClick = onOpenCreatePackage,
            ),
            IconMenuItemData(
                title = "12 Mapel",
                icon = Icons.Default.AutoAwesome,
                accent = Color(0xFF9333EA),
                enabled = !isBusy,
                testTag = "prepare_twelve_mapel_button",
                onClick = onPrepareTwelveMapel,
            ),
            IconMenuItemData(
                title = "Data Uji",
                icon = Icons.Default.Download,
                accent = Color(0xFF0D9488),
                enabled = !isBusy,
                testTag = "load_seed_kenuan_button",
                onClick = onLoadSeedKeNuAn,
            ),
            IconMenuItemData(
                title = if (isCloudConnected) "Sinkron" else "Cloud",
                icon = if (isCloudConnected) Icons.Default.CloudUpload else Icons.Default.CloudOff,
                accent = if (isCloudConnected) Color(0xFF16A34A) else Color(0xFFD97706),
                enabled = !isBusy,
                testTag = "hub_cloud_action_button",
                onClick = if (isCloudConnected) onSyncLocalToCloud else onConnectCloud,
            ),
            IconMenuItemData(
                title = "Hapus Mapel",
                icon = Icons.Default.Delete,
                accent = MaterialTheme.colorScheme.error,
                enabled = !isBusy && allExamsCount > 0,
                testTag = "open_delete_mapel_button",
                onClick = onOpenDeleteMapel,
            ),
            IconMenuItemData(
                title = "Hapus Folder",
                icon = Icons.Default.Folder,
                accent = MaterialTheme.colorScheme.error,
                enabled = !isBusy && allExamsCount > 0,
                testTag = "open_delete_folder_button",
                onClick = onOpenDeleteFolder,
            ),
            IconMenuItemData(
                title = "Memori",
                icon = Icons.Default.Storage,
                accent = Color(0xFF475569),
                testTag = "hub_storage_info_button",
                onClick = onOpenStorageInfo,
            ),
        )
    } else {
        emptyList()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HubStatPill(
                    label = "Peserta",
                    value = "${monitorRows.size}",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                HubStatPill(
                    label = "Online",
                    value = "$onlineStudents",
                    accent = Color(0xFF16A34A),
                    modifier = Modifier.weight(1f),
                )
                HubStatPill(
                    label = if (isAdmin) "Langgar" else "Selesai",
                    value = if (isAdmin) "$violationCount" else "$finishedCount",
                    accent = if (isAdmin && violationCount > 0) MaterialTheme.colorScheme.error else Color(0xFF0284C7),
                    modifier = Modifier.weight(1f),
                )
                if (isAdmin) {
                    HubStatPill(
                        label = "Pengawas",
                        value = "$onlinePengawas",
                        accent = Color(0xFF0D9488),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Compact single-line status alerts & central Cloud Hub indicator
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!isCloudConnected) {
                    Surface(
                        onClick = if (isAdmin) onConnectCloud else onOpenStorageInfo,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Default.CloudOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = when {
                                    isAdmin -> "Mode Lokal (Offline)"
                                    offlineModePreferred -> "Mode Offline dipilih di Lobby"
                                    else -> "Menunggu Admin Menghubungkan Cloud Pusat"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            if (isAdmin) {
                                TextButton(onClick = onConnectCloud) {
                                    Text("Hubungkan")
                                }
                            } else {
                                TextButton(onClick = onOpenStorageInfo) {
                                    Text("Info")
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = if (isAdmin) {
                            "Admin Cloud Pusat Aktif • Sinkronisasi Realtime"
                        } else {
                            "Cloud Pusat Aktif • Sinkronisasi Realtime"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF16A34A),
                        fontWeight = FontWeight.Medium,
                    )
                }

                if (!isPembimbing && selectedExam != null && selectedExam.jumlahSoal > 0L && !selectedExam.kunciTerverifikasi) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Kunci ${selectedExam.jumlahSoal} soal belum diverifikasi",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = onVerifyKeys,
                                    modifier = Modifier.testTag("verify_keys_banner_button"),
                                ) {
                                    Text(if (isAdmin) "Verifikasi" else "Admin")
                                }
                            }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Menu Utama",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconMenuGrid(items = primaryMenus, columns = 3)
            }
        }

        if (adminQuickActions.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Aksi Cepat Admin",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    IconMenuGrid(items = adminQuickActions, columns = 3)
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun HubStatPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = IbmPlexMonoFamily),
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun IconMenuGrid(
    items: List<IconMenuItemData>,
    columns: Int = 3,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(columns).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowItems.forEach { item ->
                    IconMenuTile(
                        item = item,
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat((columns - rowItems.size).coerceAtLeast(0)) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun IconMenuTile(
    item: IconMenuItemData,
    modifier: Modifier = Modifier,
) {
    val contentAlpha = if (item.enabled) 1f else 0.45f
    Surface(
        onClick = item.onClick,
        enabled = item.enabled,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, item.accent.copy(alpha = 0.22f)),
        modifier = modifier.testTag(item.testTag),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BadgedBox(
                badge = {
                    if (!item.badgeText.isNullOrBlank()) {
                        Badge(
                            containerColor = if (item.isAlertBadge) {
                                MaterialTheme.colorScheme.error
                            } else {
                                item.accent
                            },
                            contentColor = Color.White,
                        ) {
                            Text(
                                text = item.badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(item.accent.copy(alpha = 0.14f * contentAlpha)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.title,
                        tint = item.accent.copy(alpha = contentAlpha),
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
