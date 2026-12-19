package com.example.data

import android.app.Activity
import android.app.ActivityManager
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Color
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import android.util.Base64
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.delay

/**
 * Pure helper computing boosted alert stream volume at a target ratio (default 95%).
 */
internal fun computeBoostedAlertVolume(maxVolume: Int, ratio: Float = 0.95f): Int {
    val safeMax = maxVolume.coerceAtLeast(1)
    val clampedRatio = ratio.coerceIn(0.1f, 1.0f)
    return kotlin.math.round(safeMax * clampedRatio).toInt().coerceIn(1, safeMax)
}

/**
 * Tracks legitimate external Android flows launched by Pengawas, Pembimbing, or Admin
 * (file pickers, share sheets, print dialogs, Google Sign-In) so ON_STOP does not
 * mistakenly treat them as minimizing the app.
 */
object StaffExternalIntentGuard {
    @Volatile
    private var activeUntilMs: Long = 0L

    fun markLaunchingExternal(graceMs: Long = 60_000L) {
        activeUntilMs = System.currentTimeMillis() + graceMs.coerceAtLeast(5_000L)
    }

    fun consumeIfActive(): Boolean {
        val now = System.currentTimeMillis()
        val active = now <= activeUntilMs
        if (active) {
            activeUntilMs = 0L
        }
        return active
    }

    fun clear() {
        activeUntilMs = 0L
    }
}

/**
 * Pure helper returning a time-based ExamBro greeting & motivational quote.
 */
data class TimeGreeting(
    val greeting: String,
    val quote: String,
    val isNight: Boolean,
)

fun greetingForHour(hourOfDay: Int): TimeGreeting = when (hourOfDay.coerceIn(0, 23)) {
    in 4..10 -> TimeGreeting(
        greeting = "Halo, Selamat Pagi",
        quote = "Awali ujian dengan doa, jujur, dan percaya diri!",
        isNight = false,
    )
    in 11..14 -> TimeGreeting(
        greeting = "Halo, Selamat Siang",
        quote = "Fokus pada soal, kerjakan dengan tenang dan teliti.",
        isNight = false,
    )
    in 15..17 -> TimeGreeting(
        greeting = "Halo, Selamat Sore",
        quote = "Prestasi sejati lahir dari kerja keras dan kejujuran.",
        isNight = false,
    )
    else -> TimeGreeting(
        greeting = "Selamat Malam, Semangat",
        quote = "Ilmu yang berkah berawal dari akhlak yang mulia.",
        isNight = true,
    )
}

data class BatteryStatus(
    val percent: Int = -1,
    val isCharging: Boolean = false,
)

data class AudioPeripheralStatus(
    val wiredHeadsetConnected: Boolean = false,
    val bluetoothAudioConnected: Boolean = false,
    val bluetoothAdapterEnabled: Boolean = false,
) {
    val hasAnyHeadsetOrBtAudio: Boolean
        get() = wiredHeadsetConnected || bluetoothAudioConnected
}

data class DeviceSecuritySnapshot(
    val overlayPermissionGrantedSelf: Boolean,
    val overlayShieldSupportedApi31: Boolean,
    val splitScreenDisabledFlag: Boolean,
    val isInMultiWindow: Boolean,
    val dndPolicyGranted: Boolean,
    val screenPinningActive: Boolean,
    val battery: BatteryStatus,
    val audio: AudioPeripheralStatus,
)

fun readBatteryStatus(context: Context): BatteryStatus {
    return runCatching {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (intent == null) {
            BatteryStatus()
        } else {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val percent = if (level >= 0 && scale > 0) {
                ((level * 100f) / scale).toInt().coerceIn(0, 100)
            } else {
                -1
            }
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            BatteryStatus(percent = percent, isCharging = charging)
        }
    }.getOrDefault(BatteryStatus())
}

