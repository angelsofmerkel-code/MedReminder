package com.example.medreminder

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.example.medreminder.data.Medication
import com.example.medreminder.data.Reminder
import com.example.medreminder.repository.MedicationRepository
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var repository: MedicationRepository

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        NotificationHelper.createChannel(this)
        repository = MedicationRepository(applicationContext)

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            MaterialTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = com.example.medreminder.R.drawable.bg_main),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    MainScreen(repository)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(repository: MedicationRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { com.example.medreminder.data.AppDatabase.getDatabase(context) }
    val reminderDao = db.reminderDao()

    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Medication>>(emptyList()) }
    var savedReminders by remember { mutableStateOf<List<Reminder>>(emptyList()) }

    var editingReminder by remember { mutableStateOf<Reminder?>(null) }
    var pendingMedication by remember { mutableStateOf<Medication?>(null) }

    var isLoading by remember { mutableStateOf(true) }

    suspend fun refresh() {
        savedReminders = reminderDao.getAll()
    }

    LaunchedEffect(Unit) {
        if (repository.getCount() == 0) {
            repository.loadDataFromLocalFile()
        }
        refresh()
        isLoading = false
    }

    LaunchedEffect(query) {
        results = if (query.length > 1) repository.search(query) else emptyList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(16.dp)
    ) {
        Text("Мои напоминания", style = MaterialTheme.typography.headlineSmall, color = Color.White)
        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Найти лекарство") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color.White,
                unfocusedBorderColor = Color.Gray,
                focusedLabelColor = Color.White,
                unfocusedLabelColor = Color.LightGray
            )
        )
        Spacer(Modifier.height(8.dp))

        if (isLoading) {
            CircularProgressIndicator(color = Color.White)
        }

        LazyColumn(modifier = Modifier.weight(1f)) {
            if (results.isNotEmpty()) {
                item {
                    Text("Результаты поиска:", color = Color.LightGray,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 4.dp))
                }
                items(results) { med ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable {
                                pendingMedication = med
                                query = ""
                            },
                        colors = CardDefaults.cardColors(containerColor = Color(0xCC1A2340))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(med.tradeName, style = MaterialTheme.typography.titleMedium, color = Color.White)
                            med.inn?.let { Text("МНН: $it", color = Color.LightGray, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }

            if (savedReminders.isNotEmpty()) {
                item {
                    Text("Активные напоминания:", color = Color.LightGray,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 4.dp))
                }
                items(savedReminders) { rem ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable { editingReminder = rem },
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF4CAF50))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rem.medicationName, style = MaterialTheme.typography.titleMedium, color = Color.White)
                                Text("Дозировка: ${rem.dosage}", color = Color.White, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "Время: %02d:%02d".format(rem.hour, rem.minute),
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            IconButton(onClick = {
                                AlarmScheduler.cancel(context, rem.id)
                                scope.launch {
                                    reminderDao.delete(rem)
                                    refresh()
                                }
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "Удалить", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }

    // Диалог добавления/редактирования
    val showDialog = pendingMedication != null || editingReminder != null
    if (showDialog) {
        val initialName = editingReminder?.medicationName ?: pendingMedication?.tradeName ?: ""
        val initialDosage = editingReminder?.dosage ?: ""
        val initialHour = editingReminder?.hour ?: 12
        val initialMinute = editingReminder?.minute ?: 0
        val existingId = editingReminder?.id ?: 0L

        EditReminderDialog(
            initialName = initialName,
            initialDosage = initialDosage,
            initialHour = initialHour,
            initialMinute = initialMinute,
            onDismiss = {
                pendingMedication = null
                editingReminder = null
            },
            onSave = { name, dosage, hour, minute ->
                scope.launch {
                    val rem = Reminder(
                        id = existingId,
                        medicationName = name,
                        dosage = dosage,
                        hour = hour,
                        minute = minute
                    )
                    val savedId = reminderDao.insert(rem)
                    val finalRem = if (existingId == 0L) rem.copy(id = savedId) else rem
                    AlarmScheduler.schedule(context, finalRem)
                    refresh()
                }
                pendingMedication = null
                editingReminder = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditReminderDialog(
    initialName: String,
    initialDosage: String,
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onSave: (name: String, dosage: String, hour: Int, minute: Int) -> Unit
) {
    var dosage by remember { mutableStateOf(initialDosage) }
    var hourText by remember { mutableStateOf(initialHour.toString()) }
    var minuteText by remember { mutableStateOf(String.format("%02d", initialMinute)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(initialName) },
        text = {
            Column {
                OutlinedTextField(
                    value = dosage,
                    onValueChange = { dosage = it },
                    label = { Text("Дозировка (например, 1 таблетка)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = hourText,
                        onValueChange = {
                            if (it.length <= 2 && it.all { c -> c.isDigit() }) hourText = it
                        },
                        label = { Text("Часы") },
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(":", color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        value = minuteText,
                        onValueChange = {
                            if (it.length <= 2 && it.all { c -> c.isDigit() }) minuteText = it
                        },
                        label = { Text("Минуты") },
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val h = (hourText.toIntOrNull() ?: 12).coerceIn(0, 23)
                val m = (minuteText.toIntOrNull() ?: 0).coerceIn(0, 59)
                onSave(initialName, dosage, h, m)
            }) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}