package com.example.ui.components

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Size
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.DeviceSecuritySnapshot
import com.example.data.QrExamCrypto
import com.example.data.openDndPolicySettings
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun QrScannerDialog(
    onDismiss: () -> Unit,
    onDecodedUrl: (url: String, wasEncrypted: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var customPassphrase by remember { mutableStateOf("") }
    var scanError by remember { mutableStateOf<String?>(null) }
    var pasteEncryptedInput by remember { mutableStateOf("") }
    val alreadyHandled = remember { AtomicBoolean(false) }

    val handleRawQr: (String) -> Unit = remember(customPassphrase, onDecodedUrl) {
        { raw ->
            if (!alreadyHandled.get()) {
                when (val result = QrExamCrypto.decryptPayload(raw, customPassphrase)) {
                    is QrExamCrypto.DecodeResult.EncryptedLink -> {
                        if (alreadyHandled.compareAndSet(false, true)) {
                            onDecodedUrl(result.url, true)
                        }
                    }
                    is QrExamCrypto.DecodeResult.PlainLink -> {
                        if (alreadyHandled.compareAndSet(false, true)) {
                            onDecodedUrl(result.url, false)
                        }
                    }
                    is QrExamCrypto.DecodeResult.Invalid -> {
                        scanError = result.reason
                    }
                }
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            scanError = "Izin kamera ditolak. Anda tetap bisa memilih gambar QR dari galeri atau menempel kode CBTE1."
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            scanError = null
            val decoded = decodeQrFromImageUri(context, uri)
            if (decoded != null) {
                handleRawQr(decoded)
            } else {
                scanError = "Tidak ditemukan kode QR yang jelas pada gambar yang dipilih."
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCode2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Scan QR Ujian",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("qr_scanner_close_button"),
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup scanner QR")
                    }
                }

                Text(
                    text = "Arahkan kamera ke QR ujian standar atau QR terenkripsi (CBTE1). Tautan asli disembunyikan demi keamanan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Camera Preview or Permission Request
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.15f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black)
                        .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (hasCameraPermission) {
                        val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
                        DisposableEffect(Unit) {
                            onDispose {
                                runCatching { cameraExecutor.shutdown() }
                            }
                        }
                        AndroidView(
                            factory = { ctx ->
                                val previewView = PreviewView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                }
                                val providerFuture = ProcessCameraProvider.getInstance(ctx)
                                providerFuture.addListener({
                                    runCatching {
                                        val provider = providerFuture.get()
                                        val preview = Preview.Builder().build().also {
                                            it.surfaceProvider = previewView.surfaceProvider
                                        }
                                        val analysis = ImageAnalysis.Builder()
                                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                            .build()
                                            .also { imageAnalysis ->
                                                imageAnalysis.setAnalyzer(cameraExecutor) { proxy ->
                                                    val text = decodeQrFromImageProxy(proxy)
                                                    if (text != null) {
                                                        previewView.post { handleRawQr(text) }
                                                    }
                                                    proxy.close()
                                                }
                                            }
                                        provider.unbindAll()
                                        provider.bindToLifecycle(
                                            lifecycleOwner,
                                            CameraSelector.DEFAULT_BACK_CAMERA,
                                            preview,
                                            analysis,
                                        )
                                    }.onFailure {
                                        previewView.post {
                                            scanError = "Kamera tidak tersedia di perangkat ini. Gunakan tombol Pilih Gambar QR."
                                        }
                                    }
                                }, ContextCompat.getMainExecutor(ctx))
                                previewView
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                        // Subtle scanning target frame
                        Box(
                            modifier = Modifier
                                .size(190.dp)
                                .border(2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(14.dp)),
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(16.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(36.dp),
                            )
                            Text(
                                text = "Izin kamera diperlukan untuk memindai QR secara langsung.",
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                            )
                            Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                modifier = Modifier.testTag("qr_request_camera_button"),
                            ) {
                                Text("Izinkan Kamera")
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        galleryPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("qr_pick_gallery_button"),
                ) {
                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Pilih Gambar QR dari Galeri")
                }

                OutlinedTextField(
                    value = customPassphrase,
                    onValueChange = {
                        customPassphrase = it
                        scanError = null
                    },
                    label = { Text("Kunci Enkripsi QR (opsional)") },
                    placeholder = { Text("Kosongkan jika QR standar / kunci bawaan") },
                    visualTransformation = PasswordVisualTransformation(),
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("qr_passphrase_input"),
                )

                // Manual CBTE1 encrypted token paste option
                OutlinedTextField(
                    value = pasteEncryptedInput,
                    onValueChange = {
                        pasteEncryptedInput = it
                        scanError = null
                    },
                    label = { Text("Atau tempel kode QR terenkripsi (CBTE1:...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (pasteEncryptedInput.isNotBlank()) {
                    Button(
                        onClick = { handleRawQr(pasteEncryptedInput) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("qr_decode_manual_button"),
                    ) {
                        Text("Buka Kode QR Terenkripsi")
                    }
                }

                if (scanError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = scanError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun QrGeneratorDialog(
    initialUrl: String,
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit,
) {
    val context = LocalContext.current
    var urlInput by remember(initialUrl) { mutableStateOf(initialUrl) }
    var encryptEnabled by remember { mutableStateOf(true) }
    var passphrase by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val qrPayload = remember(urlInput, encryptEnabled, passphrase) {
        val clean = urlInput.trim()
        if (clean.isEmpty() ||
            (!clean.startsWith("https://", ignoreCase = true) && !clean.startsWith("http://", ignoreCase = true))
        ) {
            null
        } else {
            runCatching {
                if (encryptEnabled) QrExamCrypto.encryptUrl(clean, passphrase) else clean
            }.getOrNull()
        }
    }

    val qrBitmap: Bitmap? = remember(qrPayload) {
        qrPayload?.let { QrExamCrypto.generateQrBitmap(it, 640) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.QrCode2, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Generator QR Ujian")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        errorMsg = null
                    },
                    label = { Text("Tautan Ujian (https://...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Enkripsi AES-256 (CBTE1)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Menyembunyikan link asli dari pemindai QR biasa",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = encryptEnabled, onCheckedChange = { encryptEnabled = it })
                }
                if (encryptEnabled) {
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text("Kunci Enkripsi Tambahan (opsional)") },
                        placeholder = { Text("Kosongkan untuk kunci bawaan aplikasi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (qrBitmap != null && qrPayload != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .padding(12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "Kode QR Ujian",
                            modifier = Modifier.size(210.dp),
                        )
                    }
                    Text(
                        text = if (encryptEnabled) "Format: CBTE1 terenkripsi (${qrPayload.length} karakter)" else "Format: QR Tautan Standar",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("QR CBT", qrPayload))
                                onFeedback("Kode QR disalin ke clipboard.")
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Salin Kode", maxLines = 1)
                        }
                        Button(
                            onClick = {
                                val shared = shareQrBitmap(context, qrBitmap)
                                if (!shared) {
                                    errorMsg = "Gagal membagikan gambar QR."
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Bagikan", maxLines = 1)
                        }
                    }
                } else {
                    Text(
                        text = "Masukkan tautan valid yang diawali https:// atau http:// untuk membuat QR.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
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
fun SecurityStatusDialog(
    snapshot: DeviceSecuritySnapshot,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Status Proteksi CBT")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecurityRow(
                    icon = Icons.Default.Lock,
                    title = "Kunci Layar & Anti-Navigasi",
                    detail = if (snapshot.screenPinningActive) "Aktif (tersemat)" else "Siap aktif saat ujian dimulai",
                    isOk = true,
                )
                SecurityRow(
                    icon = Icons.Default.Security,
                    title = "Blokir Floating App (Overlay Shield)",
                    detail = if (snapshot.overlayShieldSupportedApi31) {
                        "Didukung Android ${Build.VERSION.RELEASE} (setHideOverlayWindows)"
                    } else {
                        "Perangkat < Android 12: gunakan mode filter sentuhan & deteksi fokus"
                    },
                    isOk = snapshot.overlayShieldSupportedApi31,
                )
                SecurityRow(
                    icon = Icons.Default.Security,
                    title = "Blokir Dual Layar / Split Screen",
                    detail = if (snapshot.isInMultiWindow) "Terdeteksi split screen aktif!" else "Diblokir (non-resizeable)",
                    isOk = !snapshot.isInMultiWindow,
                )
                SecurityRow(
                    icon = Icons.Default.DoNotDisturbOn,
                    title = "Hening Total: Notifikasi, Alarm & Dering (DND)",
                    detail = if (snapshot.dndPolicyGranted) "Aktif mode Hening Total saat ujian" else "Opsional: belum diberi izin Jangan Ganggu",
                    isOk = snapshot.dndPolicyGranted,
                )
                if (!snapshot.dndPolicyGranted) {
                    OutlinedButton(
                        onClick = { openDndPolicySettings(context) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                    ) {
                        Text("Buka Pengaturan Izin DND")
                    }
                }
                SecurityRow(
                    icon = Icons.Default.Headset,
                    title = "Headset Kabel",
                    detail = if (snapshot.audio.wiredHeadsetConnected) "TERDETEKSI terpasang!" else "Tidak terdeteksi",
                    isOk = !snapshot.audio.wiredHeadsetConnected,
                )
                SecurityRow(
                    icon = Icons.Default.Bluetooth,
                    title = "Bluetooth / Audio BT",
                    detail = when {
                        snapshot.audio.bluetoothAudioConnected -> "TERDETEKSI headset Bluetooth tersambung!"
                        snapshot.audio.bluetoothAdapterEnabled -> "Bluetooth menyala (tidak ada audio terhubung)"
                        else -> "Bluetooth nonaktif"
                    },
                    isOk = !snapshot.audio.hasAnyHeadsetOrBtAudio && !snapshot.audio.bluetoothAdapterEnabled,
                )
                SecurityRow(
                    icon = Icons.Default.BatteryChargingFull,
                    title = "Status Baterai",
                    detail = if (snapshot.battery.percent >= 0) {
                        "${snapshot.battery.percent}%${if (snapshot.battery.isCharging) " (Mengisi)" else ""}"
                    } else {
                        "Tidak terbaca"
                    },
                    isOk = snapshot.battery.percent < 0 || snapshot.battery.percent >= 20,
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Text(
                    text = "Catatan Sistem Android: Saat izin Jangan Ganggu aktif, mode Hening Total meredam notifikasi aplikasi lain, alarm HP, dan dering panggilan selama ujian. Penolakan panggilan telepon seluler langsung hanya tersedia pada aplikasi Telepon bawaan / MDM sekolah; jika layar panggilan muncul, Screen Pinning & Anti-Curang tetap mendeteksi dan mencatatnya.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Tutup")
            }
        },
    )
}

@Composable
fun CloudReadinessDialog(
    isNetworkOnline: Boolean,
    offlineModePreferred: Boolean,
    isCloudSdkAvailable: Boolean,
    cloudHubStatus: com.example.data.CloudHubStatus,
    activeCloudExamsCount: Int,
    checkState: com.example.data.CloudReadinessCheckState,
    onCheckSyncNow: () -> Unit,
    onEnableOnlineMode: () -> Unit,
    onDismiss: () -> Unit,
) {
    val timeFmt = remember {
        java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.forLanguageTag("id-ID"))
    }
    LaunchedEffect(Unit) {
        if (!offlineModePreferred && !checkState.isChecking) {
            onCheckSyncNow()
        }
    }

    val effectiveHubReady = checkState.serverReachable?.let { reachable ->
        if (reachable) checkState.hubCloudReady else cloudHubStatus.cloudReady
    } ?: cloudHubStatus.cloudReady
    val effectiveExamCount = if (checkState.serverReachable == true) {
        maxOf(activeCloudExamsCount, checkState.activeCloudExamsCount)
    } else {
        activeCloudExamsCount
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (!offlineModePreferred && isNetworkOnline && effectiveHubReady) {
                        Icons.Default.CloudDone
                    } else {
                        Icons.Default.CloudOff
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text("Cek Sinkronisasi & Cloud")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecurityRow(
                    icon = if (isNetworkOnline) Icons.Default.Wifi else Icons.Default.WifiOff,
                    title = "Koneksi Internet Perangkat",
                    detail = if (isNetworkOnline) "Terhubung ke internet" else "Tidak ada koneksi internet aktif",
                    isOk = isNetworkOnline,
                )
                SecurityRow(
                    icon = if (offlineModePreferred) Icons.Default.CloudOff else Icons.Default.CloudDone,
                    title = "Mode Portal Perangkat",
                    detail = if (offlineModePreferred) {
                        "Mode Offline dipilih (hanya memakai data lokal)"
                    } else {
                        "Mode Online aktif (siap sinkronisasi)"
                    },
                    isOk = !offlineModePreferred,
                )
                SecurityRow(
                    icon = Icons.Default.Storage,
                    title = "Kondisi Cloud Pusat",
                    detail = when {
                        offlineModePreferred -> "Tidak dicek saat Mode Offline"
                        !isCloudSdkAvailable -> "Layanan Cloud tidak tersedia pada build ini"
                        !isNetworkOnline -> "Membutuhkan internet untuk membaca status Cloud Pusat"
                        effectiveHubReady -> "Cloud Pusat Aktif • Sinkronisasi realtime siap"
                        else -> "Cloud Pusat Belum Aktif (menunggu Admin menghubungkan Cloud)"
                    },
                    isOk = !offlineModePreferred && isCloudSdkAvailable && isNetworkOnline && effectiveHubReady,
                )
                SecurityRow(
                    icon = Icons.Default.CheckCircle,
                    title = "Ujian Cloud Tersedia",
                    detail = when {
                        offlineModePreferred -> "Aktifkan Mode Online untuk melihat ujian Cloud"
                        effectiveExamCount > 0 -> "$effectiveExamCount mapel ujian aktif ditemukan di Cloud"
                        else -> "Belum ada mapel ujian yang dibuka di Cloud"
                    },
                    isOk = !offlineModePreferred && effectiveExamCount > 0,
                )

                Surface(
                    color = when {
                        checkState.isChecking -> MaterialTheme.colorScheme.surfaceVariant
                        checkState.serverReachable == true && effectiveHubReady -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        checkState.serverReachable == true -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                        checkState.errorMessage != null -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (checkState.isChecking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                            Text(
                                text = "Mengecek koneksi & status sinkronisasi ke server Cloud...",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        } else {
                            val checkedAt = checkState.lastCheckedAtMs?.let { timeFmt.format(java.util.Date(it)) }
                            val summaryText = when {
                                checkState.serverReachable == true && effectiveHubReady -> {
                                    "Server Cloud terjangkau (${checkState.latencyMs ?: 0} ms) dan Cloud Pusat AKTIF." +
                                        (checkedAt?.let { " Dicek pukul $it." } ?: "")
                                }
                                checkState.serverReachable == true -> {
                                    "Server Cloud terjangkau (${checkState.latencyMs ?: 0} ms), tetapi Cloud Pusat belum diaktifkan Admin." +
                                        (checkedAt?.let { " Dicek pukul $it." } ?: "")
                                }
                                checkState.errorMessage != null -> checkState.errorMessage
                                else -> "Tekan tombol di bawah untuk menguji koneksi langsung ke server Cloud."
                            }
                            Text(
                                text = summaryText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                if (offlineModePreferred) {
                    OutlinedButton(
                        onClick = {
                            onEnableOnlineMode()
                        },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text("Aktifkan Mode Online")
                    }
                }
                Button(
                    onClick = onCheckSyncNow,
                    enabled = !checkState.isChecking,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("cloud_readiness_check_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(if (checkState.isChecking) "Mengecek..." else "Cek Sinkronisasi Sekarang")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Tutup")
            }
        },
    )
}

@Composable
private fun SecurityRow(
    icon: ImageVector,
    title: String,
    detail: String,
    isOk: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isOk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = if (isOk) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
        }
        Icon(
            imageVector = if (isOk) Icons.Default.CheckCircle else Icons.Default.Warning,
            contentDescription = if (isOk) "Aman" else "Perlu perhatian",
            tint = if (isOk) Color(0xFF16A34A) else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp),
        )
    }
}

private fun decodeQrFromImageProxy(proxy: ImageProxy): String? {
    return runCatching {
        val plane = proxy.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val data = ByteArray(buffer.remaining())
        buffer.get(data)
        val width = proxy.width
        val height = proxy.height
        val rowStride = plane.rowStride
        val luminanceBytes = if (rowStride == width) {
            data
        } else {
            ByteArray(width * height).also { out ->
                for (row in 0 until height) {
                    val srcOffset = row * rowStride
                    if (srcOffset + width <= data.size) {
                        System.arraycopy(data, srcOffset, out, row * width, width)
                    }
                }
            }
        }
        val source = PlanarYUVLuminanceSource(
            luminanceBytes,
            width,
            height,
            0,
            0,
            width,
            height,
            false,
        )
        val bitmap = BinaryBitmap(HybridBinarizer(source))
        val hints = mapOf(
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
            DecodeHintType.TRY_HARDER to true,
        )
        MultiFormatReader().decode(bitmap, hints)?.text
    }.getOrNull()
}

private fun decodeQrFromImageUri(context: Context, uri: Uri): String? {
    return runCatching {
        val input = context.contentResolver.openInputStream(uri) ?: return null
        val bmp = input.use { BitmapFactory.decodeStream(it) } ?: return null
        val maxDim = 1024
        val scaled = if (bmp.width > maxDim || bmp.height > maxDim) {
            val ratio = minOf(maxDim.toFloat() / bmp.width, maxDim.toFloat() / bmp.height)
            Bitmap.createScaledBitmap(bmp, (bmp.width * ratio).toInt().coerceAtLeast(1), (bmp.height * ratio).toInt().coerceAtLeast(1), true)
        } else {
            bmp
        }
        val width = scaled.width
        val height = scaled.height
        val pixels = IntArray(width * height)
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)
        val source = RGBLuminanceSource(width, height, pixels)
        val bitmap = BinaryBitmap(HybridBinarizer(source))
        val hints = mapOf(
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
            DecodeHintType.TRY_HARDER to true,
        )
        MultiFormatReader().decode(bitmap, hints)?.text
    }.getOrNull()
}

private fun shareQrBitmap(context: Context, bitmap: Bitmap): Boolean {
    return runCatching {
        val dir = File(context.cacheDir, "templates").apply { mkdirs() }
        val file = File(dir, "qr_ujian_tsamaco.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "QR Ujian CBT TSAMACO")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Bagikan QR Ujian"))
        true
    }.getOrDefault(false)
}
