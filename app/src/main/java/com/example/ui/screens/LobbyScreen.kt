package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SupervisorAccount
import androidx.compose.material.icons.rounded.WbSunny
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.CloudHubStatus
import com.example.data.CloudReadinessCheckState
import com.example.data.DAFTAR_MAPEL
import com.example.data.MAPEL_FORM_OPTION
import com.example.data.MapelOption
import com.example.data.TeacherRole
import com.example.data.exitAppCleanly
import com.example.data.readSecuritySnapshot
import com.example.data.rememberAudioPeripheralStatus
import com.example.data.rememberBatteryStatus
import com.example.data.rememberLiveClockState
import com.example.data.rememberNetworkOnlineStatus
import com.example.data.validateAndCleanExamLink
import com.example.data.validateStudentMadrasah
import com.example.data.validateStudentName
import com.example.ui.components.CloudReadinessDialog
import com.example.ui.components.DayNightToggleButton
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.SecurityPasscodeDialog
import com.example.ui.components.SecurityStatusDialog
import com.example.ui.components.StudentLinkInputCard
import com.example.ui.components.TsamacoLogoMark
import com.example.ui.theme.HeaderGradientEndDark
import com.example.ui.theme.HeaderGradientEndLight
import com.example.ui.theme.HeaderGradientMidDark
import com.example.ui.theme.HeaderGradientMidLight
import com.example.ui.theme.HeaderGradientStartDark
import com.example.ui.theme.HeaderGradientStartLight
import com.example.ui.theme.IbmPlexMonoFamily
import com.example.ui.theme.MadrasahBrassDark
import com.example.ui.theme.MadrasahBrassLight
import com.example.ui.viewmodel.CbtUiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LobbyScreen(
    uiState: CbtUiState,
    signedInEmail: String?,
    cloudHubStatus: CloudHubStatus = CloudHubStatus(),
    isCloudSdkAvailable: Boolean = true,
    activeCloudExamsCount: Int = 0,
    cloudReadinessCheck: CloudReadinessCheckState = CloudReadinessCheckState(),
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onUpdateStudentLoginForm: (mapelId: String?, nama: String?, asalMadrasah: String?, linkUrl: String?) -> Unit,
    onUpdateStudentLinkMapel: (String) -> Unit = {},
    onEnterStudentPortal: () -> Unit,
    onOpenTeacherEntryForLevel: (level: Int) -> Unit,
    onOpenExamFromQr: (url: String, wasEncrypted: Boolean) -> Unit,
    onSetOfflineMode: (Boolean) -> Unit,
    onCheckCloudSync: () -> Unit = {},
    onVerifyEntryPassword: (String) -> Boolean,
    onVerifyExitPassword: (String) -> Boolean,
    onDismissMessage: () -> Unit,
    onDismissDeviceLocked: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findLobbyActivity() }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Simple single-boolean states for each dashboard sheet/dialog
    var showLoginSheet by remember { mutableStateOf(false) }
    var showMapelSheet by remember { mutableStateOf(false) }
    var showStaffSheet by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showCloudDialog by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }

    var exitPasswordInput by remember { mutableStateOf("") }
    var exitPasswordError by remember { mutableStateOf<String?>(null) }
    var linkError by remember { mutableStateOf<String?>(null) }
    var linkMapelError by remember { mutableStateOf<String?>(null) }
    var identityError by remember { mutableStateOf<String?>(null) }
    var pendingQrExam by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    val battery by rememberBatteryStatus()
    val audioStatus by rememberAudioPeripheralStatus()
    val isNetworkOnline by rememberNetworkOnlineStatus()
    val clockAndGreeting by rememberLiveClockState()
    val clockText = clockAndGreeting.first
    val timeGreeting = clockAndGreeting.second

    val allOptions = remember { DAFTAR_MAPEL + MAPEL_FORM_OPTION }
    val selectedOption = allOptions.firstOrNull { it.id == uiState.selectedMapelLoginId }
        ?: DAFTAR_MAPEL.first { it.id == "ke-nu-an" }
    val isLinkMode = selectedOption.id == MAPEL_FORM_OPTION.id

    // Optional App Entry Password Gate
    if (uiState.securityPrefsLoaded && uiState.appEntryPasswordHash.isNotBlank() && !uiState.isAppEntryUnlocked) {
        AppEntryPasswordGate(
            isDarkTheme = isDarkTheme,
            onVerify = onVerifyEntryPassword,
            onExitApp = { exitAppCleanly(activity) },
        )
        return
    }

    val submitStudentLogin: () -> Unit = {
        val qrTarget = pendingQrExam
        var canProceed = true
        val nameErr = validateStudentName(uiState.studentNameInput)
        val madrasahErr = validateStudentMadrasah(uiState.studentMadrasahInput)
        if (nameErr != null) {
            identityError = nameErr
            canProceed = false
        } else if (madrasahErr != null) {
            identityError = madrasahErr
            canProceed = false
        } else {
            identityError = null
        }

        if (qrTarget == null) {
            if (isLinkMode && uiState.studentLinkUrlInput.isNotBlank()) {
                val validation = validateAndCleanExamLink(uiState.studentLinkUrlInput)
                if (!validation.isValid) {
                    linkError = validation.errorMessage
                    canProceed = false
                } else {
                    linkError = null
                    onUpdateStudentLoginForm(null, null, null, validation.normalizedUrl)
                }
                if (uiState.studentLinkMapelInput.trim().length < 2) {
                    linkMapelError = "Pilih atau isi mata pelajaran untuk soal link ini."
                    canProceed = false
                } else {
                    linkMapelError = null
                }
            } else {
                linkError = null
                linkMapelError = null
            }
        }

        if (canProceed) {
            pendingQrExam = null
            showLoginSheet = false
            if (qrTarget != null) {
                onOpenExamFromQr(qrTarget.first, qrTarget.second)
            } else {
                onEnterStudentPortal()
            }
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onDismissMessage()
        }
    }

    // Dialogs & Sheets
    if (uiState.deviceLockedMessage != null) {
        AlertDialog(
            onDismissRequest = onDismissDeviceLocked,
            title = { Text("Sesi Terkunci di Perangkat Lain") },
            text = { Text(uiState.deviceLockedMessage) },
            confirmButton = {
                TextButton(onClick = onDismissDeviceLocked) { Text("Mengerti") }
            },
        )
    }

    if (showQrScanner) {
        QrScannerDialog(
            onDismiss = { showQrScanner = false },
            onDecodedUrl = { url, wasEncrypted ->
                showQrScanner = false
                pendingQrExam = url to wasEncrypted
                linkError = null
                identityError = null
                showLoginSheet = true
            },
        )
    }

    if (showSecurityDialog) {
        val snapshot = remember(showSecurityDialog, battery, audioStatus) {
            readSecuritySnapshot(activity, context)
        }
        SecurityStatusDialog(
            snapshot = snapshot,
            onDismiss = { showSecurityDialog = false },
        )
    }

    if (showCloudDialog) {
        CloudReadinessDialog(
            isNetworkOnline = isNetworkOnline,
            offlineModePreferred = uiState.offlineModePreferred,
            isCloudSdkAvailable = isCloudSdkAvailable,
            cloudHubStatus = cloudHubStatus,
            activeCloudExamsCount = activeCloudExamsCount,
            checkState = cloudReadinessCheck,
            onCheckSyncNow = onCheckCloudSync,
            onEnableOnlineMode = {
                onSetOfflineMode(false)
                onCheckCloudSync()
            },
            onDismiss = { showCloudDialog = false },
        )
    }

    if (showExitDialog) {
        SecurityPasscodeDialog(
            title = "Keluar Aplikasi",
            subtitle = "Masukkan kode keluar atau PIN darurat Pengawas untuk menutup aplikasi.",
            codeValue = exitPasswordInput,
            onCodeChange = {
                exitPasswordInput = it
                exitPasswordError = null
            },
            errorText = exitPasswordError,
            allowTextInput = true,
            primaryActionLabel = "Keluar",
            primaryButtonTestTag = "lobby_exit_confirm_button",
            textInputTestTag = "lobby_exit_password_input",
            onPrimaryAction = {
                when {
                    exitPasswordInput.isBlank() -> exitPasswordError = "Kode keluar wajib diisi."
                    onVerifyExitPassword(exitPasswordInput) -> {
                        showExitDialog = false
                        exitPasswordInput = ""
                        exitPasswordError = null
                        exitAppCleanly(activity)
                    }
                    else -> exitPasswordError = "Kode keluar salah."
                }
            },
            onDismiss = {
                showExitDialog = false
                exitPasswordInput = ""
                exitPasswordError = null
            },
        )
    }

    if (showLoginSheet) {
        val activeQr = pendingQrExam
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                showLoginSheet = false
                pendingQrExam = null
                identityError = null
            },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (activeQr != null) Icons.Rounded.QrCodeScanner else Icons.AutoMirrored.Rounded.Login,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Column {
                        Text(
                            text = if (activeQr != null) "Identitas Peserta Ujian QR" else "Login Peserta Ujian",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (activeQr != null) {
                                "Lengkapi nama dan asal madrasah sebelum mulai."
                            } else {
                                "Isi identitas tanpa perlu akun Gmail."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

                if (activeQr != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("qr_verified_banner"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (activeQr.second) "QR Terenkripsi Terverifikasi" else "QR Ujian Terverifikasi",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    text = "Tautan asli disembunyikan demi keamanan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                )
                            }
                            TextButton(
                                onClick = {
                                    pendingQrExam = null
                                    identityError = null
                                    showLoginSheet = false
                                    showQrScanner = true
                                },
                            ) {
                                Text("Scan Ulang")
                            }
                        }
                    }
                } else {
                // Mapel selector
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Mata Pelajaran", style = MaterialTheme.typography.labelLarge)
                    Surface(
                        onClick = { showMapelSheet = true },
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mapel_login_dropdown"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = if (isLinkMode) Icons.Rounded.Link else Icons.AutoMirrored.Rounded.MenuBook,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column {
                                    Text(
                                        text = selectedOption.nama,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = when (selectedOption.bidang) {
                                            "agama" -> "Bidang Agama"
                                            "sains" -> "Bidang Sains & Umum"
                                            else -> "Form / Sheets / Docs"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropDown,
                                contentDescription = "Pilih Mata Pelajaran",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    AnimatedVisibility(visible = isLinkMode) {
                        StudentLinkInputCard(
                            linkValue = uiState.studentLinkUrlInput,
                            errorMessage = linkError,
                            enabled = !uiState.isBusy,
                            title = "Tempel Link Soal",
                            description = "Tempel tautan ujian lalu pilih atau isi mapel agar terpantau oleh Admin, Pengawas, dan Pembimbing.",
                            showPrimaryAction = false,
                            onLinkChange = {
                                onUpdateStudentLoginForm(null, null, null, it)
                                linkError = null
                            },
                            mapelValue = uiState.studentLinkMapelInput,
                            mapelError = linkMapelError,
                            onMapelChange = {
                                onUpdateStudentLinkMapel(it)
                                linkMapelError = null
                            },
                            onPasteFeedback = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                }

                OutlinedTextField(
                    value = uiState.studentNameInput,
                    onValueChange = {
                        onUpdateStudentLoginForm(null, it, null, null)
                        identityError = null
                    },
                    label = { Text("Nama Lengkap") },
                    placeholder = { Text("Tulis nama lengkap (3–60 huruf)") },
                    leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("nama_input"),
                )

                OutlinedTextField(
                    value = uiState.studentMadrasahInput,
                    onValueChange = {
                        onUpdateStudentLoginForm(null, null, it, null)
                        identityError = null
                    },
                    label = { Text("Asal Madrasah / Sekolah") },
                    placeholder = { Text("Contoh: MTs Amtsilati Bangsri") },
                    leadingIcon = { Icon(Icons.Rounded.School, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submitStudentLogin() }),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("madrasah_input"),
                )

                if (identityError != null) {
                    Text(
                        text = identityError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Button(
                    onClick = submitStudentLogin,
                    enabled = !uiState.isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("enter_student_portal_button"),
                ) {
                    if (uiState.isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Login,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = when {
                                activeQr != null -> "Lanjut ke Ujian QR"
                                isLinkMode && uiState.studentLinkUrlInput.isNotBlank() -> "Masuk & Buka Soal Link"
                                else -> "Masuk Ujian"
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }

    if (showMapelSheet) {
        val agamaOptions = remember { DAFTAR_MAPEL.filter { it.bidang == "agama" } }
        val sainsOptions = remember { DAFTAR_MAPEL.filter { it.bidang == "sains" } }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showMapelSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
            ) {
                Text(
                    text = "Pilih Mata Pelajaran",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    GroupMenuHeader("Bidang Agama")
                    agamaOptions.forEach { option ->
                        MapelSheetRow(
                            option = option,
                            selected = option.id == selectedOption.id,
                            onClick = {
                                onUpdateStudentLoginForm(option.id, null, null, null)
                                linkError = null
                                showMapelSheet = false
                            },
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    GroupMenuHeader("Bidang Sains & Umum")
                    sainsOptions.forEach { option ->
                        MapelSheetRow(
                            option = option,
                            selected = option.id == selectedOption.id,
                            onClick = {
                                onUpdateStudentLoginForm(option.id, null, null, null)
                                linkError = null
                                showMapelSheet = false
                            },
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    GroupMenuHeader("Lainnya")
                    MapelSheetRow(
                        option = MAPEL_FORM_OPTION,
                        subtitle = "Form / Sheets / Docs",
                        icon = Icons.Rounded.Link,
                        selected = MAPEL_FORM_OPTION.id == selectedOption.id,
                        onClick = {
                            onUpdateStudentLoginForm(MAPEL_FORM_OPTION.id, null, null, null)
                            linkError = null
                            showMapelSheet = false
                        },
                    )
                }
            }
        }
    }

    val isTeacherUnlocked = uiState.isTeacherCodeUnlocked && uiState.teacherRole != TeacherRole.NONE
    val activeRoleLabel = when (uiState.teacherRole) {
        TeacherRole.ADMIN -> "Admin"
        TeacherRole.PEMBIMBING -> "Pembimbing"
        TeacherRole.PENGAWAS -> "Pengawas"
        TeacherRole.NONE -> ""
    }

    if (showStaffSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showStaffSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (isTeacherUnlocked) "Panel Aktif ($activeRoleLabel)" else "Portal Staf • Pilih Peran",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (isTeacherUnlocked) {
                            "Pilih peran untuk membuka atau berpindah panel."
                        } else {
                            "Akses khusus Pengawas, Pembimbing, dan Admin."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                StaffRoleSheetRow(
                    icon = Icons.Rounded.SupervisorAccount,
                    title = "Pengawas",
                    subtitle = "Pantau mapel & kontrol sesi",
                    testTag = "lobby_role_pengawas",
                    onClick = {
                        showStaffSheet = false
                        onOpenTeacherEntryForLevel(0)
                    },
                )
                StaffRoleSheetRow(
                    icon = Icons.Rounded.Groups,
                    title = "Pembimbing",
                    subtitle = "Pantau progres & peringkat",
                    testTag = "lobby_role_pembimbing",
                    onClick = {
                        showStaffSheet = false
                        onOpenTeacherEntryForLevel(1)
                    },
                )
                StaffRoleSheetRow(
                    icon = Icons.Rounded.AdminPanelSettings,
                    title = "Admin",
                    subtitle = "Bank soal, kunci, QR & keamanan",
                    testTag = "lobby_role_admin",
                    onClick = {
                        showStaffSheet = false
                        onOpenTeacherEntryForLevel(2)
                    },
                )
            }
        }
    }

    val headerBrush = remember(isDarkTheme) {
        if (isDarkTheme) {
            Brush.linearGradient(
                listOf(HeaderGradientStartDark, HeaderGradientMidDark, HeaderGradientEndDark),
            )
        } else {
            Brush.linearGradient(
                listOf(HeaderGradientStartLight, HeaderGradientMidLight, HeaderGradientEndLight),
            )
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outline,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (uiState.offlineModePreferred) MaterialTheme.colorScheme.tertiary
                                        else MaterialTheme.colorScheme.primary
                                    ),
                            )
                            Text(
                                text = if (uiState.offlineModePreferred) "Offline • Anti-Curang" else "Online • Anti-Curang",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (audioStatus.wiredHeadsetConnected) {
                            Icon(
                                imageVector = Icons.Rounded.Headset,
                                contentDescription = "Headset terdeteksi",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        if (audioStatus.bluetoothAudioConnected || audioStatus.bluetoothAdapterEnabled) {
                            Icon(
                                imageVector = Icons.Rounded.Bluetooth,
                                contentDescription = "Bluetooth aktif",
                                tint = if (audioStatus.bluetoothAudioConnected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        if (battery.percent >= 0) {
                            Text(
                                text = "${battery.percent}%",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = IbmPlexMonoFamily),
                                fontWeight = FontWeight.SemiBold,
                                color = if (battery.percent < 20) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                // Clean Modern Light Header (directly on canvas — airy, 2026-modern, zero heavy box)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        TsamacoLogoMark(size = 40.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                            Text(
                                text = "CBT TSAMACO",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "MTs Amtsilati Bangsri",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DayNightToggleButton(
                            isDark = isDarkTheme,
                            onToggle = onToggleTheme,
                            showLabel = false,
                            onDarkSurface = false,
                        )
                        Surface(
                            onClick = { showStaffSheet = true },
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("open_teacher_console_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ManageAccounts,
                                    contentDescription = if (isTeacherUnlocked) {
                                        "Portal Staf ($activeRoleLabel)"
                                    } else {
                                        "Portal Staf: Pengawas, Pembimbing, Admin"
                                    },
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = if (isTeacherUnlocked) activeRoleLabel else "Staf",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                // Airy Main Content
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    // Editorial Greeting Block directly on canvas
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = timeGreeting.greeting,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = timeGreeting.quote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        // Sleek inline tonal metadata pills
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                color = if (uiState.offlineModePreferred) {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (uiState.offlineModePreferred) MaterialTheme.colorScheme.tertiary
                                                else MaterialTheme.colorScheme.primary
                                            ),
                                    )
                                    Text(
                                        text = if (uiState.offlineModePreferred) "Offline" else "Online",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (uiState.offlineModePreferred) {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        },
                                    )
                                }
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Text(
                                    text = clockText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = IbmPlexMonoFamily),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                            if (battery.percent >= 0) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (battery.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                                            contentDescription = "Baterai ${battery.percent}%",
                                            tint = if (battery.percent < 20) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = "${battery.percent}%",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = IbmPlexMonoFamily),
                                            color = if (battery.percent < 20) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Peripheral warning banner (only shown if headset/BT audio attached)
                    if (audioStatus.hasAnyHeadsetOrBtAudio) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = if (audioStatus.bluetoothAudioConnected) Icons.Rounded.Bluetooth else Icons.Rounded.Headset,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Lepaskan headset / audio Bluetooth sebelum memulai ujian.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }

                    // Signature Modern Emerald Hero CTA Card (executive 2-stop tonal depth, crisp arrow CTA)
                    val heroBrush = remember(isDarkTheme) {
                        Brush.linearGradient(
                            if (isDarkTheme) {
                                listOf(Color(0xFF145335), Color(0xFF1D7349))
                            } else {
                                listOf(Color(0xFF0A663B), Color(0xFF128C54))
                            }
                        )
                    }
                    Surface(
                        onClick = { showLoginSheet = true },
                        color = Color.Transparent,
                        shape = RoundedCornerShape(22.dp),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_login_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(heroBrush),
                        ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.dp, vertical = 22.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Surface(
                                    color = Color.White.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Text(
                                        text = "Tsamaco Berbasis Computer",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                    )
                                }
                                Text(
                                    text = "Login Peserta Ujian",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                                Text(
                                    text = "Pilih mapel, tempel tautan soal, atau scan kode QR",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.86f),
                                )
                            }
                            Surface(
                                color = Color.White,
                                shape = CircleShape,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = "Masuk Login Peserta",
                                        tint = Color(0xFF0E7A48),
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                        }
                    }

                    // Clean Borderless Quick Actions Card
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Menu Cepat",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(20.dp),
                            shadowElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 18.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                DashboardIconTile(
                                    icon = Icons.Rounded.QrCodeScanner,
                                    label = "Scan QR",
                                    accent = MaterialTheme.colorScheme.primary,
                                    testTag = "tile_scan_qr",
                                    onClick = { showQrScanner = true },
                                    modifier = Modifier.weight(1f),
                                )
                                DashboardIconTile(
                                    icon = Icons.Rounded.Link,
                                    label = "Link",
                                    accent = MaterialTheme.colorScheme.primary,
                                    testTag = "tile_masuk_url",
                                    onClick = {
                                        onUpdateStudentLoginForm(MAPEL_FORM_OPTION.id, null, null, null)
                                        showLoginSheet = true
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                DashboardIconTile(
                                    icon = if (uiState.offlineModePreferred) Icons.Rounded.CloudOff else Icons.Rounded.CloudDone,
                                    label = if (uiState.offlineModePreferred) "Offline" else "Online",
                                    accent = if (uiState.offlineModePreferred) {
                                        MaterialTheme.colorScheme.tertiary
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    testTag = "tile_toggle_mode",
                                    highlighted = true,
                                    onClick = { onSetOfflineMode(!uiState.offlineModePreferred) },
                                    modifier = Modifier.weight(1f),
                                )
                                DashboardIconTile(
                                    icon = Icons.Rounded.Shield,
                                    label = "Proteksi",
                                    accent = MaterialTheme.colorScheme.primary,
                                    testTag = "tile_proteksi",
                                    onClick = { showSecurityDialog = true },
                                    modifier = Modifier.weight(1f),
                                )
                                DashboardIconTile(
                                    icon = Icons.AutoMirrored.Rounded.ExitToApp,
                                    label = "Keluar",
                                    accent = MaterialTheme.colorScheme.error,
                                    containerColorOverride = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f),
                                    testTag = "tile_keluar_app",
                                    onClick = { showExitDialog = true },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    // 2x2 Modern Bento Readiness Grid (live exam telemetry at a glance)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Kesiapan Perangkat",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ReadinessBentoTile(
                                icon = if (uiState.offlineModePreferred) Icons.Rounded.CloudOff else Icons.Rounded.CloudDone,
                                label = "Mode Ujian",
                                value = if (uiState.offlineModePreferred) "Offline" else "Online",
                                isWarning = uiState.offlineModePreferred,
                                onClick = { onSetOfflineMode(!uiState.offlineModePreferred) },
                                modifier = Modifier.weight(1f),
                            )
                            ReadinessBentoTile(
                                icon = if (battery.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                                label = "Daya Baterai",
                                value = if (battery.percent >= 0) "${battery.percent}%" else "—",
                                isWarning = battery.percent in 0..19,
                                isMonoValue = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ReadinessBentoTile(
                                icon = if (audioStatus.bluetoothAudioConnected) Icons.Rounded.Bluetooth else Icons.Rounded.Headset,
                                label = "Perangkat Audio",
                                value = if (audioStatus.hasAnyHeadsetOrBtAudio) "Terdeteksi" else "Aman",
                                isError = audioStatus.hasAnyHeadsetOrBtAudio,
                                modifier = Modifier.weight(1f),
                            )
                            ReadinessBentoTile(
                                icon = Icons.Rounded.Shield,
                                label = "Anti-Curang",
                                value = "Aktif",
                                onClick = { showSecurityDialog = true },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        val isCloudSyncReady = !uiState.offlineModePreferred &&
                            isNetworkOnline &&
                            isCloudSdkAvailable &&
                            cloudHubStatus.cloudReady
                        val cloudTileValue = when {
                            uiState.offlineModePreferred -> "Mode Offline (Ketuk Cek)"
                            !isNetworkOnline -> "Internet Terputus"
                            !isCloudSdkAvailable -> "Cloud Tidak Tersedia"
                            cloudReadinessCheck.isChecking -> "Mengecek Cloud..."
                            isCloudSyncReady -> "Cloud Aktif • Siap Sinkron"
                            else -> "Cloud Belum Aktif (Ketuk Cek)"
                        }
                        ReadinessBentoTile(
                            icon = if (isCloudSyncReady) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                            label = "Kondisi & Sinkronisasi Cloud",
                            value = cloudTileValue,
                            isWarning = !isCloudSyncReady && isNetworkOnline,
                            isError = !uiState.offlineModePreferred && !isNetworkOnline,
                            onClick = { showCloudDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tile_cloud_readiness"),
                        )
                    }

                    // Developer & automatic GitHub release version footer
                    val displayVersionName = remember {
                        BuildConfig.VERSION_NAME.removePrefix("v").ifBlank { "1.0" }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 4.dp)
                            .testTag("lobby_version_footer"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        HorizontalDivider(
                            modifier = Modifier
                                .fillMaxWidth(0.45f)
                                .padding(bottom = 6.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        )
                        Text(
                            text = stringResource(R.string.footer_developer),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(
                                R.string.footer_app_version,
                                displayVersionName,
                                BuildConfig.VERSION_CODE,
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = IbmPlexMonoFamily,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardIconTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    testTag: String,
    highlighted: Boolean = false,
    containerColorOverride: Color? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = when {
        containerColorOverride != null -> containerColorOverride
        highlighted -> accent
        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    }
    val iconTint = if (highlighted) MaterialTheme.colorScheme.onPrimary else accent
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Surface(
            color = containerColor,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.size(46.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ReadinessBentoTile(
    icon: ImageVector,
    label: String,
    value: String,
    isWarning: Boolean = false,
    isError: Boolean = false,
    isMonoValue: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val accent = when {
        isError -> MaterialTheme.colorScheme.error
        isWarning -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    val chipBg = when {
        isError -> MaterialTheme.colorScheme.errorContainer
        isWarning -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    Surface(
        onClick = onClick ?: {},
        enabled = onClick != null,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 1.dp,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                color = chipBg,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = value,
                    style = if (isMonoValue) {
                        MaterialTheme.typography.titleSmall.copy(fontFamily = IbmPlexMonoFamily)
                    } else {
                        MaterialTheme.typography.titleSmall
                    },
                    fontWeight = FontWeight.Bold,
                    color = if (isError || isWarning) accent else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun AppEntryPasswordGate(
    isDarkTheme: Boolean,
    onVerify: (String) -> Boolean,
    onExitApp: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (isDarkTheme) MaterialTheme.colorScheme.background else HeaderGradientMidLight
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                TsamacoLogoMark(size = 64.dp)
                Text(
                    text = "Akses Terkunci",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Masukkan password masuk aplikasi dari Pengawas / Admin.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMsg = null
                    },
                    label = { Text("Password Masuk Aplikasi") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("app_entry_password_input"),
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Button(
                    onClick = {
                        when {
                            password.isBlank() -> errorMsg = "Password wajib diisi."
                            !onVerify(password) -> errorMsg = "Password salah."
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("app_entry_unlock_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Buka Aplikasi")
                }
                TextButton(onClick = onExitApp) {
                    Text("Tutup Aplikasi")
                }
            }
        }
    }
}

@Composable
private fun GroupMenuHeader(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(horizontal = 20.dp, vertical = 8.dp),
    )
}

@Composable
private fun MapelSheetRow(
    option: MapelOption,
    selected: Boolean,
    subtitle: String? = null,
    icon: ImageVector = Icons.AutoMirrored.Rounded.MenuBook,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("mapel_option_${option.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = option.nama,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Dipilih",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun StaffRoleSheetRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private tailrec fun Context.findLobbyActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findLobbyActivity()
    else -> null
}
