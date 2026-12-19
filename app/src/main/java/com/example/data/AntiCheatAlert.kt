package com.example.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

private const val VIOLATION_CHANNEL_ID = "cbt_anti_cheat_alerts_v2"
private const val VIOLATION_NOTIFICATION_ID = 9271
private const val STAFF_ALERT_CHANNEL_ID = "cbt_staff_wa_alerts_v1"
private const val STAFF_ALERT_GROUP_KEY = "com.example.cbt.STAFF_VIOLATION_GROUP"
private const val STUDENT_MSG_CHANNEL_ID = "cbt_student_admin_msg_v1"
private val alertAudioMutex = Mutex()

internal data class AlertStreamTarget(
    val streamType: Int,
    val usage: Int,
)

internal fun resolveAlertStreamTarget(
    alarmVol: Int,
    musicVol: Int,
    notifVol: Int,
): AlertStreamTarget = when {
    alarmVol > 0 -> AlertStreamTarget(AudioManager.STREAM_ALARM, AudioAttributes.USAGE_ALARM)
    musicVol > 0 -> AlertStreamTarget(AudioManager.STREAM_MUSIC, AudioAttributes.USAGE_MEDIA)
    notifVol > 0 -> AlertStreamTarget(AudioManager.STREAM_NOTIFICATION, AudioAttributes.USAGE_NOTIFICATION)
    else -> AlertStreamTarget(AudioManager.STREAM_ALARM, AudioAttributes.USAGE_ALARM)
}

suspend fun playViolationAlert(context: Context) {
    val appContext = context.applicationContext
    triggerViolationVibration(appContext)
    withContext(Dispatchers.Default) {
        alertAudioMutex.withLock {
            val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val prevAlarmVolume = runCatching {
                audioManager?.getStreamVolume(AudioManager.STREAM_ALARM)
            }.getOrNull()
            val prevMusicVolume = runCatching {
                audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC)
            }.getOrNull()

            // Temporarily boost Alarm and Media stream volumes to 95% so cheating alert is loud across Android 7-16
            if (audioManager != null) {
                if (prevAlarmVolume != null) {
                    runCatching {
                        val maxAlarm = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
                        val targetAlarm = computeBoostedAlertVolume(maxAlarm, 0.95f)
                        if (prevAlarmVolume < targetAlarm) {
                            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, targetAlarm, 0)
                        }
                    }
                }
                if (prevMusicVolume != null) {
                    runCatching {
                        val maxMusic = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        val targetMusic = computeBoostedAlertVolume(maxMusic, 0.95f)
                        if (prevMusicVolume < targetMusic) {
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetMusic, 0)
                        }
                    }
                }
            }

            val currentAlarmVol = runCatching {
                audioManager?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 1
            }.getOrDefault(1)
            val currentMusicVol = runCatching {
                audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
            }.getOrDefault(0)
            val currentNotifVol = runCatching {
                audioManager?.getStreamVolume(AudioManager.STREAM_NOTIFICATION) ?: 0
            }.getOrDefault(0)
            val dndTotalSilence = runCatching {
                val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE
            }.getOrDefault(false)
            val baseTarget = resolveAlertStreamTarget(currentAlarmVol, currentMusicVol, currentNotifVol)
            val target = if (dndTotalSilence && currentMusicVol > 0) {
                AlertStreamTarget(AudioManager.STREAM_MUSIC, AudioAttributes.USAGE_MEDIA)
            } else {
                baseTarget
            }

            try {
                val playedSiren = playLoudSirenTrack(target.usage)
                if (!playedSiren) {
                    val playedTone = playFallbackToneGenerator(target.streamType)
                    if (!playedTone) {
                        playFallbackRingtone(appContext, target.usage)
                    }
                }
            } finally {
                if (audioManager != null) {
                    if (prevAlarmVolume != null) {
                        runCatching {
                            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, prevAlarmVolume, 0)
                        }
                    }
                    if (prevMusicVolume != null) {
                        runCatching {
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, prevMusicVolume, 0)
                        }
                    }
                }
            }
        }
    }
}

