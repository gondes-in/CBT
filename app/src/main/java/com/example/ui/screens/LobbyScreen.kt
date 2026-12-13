package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SupervisorAccount
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.DAFTAR_MAPEL
import com.example.data.MAPEL_FORM_OPTION
import com.example.data.TeacherRole
import com.example.data.validateAndCleanExamLink
import com.example.ui.components.DayNightToggleButton
import com.example.ui.components.StudentLinkInputCard
import com.example.ui.components.TsamacoLogoMark
import com.example.ui.viewmodel.CbtUiState
import kotlinx.coroutines.launch

@Composable
fun LobbyScreen(
    uiState: CbtUiState,
    signedInEmail: String?,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onUpdateStudentLoginForm: (mapelId: String?, nama: String?, asalMadrasah: String?, linkUrl: String?) -> Unit,
    onEnterStudentPortal: () -> Unit,
    onOpenTeacherEntryForLevel: (level: Int) -> Unit,
    onDismissMessage: () -> Unit,
    onDismissDeviceLocked: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var mapelDropdownExpanded by remember { mutableStateOf(false) }
    var staffMenuExpanded by remember { mutableStateOf(false) }
    var linkError by remember { mutableStateOf<String?>(null) }

    val allOptions = remember { DAFTAR_MAPEL + MAPEL_FORM_OPTION }
    val selectedOption = allOptions.firstOrNull { it.id == uiState.selectedMapelLoginId }
        ?: DAFTAR_MAPEL.first { it.id == "ke-nu-an" }
    val isLinkMode = selectedOption.id == MAPEL_FORM_OPTION.id

    // Request notification permission BEFORE entering exam flow on Android 13+
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        onEnterStudentPortal()
    }

    val proceedToStudentPortal: () -> Unit = {
        var canProceed = true
        if (isLinkMode && uiState.studentLinkUrlInput.isNotBlank()) {
            val validation = validateAndCleanExamLink(uiState.studentLinkUrlInput)
            if (!validation.isValid) {
                linkError = validation.errorMessage
                canProceed = false
            } else {
                linkError = null
                onUpdateStudentLoginForm(null, null, null, validation.normalizedUrl)
            }
        } else {
            linkError = null
        }

        if (canProceed) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    onEnterStudentPortal()
                } else {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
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

    if (uiState.deviceLockedMessage != null) {
        AlertDialog(
            onDismissRequest = onDismissDeviceLocked,
            title = { Text("Sesi Terkunci di Perangkat Lain") },
            text = { Text(uiState.deviceLockedMessage) },
            confirmButton = {
                TextButton(onClick = onDismissDeviceLocked) {
                    Text("Mengerti")
                }
            },
        )
    }


    val isTeacherUnlocked = uiState.isTeacherCodeUnlocked &&
        uiState.teacherRole != TeacherRole.NONE
    val activeRoleLabel = when (uiState.teacherRole) {
        TeacherRole.ADMIN -> "Admin"
        TeacherRole.PEMBIMBING -> "Pembimbing"
        TeacherRole.PENGAWAS -> "Pengawas"
        TeacherRole.NONE -> ""
    }

    val agamaOptions = remember { DAFTAR_MAPEL.filter { it.bidang == "agama" } }
    val sainsOptions = remember { DAFTAR_MAPEL.filter { it.bidang == "sains" } }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Top Header Bar with compact Theme Toggle + Top-Right Staff Login Menu
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TsamacoLogoMark(size = 44.dp)
                        Column {
                            Text(
                                text = "CBT TSAMACO",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "MTs Amtsilati Bangsri - Jepara",
                                style = MaterialTheme.typography.bodySmall,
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
                        )

                        Box {
                            Surface(
                                onClick = { staffMenuExpanded = true },
                                color = if (isTeacherUnlocked) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isTeacherUnlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                ),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("open_teacher_console_button"),
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AccountCircle,
                                        contentDescription = if (isTeacherUnlocked) {
                                            "Menu Pengelola ($activeRoleLabel)"
                                        } else {
                                            "Menu Login Pengelola"
                                        },
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = staffMenuExpanded,
                                onDismissRequest = { staffMenuExpanded = false },
                                modifier = Modifier.widthIn(min = 220.dp),
                            ) {
                                Text(
                                    text = if (isTeacherUnlocked) {
                                        "PANEL AKTIF ($activeRoleLabel)"
                                    } else {
                                        "MASUK STAF / PENGELOLA"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(Icons.Default.SupervisorAccount, contentDescription = null)
                                    },
                                    text = {
                                        Column {
                                            Text("Pengawas", fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "Pantau mapel & kontrol sesi",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    },
                                    modifier = Modifier.testTag("lobby_role_pengawas"),
                                    onClick = {
                                        staffMenuExpanded = false
                                        onOpenTeacherEntryForLevel(0)
                                    },
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(Icons.Default.Groups, contentDescription = null)
                                    },
                                    text = {
                                        Column {
                                            Text("Pembimbing", fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "Pantau progres & peringkat",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    },
                                    modifier = Modifier.testTag("lobby_role_pembimbing"),
                                    onClick = {
                                        staffMenuExpanded = false
                                        onOpenTeacherEntryForLevel(1)
                                    },
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null)
                                    },
                                    text = {
                                        Column {
                                            Text("Admin", fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "Bank soal, kunci & cloud",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    },
                                    modifier = Modifier.testTag("lobby_role_admin"),
                                    onClick = {
                                        staffMenuExpanded = false
                                        onOpenTeacherEntryForLevel(2)
                                    },
                                )
                            }
                        }
                    }
                }

                // Clean Student Login Card
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Masuk Peserta Ujian",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Pilih mata pelajaran, isi nama lengkap, dan asal madrasah/sekolah Anda. Siswa masuk tanpa akun Gmail.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        // Grouped Mapel Dropdown
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Nama Mapel",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Surface(
                                    onClick = { mapelDropdownExpanded = true },
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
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
                                                imageVector = Icons.Default.MenuBook,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Column {
                                                Text(
                                                    text = selectedOption.nama,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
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
                                            imageVector = Icons.Default.ArrowDropDown,
                                            contentDescription = "Pilih Mata Pelajaran",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = mapelDropdownExpanded,
                                    onDismissRequest = { mapelDropdownExpanded = false },
                                    modifier = Modifier
                                        .widthIn(min = 280.dp, max = 440.dp)
                                        .heightIn(max = 360.dp),
                                ) {
                                    GroupMenuHeader("Bidang Agama")
                                    agamaOptions.forEach { option ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = option.nama,
                                                    fontWeight = if (option.id == selectedOption.id) FontWeight.SemiBold else FontWeight.Normal,
                                                )
                                            },
                                            onClick = {
                                                onUpdateStudentLoginForm(option.id, null, null, null)
                                                linkError = null
                                                mapelDropdownExpanded = false
                                            },
                                        )
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                    GroupMenuHeader("Bidang Sains dan Umum")
                                    sainsOptions.forEach { option ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = option.nama,
                                                    fontWeight = if (option.id == selectedOption.id) FontWeight.SemiBold else FontWeight.Normal,
                                                )
                                            },
                                            onClick = {
                                                onUpdateStudentLoginForm(option.id, null, null, null)
                                                linkError = null
                                                mapelDropdownExpanded = false
                                            },
                                        )
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                    GroupMenuHeader("Lainnya")
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = MAPEL_FORM_OPTION.nama,
                                                fontWeight = if (MAPEL_FORM_OPTION.id == selectedOption.id) FontWeight.SemiBold else FontWeight.Normal,
                                            )
                                        },
                                        onClick = {
                                            onUpdateStudentLoginForm(MAPEL_FORM_OPTION.id, null, null, null)
                                            linkError = null
                                            mapelDropdownExpanded = false
                                        },
                                    )
                                }
                            }

                            AnimatedVisibility(visible = isLinkMode) {
                                StudentLinkInputCard(
                                    linkValue = uiState.studentLinkUrlInput,
                                    errorMessage = linkError,
                                    enabled = !uiState.isBusy,
                                    title = "Tempel Link Soal (Sebelum Mengunci)",
                                    description = "Tempel tautan Google Form, Sheets, atau Docs dari Pengawas langsung di sini agar bebas copy-paste sebelum layar ujian dikunci. Boleh dikosongkan jika ingin memilih folder tautan setelah masuk.",
                                    showPrimaryAction = false,
                                    onLinkChange = {
                                        onUpdateStudentLoginForm(null, null, null, it)
                                        linkError = null
                                    },
                                    onPasteFeedback = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    },
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }

                        // Student Name Input
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Nama Siswa",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            OutlinedTextField(
                                value = uiState.studentNameInput,
                                onValueChange = { onUpdateStudentLoginForm(null, it, null, null) },
                                placeholder = { Text("Tulis nama lengkap (3–60 huruf)") },
                                leadingIcon = {
                                    Icon(Icons.Default.Person, contentDescription = null)
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Words,
                                    imeAction = ImeAction.Next,
                                ),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("nama_input"),
                            )
                        }

                        // Student Origin Madrasah / School Input
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Asal Madrasah / Sekolah",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            OutlinedTextField(
                                value = uiState.studentMadrasahInput,
                                onValueChange = { onUpdateStudentLoginForm(null, null, it, null) },
                                placeholder = { Text("Contoh: MTs Amtsilati Bangsri") },
                                leadingIcon = {
                                    Icon(Icons.Default.School, contentDescription = null)
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Words,
                                    imeAction = ImeAction.Done,
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { proceedToStudentPortal() }
                                ),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("madrasah_input"),
                            )
                        }

                        Button(
                            onClick = proceedToStudentPortal,
                            enabled = !uiState.isBusy,
                            shape = RoundedCornerShape(6.dp),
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
                                    imageVector = Icons.AutoMirrored.Filled.Login,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    text = if (isLinkMode && uiState.studentLinkUrlInput.isNotBlank()) {
                                        "Masuk & Buka Soal Link"
                                    } else {
                                        "Masuk"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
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
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}
