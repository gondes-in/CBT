package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SupervisorAccount
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.CloudHubStatus
import com.example.data.DAFTAR_MAPEL
import com.example.data.MAPEL_FORM_OPTION
import com.example.data.isAuthorizedCloudEmail
import com.example.data.onGoogleSignInClicked
import com.example.data.performSignOut
import com.example.ui.components.DayNightToggleButton
import com.example.ui.components.TsamacoLogoMark
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.HeaderGradientEndDark
import com.example.ui.theme.HeaderGradientEndLight
import com.example.ui.theme.HeaderGradientMidDark
import com.example.ui.theme.HeaderGradientMidLight
import com.example.ui.theme.HeaderGradientStartDark
import com.example.ui.theme.HeaderGradientStartLight
import com.example.ui.theme.MadrasahBrassDark
import com.example.ui.theme.MadrasahBrassLight
import com.example.ui.viewmodel.CbtUiState
import kotlinx.coroutines.launch

@Composable
fun TeacherAuthScreen(
    uiState: CbtUiState,
    signedInEmail: String?,
    cloudHubStatus: CloudHubStatus = CloudHubStatus(),
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onSelectSupervisedMapel: (mapelId: String) -> Unit,
    onPreValidateTeacherCode: (mapelId: String, code: String) -> String?,
    onSubmitTeacherCode: (mapelId: String, code: String, onError: (String) -> Unit) -> Unit,
    onPreValidatePembimbingCode: (mapelId: String, madrasahFilter: String, code: String) -> String?,
    onSubmitPembimbingCode: (mapelId: String, madrasahFilter: String, code: String, onError: (String) -> Unit) -> Unit,
    onPreValidateAdminCredentials: (user: String, code: String) -> String?,
    onSubmitAdminCredentials: (user: String, code: String, onError: (String) -> Unit) -> Unit,
    onAuthorizedTeacherSignedIn: () -> Unit,
    onBeforeCloudSignOut: suspend () -> Unit = {},
    onBackToStudentLobby: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    // 0 = Pengawas, 1 = Pembimbing, 2 = Admin Utama
    var selectedLevel by remember(uiState.preferredAuthLevel) {
        mutableIntStateOf(uiState.preferredAuthLevel.coerceIn(0, 2))
    }
    var mapelMenuExpanded by remember { mutableStateOf(false) }

    // Pengawas state
    var kodeInput by remember { mutableStateOf("") }
    var showKode by remember { mutableStateOf(false) }
    var codeError by remember { mutableStateOf<String?>(null) }

    // Pembimbing state
    var pembimbingMapelMenuExpanded by remember { mutableStateOf(false) }
    var pembimbingMapelId by remember(uiState.preferredAuthLevel, uiState.teacherRole) {
        mutableStateOf(
            if (uiState.teacherRole == com.example.data.TeacherRole.PEMBIMBING && uiState.supervisedMapelId.isNotBlank()) {
                uiState.supervisedMapelId
            } else {
                "all"
            }
        )
    }
    var pembimbingMadrasah by remember(uiState.pembimbingMadrasahFilter) {
        mutableStateOf(uiState.pembimbingMadrasahFilter)
    }
    var pembimbingKode by remember { mutableStateOf("") }
    var showPembimbingKode by remember { mutableStateOf(false) }
    var pembimbingError by remember { mutableStateOf<String?>(null) }

    // Admin state (User + Kode, plus optional Cloud Google Sign-In)
    var adminUserInput by remember { mutableStateOf("") }
    var adminCodeInput by remember { mutableStateOf("") }
    var showAdminCode by remember { mutableStateOf(false) }
    var adminCredError by remember { mutableStateOf<String?>(null) }

    var isGoogleLoading by remember { mutableStateOf(false) }
    var googleError by remember { mutableStateOf<String?>(null) }

    BackHandler {
        onBackToStudentLobby()
    }

    val isCloudAdminSignedIn = isAuthorizedCloudEmail(signedInEmail)
    val isWrongAccount = !signedInEmail.isNullOrBlank() && !isAuthorizedCloudEmail(signedInEmail)

    val allMapels = remember { DAFTAR_MAPEL + MAPEL_FORM_OPTION }
    val selectedMapel = allMapels.firstOrNull { it.id == uiState.supervisedMapelId } ?: DAFTAR_MAPEL.first()

    val headerBrush = remember(isDarkTheme) {
        if (isDarkTheme) {
            Brush.linearGradient(listOf(HeaderGradientStartDark, HeaderGradientMidDark, HeaderGradientEndDark))
        } else {
            Brush.linearGradient(listOf(HeaderGradientStartLight, HeaderGradientMidLight, HeaderGradientEndLight))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Clean Modern Light Header (unified with LobbyScreen)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Surface(
                        onClick = onBackToStudentLobby,
                        color = MaterialTheme.colorScheme.surface,
                        shape = CircleShape,
                        shadowElevation = if (isDarkTheme) 0.dp else 1.dp,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("back_to_student_lobby_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali ke beranda siswa",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    DayNightToggleButton(
                        isDark = isDarkTheme,
                        onToggle = onToggleTheme,
                        showLabel = false,
                        onDarkSurface = false,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    TsamacoLogoMark(size = 50.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Portal Staf",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Masuk sebagai Pengawas, Pembimbing, atau Admin.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {

            // Three-Tier Staff Role Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StaffRoleTabButton(
                    selected = selectedLevel == 0,
                    label = "Pengawas",
                    icon = Icons.Default.SupervisorAccount,
                    tag = "role_tab_pengawas",
                    modifier = Modifier.weight(1f),
                    onClick = { selectedLevel = 0 },
                )
                StaffRoleTabButton(
                    selected = selectedLevel == 1,
                    label = "Pembimbing",
                    icon = Icons.Default.Groups,
                    tag = "role_tab_pembimbing",
                    modifier = Modifier.weight(1f),
                    onClick = { selectedLevel = 1 },
                )
                StaffRoleTabButton(
                    selected = selectedLevel == 2,
                    label = "Admin",
                    icon = Icons.Default.AdminPanelSettings,
                    tag = "role_tab_admin",
                    modifier = Modifier.weight(1f),
                    onClick = { selectedLevel = 2 },
                )
            }

            if (selectedLevel == 0 || selectedLevel == 1) {
                val isStaffCloudReady = !uiState.offlineModePreferred && cloudHubStatus.cloudReady
                Surface(
                    color = if (isStaffCloudReady) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isStaffCloudReady) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                        },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = if (isStaffCloudReady) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (isStaffCloudReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = when {
                                uiState.offlineModePreferred -> "Mode Offline dipilih di Lobby — data berjalan lokal di perangkat ini."
                                cloudHubStatus.cloudReady -> "Cloud Pusat Aktif (Admin sudah terhubung) — cukup masukkan kode untuk sinkron realtime."
                                else -> "Menunggu Admin menghubungkan Cloud Pusat — saat ini hanya data lokal yang tersedia."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isStaffCloudReady) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            when (selectedLevel) {
                0 -> {
                    // Level 0: Pengawas (Scoped to 1 Selected Mapel + Kode Pengawas)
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
                                    text = "Login Pengawas Mapel",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Memantau jalannya ujian 1 mata pelajaran, mengontrol penguncian peserta, dan membuka sesi ujian.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                            // Supervised Mapel Dropdown
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Mapel yang Diawasi", style = MaterialTheme.typography.labelLarge)
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    Surface(
                                        onClick = { mapelMenuExpanded = true },
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("pengawas_mapel_dropdown"),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                Column {
                                                    Text(selectedMapel.nama, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                                    Text(
                                                        text = when (selectedMapel.bidang) {
                                                            "agama" -> "Bidang Agama"
                                                            "sains" -> "Bidang Sains & Umum"
                                                            else -> "Soal Google Form / Link"
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Pilih mapel pengawasan")
                                        }
                                    }

                                    DropdownMenu(
                                        expanded = mapelMenuExpanded,
                                        onDismissRequest = { mapelMenuExpanded = false },
                                        modifier = Modifier.widthIn(min = 280.dp, max = 440.dp),
                                    ) {
                                        allMapels.forEach { opt ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = opt.nama,
                                                        fontWeight = if (opt.id == selectedMapel.id) FontWeight.Bold else FontWeight.Normal,
                                                    )
                                                },
                                                onClick = {
                                                    onSelectSupervisedMapel(opt.id)
                                                    mapelMenuExpanded = false
                                                    codeError = null
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            val submitPengawas = {
                                val validationErr = onPreValidateTeacherCode(selectedMapel.id, kodeInput)
                                if (validationErr != null) {
                                    codeError = validationErr
                                } else {
                                    onSubmitTeacherCode(selectedMapel.id, kodeInput) { codeError = it }
                                }
                            }

                            OutlinedTextField(
                                value = kodeInput,
                                onValueChange = {
                                    kodeInput = it
                                    codeError = null
                                },
                                label = { Text("Kode Pengawas") },
                                placeholder = { Text("Masukkan kode pengawas") },
                                leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { showKode = !showKode }) {
                                        Icon(
                                            imageVector = if (showKode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = if (showKode) "Sembunyikan kode" else "Tampilkan kode",
                                        )
                                    }
                                },
                                visualTransformation = if (showKode) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = { submitPengawas() }
                                ),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("teacher_code_input"),
                            )

                            if (codeError != null) {
                                AuthErrorBox(codeError.orEmpty())
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Hak akses Pengawas (${selectedMapel.nama}): pantau peserta, tambah waktu, lepas kunci perangkat, paksa selesai, ranking, & pengaturan sesi ujian. Bank soal & kunci jawaban dilindungi khusus Admin.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }

                            Button(
                                onClick = submitPengawas,
                                enabled = !uiState.isBusy && !isGoogleLoading,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("teacher_code_submit_button"),
                            ) {
                                if (isGoogleLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(8.dp))
                                    Text("Masuk Sebagai Pengawas")
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Level 3: Pembimbing Madrasah / Kontingen
                    val selectedPembimbingMapelName = if (pembimbingMapelId == "all") {
                        "Semua Mapel (Lintas Mapel)"
                    } else {
                        allMapels.firstOrNull { it.id == pembimbingMapelId }?.nama ?: "Semua Mapel (Lintas Mapel)"
                    }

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
                                    text = "Login Pembimbing Madrasah",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Memantau progres peserta binaan, melihat peringkat/ranking, rekap madrasah, & mencetak sertifikat PDF secara aman (lihat-saja).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                            OutlinedTextField(
                                value = pembimbingMadrasah,
                                onValueChange = {
                                    pembimbingMadrasah = it
                                    pembimbingError = null
                                },
                                label = { Text("Filter Asal Madrasah Binaan (Opsional)") },
                                placeholder = { Text("Contoh: MTs Amtsilati (kosong = semua)") },
                                supportingText = {
                                    Text("Isi sebagian nama madrasah agar daftar pantau otomatis menyorot peserta binaan Anda, atau kosongkan untuk melihat semua.")
                                },
                                leadingIcon = { Icon(Icons.Default.School, contentDescription = null) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Words,
                                    imeAction = ImeAction.Next,
                                ),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pembimbing_madrasah_input"),
                            )

                            // Mapel Bimbingan Dropdown (includes "all")
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Cakupan Mapel Bimbingan", style = MaterialTheme.typography.labelLarge)
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    Surface(
                                        onClick = { pembimbingMapelMenuExpanded = true },
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("pembimbing_mapel_dropdown"),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                Text(
                                                    text = selectedPembimbingMapelName,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                )
                                            }
                                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Pilih cakupan mapel pembimbing")
                                        }
                                    }

                                    DropdownMenu(
                                        expanded = pembimbingMapelMenuExpanded,
                                        onDismissRequest = { pembimbingMapelMenuExpanded = false },
                                        modifier = Modifier.widthIn(min = 280.dp, max = 440.dp),
                                    ) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "Semua Mapel (Lintas Mapel)",
                                                    fontWeight = if (pembimbingMapelId == "all") FontWeight.Bold else FontWeight.Normal,
                                                )
                                            },
                                            onClick = {
                                                pembimbingMapelId = "all"
                                                pembimbingMapelMenuExpanded = false
                                                pembimbingError = null
                                            },
                                        )
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                        allMapels.forEach { opt ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = opt.nama,
                                                        fontWeight = if (opt.id == pembimbingMapelId) FontWeight.Bold else FontWeight.Normal,
                                                    )
                                                },
                                                onClick = {
                                                    pembimbingMapelId = opt.id
                                                    pembimbingMapelMenuExpanded = false
                                                    pembimbingError = null
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            val submitPembimbing = {
                                val validationErr = onPreValidatePembimbingCode(
                                    pembimbingMapelId,
                                    pembimbingMadrasah,
                                    pembimbingKode,
                                )
                                if (validationErr != null) {
                                    pembimbingError = validationErr
                                } else {
                                    onSubmitPembimbingCode(
                                        pembimbingMapelId,
                                        pembimbingMadrasah,
                                        pembimbingKode,
                                    ) { pembimbingError = it }
                                }
                            }

                            OutlinedTextField(
                                value = pembimbingKode,
                                onValueChange = {
                                    pembimbingKode = it
                                    pembimbingError = null
                                },
                                label = { Text("Kode Pembimbing") },
                                placeholder = { Text("Masukkan kode pembimbing") },
                                leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { showPembimbingKode = !showPembimbingKode }) {
                                        Icon(
                                            imageVector = if (showPembimbingKode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = if (showPembimbingKode) "Sembunyikan kode" else "Tampilkan kode",
                                        )
                                    }
                                },
                                visualTransformation = if (showPembimbingKode) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = { submitPembimbing() }
                                ),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pembimbing_code_input"),
                            )

                            if (pembimbingError != null) {
                                AuthErrorBox(pembimbingError.orEmpty())
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Hak akses Pembimbing (lihat-saja): pantau progres & nilai peserta binaan, lihat Ranking & Juara, Rekap Madrasah, ekspor laporan CSV, & cetak Sertifikat PDF. Pembimbing tidak dapat mengubah soal, kunci, waktu, atau status ujian.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }

                            Button(
                                onClick = submitPembimbing,
                                enabled = !uiState.isBusy && !isGoogleLoading,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("pembimbing_code_submit_button"),
                            ) {
                                if (isGoogleLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(8.dp))
                                    Text("Masuk Sebagai Pembimbing")
                                }
                            }
                        }
                    }
                }

                else -> {
                    // Level 4: Admin Utama (User + Kode, with optional Cloud Firestore Sync)
                    val submitAdmin = {
                        val validationErr = onPreValidateAdminCredentials(adminUserInput, adminCodeInput)
                        if (validationErr != null) {
                            adminCredError = validationErr
                        } else {
                            onSubmitAdminCredentials(adminUserInput, adminCodeInput) { adminCredError = it }
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Text(
                                    text = "Login Admin Utama",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            Text(
                                text = "Admin memiliki kendali penuh untuk seluruh 12+ mata pelajaran, impor bank soal Word/Excel/JSON & tarik soal dari Google Form/Sheets/Docs, analisis butir soal, verifikasi kunci jawaban, & reset peserta.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                            OutlinedTextField(
                                value = adminUserInput,
                                onValueChange = {
                                    adminUserInput = it
                                    adminCredError = null
                                },
                                label = { Text("User Admin") },
                                placeholder = { Text("Masukkan username admin") },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_user_input"),
                            )

                            OutlinedTextField(
                                value = adminCodeInput,
                                onValueChange = {
                                    adminCodeInput = it
                                    adminCredError = null
                                },
                                label = { Text("Kode Admin") },
                                placeholder = { Text("Masukkan kode admin") },
                                leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { showAdminCode = !showAdminCode }) {
                                        Icon(
                                            imageVector = if (showAdminCode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = if (showAdminCode) "Sembunyikan kode" else "Tampilkan kode",
                                        )
                                    }
                                },
                                visualTransformation = if (showAdminCode) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = { submitAdmin() }
                                ),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_code_input"),
                            )

                            if (adminCredError != null) {
                                AuthErrorBox(adminCredError.orEmpty())
                            }

                            Button(
                                onClick = submitAdmin,
                                enabled = !uiState.isBusy && !isGoogleLoading,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("admin_credentials_submit_button"),
                            ) {
                                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                Text("Masuk Sebagai Admin")
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudSync,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Sinkronisasi Database Online (Cloud Firestore)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("Status Database Online:", style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        text = if (isCloudAdminSignedIn) {
                                            "Terhubung ($signedInEmail) — soal & nilai langsung sinkron online"
                                        } else {
                                            "Tautkan akun Google resmi (mtstsamaco@gmail.com) agar soal otomatis tersinkron ke semua HP siswa"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isCloudAdminSignedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (isCloudAdminSignedIn) FontWeight.Bold else FontWeight.Normal,
                                    )
                                }
                            }

                            if (isWrongAccount) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                        Text(
                                            text = "Akun '$signedInEmail' tidak terdaftar sebagai Admin Cloud. Silakan ganti dengan akun Google Admin resmi.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        isGoogleLoading = true
                                        performSignOut(credentialManager, scope) {
                                            isGoogleLoading = false
                                        }
                                    },
                                    enabled = !isGoogleLoading,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Default.SwapHoriz, contentDescription = null)
                                    Spacer(Modifier.size(6.dp))
                                    Text("Ganti Akun Google")
                                }
                            } else {
                                if (googleError != null) {
                                    Text(
                                        text = googleError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (isCloudAdminSignedIn) {
                                            onAuthorizedTeacherSignedIn()
                                        } else {
                                            googleError = null
                                            isGoogleLoading = true
                                            onGoogleSignInClicked(
                                                context = context,
                                                credentialManager = credentialManager,
                                                onAuthSuccess = {
                                                    isGoogleLoading = false
                                                    onAuthorizedTeacherSignedIn()
                                                },
                                                onAuthError = { msg ->
                                                    isGoogleLoading = false
                                                    googleError = msg
                                                },
                                                scope = scope,
                                                onAuthCancelled = { isGoogleLoading = false },
                                            )
                                        }
                                    },
                                    enabled = !isGoogleLoading,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("google_sign_in_button"),
                                ) {
                                    if (isGoogleLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                        )
                                    } else {
                                        Text(
                                            if (isCloudAdminSignedIn) {
                                                "Masuk Panel Admin (Cloud Aktif)"
                                            } else {
                                                "Hubungkan Google (Admin Cloud)"
                                            }
                                        )
                                    }
                                }
                                if (isCloudAdminSignedIn) {
                                    OutlinedButton(
                                        onClick = {
                                            isGoogleLoading = true
                                            scope.launch {
                                                onBeforeCloudSignOut()
                                                performSignOut(credentialManager, scope) {
                                                    isGoogleLoading = false
                                                }
                                            }
                                        },
                                        enabled = !isGoogleLoading,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(Icons.Default.SwapHoriz, contentDescription = null)
                                        Spacer(Modifier.size(6.dp))
                                        Text("Keluar / Ganti Akun Google")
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
private fun StaffRoleTabButton(
    selected: Boolean,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
            contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        ),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 8.dp),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .height(50.dp)
            .testTag(tag),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.size(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun AuthErrorBox(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(10.dp),
        )
    }
}
