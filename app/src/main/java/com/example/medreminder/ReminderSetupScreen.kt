package com.example.medreminder

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.medreminder.data.Medication
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderSetupScreen(
    selectedMedications: List<Medication>,
    onSave: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    // Храним дозировки и время для каждого лекарства (по id)
    val dosages = remember { mutableStateMapOf<Long, String>() }
    val times = remember { mutableStateMapOf<Long, String>() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1A2340))
            .systemBarsPadding()
            .padding(16.dp)
    ) {
        Text("Настройка напоминаний", style = MaterialTheme.typography.headlineSmall, color = Color.White)
        Spacer(Modifier.height(16.dp))

        LazyColumn(modifier = Modifier.weight(1f)) {
            items(selectedMedications) { med ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF2C3A5A))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(med.tradeName, style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Spacer(Modifier.height(8.dp))

                        // Поле дозировки
                        OutlinedTextField(
                            value = dosages[med.id] ?: "",
                            onValueChange = { dosages[med.id] = it },
                            label = { Text("Дозировка (например, 1 таблетка)") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color.White
                            )
                        )
                        Spacer(Modifier.height(8.dp))

                        // Кнопка выбора времени
                        Button(
                            onClick = {
                                val calendar = Calendar.getInstance()
                                TimePickerDialog(
                                    context,
                                    { _, hour, minute ->
                                        times[med.id] = String.format("%02d:%02d", hour, minute)
                                    },
                                    calendar.get(Calendar.HOUR_OF_DAY),
                                    calendar.get(Calendar.MINUTE),
                                    true
                                ).show()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2196F3))
                        ) {
                            Text(times[med.id]?.let { "Время: $it" } ?: "Выбрать время", color = Color.White)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            OutlinedButton(onClick = onBack) {
                Text("Назад", color = Color.White)
            }
            Button(
                onClick = { onSave() },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
            ) {
                Text("Сохранить", color = Color.White)
            }
        }
    }
}