@Composable
fun rememberBatteryStatus(): State<BatteryStatus> {
    val context = LocalContext.current
    val state = remember(context) { mutableStateOf(readBatteryStatus(context)) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent == null) return
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                val percent = if (level >= 0 && scale > 0) {
                    ((level * 100f) / scale).toInt().coerceIn(0, 100)
                } else {
                    -1
                }
                val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
                state.value = BatteryStatus(percent = percent, isCharging = charging)
            }
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
    return state
}

@Composable
fun rememberLiveClockState(): State<Pair<String, TimeGreeting>> {
    val formatter = remember { SimpleDateFormat("HH:mm:ss", Locale.forLanguageTag("id-ID")) }
    val state = remember {
        val now = Date()
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        mutableStateOf(formatter.format(now) to greetingForHour(hour))
    }
    LaunchedEffect(Unit) {
        while (true) {
            val cal = Calendar.getInstance()
            state.value = formatter.format(cal.time) to greetingForHour(cal.get(Calendar.HOUR_OF_DAY))
            delay(1_000L)
        }
    }
    return state
}

/**
 * Checks wired headset and Bluetooth audio outputs via AudioManager (zero BLUETOOTH_CONNECT runtime prompt).
 * Also checks BluetoothAdapter enabled state safely.
 */
fun readAudioPeripheralStatus(context: Context): AudioPeripheralStatus {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    var wired = false
    var btAudio = false
    if (audioManager != null) {
        runCatching {
            val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            for (device in outputs) {
                when (device.type) {
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                    AudioDeviceInfo.TYPE_USB_HEADSET,
                    -> wired = true
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                    -> btAudio = true
                    else -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            (device.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                                device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
                        ) {
                            btAudio = true
                        }
                    }
                }
            }
        }
    }
    val btEnabled = runCatching {
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        btManager?.adapter?.isEnabled == true
    }.getOrDefault(false)
    return AudioPeripheralStatus(
        wiredHeadsetConnected = wired,
        bluetoothAudioConnected = btAudio,
        bluetoothAdapterEnabled = btEnabled,
    )
}

@Composable
fun rememberAudioPeripheralStatus(): State<AudioPeripheralStatus> {
    val context = LocalContext.current
    val state = remember(context) { mutableStateOf(readAudioPeripheralStatus(context)) }
    DisposableEffect(context) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                state.value = readAudioPeripheralStatus(context)
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                state.value = readAudioPeripheralStatus(context)
            }
        }
        runCatching { audioManager?.registerAudioDeviceCallback(callback, null) }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                state.value = readAudioPeripheralStatus(context)
            }
        }
        val filter = IntentFilter().apply {
            addAction(AudioManager.ACTION_HEADSET_PLUG)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED,
            )
        }
        onDispose {
            runCatching { audioManager?.unregisterAudioDeviceCallback(callback) }
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
    return state
}

fun readNetworkOnlineStatus(context: Context): Boolean {
    return runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(false)
}

@Composable
fun rememberNetworkOnlineStatus(): State<Boolean> {
    val context = LocalContext.current
    val state = remember(context) { mutableStateOf(readNetworkOnlineStatus(context)) }
    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                state.value = readNetworkOnlineStatus(context)
            }

            override fun onLost(network: Network) {
                state.value = readNetworkOnlineStatus(context)
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                state.value = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }
        }
        runCatching { cm?.registerDefaultNetworkCallback(callback) }
        onDispose {
            runCatching { cm?.unregisterNetworkCallback(callback) }
        }
    }
    return state
}

fun clearSystemClipboard(context: Context) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            cm.clearPrimaryClip()
        } else {
            cm.setPrimaryClip(ClipData.newPlainText("", ""))
        }
    }
}

fun applyOverlayDefense(activity: Activity?, enabled: Boolean) {
    if (activity == null) return
    val window = activity.window ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        runCatching {
            window.setHideOverlayWindows(enabled)
        }
    }
    runCatching {
        window.decorView.filterTouchesWhenObscured = enabled
    }
}

fun isNotificationPolicyGranted(context: Context): Boolean {
    return runCatching {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.isNotificationPolicyAccessGranted == true
    }.getOrDefault(false)
}

