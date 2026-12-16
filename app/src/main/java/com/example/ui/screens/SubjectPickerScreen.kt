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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.example.ui.theme.HeaderGradientEndDark
import com.example.ui.theme.HeaderGradientEndLight
import com.example.ui.theme.HeaderGradientMidDark
import com.example.ui.theme.HeaderGradientMidLight
import com.example.ui.theme.HeaderGradientStartDark
import com.example.ui.theme.HeaderGradientStartLight
import com.example.ui.theme.MadrasahBrassDark
import com.example.ui.theme.MadrasahBrassLight
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.ui.platform.LocalContext
import com.example.data.detectSplitOrFloatingWindow
import com.example.data.exitAppCleanly
import com.example.ui.components.SplitWindowBlockerOverlay
import com.example.ui.viewmodel.CbtUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private tailrec fun Context.findPickerActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findPickerActivity()
    else -> null
}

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
    onUpdateStudentLinkMapel: (String) -> Unit = {},
    onOpenPastedLinkExam: (String) -> Unit = {},
    onLogoutToLobby: () -> Unit,
    onDismissMessage: () -> Unit,
    onDismissDeviceLocked: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val context = LocalContext.current
    val activity = remember(context) { context.findPickerActivity() }
    val isEmulator = remember { isRunningOnEmulator() }
    var splitWindowReason by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(activity, isEmulator) {
        if (isEmulator) {
            splitWindowReason = null
            return@LaunchedEffect
        }
        while (true) {
            splitWindowReason = detectSplitOrFloatingWindow(activity)
            delay(1_500L)
        }
    }

    BackHandler(enabled = true) {
        // Hardware back button locked after student login; use explicit Keluar button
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
                TextButton(onClick = onDismissDeviceLocked) { Text("Mengerti") }
            },
        )
    }

    val isLinkMode = identity.mapelId == MAPEL_FORM_OPTION.id
    val filteredExams = remember(activeExams, identity.mapelId) {
        activeExams.filter { exam -> matchesLoginMapel(exam, identity.mapelId) }
    }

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
    var pasteLinkMapelError by remember(identity.uid) { mutableStateOf<String?>(null) }

    val validateAndOpenLink = {
        val result = validateAndCleanExamLink(uiState.studentLinkUrlInput)
        val cleanMapel = uiState.studentLinkMapelInput.trim()
        var valid = true
        if (!result.isValid) {
            pasteLinkError = result.errorMessage
            valid = false
        } else {
            pasteLinkError = null
        }
        if (cleanMapel.length < 2) {
            pasteLinkMapelError = "Pilih atau isi mata pelajaran untuk soal link ini."
            valid = false
        } else {
            pasteLinkMapelError = null
        }
        if (valid) {
            onUpdateStudentLinkUrl(result.normalizedUrl)
            onOpenPastedLinkExam(result.normalizedUrl)
        }
    }

    val headerBrush = remember(isDarkTheme) {
        if (isDarkTheme) {
            Brush.linearGradient(listOf(HeaderGradientStartDark, HeaderGradientMidDark, HeaderGradientEndDark))
        } else {
            Brush.linearGradient(listOf(HeaderGradientStartLight, HeaderGradientMidLight, HeaderGradientEndLight))
        }
    }

    val initials = remember(identity.nama) {
        identity.nama.trim().split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.take(1).uppercase() }
            .ifBlank { "P" }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
            ) {
                // Clean Modern Light Header (unified with LobbyScreen)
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
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape,
                            modifier = Modifier.size(46.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = initials,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                        Column {
                            Text(
                                text = identity.nama,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                            )
                            Text(
                                text = identity.asalMadrasah.ifBlank { "Peserta Ujian" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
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
                            onClick = onLogoutToLobby,
                            color = MaterialTheme.colorScheme.surface,
                            shape = CircleShape,
                            shadowElevation = if (isDarkTheme) 0.dp else 1.dp,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("student_logout_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = "Keluar",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Subject & Source Summary Card
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(18.dp),
                        shadowElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                color = if (isCloudExamsActive) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.size(46.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isCloudExamsActive) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                        contentDescription = null,
                                        tint = if (isCloudExamsActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = identity.mapelNama,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (isCloudExamsActive) {
                                        "Database Online aktif • ${filteredExams.size} paket tersedia"
                                    } else {
                                        "Bank soal lokal • ${filteredExams.size} paket tersedia"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    if (uiState.isBusy) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.size(8.dp))
                            Text("Membuka ujian...", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    if (isLinkMode) {
                        StudentLinkInputCard(
                            linkValue = uiState.studentLinkUrlInput,
                            errorMessage = pasteLinkError,
                            enabled = !uiState.isBusy,
                            title = "Tempel Link Soal dari Pengawas",
                            description = "Salin tautan Google Form, Sheets, Docs, atau PDF lalu pilih/isi mapel agar terpantau dengan jelas.",
                            showPrimaryAction = true,
                            primaryActionLabel = "Buka Soal Link",
                            onLinkChange = {
                                onUpdateStudentLinkUrl(it)
                                pasteLinkError = null
                            },
                            mapelValue = uiState.studentLinkMapelInput,
                            mapelError = pasteLinkMapelError,
                            onMapelChange = {
                                onUpdateStudentLinkMapel(it)
                                pasteLinkMapelError = null
                            },
                            onPasteFeedback = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                            onPrimaryAction = { validateAndOpenLink() },
                        )
                    }

                    if (folderGroups.isNotEmpty()) {
                        Text(
                            text = if (isLinkMode) "Paket Tautan Tersedia" else "Folder Soal ${identity.mapelNama}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 4.dp),
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            folderGroups.forEach { (folderName, examsInFolder) ->
                                val isExpanded = folderExpandedState[folderName] ?: true
                                FolderGroupCard(
                                    folderName = folderName,
                                    exams = examsInFolder,
                                    isExpanded = isExpanded,
                                    isBusy = uiState.isBusy,
                                    onToggleExpand = { folderExpandedState[folderName] = !isExpanded },
                                    onSelectExam = onSelectExam,
                                )
                            }
                        }
                    } else if (!isLinkMode) {
                        // Friendly Empty State Card
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(20.dp),
                            shadowElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = CircleShape,
                                    modifier = Modifier.size(64.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Inbox,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(32.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = "Belum Ada Paket Soal Aktif",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = "Pengawas atau Admin belum membuka akses ujian untuk ${identity.mapelNama}. Tunggu arahan Pengawas.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
            val blockedReason = splitWindowReason
            if (blockedReason != null) {
                SplitWindowBlockerOverlay(
                    reason = blockedReason,
                    onExitApp = { exitAppCleanly(activity) },
                )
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
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("folder_group_${folderName.lowercase().replace(" ", "_")}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = onToggleExpand,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("folder_toggle_${folderName.lowercase().replace(" ", "_")}"),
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
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isExpanded) Icons.Rounded.FolderOpen else Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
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
                        imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (isExpanded) "Tutup folder" else "Buka folder",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    exams.forEach { exam ->
                        val hasExternalLink = exam.formUrl.isNotBlank()
                        val isAvailable = exam.aktif && (exam.jumlahSoal > 0L || hasExternalLink)
                        SubjectExamRow(
                            title = exam.judul.ifBlank { exam.mapel },
                            subtitle = when {
                                exam.jumlahSoal > 0L ->
                                    "${exam.jumlahSoal} soal • ${exam.durasi} menit • ${exam.skema.uppercase()}"
                                hasExternalLink ->
                                    "Tautan Soal • ${exam.durasi} menit"
                                else ->
                                    "Menunggu soal dari Pengawas"
                            },
                            isLink = hasExternalLink && exam.jumlahSoal == 0L,
                            isEnabled = isAvailable && !isBusy,
                            badgeText = if (!isAvailable) "Belum siap" else "Siap",
                            onClick = { onSelectExam(exam) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjectExamRow(
    title: String,
    subtitle: String,
    isLink: Boolean,
    isEnabled: Boolean,
    badgeText: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = isEnabled,
        color = if (isEnabled) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        },
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            if (isEnabled) 1.25.dp else 1.dp,
            if (isEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .testTag("subject_row_${title.lowercase().replace(" ", "_")}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                color = if (isEnabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isLink) Icons.Rounded.Link else Icons.Rounded.Quiz,
                        contentDescription = null,
                        tint = if (isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Surface(
                        color = if (isEnabled) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isEnabled) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = if (isEnabled) Icons.Rounded.ChevronRight else Icons.Rounded.Lock,
                contentDescription = if (isEnabled) "Buka ujian" else "Belum tersedia",
                tint = if (isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