fun showViolationNotification(
    context: Context,
    title: String,
    message: String,
) {
    val appContext = context.applicationContext
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val granted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            Log.w("AntiCheatAlert", "POST_NOTIFICATIONS belum diizinkan; menampilkan peringatan di dalam layar.")
            return
        }
    }
    if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) {
        Log.w("AntiCheatAlert", "Notifikasi sistem dinonaktifkan oleh pengguna.")
        return
    }

    runCatching {
        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                VIOLATION_CHANNEL_ID,
                "Peringatan Anti-Curang CBT",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Notifikasi peringatan saat peserta meninggalkan atau memindahkan layar ujian."
                setSound(null, null) // Sirene keras diputar via AudioTrack agar tidak bertabrakan
                enableLights(true)
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 250L, 120L, 250L)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }

        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            VIOLATION_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(appContext, VIOLATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_warning)
            .setColor(0xFFD32F2F.toInt())
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setVibrate(longArrayOf(0L, 250L, 120L, 250L))
            .setDefaults(NotificationCompat.DEFAULT_LIGHTS)
            .setSound(null)
            .setOnlyAlertOnce(false)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        nm.notify(VIOLATION_NOTIFICATION_ID, notification)
    }.onFailure { err ->
        Log.w("AntiCheatAlert", "Gagal menampilkan notifikasi pelanggaran: ${err.message}", err)
    }
}

/**
 * WhatsApp-style heads-up notification for Pengawas & Admin when a participant triggers a violation.
 */
fun showStaffViolationNotification(
    context: Context,
    alert: StaffViolationAlert,
) {
    val appContext = context.applicationContext
    triggerStaffAlertChime(appContext)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val granted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return
    }
    if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) return

    runCatching {
        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val channel = NotificationChannel(
                STAFF_ALERT_CHANNEL_ID,
                "Notifikasi Pelanggaran Peserta (Pengawas/Admin)",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Pemberitahuan langsung seperti pesan masuk saat peserta melakukan pelanggaran."
                setSound(soundUri, attrs)
                enableLights(true)
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 160L, 80L, 180L)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }

        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val notifId = 14_000 + (alert.uid.hashCode() and 0x3FFF)
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            notifId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val senderLabel = buildString {
            append(alert.studentName)
            if (alert.asalMadrasah.isNotBlank()) append(" • ${alert.asalMadrasah}")
        }
        val limitText = if (alert.maxLimit > 0) "${alert.count}/${alert.maxLimit}" else "${alert.count}x"
        val bodyText = "[$limitText] ${alert.mapel}: ${alert.violationText}" +
            if (alert.maxLimit > 0 && alert.count >= alert.maxLimit) " — Ujian dihentikan & keluar otomatis." else ""

        val senderPerson = androidx.core.app.Person.Builder()
            .setName(senderLabel)
            .build()
        val style = NotificationCompat.MessagingStyle(senderPerson)
            .setConversationTitle("Peringatan CBT TSAMACO")
            .addMessage(bodyText, alert.timestampMs, senderPerson)

        val notification = NotificationCompat.Builder(appContext, STAFF_ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_warning)
            .setColor(0xFF00897B.toInt())
            .setContentTitle(senderLabel)
            .setContentText(bodyText)
            .setStyle(style)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setGroup(STAFF_ALERT_GROUP_KEY)
            .setAutoCancel(true)
            .setWhen(alert.timestampMs)
            .setShowWhen(true)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_LIGHTS)
            .setVibrate(longArrayOf(0L, 160L, 80L, 180L))
            .setContentIntent(pendingIntent)
            .build()

        nm.notify(notifId, notification)
    }.onFailure { err ->
        Log.w("AntiCheatAlert", "Gagal menampilkan notifikasi staf: ${err.message}", err)
    }
}

/**
 * WhatsApp-style heads-up notification for participants when Admin sends a message.
 */
