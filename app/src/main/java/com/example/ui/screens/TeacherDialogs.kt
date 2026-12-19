package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MarkChatUnread
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ChatKeyLeakDetector
import com.example.data.CloudHubStatus
import com.example.data.DAFTAR_MAPEL
import com.example.data.FOLDER_SUGGESTIONS
import com.example.data.ImportedExamBundle
import com.example.data.MAPEL_FORM_OPTION
import com.example.data.MapelOption
import com.example.data.MonitorRow
import com.example.data.PelanggaranLog
import com.example.data.SoalDoc
import com.example.data.TeacherRole
import com.example.data.TemplateFormat
import com.example.data.UjianDoc
import com.example.data.resolveExamFolderName
import com.example.ui.components.RichExamContent
import com.example.ui.components.encodeImageUriToDataUri
import com.example.ui.theme.IbmPlexMonoFamily
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportPreviewDialog(
    bundle: ImportedExamBundle,
    allExams: List<UjianDoc>,
    currentSelectedUjianId: String,
    isBusy: Boolean,
    hasExistingParticipants: (String) -> Boolean,
    onUpdatePreviewKey: (no: Long, newKeys: List<String>) -> Unit,
    onCommitImport: (targetMapel: MapelOption?, targetUjianId: String, replaceAll: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val defaultTargetId = bundle.suggestedUjian?.id ?: currentSelectedUjianId
    var targetUjianId by remember(bundle) { mutableStateOf(defaultTargetId) }
    var dropdownOpen by remember { mutableStateOf(false) }

    val allKnownMapels = remember { DAFTAR_MAPEL + MAPEL_FORM_OPTION }
    val selectedTargetExam = allExams.firstOrNull { it.id == targetUjianId }
    val targetMapelOption = selectedTargetExam?.let { ex ->
        allKnownMapels.firstOrNull { it.id == ex.mapelId || it.ujianId == ex.id }
    } ?: allKnownMapels.firstOrNull { it.ujianId == targetUjianId }
    val targetLabel = selectedTargetExam?.let {
        "[${resolveExamFolderName(it)}] ${it.judul.ifBlank { it.mapel }} (${it.id})"
    } ?: targetMapelOption?.let { "${it.nama} (${it.ujianId})" } ?: targetUjianId

    val lockedByParticipants = hasExistingParticipants(targetUjianId)
    val missingKeyNos = bundle.questions.filter { it.kunci.isEmpty() }.map { it.no }
    val invalidOptionNos = bundle.questions.filter { it.opsi.size < 2 }.map { it.no }
    val canCommitImport = !isBusy && !lockedByParticipants && missingKeyNos.isEmpty() && invalidOptionNos.isEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Pratinjau Impor (${bundle.questions.size} soal)")
                Text(
                    text = bundle.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Tujuan Simpan Mapel / Ujian", style = MaterialTheme.typography.labelLarge)
                Box {
                    Surface(
                        onClick = { dropdownOpen = true },
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = targetLabel,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }
                    }
                    DropdownMenu(
                        expanded = dropdownOpen,
                        onDismissRequest = { dropdownOpen = false },
                    ) {
                        allKnownMapels.forEach { opt ->
                            val existing = allExams.firstOrNull { it.id == opt.ujianId }
                            val label = if (existing != null) {
                                "[${resolveExamFolderName(existing)}] ${existing.judul.ifBlank { opt.nama }} (${opt.ujianId})"
                            } else {
                                "${opt.nama} (${opt.ujianId})"
                            }
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    targetUjianId = opt.ujianId
                                    dropdownOpen = false
                                },
                            )
                        }
                        allExams.filter { e -> allKnownMapels.none { it.ujianId == e.id } }.forEach { custom ->
                            DropdownMenuItem(
                                text = {
                                    Text("[${resolveExamFolderName(custom)}] ${custom.judul.ifBlank { custom.mapel }} (${custom.id})")
                                },
                                onClick = {
                                    targetUjianId = custom.id
                                    dropdownOpen = false
                                },
                            )
                        }
                    }
                }

                if (missingKeyNos.isNotEmpty() || invalidOptionNos.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (missingKeyNos.isNotEmpty()) {
                                val sample = missingKeyNos.take(6).joinToString(", ")
                                val tail = if (missingKeyNos.size > 6) ", dst." else ""
                                Text(
                                    text = "${missingKeyNos.size} soal belum memiliki kunci jawaban (No. $sample$tail). Klik chip kunci di kartu soal sebelum menyimpan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                            if (invalidOptionNos.isNotEmpty()) {
                                Text(
                                    text = "Soal No. ${invalidOptionNos.joinToString(", ")} memiliki kurang dari 2 pilihan jawaban.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }

                if (lockedByParticipants) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    ) {
                        Text(
                            text = "Ujian tujuan sudah memiliki peserta. Ulang semua siswa dari tab Pantau terlebih dahulu sebelum menyimpan soal.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                if (bundle.catatanKunci.isNotBlank() || bundle.globalWarnings.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Catatan Verifikasi Kunci",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                            if (bundle.catatanKunci.isNotBlank()) {
                                Text(
                                    text = bundle.catatanKunci,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                            if (bundle.kunciPerluDicekRendah.isNotEmpty()) {
                                Text(
                                    text = "Prioritas cek rendah: No. ${bundle.kunciPerluDicekRendah.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                            if (bundle.kunciPerluDicekSedang.isNotEmpty()) {
                                Text(
                                    text = "Cek sedang: No. ${bundle.kunciPerluDicekSedang.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                            bundle.globalWarnings.forEach { w ->
                                Text(
                                    text = "• $w",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                        }
                    }
                }

                bundle.questions.forEach { item ->
                    val isLow = item.no in bundle.kunciPerluDicekRendah
                    val isMed = item.no in bundle.kunciPerluDicekSedang
                    val note = bundle.catatanSoal[item.no.toString()]

                    Surface(
                        color = if (isLow || item.warnings.isNotEmpty()) {
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isLow || item.warnings.isNotEmpty()) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Soal #${item.no}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = IbmPlexMonoFamily),
                                )
                                if (isLow) {
                                    Text(
                                        text = "Kunci perlu dicek",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                } else if (isMed) {
                                    Text(
                                        text = "Cek sedang",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary,
                                    )
                                }
                            }

                            RichExamContent(
                                rawText = item.teks,
                                gambarMap = bundle.imagesDataUriById,
                            )

                            if (!note.isNullOrBlank()) {
                                Text(
                                    text = "Catatan: $note",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            if (item.warnings.isNotEmpty()) {
                                Text(
                                    text = "Peringatan: ${item.warnings.joinToString("; ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                item.opsi.keys.forEach { key ->
                                    val selected = key in item.kunci
                                    Surface(
                                        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(4.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                                        ),
                                        modifier = Modifier.clickable {
                                            val next = if (selected) {
                                                item.kunci - key
                                            } else {
                                                (item.kunci + key).distinct().sorted()
                                            }
                                            onUpdatePreviewKey(item.no, next)
                                        },
                                    ) {
                                        Text(
                                            text = "Kunci $key",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onCommitImport(targetMapelOption, targetUjianId, false) },
                    enabled = canCommitImport,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text("Tambah")
                }
                Button(
                    onClick = { onCommitImport(targetMapelOption, targetUjianId, true) },
                    enabled = canCommitImport,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.testTag("commit_replace_import_button"),
                ) {
                    Text("Ganti Semua")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        },
    )
}

@Composable
fun QuestionEditorDialog(
    initialSoal: SoalDoc?,
    initialWacana: String,
    initialKeys: List<String>,
    onUploadImage: (dataUri: String, onTagReady: (String) -> Unit) -> Unit,
    onSave: (
        existingNo: Long?,
        teks: String,
        wacana: String,
        opsi: Map<String, String>,
        kunci: List<String>,
        onSuccess: () -> Unit,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var wacana by remember { mutableStateOf(initialWacana) }
    var teks by remember { mutableStateOf(initialSoal?.teks.orEmpty()) }
    var optA by remember { mutableStateOf(initialSoal?.opsi?.get("A").orEmpty()) }
    var optB by remember { mutableStateOf(initialSoal?.opsi?.get("B").orEmpty()) }
    var optC by remember { mutableStateOf(initialSoal?.opsi?.get("C").orEmpty()) }
    var optD by remember { mutableStateOf(initialSoal?.opsi?.get("D").orEmpty()) }
    var optE by remember { mutableStateOf(initialSoal?.opsi?.get("E").orEmpty()) }
    var selectedKeys by remember {
        mutableStateOf(initialKeys.ifEmpty { listOf("A") }.toSet())
    }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isEncodingImage by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            errorText = null
            isEncodingImage = true
            scope.launch {
                val dataUri = withContext(Dispatchers.IO) { encodeImageUriToDataUri(context, uri) }
                isEncodingImage = false
                if (dataUri != null) {
                    onUploadImage(dataUri) { tag ->
                        teks = if (teks.isBlank()) tag else "$teks\n$tag"
                    }
                } else {
                    errorText = "Gagal memproses gambar. Gunakan gambar PNG/JPG berukuran lebih kecil."
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialSoal == null) "Tambah Soal Baru" else "Edit Soal No. ${initialSoal.no}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (errorText != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    ) {
                        Text(
                            text = errorText.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            com.example.data.StaffExternalIntentGuard.markLaunchingExternal()
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isEncodingImage,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(if (isEncodingImage) "Memproses..." else "Sisip Gambar", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val snippet = "\n[tabel]\nKolom 1|Kolom 2\nIsi 1|Isi 2\n[/tabel]"
                            teks += snippet
                        },
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Sisip Tabel", maxLines = 1)
                    }
                }

                OutlinedTextField(
                    value = wacana,
                    onValueChange = { wacana = it },
                    label = { Text("Wacana (opsional)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = teks,
                    onValueChange = { teks = it; errorText = null },
                    label = { Text("Teks Pertanyaan (mendukung $...$ dan [tabel])") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )

                listOf(
                    "A" to Pair(optA) { v: String -> optA = v; errorText = null },
                    "B" to Pair(optB) { v: String -> optB = v; errorText = null },
                    "C" to Pair(optC) { v: String -> optC = v; errorText = null },
                    "D" to Pair(optD) { v: String -> optD = v; errorText = null },
                    "E" to Pair(optE) { v: String -> optE = v; errorText = null },
                ).forEach { (letter, pair) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val checked = selectedKeys.contains(letter)
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (checked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable {
                                    selectedKeys = if (checked) selectedKeys - letter else selectedKeys + letter
                                    errorText = null
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = letter,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (checked) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        OutlinedTextField(
                            value = pair.first,
                            onValueChange = pair.second,
                            label = { Text("Opsi $letter") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val map = linkedMapOf<String, String>()
                    if (optA.isNotBlank()) map["A"] = optA.trim()
                    if (optB.isNotBlank()) map["B"] = optB.trim()
                    if (optC.isNotBlank()) map["C"] = optC.trim()
                    if (optD.isNotBlank()) map["D"] = optD.trim()
                    if (optE.isNotBlank()) map["E"] = optE.trim()
                    val validKeys = selectedKeys.filter { it in map.keys }.sorted()
                    when {
                        teks.isBlank() -> errorText = "Teks pertanyaan wajib diisi."
                        map.size < 2 -> errorText = "Minimal harus mengisi 2 pilihan jawaban."
                        validKeys.isEmpty() -> errorText = "Pilih minimal 1 kunci jawaban pada opsi yang terisi."
                        else -> onSave(
                            initialSoal?.no,
                            teks,
                            wacana,
                            map,
                            validKeys,
                            onDismiss,
                        )
                    }
                },
                enabled = !isEncodingImage,
                shape = RoundedCornerShape(6.dp),
            ) {
                Text("Simpan Soal")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ParticipantActionDialog(
    row: MonitorRow,
    exam: UjianDoc?,
    questions: List<SoalDoc>,
    keysMap: Map<String, List<String>>,
    logs: List<PelanggaranLog>,
    canResetParticipant: Boolean,
    canManageParticipant: Boolean = true,
    canViewAnswerDetail: Boolean = true,
    canRemoteControl: Boolean = false,
    canMessageParticipant: Boolean = canRemoteControl,
    onAddExtraTime: (Int) -> Unit,
    onReleaseDeviceLock: () -> Unit,
    onForceSubmit: () -> Unit,
    onResetParticipant: () -> Unit,
    onDeleteParticipant: () -> Unit = {},
    onSendMessage: () -> Unit = {},
    onToggleAdminLock: (Boolean) -> Unit = {},
    onForceExitApp: () -> Unit = {},
    onPrintCertificate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.forLanguageTag("id-ID")) }
    val shortTimeFmt = remember { SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID")) }
    var activeTab by remember { mutableStateOf(0) }
    var answerFilter by remember { mutableStateOf("Semua") }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmDeleteParticipant by remember { mutableStateOf(false) }
    var confirmForceFinish by remember { mutableStateOf(false) }
    var confirmForceExit by remember { mutableStateOf(false) }
    val hasDeviceLock = !row.deviceId.isNullOrBlank() || row.lastSeenMs > 0L
    var showDeviceReleasedBanner by remember(row.uid) { mutableStateOf(false) }
    LaunchedEffect(hasDeviceLock) {
        if (hasDeviceLock) {
            showDeviceReleasedBanner = false
        }
    }

    val questionByNo = remember(questions) { questions.associateBy { it.no } }
    val displayIds = remember(row.orderedIds, questions) {
        if (row.orderedIds.isNotEmpty()) row.orderedIds else questions.sortedBy { it.no }.map { it.no }
    }
    val initials = remember(row.nama) {
        row.nama.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "P" }
    }
    val maxLimit = com.example.data.resolveMaxViolations(exam?.antiCurang ?: true, exam?.batas ?: 3L)
    val hasViolation = row.pelanggaran > 0 || row.darurat > 0
    val completionPct = if (row.total > 0) ((row.terjawab * 100) / row.total).coerceIn(0, 100) else 0
    val mapelLabel = row.mapelLogin.ifBlank { row.mapel.ifBlank { exam?.mapel.orEmpty() } }.ifBlank { "-" }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .widthIn(max = 600.dp)
                .heightIn(max = 760.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header Kartu Detail Peserta
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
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
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = row.nama,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${row.asalMadrasah.ifBlank { "Madrasah belum diisi" }} • $mapelLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("participant_detail_close_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Tutup kartu detail peserta",
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            StatusPillBadge(
                                text = if (row.isOnline) "Online" else "Offline",
                                containerColor = if (row.isOnline) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (row.isOnline) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                showDot = true,
                                dotColor = if (row.isOnline) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                            )
                            StatusPillBadge(
                                text = row.status,
                                containerColor = if (row.status == "Selesai") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = if (row.status == "Selesai") MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            StatusPillBadge(
                                text = if (row.deviceId.isNullOrBlank()) "Perangkat Bebas" else "Perangkat Terkunci",
                                containerColor = if (row.deviceId.isNullOrBlank()) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = if (row.deviceId.isNullOrBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            if (row.adminLocked) {
                                StatusPillBadge(
                                    text = "Layar Dikunci Admin",
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                            if (hasViolation) {
                                val vText = if (maxLimit > 0) "Pelanggaran ${row.pelanggaran}/$maxLimit" else "Pelanggaran ${row.pelanggaran}"
                                StatusPillBadge(
                                    text = vText,
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                // Navigation Tabs
                val tabs = if (canViewAnswerDetail) {
                    listOf(
                        0 to "Kartu Detail",
                        1 to "Jawaban (${row.terjawab}/${row.total})",
                        2 to "Log (${logs.size})",
                    )
                } else {
                    listOf(
                        0 to "Kartu Detail",
                        2 to "Log (${logs.size})",
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tabs.forEach { (tabId, label) ->
                        val selected = activeTab == tabId
                        Surface(
                            onClick = { activeTab = tabId },
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                // Body
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .padding(horizontal = 16.dp),
                ) {
                    when (activeTab) {
                        0 -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                // 1. Kartu Identitas & Perangkat
                                DetailSectionCard(
                                    title = "Identitas & Perangkat",
                                    icon = Icons.Default.Person,
                                ) {
                                    DetailKeyValueRow("ID Peserta", row.uid)
                                    DetailKeyValueRow("Asal Madrasah", row.asalMadrasah.ifBlank { "-" })
                                    DetailKeyValueRow("Mapel Ujian", mapelLabel)
                                    DetailKeyValueRow(
                                        "Kunci Perangkat",
                                        if (row.deviceId.isNullOrBlank()) "Terlepas / Bebas" else "Terkunci (${row.deviceId.take(12)})",
                                    )
                                    DetailKeyValueRow(
                                        "Kunci Layar Admin",
                                        if (row.adminLocked) "TERKUNCI (Blur & Gembok Aktif)" else "Normal (Terbuka)",
                                    )
                                }

                                // 2. Kartu Waktu & Durasi
                                DetailSectionCard(
                                    title = "Waktu & Durasi",
                                    icon = Icons.Default.Schedule,
                                ) {
                                    val endRefMs = row.selesaiPadaMs ?: row.lastSeenMs.takeIf { it > 0L }
                                    val elapsedLabel = formatElapsedDuration(row.mulaiMs, endRefMs)
                                    val remainingLabel = row.sisaDetik?.let { sec ->
                                        "%02d:%02d".format(sec / 60L, sec % 60L)
                                    } ?: "Selesai"

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        DetailStatTile(
                                            label = "Sisa Waktu",
                                            value = remainingLabel,
                                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.weight(1f),
                                        )
                                        DetailStatTile(
                                            label = "Durasi Jalan",
                                            value = elapsedLabel,
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                        DetailStatTile(
                                            label = "Tambahan",
                                            value = "+${row.tambahMenit}m",
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    DetailKeyValueRow("Jam Mulai", row.mulaiMs?.let { timeFmt.format(java.util.Date(it)) } ?: "-")
                                    DetailKeyValueRow(
                                        if (row.selesaiPadaMs != null) "Jam Selesai" else "Aktif Terakhir",
                                        if (row.selesaiPadaMs != null) {
                                            timeFmt.format(java.util.Date(row.selesaiPadaMs))
                                        } else if (row.lastSeenMs > 0L) {
                                            timeFmt.format(java.util.Date(row.lastSeenMs))
                                        } else {
                                            "-"
                                        },
                                    )
                                }

                                // 3. Kartu Progres & Peta Soal
                                DetailSectionCard(
                                    title = "Progres Pengerjaan ($completionPct%)",
                                    icon = Icons.Default.Assessment,
                                ) {
                                    val ratio = if (row.total > 0) (row.terjawab.toFloat() / row.total.toFloat()).coerceIn(0f, 1f) else 0f
                                    LinearProgressIndicator(
                                        progress = { ratio },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        DetailStatTile(
                                            label = "Terjawab",
                                            value = "${row.terjawab}/${row.total}",
                                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                            contentColor = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.weight(1f),
                                        )
                                        DetailStatTile(
                                            label = "Ragu-ragu",
                                            value = "${row.raguCount}",
                                            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                                            contentColor = MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.weight(1f),
                                        )
                                        DetailStatTile(
                                            label = "Kosong",
                                            value = "${row.belumTerjawab}",
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }

                                    if (displayIds.isNotEmpty()) {
                                        Text(
                                            text = if (canViewAnswerDetail) {
                                                "Peta Nomor Soal (Hijau: Benar • Kuning: Sebagian/Ragu • Merah: Salah • Abu: Kosong)"
                                            } else {
                                                "Peta Nomor Soal (Biru: Terjawab • Kuning: Ragu • Abu: Kosong)"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            displayIds.forEachIndexed { idx, qNo ->
                                                val keyStr = qNo.toString()
                                                val studentAns = row.jawaban[keyStr].orEmpty()
                                                val isRagu = row.ragu[keyStr] == true
                                                val chipColors = if (canViewAnswerDetail) {
                                                    val correctKeys = keysMap[keyStr].orEmpty().sorted()
                                                    val studentSet = studentAns.split(",").filter { it.isNotBlank() }.sorted()
                                                    when {
                                                        studentAns.isBlank() && isRagu -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                                                        studentAns.isBlank() -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                                                        correctKeys.isEmpty() -> if (isRagu) {
                                                            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                                                        }
                                                        studentSet.joinToString(",") == correctKeys.joinToString(",") ->
                                                            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                                                        studentSet.any { it in correctKeys } ->
                                                            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                                                        else -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                                                    }
                                                } else {
                                                    when {
                                                        isRagu -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                                                        studentAns.isNotBlank() -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                                                        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                }
                                                Surface(
                                                    color = chipColors.first,
                                                    shape = RoundedCornerShape(5.dp),
                                                    border = BorderStroke(
                                                        1.dp,
                                                        chipColors.second.copy(alpha = 0.25f),
                                                    ),
                                                ) {
                                                    Text(
                                                        text = "${idx + 1}",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = IbmPlexMonoFamily),
                                                        fontWeight = FontWeight.Bold,
                                                        color = chipColors.second,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                                    )
                                                }
                                            }
                                        }
                                        if (canViewAnswerDetail) {
                                            OutlinedButton(
                                                onClick = { activeTab = 1 },
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp),
                                            ) {
                                                Text("Buka Rincian Jawaban Per-Soal")
                                            }
                                        }
                                    }
                                }

                                // 4. Kartu Nilai & Sertifikat
                                if (row.nilai != null) {
                                    DetailSectionCard(
                                        title = "Nilai & Evaluasi",
                                        icon = Icons.Default.CheckCircle,
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                                    ) {
                                        val scoreLabel = if (exam?.skema == "poin") {
                                            "${row.nilai.toInt()} / ${row.maks?.toInt() ?: 0} poin"
                                        } else {
                                            "${row.nilai} / 100"
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column {
                                                Text(
                                                    text = "Skor Akhir",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Text(
                                                    text = scoreLabel,
                                                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = IbmPlexMonoFamily),
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                            if (row.persen != null) {
                                                Surface(
                                                    color = MaterialTheme.colorScheme.primary,
                                                    shape = RoundedCornerShape(8.dp),
                                                ) {
                                                    Text(
                                                        text = "${row.persen}%",
                                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = IbmPlexMonoFamily),
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onPrimary,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                                    )
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            DetailStatTile(
                                                label = "Benar",
                                                value = "${row.benar ?: 0}",
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.weight(1f),
                                            )
                                            DetailStatTile(
                                                label = "Sebagian",
                                                value = "${row.sebagian ?: 0}",
                                                containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.weight(1f),
                                            )
                                            DetailStatTile(
                                                label = "Salah",
                                                value = "${row.salah ?: 0}",
                                                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.weight(1f),
                                            )
                                            DetailStatTile(
                                                label = "Kosong",
                                                value = "${row.kosong ?: 0}",
                                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (row.status == "Selesai") {
                                            OutlinedButton(
                                                onClick = onPrintCertificate,
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .testTag("participant_print_certificate_button"),
                                            ) {
                                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.size(6.dp))
                                                Text("Cetak Sertifikat PDF")
                                            }
                                        }
                                    }
                                }

                                // 5. Kartu Integritas & Pelanggaran Terakhir
                                DetailSectionCard(
                                    title = "Integritas & Keamanan",
                                    icon = Icons.Default.Security,
                                    containerColor = if (hasViolation) {
                                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f)
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                    borderColor = if (hasViolation) {
                                        MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                ) {
                                    val limitLabel = if (maxLimit > 0) "${row.pelanggaran}/$maxLimit" else "${row.pelanggaran}"
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        DetailStatTile(
                                            label = "Pelanggaran",
                                            value = limitLabel,
                                            containerColor = if (row.pelanggaran > 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = if (row.pelanggaran > 0) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                        DetailStatTile(
                                            label = "Mode Darurat",
                                            value = "${row.darurat}/2",
                                            containerColor = if (row.darurat > 0) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = if (row.darurat > 0) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    val latestViolation = logs.maxByOrNull { it.t?.toDate()?.time ?: 0L }
                                    if (latestViolation != null) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                val vTime = latestViolation.t?.toDate()?.let { timeFmt.format(it) } ?: "-"
                                                Text(
                                                    text = "Pelanggaran Terakhir • $vTime",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                                )
                                                Text(
                                                    text = "${latestViolation.jenis} (${latestViolation.detik} dtk)",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                                )
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { activeTab = 2 },
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp),
                                        ) {
                                            Text("Lihat Semua Log Pelanggaran (${logs.size})")
                                        }
                                    } else {
                                        Text(
                                            text = "Belum ada catatan pelanggaran untuk peserta ini.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }

                                // 6. Kartu Aksi Pengawas / Admin
                                if (canManageParticipant) {
                                    DetailSectionCard(
                                        title = if (canRemoteControl) "Aksi Pengawas & Kontrol Admin" else "Aksi Pengawas",
                                        icon = Icons.Default.LockOpen,
                                    ) {
                                        if (showDeviceReleasedBanner) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Default.CheckCircle,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                    Text(
                                                        text = "Kunci perangkat dilepas. Peserta dapat langsung masuk dari perangkat baru.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    )
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            OutlinedButton(
                                                onClick = { onAddExtraTime(5) },
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp),
                                            ) {
                                                Text("+5 Menit", maxLines = 1)
                                            }
                                            OutlinedButton(
                                                onClick = { onAddExtraTime(10) },
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp),
                                            ) {
                                                Text("+10 Menit", maxLines = 1)
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    showDeviceReleasedBanner = true
                                                    onReleaseDeviceLock()
                                                },
                                                enabled = hasDeviceLock,
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("participant_release_device_lock_button"),
                                            ) {
                                                Icon(
                                                    imageVector = if (hasDeviceLock) Icons.Default.LockOpen else Icons.Default.CheckCircle,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Spacer(Modifier.size(5.dp))
                                                Text(
                                                    text = if (hasDeviceLock) "Lepas Perangkat" else "Perangkat Bebas",
                                                    maxLines = 1,
                                                    style = MaterialTheme.typography.labelMedium,
                                                )
                                            }
                                            if (row.status != "Selesai") {
                                                if (!confirmForceFinish) {
                                                    OutlinedButton(
                                                        onClick = { confirmForceFinish = true },
                                                        shape = RoundedCornerShape(8.dp),
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .heightIn(min = 48.dp),
                                                    ) {
                                                        Text(
                                                            text = "Paksa Selesai",
                                                            maxLines = 1,
                                                            style = MaterialTheme.typography.labelMedium,
                                                        )
                                                    }
                                                } else {
                                                    Button(
                                                        onClick = {
                                                            confirmForceFinish = false
                                                            onForceSubmit()
                                                        },
                                                        shape = RoundedCornerShape(8.dp),
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .heightIn(min = 48.dp),
                                                    ) {
                                                        Text(
                                                            text = "Ya, Selesaikan",
                                                            maxLines = 1,
                                                            style = MaterialTheme.typography.labelMedium,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (row.adminLocked && !canRemoteControl) {
                                            Text(
                                                text = "Catatan: Layar peserta sedang dikunci Admin (Blur & Gembok); pembukaan kunci layar dilakukan oleh Admin.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                        if (canMessageParticipant) {
                                            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                                            Text(
                                                text = if (canRemoteControl) "Kontrol & Pesan Admin" else "Pesan Resmi ke Peserta",
                                                style = MaterialTheme.typography.labelLarge,
                                            )
                                            if (!canRemoteControl) {
                                                Text(
                                                    text = "Pesan Pengawas dicatat untuk dipantau Admin dan diperiksa otomatis terhadap pola kunci jawaban.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Button(
                                                onClick = onSendMessage,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = androidx.compose.ui.graphics.Color(0xFF00897B),
                                                    contentColor = androidx.compose.ui.graphics.Color.White,
                                                ),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .testTag("participant_send_message_button"),
                                            ) {
                                                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.size(6.dp))
                                                Text("Kirim Pesan ke Peserta")
                                            }
                                        }
                                        if (canRemoteControl) {
                                            if (row.adminLocked) {
                                                Button(
                                                    onClick = { onToggleAdminLock(false) },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = MaterialTheme.colorScheme.secondary,
                                                        contentColor = MaterialTheme.colorScheme.onSecondary,
                                                    ),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 48.dp)
                                                        .testTag("participant_unlock_screen_button"),
                                                ) {
                                                    Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.size(6.dp))
                                                    Text("Buka Kunci Layar Peserta")
                                                }
                                            } else {
                                                OutlinedButton(
                                                    onClick = { onToggleAdminLock(true) },
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        contentColor = MaterialTheme.colorScheme.error,
                                                    ),
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 48.dp)
                                                        .testTag("participant_lock_screen_button"),
                                                ) {
                                                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.size(6.dp))
                                                    Text("Kunci Layar (Blur & Gembok)")
                                                }
                                            }
                                            if (!confirmForceExit) {
                                                OutlinedButton(
                                                    onClick = { confirmForceExit = true },
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        contentColor = MaterialTheme.colorScheme.error,
                                                    ),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 48.dp)
                                                        .testTag("participant_force_exit_button"),
                                                ) {
                                                    Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.size(6.dp))
                                                    Text("Keluarkan Aplikasi Peserta")
                                                }
                                            } else {
                                                Button(
                                                    onClick = {
                                                        confirmForceExit = false
                                                        onForceExitApp()
                                                    },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = MaterialTheme.colorScheme.error,
                                                        contentColor = MaterialTheme.colorScheme.onError,
                                                    ),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 48.dp)
                                                        .testTag("participant_confirm_force_exit_button"),
                                                ) {
                                                    Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.size(6.dp))
                                                    Text("Ya, Tutup Paksa Aplikasi")
                                                }
                                            }
                                        }
                                        if (canResetParticipant) {
                                            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                                            if (!confirmReset) {
                                                OutlinedButton(
                                                    onClick = { confirmReset = true },
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 48.dp),
                                                ) {
                                                    Text("Ulang Peserta dari Awal")
                                                }
                                            } else {
                                                Button(
                                                    onClick = {
                                                        onResetParticipant()
                                                        onDismiss()
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 48.dp),
                                                ) {
                                                    Text("Konfirmasi: Hapus Progres & Ulang Awal")
                                                }
                                            }
                                            if (!confirmDeleteParticipant) {
                                                OutlinedButton(
                                                    onClick = { confirmDeleteParticipant = true },
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 48.dp)
                                                        .testTag("participant_delete_button"),
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.size(6.dp))
                                                    Text("Hapus Peserta Permanen")
                                                }
                                            } else {
                                                Button(
                                                    onClick = {
                                                        confirmDeleteParticipant = false
                                                        onDeleteParticipant()
                                                        onDismiss()
                                                    },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = MaterialTheme.colorScheme.error,
                                                        contentColor = MaterialTheme.colorScheme.onError,
                                                    ),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 48.dp)
                                                        .testTag("participant_confirm_delete_button"),
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.size(6.dp))
                                                    Text("Ya, Hapus Data Peserta Ini")
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = "Mode Pembimbing (lihat-saja): Anda dapat memantau kartu detail progres, hasil nilai, cetak sertifikat PDF, dan log pelanggaran peserta.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(12.dp),
                                        )
                                    }
                                }
                            }
                        }

                        1 -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val filterOptions = listOf("Semua", "Benar", "Sebagian", "Salah", "Ragu", "Kosong")
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    filterOptions.forEach { option ->
                                        FilterChip(
                                            selected = answerFilter == option,
                                            onClick = { answerFilter = option },
                                            label = { Text(option) },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (displayIds.isEmpty()) {
                                        Text(
                                            text = "Belum ada daftar soal untuk peserta ini.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    } else {
                                        val renderedItems = displayIds.mapIndexedNotNull { idx, qNo ->
                                            val keyStr = qNo.toString()
                                            val studentAns = row.jawaban[keyStr].orEmpty()
                                            val isRagu = row.ragu[keyStr] == true
                                            val correctKeys = keysMap[keyStr].orEmpty().sorted()
                                            val correctJoin = correctKeys.joinToString(",")
                                            val studentSet = studentAns.split(",").filter { it.isNotBlank() }.sorted()
                                            val studentJoin = studentSet.joinToString(",")

                                            val statusText = when {
                                                studentAns.isBlank() -> if (isRagu) "Ragu (Kosong)" else "Kosong"
                                                correctKeys.isEmpty() -> if (isRagu) "Ragu" else "Terjawab"
                                                studentJoin == correctJoin -> "Benar"
                                                studentSet.any { it in correctKeys } -> "Sebagian"
                                                else -> "Salah"
                                            }
                                            val matches = when (answerFilter) {
                                                "Semua" -> true
                                                "Benar" -> statusText == "Benar"
                                                "Sebagian" -> statusText == "Sebagian"
                                                "Salah" -> statusText == "Salah"
                                                "Ragu" -> isRagu
                                                "Kosong" -> studentAns.isBlank()
                                                else -> true
                                            }
                                            if (!matches) {
                                                null
                                            } else {
                                                Triple(idx, qNo, Triple(statusText, studentAns, correctJoin))
                                            }
                                        }

                                        if (renderedItems.isEmpty()) {
                                            Text(
                                                text = "Tidak ada soal pada kategori '$answerFilter'.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(vertical = 8.dp),
                                            )
                                        } else {
                                            renderedItems.forEach { (idx, qNo, info) ->
                                                val (statusText, studentAns, correctJoin) = info
                                                val isRagu = row.ragu[qNo.toString()] == true
                                                val statusColor = when (statusText) {
                                                    "Benar" -> MaterialTheme.colorScheme.secondary
                                                    "Salah" -> MaterialTheme.colorScheme.error
                                                    "Sebagian", "Ragu", "Ragu (Kosong)" -> MaterialTheme.colorScheme.tertiary
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                                val snippet = questionByNo[qNo]?.teks.orEmpty()
                                                    .replace(Regex("\\[tabel][\\s\\S]*?\\[/tabel]"), "[Tabel]")
                                                    .replace("\n", " ")
                                                    .take(80)

                                                Surface(
                                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                    modifier = Modifier.fillMaxWidth(),
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(10.dp),
                                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically,
                                                        ) {
                                                            Text(
                                                                text = "Urutan #${idx + 1} (Soal #$qNo)",
                                                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = IbmPlexMonoFamily),
                                                                fontWeight = FontWeight.Bold,
                                                            )
                                                            Text(
                                                                text = statusText,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.Bold,
                                                                color = statusColor,
                                                            )
                                                        }
                                                        if (snippet.isNotBlank()) {
                                                            Text(
                                                                text = snippet + if ((questionByNo[qNo]?.teks?.length ?: 0) > 80) "..." else "",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            )
                                                        }
                                                        Text(
                                                            text = "Jawab: ${studentAns.ifBlank { "-" }}  |  Kunci: ${correctJoin.ifBlank { "-" }}${if (isRagu) "  • RAGU" else ""}",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = IbmPlexMonoFamily),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    DetailStatTile(
                                        label = "Total Pelanggaran",
                                        value = if (maxLimit > 0) "${row.pelanggaran}/$maxLimit" else "${row.pelanggaran}",
                                        containerColor = if (row.pelanggaran > 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = if (row.pelanggaran > 0) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    DetailStatTile(
                                        label = "Mode Darurat",
                                        value = "${row.darurat}/2",
                                        containerColor = if (row.darurat > 0) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = if (row.darurat > 0) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (logs.isEmpty()) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = "Bersih — belum ada catatan pelanggaran untuk peserta ini.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(12.dp),
                                        )
                                    }
                                } else {
                                    val chronologicalLogs = logs.sortedBy { it.t?.toDate()?.time ?: 0L }
                                    val logTimeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.forLanguageTag("id-ID")) }
                                    chronologicalLogs.forEachIndexed { idx, log ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.Top,
                                            ) {
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                                ) {
                                                    Text(
                                                        text = "Pelanggaran #${idx + 1}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.error,
                                                    )
                                                    Text(
                                                        text = "${log.jenis} (${log.detik} dtk)",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                    )
                                                }
                                                Text(
                                                    text = log.t?.toDate()?.let { logTimeFmt.format(it) } ?: "-",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = IbmPlexMonoFamily),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = row.mulaiMs?.let { "Mulai ${shortTimeFmt.format(java.util.Date(it))}" } ?: "Belum memulai ujian",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Tutup")
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    containerColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
    borderColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.outlineVariant,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, borderColor),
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
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            content()
        }
    }
}

@Composable
private fun DetailStatTile(
    label: String,
    value: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = IbmPlexMonoFamily),
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StatusPillBadge(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    showDot: Boolean = false,
    dotColor: androidx.compose.ui.graphics.Color = contentColor,
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(6.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

private fun formatElapsedDuration(startMs: Long?, endMs: Long?): String {
    if (startMs == null || endMs == null || endMs < startMs) return "-"
    val totalSec = ((endMs - startMs) / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return if (mins >= 60L) {
        val hours = mins / 60L
        val remMins = mins % 60L
        "${hours}j ${remMins}m"
    } else {
        "${mins}m ${secs}d"
    }
}

@Composable
private fun DetailKeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = IbmPlexMonoFamily),
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.58f),
        )
    }
}

@Composable
fun ImportFormatGuideDialog(
    onCopyWordSample: () -> Unit,
    onCopyExcelCsvTemplate: () -> Unit,
    onShareExcelCsvTemplate: () -> Unit,
    onOpenExportTemplates: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Panduan Impor & Template Soal") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Ekspor File Template Siap Isi (.docx, .xlsx, .csv, .json)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Bagikan langsung file template ke pembuat soal atau pengawas agar mereka tinggal mengisi tanpa mengetik format dari awal.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Button(
                            onClick = {
                                onDismiss()
                                onOpenExportTemplates()
                            },
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Buka Ekspor Multi-Format")
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("1. Microsoft Word (.docx)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Mendukung tag [WACANA], [SOAL], [A]..[E], [KUNCI] (termasuk gambar, tabel Word, dan rumus Equation), serta format nomor biasa (1. ... A. ... B. ... Kunci: A).",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(4.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = com.example.data.ExamImporter.WORD_TEMPLATE_EXAMPLE,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = IbmPlexMonoFamily),
                                modifier = Modifier.padding(8.dp),
                            )
                        }
                        OutlinedButton(
                            onClick = onCopyWordSample,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Salin Contoh Format Word")
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("2. Microsoft Excel (.xlsx / .csv)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Buat tabel pada sheet pertama dengan baris header kolom:\nNo | Wacana | Soal | A | B | C | D | E | Kunci\nKolom Wacana & E boleh dikosongkan. Kunci mendukung lebih dari satu jawaban (contoh: A,C).",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onCopyExcelCsvTemplate,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Salin CSV")
                            }
                            Button(
                                onClick = onShareExcelCsvTemplate,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Bagikan CSV")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        },
    )
}

@Composable
fun ExportTemplateDialog(
    onShareFormat: (TemplateFormat) -> Unit,
    onSaveFormat: (TemplateFormat) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Default.Download,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text("Ekspor Template Soal") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Pilih format file template siap isi untuk dibagikan ke pembuat soal atau pengawas (Word, Excel, CSV, atau JSON). Setelah diisi, file dapat langsung diimpor kembali.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                TemplateFormat.entries.forEach { format ->
                    val icon = when (format) {
                        TemplateFormat.DOCX -> Icons.Default.Description
                        TemplateFormat.XLSX -> Icons.Default.TableChart
                        TemplateFormat.CSV -> Icons.Default.TableChart
                        TemplateFormat.JSON -> Icons.Default.Code
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = format.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = format.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { onSaveFormat(format) },
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("export_save_${format.ext}_button"),
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Simpan", maxLines = 1)
                                }
                                Button(
                                    onClick = { onShareFormat(format) },
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("export_share_${format.ext}_button"),
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Bagikan", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateCustomExamDialog(
    defaultMapelId: String = "ke-nu-an",
    onCreate: (judul: String, mapelId: String, folder: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val allOptions = remember { DAFTAR_MAPEL + MAPEL_FORM_OPTION }
    var selectedMapelId by remember(defaultMapelId) {
        mutableStateOf(
            allOptions.firstOrNull { it.id == defaultMapelId }?.id ?: "ke-nu-an"
        )
    }
    var mapelDropdownOpen by remember { mutableStateOf(false) }
    var folder by remember { mutableStateOf("TSAMACO 2026") }
    var judul by remember { mutableStateOf("") }
    val selectedOption = allOptions.firstOrNull { it.id == selectedMapelId } ?: allOptions.first()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Buat Paket / Folder Soal Baru") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Mata Pelajaran Induk", style = MaterialTheme.typography.labelLarge)
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        onClick = { mapelDropdownOpen = true },
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_exam_mapel_dropdown"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = selectedOption.nama,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }
                    }
                    DropdownMenu(
                        expanded = mapelDropdownOpen,
                        onDismissRequest = { mapelDropdownOpen = false },
                    ) {
                        allOptions.forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt.nama) },
                                onClick = {
                                    selectedMapelId = opt.id
                                    mapelDropdownOpen = false
                                },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = folder,
                    onValueChange = { folder = it },
                    label = { Text("Folder Kelompok Soal") },
                    placeholder = { Text("Contoh: TSAMACO 2026, Tryout 1, LP. Ma'arif") },
                    leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_exam_folder_input"),
                )

                Text(
                    text = "Saran Folder Cepat:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FOLDER_SUGGESTIONS.forEach { suggestion ->
                        FilterChip(
                            selected = folder.equals(suggestion, ignoreCase = true),
                            onClick = {
                                folder = suggestion
                                if (judul.isBlank()) {
                                    judul = "${selectedOption.nama} $suggestion"
                                }
                            },
                            label = { Text(suggestion, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                OutlinedTextField(
                    value = judul,
                    onValueChange = { judul = it },
                    label = { Text("Judul Paket Soal") },
                    placeholder = { Text("Contoh: ${selectedOption.nama} ${folder.ifBlank { "TSAMACO 2026" }}") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_exam_title_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = judul.trim()
                    if (cleanTitle.isNotEmpty()) {
                        onCreate(cleanTitle, selectedMapelId, folder.trim())
                        onDismiss()
                    }
                },
                enabled = judul.isNotBlank(),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.testTag("confirm_create_exam_button"),
            ) {
                Text("Buat Paket")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

@Composable
fun StorageInfoDialog(
    isCloudConnected: Boolean,
    teacherRole: TeacherRole = TeacherRole.ADMIN,
    cloudHubStatus: CloudHubStatus = CloudHubStatus(),
    offlineModePreferred: Boolean = false,
    onDismiss: () -> Unit,
) {
    val isAdmin = teacherRole == TeacherRole.ADMIN
    val statusTitle = when {
        isCloudConnected && isAdmin -> "Status Saat Ini: Admin Cloud Pusat Aktif"
        isCloudConnected -> "Status Saat Ini: Cloud Pusat Aktif (Realtime)"
        !isAdmin && offlineModePreferred -> "Status Saat Ini: Mode Offline Dipilih di Lobby"
        !isAdmin -> "Status Saat Ini: Menunggu Admin Menghubungkan Cloud Pusat"
        else -> "Status Saat Ini: Mode Lokal (Offline)"
    }
    val statusBody = when {
        isCloudConnected && isAdmin ->
            "Akun Google Admin aktif. Pengawas dan Pembimbing otomatis tersinkronisasi realtime ke Cloud Firestore hanya dengan memasukkan kode, bahkan saat aplikasi Admin ditutup."
        isCloudConnected ->
            "Admin Pusat telah mengaktifkan Cloud Pusat. Anda tersinkronisasi realtime ke database pusat tanpa perlu login Google."
        !isAdmin && offlineModePreferred ->
            "Anda memilih mode Offline di Lobby sehingga perangkat tidak terhubung ke Cloud. Pindahkan sakelar ke Online di Lobby untuk sinkronisasi realtime."
        !isAdmin ->
            "Admin belum menghubungkan akun Google Cloud Pusat (atau Admin menekan Keluar / Ganti Akun Google). Saat ini data hanya berjalan lokal sampai Admin menghubungkan Cloud Pusat."
        else ->
            "Belum terhubung ke akun Google Cloud. Data ujian & pemantauan berjalan lokal di perangkat. Hubungkan akun Google Admin untuk mengaktifkan sinkronisasi realtime bagi semua perangkat."
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Default.Storage,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text("Arsitektur Penyimpanan Lokal & Cloud") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StorageInfoCard(
                    title = statusTitle,
                    body = statusBody,
                )
                StorageInfoCard(
                    title = "1. Letak Data Hasil Impor Soal & Jawaban",
                    body = "• Mode Cloud (Firestore): soal disimpan di koleksi ujian/{ujianId}/soal, bacaan di ujian/{ujianId}/wacana, gambar di ujian/{ujianId}/gambar, dan kunci jawaban di koleksi rahasia kunci/{ujianId}.\n• Mode Lokal (Offline): seluruh soal, kunci, dan progres tersimpan di file internal perangkat tsamaco_local_cbt_v1.json.",
                )
                StorageInfoCard(
                    title = "2. Soal dari Link Google Form, Sheets & Docs",
                    body = "Untuk mapel berbasis tautan, Admin cukup menempelkan link publik Google Form, Google Sheets (dibuka publik / Publish CSV), atau Google Docs (dibuka publik dengan format [SOAL] atau 1. A-D). Soal ditarik ke tampilan CBT terkunci dengan anti-screenshot & alarm penuh.",
                )
                StorageInfoCard(
                    title = "3. Pembagian 4 Tingkatan Pengguna",
                    body = "• Peserta: mengerjakan ujian terkunci.\n• Pengawas: kelola sesi 1 mapel & kontrol peserta.\n• Pembimbing: pantau madrasah binaan, ranking, & cetak sertifikat (lihat-saja).\n• Admin: kendali penuh soal, kunci, & seluruh mapel.",
                )
                StorageInfoCard(
                    title = "4. Mode Siang / Malam (Theme)",
                    body = "Pilihan tampilan Siang/Malam disimpan lokal per perangkat menggunakan Android DataStore agar tiap siswa/pengawas bisa memilih kenyamanan layar masing-masing tanpa menimpa pengaturan perangkat lain.",
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, shape = RoundedCornerShape(6.dp)) {
                Text("Mengerti")
            }
        },
    )
}

@Composable
private fun StorageInfoCard(title: String, body: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SendAdminMessageDialog(
    targetLabel: String,
    titleText: String = "Kirim Pesan ke Peserta",
    subtitleText: String = "Pesan akan muncul sebagai notifikasi masuk seperti WhatsApp di layar peserta.",
    presetsList: List<String> = listOf(
        "Waktu ujian tinggal 15 menit.",
        "Waktu tinggal 5 menit, segera periksa jawaban.",
        "Harap tetap fokus di layar ujian.",
        "Pastikan semua soal sudah terjawab sebelum selesai.",
    ),
    warnKeyLeak: Boolean = false,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var messageText by remember { mutableStateOf("") }
    val leakAnalysis = remember(messageText, warnKeyLeak) {
        if (warnKeyLeak && messageText.isNotBlank()) ChatKeyLeakDetector.analyze(messageText) else null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.MarkChatUnread,
                contentDescription = null,
                tint = androidx.compose.ui.graphics.Color(0xFF00897B),
            )
        },
        title = {
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Tujuan: $targetLabel\n$subtitleText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = messageText,
                    onValueChange = { if (it.length <= 400) messageText = it },
                    label = { Text("Isi Pesan (maks. 400 karakter)") },
                    minLines = 3,
                    maxLines = 5,
                    supportingText = { Text("${messageText.length}/400") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_message_input"),
                )
                if (leakAnalysis?.suspectedKeyLeak == true) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Terdeteksi pola mirip kunci jawaban",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Text(
                                    text = leakAnalysis.reasons.joinToString(" • ") +
                                        " — pesan ini akan ditahan sistem dan dicatat ke Admin.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }
                Text("Template Cepat:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    presetsList.forEach { preset ->
                        FilterChip(
                            selected = messageText == preset,
                            onClick = { messageText = preset },
                            label = { Text(preset, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = messageText.trim()
                    if (clean.isNotEmpty()) {
                        onSend(clean)
                        onDismiss()
                    }
                },
                enabled = messageText.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = androidx.compose.ui.graphics.Color(0xFF00897B),
                    contentColor = androidx.compose.ui.graphics.Color.White,
                ),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.testTag("send_admin_message_confirm"),
            ) {
                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("Kirim Pesan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        },
    )
}

@Composable
fun DeleteMapelDialog(
    allExams: List<UjianDoc>,
    onDeleteExam: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<UjianDoc?>(null) }
    val sortedExams = remember(allExams) {
        allExams.sortedWith(
            compareBy<UjianDoc> { resolveExamFolderName(it).lowercase() }
                .thenBy { it.mapel.ifBlank { it.judul }.lowercase() }
        )
    }

    AlertDialog(
        onDismissRequest = {
            pendingDelete = null
            onDismiss()
        },
        icon = {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = { Text("Hapus Mapel / Paket Soal") },
        text = {
            val target = pendingDelete
            if (target != null) {
                val isLink = target.bidang == "form" || target.formUrl.isNotBlank()
                Text(
                    text = "Mapel \"${target.mapel.ifBlank { target.judul }}\" (${resolveExamFolderName(target)}) " +
                        "${if (isLink) "beserta tautan soal" else "beserta ${target.jumlahSoal} soal"} dan seluruh data pesertanya akan dihapus permanen. Lanjutkan?",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else if (sortedExams.isEmpty()) {
                Text(
                    text = "Belum ada mapel atau paket soal yang tersimpan.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Pilih mapel atau paket yang ingin dihapus satu per satu:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    sortedExams.forEach { exam ->
                        val isLink = exam.jumlahSoal == 0L && exam.formUrl.isNotBlank()
                        val countLabel = if (isLink) "Tautan Soal" else "${exam.jumlahSoal} soal"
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
                                        text = exam.mapel.ifBlank { exam.judul },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "${resolveExamFolderName(exam)} • ${exam.judul} • $countLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                androidx.compose.material3.IconButton(
                                    onClick = { pendingDelete = exam },
                                    modifier = Modifier.testTag("select_delete_mapel_${exam.id}"),
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Hapus mapel ${exam.mapel.ifBlank { exam.judul }}",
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
            val target = pendingDelete
            if (target != null) {
                Button(
                    onClick = {
                        onDeleteExam(target.id)
                        pendingDelete = null
                        if (allExams.size <= 1) onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_delete_mapel_button"),
                ) {
                    Text("Ya, Hapus Mapel")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    if (pendingDelete != null) {
                        pendingDelete = null
                    } else {
                        onDismiss()
                    }
                },
            ) {
                Text(if (pendingDelete != null) "Kembali" else "Tutup")
            }
        },
    )
}

