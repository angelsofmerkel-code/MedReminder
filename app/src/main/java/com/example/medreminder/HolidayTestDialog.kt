package com.example.medreminder

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.util.Calendar

@Composable
fun HolidayTestDialog(onDismiss: () -> Unit) {
    val currentYear = Calendar.getInstance().get(Calendar.YEAR)
    val allHolidays = remember { HolidayManager.getAllHolidaysForYear(currentYear) }
    val today = Calendar.getInstance()
    val todayStr = String.format("%02d.%02d.%d", today.get(Calendar.DAY_OF_MONTH), today.get(Calendar.MONTH) + 1, currentYear)

    var previewHoliday by remember { mutableStateOf<Holiday?>(null) }

    // Используем обычный Dialog вместо AlertDialog, чтобы LazyColumn точно скроллился
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp), // Ограничиваем высоту, чтобы появился скролл
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "🎄 Праздники $currentYear (нажми для теста)",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                Text("Сегодня: $todayStr", color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                val todayHoliday = HolidayManager.currentHoliday(today)
                if (todayHoliday != null) {
                    Text("🎉 ${todayHoliday.name}: ${todayHoliday.phrase}", color = Color(0xFF4CAF50), fontSize = 13.sp)
                } else {
                    Text("Сегодня нет праздника", color = Color.Gray, fontSize = 13.sp)
                }

                Spacer(Modifier.height(8.dp))
                Text("Нажми на праздник, чтобы увидеть анимацию:", color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))

                // LazyColumn теперь точно будет скроллиться внутри Surface с ограниченной высотой
                LazyColumn(modifier = Modifier.fillMaxWidth().height(400.dp)) {
                    items(allHolidays) { (date, holiday) ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable { previewHoliday = holiday },
                            colors = CardDefaults.cardColors(
                                containerColor = if (date.startsWith(todayStr)) Color(0xFFE8F5E9) else Color(0xFFF5F5F5)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("$date: ${holiday.name}", color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    Text(holiday.phrase, color = Color.DarkGray, fontSize = 12.sp)
                                }
                                Text("👁️", fontSize = 20.sp)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Закрыть", color = Color.White)
                }
            }
        }
    }

    // Диалог предпросмотра анимации (он уже работает отлично)
    previewHoliday?.let { holiday ->
        HolidayPreviewDialog(
            holiday = holiday,
            onDismiss = { previewHoliday = null }
        )
    }
}

@Composable
fun HolidayPreviewDialog(holiday: Holiday, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(500.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color.Black
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    painter = painterResource(R.drawable.bg_main),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )

                HolidayOverlay(holiday.overlay, holiday.color)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "🎉 ${holiday.name}",
                        color = Color.White,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                    Text(
                        text = holiday.phrase,
                        color = Color.White,
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 26.sp,
                        modifier = Modifier.padding(bottom = 32.dp)
                    )
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
                    ) {
                        Text("Закрыть предпросмотр", color = Color.White)
                    }
                }
            }
        }
    }
}