fun showStudentAdminMessageNotification(
    context: Context,
    message: StudentAdminMessage,
) {
    val appContext = context.applicationContext
    triggerStaffAlertChime(appContext)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val granted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return
    }
    if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) return

    runCatching {
        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val channel = NotificationChannel(
                STUDENT_MSG_CHANNEL_ID,
                "Pesan Admin CBT",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Notifikasi pesan langsung dari Admin kepada peserta ujian."
                setSound(soundUri, attrs)
                enableLights(true)
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 140L, 80L, 160L)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }

        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val notifId = 15_000 + ((message.id and 0x3FFF).toInt())
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            notifId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val senderLabel = message.sender.ifBlank { "Admin CBT" }
        val senderPerson = androidx.core.app.Person.Builder()
            .setName(senderLabel)
            .build()
        val style = NotificationCompat.MessagingStyle(senderPerson)
            .setConversationTitle("Pesan CBT TSAMACO")
            .addMessage(message.text, message.timestampMs, senderPerson)

        val notification = NotificationCompat.Builder(appContext, STUDENT_MSG_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_warning)
            .setColor(0xFF00897B.toInt())
            .setContentTitle(senderLabel)
            .setContentText(message.text)
            .setStyle(style)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setWhen(message.timestampMs)
            .setShowWhen(true)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_LIGHTS)
            .setVibrate(longArrayOf(0L, 140L, 80L, 160L))
            .setContentIntent(pendingIntent)
            .build()

        nm.notify(notifId, notification)
    }.onFailure { err ->
        Log.w("AntiCheatAlert", "Gagal menampilkan notifikasi pesan admin: ${err.message}", err)
    }
}

fun triggerStaffAlertChime(context: Context) {
    runCatching {
        val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            v?.vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 140L, 70L, 160L), -1))
        } else {
            @Suppress("DEPRECATION")
            v?.vibrate(longArrayOf(0L, 140L, 70L, 160L), -1)
        }
    }
    runCatching {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val ringtone = RingtoneManager.getRingtone(context, uri)
        val dndTotalSilence = runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE
        }.getOrDefault(false)
        if (dndTotalSilence) {
            ringtone?.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        }
        ringtone?.play()
    }
}

private suspend fun playLoudSirenTrack(usage: Int): Boolean {
    return try {
        val sampleRate = 22050
        val pulseMs = 175
        val pulseCount = 12 // ~2.1 seconds alternating high/low warning siren
        val samplesPerPulse = (sampleRate * pulseMs) / 1000
        val totalSamples = samplesPerPulse * pulseCount
        val pcm = ShortArray(totalSamples)

        for (p in 0 until pulseCount) {
            val freq = if (p % 2 == 0) 980.0 else 1520.0
            val offset = p * samplesPerPulse
            val fadeSamples = min(120, samplesPerPulse / 6)
            for (i in 0 until samplesPerPulse) {
                val env = when {
                    i < fadeSamples -> i.toDouble() / fadeSamples
                    i > samplesPerPulse - fadeSamples -> (samplesPerPulse - i).toDouble() / fadeSamples
                    else -> 1.0
                }
                val angle = 2.0 * PI * freq * i / sampleRate
                // Add slight harmonic punch so mobile speaker projection is loud and unmistakable
                val wave = (0.78 * sin(angle) + 0.22 * sin(angle * 2.0)) * env
                pcm[offset + i] = (wave * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }

        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufferBytes = maxOf(pcm.size * 2, if (minBuf > 0) minBuf else pcm.size * 2)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        try {
            if (track.state != AudioTrack.STATE_INITIALIZED) {
                return false
            }
            val written = track.write(pcm, 0, pcm.size)
            if (written <= 0) {
                return false
            }
            track.setVolume(AudioTrack.getMaxVolume())
            track.play()
            delay((pulseMs * pulseCount + 120).toLong())
            true
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Exception) {
        false
    }
}

private suspend fun playFallbackToneGenerator(streamType: Int): Boolean {
    return try {
        val toneGen = ToneGenerator(streamType, 100)
        try {
            repeat(3) {
                toneGen.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 320)
                delay(360L)
                toneGen.startTone(ToneGenerator.TONE_SUP_ERROR, 320)
                delay(360L)
            }
            true
        } finally {
            toneGen.release()
        }
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Exception) {
        false
    }
}

private fun playFallbackRingtone(context: Context, usage: Int) {
    runCatching {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        if (uri != null) {
            val ringtone = RingtoneManager.getRingtone(context, uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone?.isLooping = false
            }
            ringtone?.audioAttributes = AudioAttributes.Builder()
                .setUsage(usage)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            ringtone?.play()
        }
    }
}

@Suppress("DEPRECATION")
private fun triggerViolationVibration(context: Context) {
    runCatching {
        val pattern = longArrayOf(0L, 320L, 100L, 320L, 100L, 320L, 100L, 480L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            val vibrator = manager?.defaultVibrator
            if (vibrator?.hasVibrator() == true) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            }
        } else {
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    vibrator.vibrate(pattern, -1)
                }
            }
        }
    }
}
