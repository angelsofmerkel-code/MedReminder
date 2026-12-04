package com.example.medreminder

import android.app.AlarmManager
import android.app.KeyguardManager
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch

class ReminderActivity : ComponentActivity() {
    private var reminderIds = mutableListOf<Long>()
    private var medicationsText by mutableStateOf("")
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var previousVolume = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            (getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager)
                .requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
            "MedReminder:AlarmLock"
        )
        wakeLock?.acquire(10 * 60 * 1000L)

        readIntent(intent)

        startAlarmSoundAndVibration()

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
                if (holiday != null) HolidayOverlay(holiday.overlay, holiday.color)

                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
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
                        onClick = { acceptAndClose() },
                        modifier = Modifier.fillMaxWidth().height(60.dp),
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

    private fun readIntent(i: Intent) {
        reminderIds = i.getLongArrayExtra("reminder_ids")?.toMutableList() ?: mutableListOf()
        medicationsText = i.getStringExtra("medications") ?: "Лекарство"
    }

    /** Пока экран открыт, сработало ещё одно напоминание: обновляем общий текст. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntent(intent)
        stopAlarm()
        startAlarmSoundAndVibration()
    }

    private fun acceptAndClose() {
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(ReminderReceiver.NOTIFICATION_ID)
        val ids = reminderIds.toList()
        PendingDoses.remove(this, ids)
        if (PendingDoses.ids(this).isEmpty()) {
            AlarmScheduler.cancelRepeat(this)
        } else {
            // Пока шёл экран, сработало что-то ещё: продолжаем напоминать о нём
            AlarmScheduler.scheduleRepeat(this, ReminderReceiver.REPEAT_DELAY_MS)
        }
        if (ids.isNotEmpty()) {
            val appContext = applicationContext
            val now = System.currentTimeMillis()
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                val dao = com.example.medreminder.data.AppDatabase.getDatabase(appContext).reminderDao()
                ids.forEach { id ->
                    dao.getById(id)?.let { dao.update(it.copy(lastTakenTimestamp = now)) }
                }
            }
        }
        finish()
    }

    private fun startAlarmSoundAndVibration() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        previousVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
        audioManager.setStreamVolume(AudioManager.STREAM_ALARM,
            audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)

        val alarmUri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_NOTIFICATION)

        if (alarmUri != null) {
            try {
                player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(this@ReminderActivity, alarmUri)
                    isLooping = true
                    setVolume(1.0f, 1.0f)
                    prepare()
                    start()
                }
            } catch (e: Exception) {
                try {
                    player?.release()
                    player = MediaPlayer.create(this, alarmUri)?.apply {
                        @Suppress("DEPRECATION")
                        setAudioStreamType(AudioManager.STREAM_ALARM)
                        setVolume(1.0f, 1.0f)
                        isLooping = true
                        start()
                    }
                } catch (_: Exception) {}
            }
        }

        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        else
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator

        val pattern = longArrayOf(0, 500, 300, 500, 300, 500, 300, 500)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            else
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
        } catch (_: Exception) {}
    }

    private fun stopAlarm() {
        try { player?.stop(); player?.release() } catch (_: Exception) {}
        player = null
        try { vibrator?.cancel() } catch (_: Exception) {}
        vibrator = null
        try {
            (getSystemService(Context.AUDIO_SERVICE) as AudioManager)
                .setStreamVolume(AudioManager.STREAM_ALARM, previousVolume, 0)
        } catch (_: Exception) {}
    }

    override fun onPause() { super.onPause(); stopAlarm() }
    override fun onDestroy() {
        super.onDestroy()
        stopAlarm()
        try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Exception) {}
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { finish() }
}