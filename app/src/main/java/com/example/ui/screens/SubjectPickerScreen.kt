package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.FOLDER_SUGGESTIONS
import com.example.data.MAPEL_FORM_OPTION
import com.example.data.StudentIdentity
import com.example.data.UjianDoc
import com.example.data.matchesLoginMapel
import com.example.data.resolveExamFolderName
import com.example.data.validateAndCleanExamLink
import com.example.ui.components.DayNightToggleButton
import com.example.ui.components.StudentLinkInputCard
import com.example.ui.components.TsamacoLogoMark
import com.example.ui.viewmodel.CbtUiState
import kotlinx.coroutines.launch

@Composable
fun SubjectPickerScreen(
    uiState: CbtUiState,
    identity: StudentIdentity,
    activeExams: List<UjianDoc>,
    isCloudExamsActive: Boolean = false,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onSelectExam: (UjianDoc) -> Unit,
    onUpdateStudentLinkUrl: (String) -> Unit = {},
    onOpenPastedLinkExam: (String) -> Unit = {},
    onLogoutToLobby: () -> Unit,
    onDismissMessage: () -> Unit,
    onDismissDeviceLocked: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(enabled = true) {
        // Hardware back button locked after student login; use explicit Keluar button if needed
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

    val isLinkMode = identity.mapelId == MAPEL_FORM_OPTION.id

    // Strictly filter exams to only the subject chosen before student login
    val filteredExams = remember(activeExams, identity.mapelId) {
        activeExams.filter { exam ->
            matchesLoginMapel(exam, identity.mapelId)
        }
    }

    // Group filtered exams into folders (e.g. TSAMACO 2026, TSAMACO 2023, Tryout 1, LP. Ma'arif)
    val folderGroups = remember(filteredExams) {
        val grouped = filteredExams.groupBy { resolveExamFolderName(it) }
        val priorityOrder = FOLDER_SUGGESTIONS.mapIndexed { idx, name -> name.lowercase() to idx }.toMap()
        grouped.entries
            .sortedWith(
                compareBy<Map.Entry<String, List<UjianDoc>>> {
                    priorityOrder[it.key.lowercase()] ?: Int.MAX_VALUE
                }.thenBy { it.key.lowercase() }
            )
            .map { (folderName, list) ->
                val sortedList = list.sortedWith(
                    compareByDescending<UjianDoc> { it.aktif && (it.jumlahSoal > 0L || it.formUrl.isNotBlank()) }
                        .thenBy { it.judul.lowercase() }
                )
                folderName to sortedList
            }
    }

    val folderExpandedState = remember { mutableStateMapOf<String, Boolean>() }

    var pasteLinkError by remember(identity.uid) { mutableStateOf<String?>(null) }

    val validateAndOpenLink = {
        val result = validateAndCleanExamLink(uiState.studentLinkUrlInput)
        if (!result.isValid) {
            pasteLinkError = result.errorMessage
        } else {
            pasteLinkError = null
            onUpdateStudentLinkUrl(result.normalizedUrl)
            onOpenPastedLinkExam(result.normalizedUrl)
        }
    }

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
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Header Bar
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            TsamacoLogoMark(size = 36.dp)
                            Column {
                                Text(
                                    text = identity.nama,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "${identity.asalMadrasah.ifBlank { "-" }} • Mapel: ${identity.mapelNama}",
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
                            OutlinedButton(
                                onClick = onLogoutToLobby,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("student_logout_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = "Keluar",
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.size(4.dp))
                                Text("Keluar", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                if (uiState.isBusy) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(8.dp))
                        Text("Membuka ujian...", style = MaterialTheme.typography.bodySmall)
                    }
                }

                // Selected Subject Scope & Database Source Banner
                Surface(
                    color = if (isCloudExamsActive) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isCloudExamsActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Paket Soal Mapel: ${identity.mapelNama}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (isCloudExamsActive) {
                                "Sumber Soal: Database Online (Cloud Firestore) — hanya menampilkan folder & paket soal untuk mapel yang Anda pilih."
                            } else {
                                "Sumber Soal: Menunggu sinkronisasi dari Database Online (menampilkan paket lokal mapel ${identity.mapelNama})."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isCloudExamsActive) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }

                // Direct Student Copy-Paste Link Card when "Lainnya / Soal Link" is selected
                if (isLinkMode) {
                    StudentLinkInputCard(
                        linkValue = uiState.studentLinkUrlInput,
                        errorMessage = pasteLinkError,
                        enabled = !uiState.isBusy,
                        title = "Tempel Link Soal dari Pengawas",
                        description = "Salin tautan Google Form, Google Sheets, atau Google Docs dari Pengawas (boleh seluruh pesan chat), lalu tekan Tempel untuk langsung membuka ujian.",
                        showPrimaryAction = true,
                        primaryActionLabel = "Buka Soal Link",
                        onLinkChange = {
                            onUpdateStudentLinkUrl(it)
                            pasteLinkError = null
                        },
                        onPasteFeedback = { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        },
                        onPrimaryAction = { validateAndOpenLink() },
                    )
                }

                // Folder Groups for the Selected Mapel
                if (folderGroups.isNotEmpty()) {
                    SectionTitle(
                        if (isLinkMode) "Paket Tautan Tersedia dari Pengawas"
                        else "Folder Soal ${identity.mapelNama}"
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        folderGroups.forEach { (folderName, examsInFolder) ->
                            val isExpanded = folderExpandedState[folderName] ?: true
                            FolderGroupCard(
                                folderName = folderName,
                                exams = examsInFolder,
                                isExpanded = isExpanded,
                                isBusy = uiState.isBusy,
                                onToggleExpand = {
                                    folderExpandedState[folderName] = !isExpanded
                                },
                                onSelectExam = onSelectExam,
                            )
                        }
                    }
                } else if (!isLinkMode) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Belum Ada Paket Soal Aktif untuk ${identity.mapelNama}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Pengawas atau Admin belum membuka akses ujian untuk mapel ${identity.mapelNama}, atau paket soal masih kosong. Tunggu arahan Pengawas lalu coba muat ulang.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderGroupCard(
    folderName: String,
    exams: List<UjianDoc>,
    isExpanded: Boolean,
    isBusy: Boolean,
    onToggleExpand: () -> Unit,
    onSelectExam: (UjianDoc) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("folder_group_${folderName.lowercase().replace(" ", "_")}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = onToggleExpand,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("folder_toggle_${folderName.lowercase().replace(" ", "_")}"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.FolderOpen else Icons.Default.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = folderName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "${exams.size} paket soal",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) "Tutup folder" else "Buka folder",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    exams.forEach { exam ->
                        val hasExternalLink = exam.formUrl.isNotBlank()
                        val isAvailable = exam.aktif && (exam.jumlahSoal > 0L || hasExternalLink)
                        SubjectExamRow(
                            title = exam.judul.ifBlank { exam.mapel },
                            subtitle = when {
                                exam.jumlahSoal > 0L ->
                                    "${exam.jumlahSoal} soal • ${exam.durasi} menit • Skema ${exam.skema.uppercase()}"
                                hasExternalLink ->
                                    "Tautan Soal • ${exam.durasi} menit (Terkunci di Aplikasi)"
                                else ->
                                    "Menunggu pengawas mengisi soal"
                            },
                            isYourMapel = true,
                            isEnabled = isAvailable && !isBusy,
                            badgeText = if (!isAvailable) "Belum tersedia" else null,
                            onClick = { onSelectExam(exam) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun SubjectExamRow(
    title: String,
    subtitle: String,
    isYourMapel: Boolean,
    isEnabled: Boolean,
    badgeText: String?,
    onClick: () -> Unit,
) {
    val borderColor = if (isYourMapel && isEnabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline
    }

    Surface(
        onClick = onClick,
        enabled = isEnabled,
        color = if (isEnabled) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(if (isYourMapel && isEnabled) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("subject_row_${title.lowercase().replace(" ", "_")}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isEnabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    if (badgeText != null) {
                        Box(
                            modifier = Modifier
                                .background(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(4.dp),
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.size(10.dp))

            Icon(
                imageVector = if (isEnabled) Icons.Default.ChevronRight else Icons.Default.Lock,
                contentDescription = if (isEnabled) "Buka ujian" else "Belum tersedia",
                tint = if (isEnabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}