fun openDndPolicySettings(context: Context) {
    runCatching {
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

@Volatile
private var savedDndInterruptionFilter: Int? = null

fun setExamDndMode(context: Context, enable: Boolean): Boolean {
    return runCatching {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        if (!nm.isNotificationPolicyAccessGranted) return false
        if (enable) {
            val current = nm.currentInterruptionFilter
            if (savedDndInterruptionFilter == null && current != NotificationManager.INTERRUPTION_FILTER_NONE) {
                savedDndInterruptionFilter = current
            }
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
        } else {
            val restore = savedDndInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
            savedDndInterruptionFilter = null
            nm.setInterruptionFilter(restore)
        }
        true
    }.getOrDefault(false)
}

fun readSecuritySnapshot(activity: Activity?, context: Context): DeviceSecuritySnapshot {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val isPinned = am != null && am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
    return DeviceSecuritySnapshot(
        overlayPermissionGrantedSelf = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false),
        overlayShieldSupportedApi31 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
        splitScreenDisabledFlag = true,
        isInMultiWindow = activity?.isInMultiWindowMode == true,
        dndPolicyGranted = isNotificationPolicyGranted(context),
        screenPinningActive = isPinned,
        battery = readBatteryStatus(context),
        audio = readAudioPeripheralStatus(context),
    )
}

fun detectSplitOrFloatingWindow(activity: Activity?): String? {
    if (activity == null) return null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && runCatching { activity.isInMultiWindowMode }.getOrDefault(false)) {
        return "Layar terpisah (Split Screen / Multi-Window)"
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && runCatching { activity.isInPictureInPictureMode }.getOrDefault(false)) {
        return "Jendela mengambang (Picture-in-Picture)"
    }
    // Heuristic for OEM floating/pop-up windows (MIUI, Samsung Pop-up, ColorOS FlexDrop, Vivo Mini Window)
    // that may already be open before launching CBT or keep isInMultiWindowMode false.
    val decor = activity.window?.decorView ?: return null
    val viewW = decor.width
    val viewH = decor.height
    if (viewW <= 0 || viewH <= 0) return null

    // Ignore height shrinkage when the soft keyboard (IME) is visible
    val imeVisible = runCatching {
        val insets = androidx.core.view.ViewCompat.getRootWindowInsets(decor)
        insets?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == true
    }.getOrDefault(false)

    val (displayW, displayH) = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = activity.windowManager.maximumWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val pt = android.graphics.Point()
            @Suppress("DEPRECATION")
            activity.windowManager.defaultDisplay.getRealSize(pt)
            pt.x to pt.y
        }
    }.getOrDefault(0 to 0)

    if (displayW <= 0 || displayH <= 0) return null
    val widthRatio = viewW.toFloat() / displayW.toFloat()
    val heightRatio = viewH.toFloat() / displayH.toFloat()

    // Check if window itself is floating/shrunk relative to physical display.
    // On foldables/tablets, skip only if aspect & width match full screen.
    if (widthRatio < 0.82f) {
        return "Jendela mengambang / layar diperkecil (Floating Window)"
    }
    if (!imeVisible && heightRatio < 0.78f) {
        return "Layar terpisah / jendela mengambang (Floating / Split Screen)"
    }
    return null
}

fun exitAppCleanly(activity: Activity?) {
    if (activity == null) return
    runCatching {
        val am = activity.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (am != null && am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE) {
            activity.stopLockTask()
        }
    }
    runCatching { activity.finishAndRemoveTask() }
    runCatching { activity.finishAffinity() }
}

/**
 * Helper to hash user-configured app entry / exit passwords with a deterministic domain salt.
 * Never stores plaintext passwords on disk.
 */
fun hashSecurityPasscode(raw: String, domain: String): String {
    val clean = raw.trim()
    if (clean.isEmpty()) return ""
    return sha256Hex("tsamaco::$domain::$clean")
}

