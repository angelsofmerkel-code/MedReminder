package com.example.medreminder

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

class ReminderActivity : ComponentActivity() {

    companion object {
        private const val CHANNEL_ID = "reminder_alarm_channel"
        private const val NOTIFICATION_ID = 999
    }

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var audioManager: AudioManager? = null
    private var previousVolume: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. Разблокировка экрана
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            keyguardManager.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }

        // 2. WakeLock — держим экран включённым
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
            "MedReminder:AlarmWakeLock"
        )
        wakeLock?.acquire(10 * 60 * 1000L)

        // 3. Получаем данные
        val reminderIds = intent.getLongArrayExtra("reminder_ids")?.toMutableList() ?: mutableListOf()
        val medicationsText = intent.getStringExtra("medications") ?: "Лекарство"

        // 4. Создаём канал уведомлений (ОБЯЗАТЕЛЬНО со звуком!)
        createAlarmChannel()

        // 5. Показываем уведомление в трее
        showNotification(reminderIds, medicationsText)

        // 6. Запускаем звук и вибрацию
        startAlarmSound()
        startVibration()

        // 7. UI
        setContent {
            val holiday = HolidayManager.currentHoliday()
            val greeting = holiday?.phrase ?: CarePhrases.get(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))

            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    painter = painterResource(R.drawable.bg_main),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                if (holiday != null) {
                    HolidayOverlay(holiday.overlay, holiday.color)
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = greeting,
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 24.dp)
                    )
                    Text(
                        text = medicationsText,
                        color = Color.White,
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 26.sp,
                        modifier = Modifier.padding(bottom = 40.dp)
                    )
                    Button(
                        onClick = { stopAlarmAndFinish() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
                    ) {
                        Text(
                            text = "✅ Принял лекарство",
                            fontSize = 20.sp,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }

    private fun createAlarmChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // Удаляем старый канал если был (чтобы применить новые настройки)
            notificationManager.deleteNotificationChannel("reminder_channel_v5")

            val alarmSoundUri = RingtoneManager.getActualDefaultRingtoneUri(
                this,
                RingtoneManager.TYPE_ALARM
            ) ?: RingtoneManager.getActualDefaultRingtoneUri(
                this,
                RingtoneManager.TYPE_NOTIFICATION
            )

            val channel = NotificationChannel(
                CHANNEL_ID,
                "Будильник напоминания",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Полноэкранные напоминания о лекарствах"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 300, 500, 300, 500)
                setBypassDnd(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                if (alarmSoundUri != null) {
                    setSound(
                        alarmSoundUri,
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                }
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun showNotification(reminderIds: MutableList<Long>, medicationsText: String) {
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val fullScreenIntent = Intent(this, ReminderActivity::class.java).apply {
            putExtra("reminder_ids", reminderIds.toLongArray())
            putExtra("medications", medicationsText)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            77777,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = androidx.core.app.NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("⏰ Пора принять лекарства")
            .setContentText(medicationsText.take(100))
            .setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(medicationsText))
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_MAX)
            .setCategory(androidx.core.app.NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(fullScreenPendingIntent)
            .setOngoing(true)
            .setAutoCancel(false)
            .setVibrate(longArrayOf(0, 500, 300, 500, 300, 500))
            .build()

        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun startAlarmSound() {
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        // Сохраняем текущую громкость и ставим максимум
        previousVolume = audioManager?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 0
        val maxVolume = audioManager?.getStreamMaxVolume(AudioManager.STREAM_ALARM) ?: 15
        audioManager?.setStreamVolume(AudioManager.STREAM_ALARM, maxVolume, 0)

        // Получаем URI будильника
        val alarmUri = RingtoneManager.getActualDefaultRingtoneUri(
            this,
            RingtoneManager.TYPE_ALARM
        ) ?: RingtoneManager.getActualDefaultRingtoneUri(
            this,
            RingtoneManager.TYPE_NOTIFICATION
        )

        if (alarmUri != null) {
            try {
                mediaPlayer = MediaPlayer().apply {
                    setDataSource(this@ReminderActivity, alarmUri)
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    isLooping = true
                    setVolume(1.0f, 1.0f)
                    prepare()
                    start()
                }
            } catch (e: Exception) {
                // Fallback
                try {
                    mediaPlayer?.release()
                    mediaPlayer = MediaPlayer.create(this, alarmUri)?.apply {
                        setAudioStreamType(AudioManager.STREAM_ALARM)
                        setVolume(1.0f, 1.0f)
                        isLooping = true
                        start()
                    }
                } catch (e2: Exception) {
                    // Не удалось запустить звук
                }
            }
        }
    }

    private fun startVibration() {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

        val pattern = longArrayOf(0, 500, 300, 500, 300, 500, 300, 500)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(
                VibrationEffect.createWaveform(pattern, 0)
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(pattern, 0)
        }
    }

    private fun stopAlarmAndFinish() {
        // Останавливаем звук
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (e: Exception) {
        }
        mediaPlayer = null

        // Останавливаем вибрацию
        try {
            vibrator?.cancel()
        } catch (e: Exception) {
        }
        vibrator = null

        // Возвращаем громкость
        audioManager?.setStreamVolume(AudioManager.STREAM_ALARM, previousVolume, 0)

        // Отменяем повтор через 15 минут
        val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val repeatIntent = Intent(this, ReminderReceiver::class.java)
        val repeatPending = PendingIntent.getBroadcast(
            this,
            ReminderReceiver.REPEAT_REQUEST_CODE,
            repeatIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(repeatPending)

        // Убираем уведомление
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIFICATION_ID)

        finish()
    }

    override fun onPause() {
        super.onPause()
        stopAlarmAndFinish()
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (e: Exception) {
        }
        mediaPlayer = null
        try {
            vibrator?.cancel()
        } catch (e: Exception) {
        }
        vibrator = null
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (e: Exception) {
        }
        wakeLock = null
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        stopAlarmAndFinish()
    }
}