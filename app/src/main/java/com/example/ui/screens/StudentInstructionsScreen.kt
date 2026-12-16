package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.Grading
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.DEFAULT_PETUNJUK
import com.example.data.StudentIdentity
import com.example.data.UjianDoc
import com.example.ui.components.DayNightToggleButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.data.detectSplitOrFloatingWindow
import com.example.data.exitAppCleanly
import com.example.data.resolveMaxViolations
import com.example.ui.components.SplitWindowBlockerOverlay
import com.example.ui.viewmodel.CbtUiState
import kotlinx.coroutines.delay

private tailrec fun Context.findInstrActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findInstrActivity()
    else -> null
}

@Composable
fun StudentInstructionsScreen(
    uiState: CbtUiState,
    identity: StudentIdentity,
    ujian: UjianDoc,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onStartExam: () -> Unit,
    onBack: () -> Unit,
    onDismissMessage: () -> Unit,
    onDismissDeviceLocked: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val activity = remember(context) { context.findInstrActivity() }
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
        // Hardware back button locked after student login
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

    val instructions = ujian.petunjuk.ifEmpty { DEFAULT_PETUNJUK }
    val isGoogleFormOnly = ujian.jumlahSoal == 0L && ujian.formUrl.isNotBlank()
    val schemeLabel = if (ujian.skema == "poin") "Poin (+${ujian.poin.benar}/${ujian.poin.salah})" else "Persen (0–100)"

    val headerBrush = remember(isDarkTheme) {
        if (isDarkTheme) {
            Brush.linearGradient(listOf(HeaderGradientStartDark, HeaderGradientMidDark, HeaderGradientEndDark))
        } else {
            Brush.linearGradient(listOf(HeaderGradientStartLight, HeaderGradientMidLight, HeaderGradientEndLight))
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { _ ->
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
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
                            onClick = onBack,
                            color = MaterialTheme.colorScheme.surface,
                            shape = CircleShape,
                            shadowElevation = if (isDarkTheme) 0.dp else 1.dp,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("instructions_back_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Kembali pilih mapel",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Petunjuk Ujian",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "${identity.nama} • ${identity.asalMadrasah.ifBlank { "-" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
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

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Exam Info Summary Card
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(18.dp),
                        shadowElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Text(
                                        text = ujian.mapel.ifBlank { "Ujian CBT" },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                                Text(
                                    text = ujian.judul.ifBlank { ujian.mapel },
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            // 2x2 Compact Metric Grid
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    MetricChipCard(
                                        icon = Icons.Rounded.Assignment,
                                        label = "Jumlah Soal",
                                        value = if (ujian.jumlahSoal > 0L) "${ujian.jumlahSoal} Soal" else "Tautan CBT",
                                        modifier = Modifier.weight(1f),
                                    )
                                    MetricChipCard(
                                        icon = Icons.Rounded.Schedule,
                                        label = "Durasi",
                                        value = "${ujian.durasi} Menit",
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    MetricChipCard(
                                        icon = Icons.Rounded.Grading,
                                        label = "Penilaian",
                                        value = schemeLabel,
                                        modifier = Modifier.weight(1f),
                                    )
                                    MetricChipCard(
                                        icon = Icons.Rounded.Shield,
                                        label = "Pengawasan",
                                        value = if (ujian.antiCurang) "Maks ${resolveMaxViolations(true, ujian.batas)}x" else "Standar",
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

                            Text(
                                text = "Tata Tertib Peserta",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                instructions.forEachIndexed { idx, rule ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = CircleShape,
                                            modifier = Modifier.size(26.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "${idx + 1}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                        Text(
                                            text = rule,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(top = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            onClick = onBack,
                            enabled = !uiState.isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp),
                        ) {
                            Text("Kembali")
                        }
                        Button(
                            onClick = onStartExam,
                            enabled = !uiState.isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.7f)
                                .height(52.dp)
                                .testTag("start_exam_button"),
                        ) {
                            if (uiState.isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(
                                    text = if (isGoogleFormOnly) "Mulai Ujian" else "Mulai / Lanjutkan",
                                    fontWeight = FontWeight.Bold,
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
private fun MetricChipCard(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}