fun verifySecurityPasscode(input: String, savedHash: String, domain: String): Boolean {
    if (savedHash.isBlank()) return true
    val candidate = hashSecurityPasscode(input, domain)
    return candidate.isNotEmpty() && candidate.equals(savedHash, ignoreCase = true)
}

/**
 * AES-256-GCM Encrypted QR exam link encoder/decoder.
 * Prefix: `CBTE1:` followed by Base64 URL-safe payload (12-byte IV + ciphertext + 128-bit tag).
 */
object QrExamCrypto {
    const val ENCRYPTED_PREFIX = "CBTE1:"
    private const val DEFAULT_KEY_SEED = "CBT-TSAMACO-QR-V1::mts-amtsilati-bangsri::2026"
    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_BITS = 128

    sealed class DecodeResult {
        data class EncryptedLink(val url: String) : DecodeResult()
        data class PlainLink(val url: String) : DecodeResult()
        data class Invalid(val reason: String) : DecodeResult()
    }

    private fun deriveAesKey(passphrase: String): SecretKeySpec {
        val material = if (passphrase.isBlank()) DEFAULT_KEY_SEED else "CBT-QR-USER::$passphrase"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(material.toByteArray(StandardCharsets.UTF_8))
        return SecretKeySpec(digest, "AES")
    }

    fun encryptUrl(url: String, customPassphrase: String = ""): String {
        val clean = url.trim()
        require(clean.startsWith("https://", ignoreCase = true) || clean.startsWith("http://", ignoreCase = true)) {
            "Tautan harus diawali https:// atau http://"
        }
        val iv = ByteArray(GCM_IV_LENGTH)
        SecureRandom().nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveAesKey(customPassphrase), GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(clean.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        val encoded = Base64.encodeToString(
            combined,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
        return ENCRYPTED_PREFIX + encoded
    }

    fun decryptPayload(rawPayload: String, customPassphrase: String = ""): DecodeResult {
        val trimmed = rawPayload.trim()
        if (trimmed.isEmpty()) return DecodeResult.Invalid("Kode QR kosong.")

        if (trimmed.startsWith(ENCRYPTED_PREFIX)) {
            val b64 = trimmed.removePrefix(ENCRYPTED_PREFIX)
            return runCatching {
                val combined = Base64.decode(
                    b64,
                    Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
                )
                if (combined.size <= GCM_IV_LENGTH + 16) {
                    return DecodeResult.Invalid("Payload QR terenkripsi tidak lengkap atau rusak.")
                }
                val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
                val ciphertext = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    deriveAesKey(customPassphrase),
                    GCMParameterSpec(GCM_TAG_BITS, iv),
                )
                val plainBytes = cipher.doFinal(ciphertext)
                val url = String(plainBytes, StandardCharsets.UTF_8).trim()
                if (!isHttpUrl(url)) {
                    DecodeResult.Invalid("Isi QR bukan tautan HTTP/HTTPS yang valid.")
                } else {
                    DecodeResult.EncryptedLink(url)
                }
            }.getOrElse {
                DecodeResult.Invalid("QR terenkripsi gagal dibuka. Pastikan kunci enkripsi sesuai.")
            }
        }

        return if (isHttpUrl(trimmed)) {
            DecodeResult.PlainLink(trimmed)
        } else {
            DecodeResult.Invalid("QR bukan tautan ujian atau format CBTE1 yang dikenali.")
        }
    }

    private fun isHttpUrl(text: String): Boolean {
        return text.startsWith("https://", ignoreCase = true) || text.startsWith("http://", ignoreCase = true)
    }

    fun generateQrBitmap(content: String, sizePx: Int = 640): Bitmap? {
        return runCatching {
            val hints = mapOf(
                EncodeHintType.MARGIN to 2,
                EncodeHintType.CHARACTER_SET to "UTF-8",
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val pixels = IntArray(sizePx * sizePx)
            for (y in 0 until sizePx) {
                val offset = y * sizePx
                for (x in 0 until sizePx) {
                    pixels[offset + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
            }
        }.getOrNull()
    }
}
