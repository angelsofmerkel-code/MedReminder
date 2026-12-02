package com.example.medreminder

import androidx.compose.runtime.Composable

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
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
import com.example.medreminder.ui.theme.MedReminderTheme

class ReminderActivity : ComponentActivity() {
    private var reminderIds = mutableListOf<Long>()
    private var medicationsText = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Показываем поверх lock screen
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            keyguardManager.requestDismissKeyguard(this, null)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }

        // Получаем данные из intent
        reminderIds = intent.getLongArrayExtra("reminder_ids")?.toMutableList() ?: mutableListOf()
        medicationsText = intent.getStringExtra("medications") ?: "Лекарство"

        setContent {
            MedReminderTheme {
                ReminderScreen(
                    medicationsText = medicationsText,
                    onAccepted = {
                        // Отменяем все повторные уведомления
                        reminderIds.forEach { id ->
                            AlarmScheduler.cancel(this, id)
                        }
                        finish()
                    }
                )
            }
        }
    }

    override fun onBackPressed() {
        // Не даём закрыть кнопкой "Назад" — просто сворачиваем
        moveTaskToBack(true)
    }
}

@Composable
fun ReminderScreen(
    medicationsText: String,
    onAccepted: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Фон как у всего приложения
        Image(
            painter = painterResource(id = R.drawable.bg_main),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        // Контент по центру
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "⏰ Время принять лекарства!",
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 32.dp)
            )

            Text(
                text = medicationsText,
                color = Color.White,
                fontSize = 20.sp,
                textAlign = TextAlign.Center,
                lineHeight = 28.sp,
                modifier = Modifier.padding(bottom = 48.dp)
            )

            Button(
                onClick = onAccepted,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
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