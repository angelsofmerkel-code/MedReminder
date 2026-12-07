package com.example.medreminder

import android.Manifest
import android.app.AlarmManager
import android.app.DatePickerDialog
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.example.medreminder.data.AppDatabase
import com.example.medreminder.data.Medication
import com.example.medreminder.data.Reminder
import com.example.medreminder.repository.MedicationRepository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class MainActivity : ComponentActivity() {
    private lateinit var repository: MedicationRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        NotificationHelper.createChannel(this)
        repository = MedicationRepository(applicationContext)
        HolidayScheduler.scheduleNextGreeting(this)
        setContent {
            MaterialTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.bg_main),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    MainScreen(repository)
                }
            }
        }
    }

    // Автозапрос разрешений при запуске удалён (onResume, requestAllPermissions,
    // checkAndRequestRemainingPermissions, permissionsLauncher).
    // Проверка разрешений и кнопка «Исправить» остались в MainScreen.
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(repository: MedicationRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { AppDatabase.getDatabase(context) }
    val reminderDao = db.reminderDao()

    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Medication>>(emptyList()) }
    var savedReminders by remember { mutableStateOf<List<Reminder>>(emptyList()) }
    var editingReminder by remember { mutableStateOf<Reminder?>(null) }
    var pendingMedication by remember { mutableStateOf<Medication?>(null) }
    var infoMedication by remember { mutableStateOf<Medication?>(null) }
    var reminderToDelete by remember { mutableStateOf<Reminder?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isUpdating by remember { mutableStateOf(false) }
    var lastUpdate by remember { mutableStateOf<String?>(null) }
    var medCount by remember { mutableStateOf(0) }
    var showPermissionDialog by remember { mutableStateOf(false) }

    val holiday = remember { HolidayManager.currentHoliday() }
    var permTick by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) permTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    @Suppress("UNUSED_VARIABLE") val permTickRead = permTick

    // ===== ПРОВЕРКА РАЗРЕШЕНИЙ (без автозапроса) =====
    val notificationsGranted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    val exactAlarmsGranted = Build.VERSION.SDK_INT < 31 ||
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

    val fullScreenGranted = Build.VERSION.SDK_INT < 34 ||
            (context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() ?: true)

    val allGranted = notificationsGranted && exactAlarmsGranted && fullScreenGranted
    // =================================================

    suspend fun refresh() {
        savedReminders = reminderDao.getAll()
        lastUpdate = repository.getLastUpdateDate()
        medCount = repository.getCount()
    }

    LaunchedEffect(Unit) {
        if (repository.getCount() == 0) repository.loadDataFromLocalFile()
        if (repository.needsRefresh()) { isUpdating = true; repository.updateDataFromNetwork(); isUpdating = false }
        refresh()
        isLoading = false
    }

    LaunchedEffect(query) { results = if (query.length > 1) repository.search(query) else emptyList() }

    // Обновляем список и статусы при возврате на экран (после «Принял») и раз в полминуты,
    // чтобы карточка сама стала «не принято», когда время приёма пройдёт
    LaunchedEffect(permTick) { refresh() }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(30_000L)
            permTick++
        }
    }

    if (showPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDialog = false },
            title = { Text("Нужны разрешения") },
            text = {
                Column {
                    if (!notificationsGranted) Text("• Уведомления — выключены")
                    if (!exactAlarmsGranted) Text("• Точные будильники — выключены")
                    if (!fullScreenGranted) Text("• Полноэкранные уведомления — выключены")
                    Spacer(Modifier.height(8.dp))
                    Text("Без этого напоминания не сработают.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showPermissionDialog = false
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }) { Text("Открыть настройки") }
            },
            dismissButton = { TextButton(onClick = { showPermissionDialog = false }) { Text("Позже") } }
        )
    }

    Column(modifier = Modifier.fillMaxSize().systemBarsPadding().padding(16.dp)) {
        Text("Мои напоминания", style = MaterialTheme.typography.headlineSmall, color = Color.White)

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (allGranted) "✅ Все разрешения получены" else "❌ Не все разрешения получены",
                color = if (allGranted) Color(0xFF69F0AE) else Color(0xFFFF5252),
                fontSize = 12.sp
            )
            if (!allGranted) {
                TextButton(
                    onClick = { showPermissionDialog = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = Color.White)
                ) { Text("Исправить", fontSize = 12.sp) }
            }
        }

        if (holiday != null) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                colors = CardDefaults.cardColors(containerColor = Color(holiday.color).copy(alpha = 0.85f))
            ) {
                Text(holiday.phrase, color = Color.White, fontSize = 14.sp,
                    fontWeight = FontWeight.Medium, modifier = Modifier.padding(12.dp))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (lastUpdate != null) "📊 База: $medCount препаратов, обновлена $lastUpdate"
                else "📊 База: $medCount препаратов",
                color = Color.LightGray, fontSize = 12.sp
            )
            if (isUpdating) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        }

        Spacer(Modifier.height(4.dp))

        OutlinedTextField(
            value = query, onValueChange = { query = it },
            label = { Text("Найти лекарство") },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                focusedBorderColor = Color.White, unfocusedBorderColor = Color.Gray,
                focusedLabelColor = Color.White, unfocusedLabelColor = Color.LightGray
            )
        )

        Spacer(Modifier.height(8.dp))

        if (isLoading) CircularProgressIndicator(color = Color.White)

        LazyColumn(modifier = Modifier.weight(1f)) {
            if (results.isNotEmpty()) {
                item { Text("Результаты поиска:", color = Color.LightGray,
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp)) }
                items(results) { med ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { infoMedication = med },
                        colors = CardDefaults.cardColors(containerColor = Color(0xCC1A2340))
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(med.tradeName, style = MaterialTheme.typography.titleMedium, color = Color.White)
                                if (!med.indications.isNullOrBlank()) {
                                    Text(med.indications.take(100) + if (med.indications.length > 100) "..." else "",
                                        color = Color(0xFF90CAF9), style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                }
                            }
                            Icon(Icons.Default.Info, contentDescription = "Инфо", tint = Color.White)
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }

            if (savedReminders.isNotEmpty()) {
                item { Text("Активные напоминания:", color = Color.LightGray,
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp)) }
                items(savedReminders) { rem ->
                    val status = ReminderStatus.of(rem)
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { editingReminder = rem },
                        colors = CardDefaults.cardColors(
                            containerColor = when (status) {
                                DoseStatus.TAKEN -> Color(0xFF2E7D32)
                                DoseStatus.MISSED -> Color(0xFFE65100)
                                DoseStatus.UPCOMING -> Color(0xFF4CAF50)
                            }
                        )
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rem.medicationName, style = MaterialTheme.typography.titleMedium, color = Color.White)
                                Text("Дозировка: ${rem.dosage}", color = Color.White, style = MaterialTheme.typography.bodySmall)
                                val dateStr = if (rem.targetDate > 0)
                                    SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(rem.targetDate) + " " else ""
                                Text("Время: ${dateStr}%02d:%02d".format(rem.hour, rem.minute),
                                    color = Color.White, style = MaterialTheme.typography.bodySmall)
                                if (rem.targetDate == 0L && rem.daysMask != Weekdays.ALL) {
                                    Text("📅 ${Weekdays.label(rem.daysMask)}",
                                        color = Color.White, style = MaterialTheme.typography.bodySmall)
                                }

                                val oneTime = rem.targetDate > 0L
                                when (status) {
                                    DoseStatus.TAKEN -> Text(
                                        if (oneTime) "✅ Принято" else "✅ Сегодня принято",
                                        color = Color(0xFFC8E6C9), style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                                    DoseStatus.MISSED -> Text(
                                        if (oneTime) "⚠️ Пропущено" else "⚠️ Сегодня не принято",
                                        color = Color(0xFFFFE0B2), style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                                    DoseStatus.UPCOMING -> {}
                                }
                            }
                            IconButton(onClick = { reminderToDelete = rem }) {
                                Icon(Icons.Default.Close, contentDescription = "Удалить", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }

    val showDialog = pendingMedication != null || editingReminder != null
    if (showDialog) {
        val initialName = editingReminder?.medicationName ?: pendingMedication?.tradeName ?: ""
        val initialDosage = editingReminder?.dosage ?: ""
        val initialHour = editingReminder?.hour ?: 12
        val initialMinute = editingReminder?.minute ?: 0
        val initialTargetDate = editingReminder?.targetDate ?: 0L
        val initialDaysMask = editingReminder?.daysMask ?: Weekdays.ALL
        val existingId = editingReminder?.id ?: 0L

        EditReminderDialog(
            initialName = initialName, initialDosage = initialDosage,
            initialHour = initialHour, initialMinute = initialMinute,
            initialTargetDate = initialTargetDate, initialDaysMask = initialDaysMask,
            onDismiss = { pendingMedication = null; editingReminder = null },
            onSave = { name, dosage, hour, minute, targetDate, daysMask ->
                scope.launch {
                    val finalRem = if (existingId == 0L) {
                        val rem = Reminder(0L, name, dosage, hour, minute, targetDate,
                            createdAt = System.currentTimeMillis(), daysMask = daysMask)
                        rem.copy(id = reminderDao.insert(rem))
                    } else {
                        val old = reminderDao.getById(existingId)
                        // Если поменялось время или дата, считаем напоминание «новым»,
                        // чтобы сегодняшнее время, уже прошедшее, не считалось пропуском
                        val timeChanged = old == null || old.hour != hour ||
                                old.minute != minute || old.targetDate != targetDate ||
                                old.daysMask != daysMask
                        val rem = Reminder(existingId, name, dosage, hour, minute, targetDate,
                            lastTakenTimestamp = old?.lastTakenTimestamp ?: 0L,
                            createdAt = if (timeChanged) System.currentTimeMillis() else old!!.createdAt,
                            daysMask = daysMask)
                        reminderDao.update(rem)
                        rem
                    }
                    AlarmScheduler.schedule(context, finalRem)
                    saveDosageToHistory(context, dosage)
                    refresh()
                }
                pendingMedication = null; editingReminder = null; query = ""
            }
        )
    }

    infoMedication?.let { med ->
        MedicationInfoDialog(med,
            onDismiss = { infoMedication = null },
            onAddReminder = { pendingMedication = med; infoMedication = null })
    }

    reminderToDelete?.let { rem ->
        AlertDialog(
            onDismissRequest = { reminderToDelete = null },
            title = { Text("Удалить напоминание?") },
            text = { Text("«${rem.medicationName}» будет удалено.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        AlarmScheduler.cancel(context, rem.id)
                        reminderDao.delete(rem)
                        refresh()
                    }
                    reminderToDelete = null
                }) { Text("Удалить", color = Color(0xFFFF5252)) }
            },
            dismissButton = { TextButton(onClick = { reminderToDelete = null }) { Text("Отмена") } }
        )
    }
}

@Composable
fun MedicationInfoDialog(medication: Medication, onDismiss: () -> Unit, onAddReminder: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(medication.tradeName, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.Black) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (!medication.indications.isNullOrBlank()) {
                    Text("Показания:", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.Black)
                    Text(medication.indications, modifier = Modifier.padding(bottom = 10.dp), color = Color.Black)
                } else {
                    Text("Информация отсутствует.", color = Color.Gray, fontSize = 13.sp)
                }
                Text("⚠️ Справочная информация, не назначение.",
                    color = Color(0xFFFFA726), fontSize = 11.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(onClick = onAddReminder) { Text("Добавить напоминание") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditReminderDialog(
    initialName: String, initialDosage: String, initialHour: Int, initialMinute: Int,
    initialTargetDate: Long, initialDaysMask: Int = Weekdays.ALL, onDismiss: () -> Unit,
    onSave: (String, String, Int, Int, Long, Int) -> Unit
) {
    val context = LocalContext.current
    var dosage by remember { mutableStateOf(initialDosage) }
    var hourText by remember { mutableStateOf(String.format("%02d", initialHour)) }
    var minuteText by remember { mutableStateOf(String.format("%02d", initialMinute)) }
    var isEveryDayState by remember { mutableStateOf(initialTargetDate == 0L) }
    var daysMask by remember { mutableStateOf(if (initialDaysMask == 0) Weekdays.ALL else initialDaysMask) }

    // Храним ТОЛЬКО дату (полночь). Время берётся из полей «Часы» и «Минуты» ниже.
    var selectedDate by remember {
        mutableStateOf(
            Calendar.getInstance().apply {
                if (initialTargetDate > 0L) timeInMillis = initialTargetDate
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        )
    }

    var showDatePicker by remember { mutableStateOf(false) }
    val dosageHistory = remember { getDosageHistory(context) }
    var expanded by remember { mutableStateOf(false) }
    val dateFormat = remember { SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()) }

    // Время для превью рядом с датой — всегда из полей ввода
    val previewHour = hourText.toIntOrNull()?.coerceIn(0, 23) ?: 0
    val previewMinute = minuteText.toIntOrNull()?.coerceIn(0, 59) ?: 0

    if (showDatePicker) {
        // Показываем системный диалог один раз на каждое открытие, а не при каждой перекомпозиции
        LaunchedEffect(Unit) {
            val cal = Calendar.getInstance().apply { timeInMillis = selectedDate }
            DatePickerDialog(context, { _, year, month, dayOfMonth ->
                val newCal = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, dayOfMonth)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                selectedDate = newCal.timeInMillis
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).apply {
                setOnDismissListener { showDatePicker = false }
            }.show()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(initialName, color = Color.Black, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                    OutlinedTextField(
                        value = dosage, onValueChange = { dosage = it },
                        label = { Text("Дозировка") },
                        modifier = Modifier.fillMaxWidth().menuAnchor(),
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.Black, unfocusedTextColor = Color.Black,
                            focusedBorderColor = Color(0xFF4CAF50), unfocusedBorderColor = Color.Gray,
                            focusedLabelColor = Color.Gray, unfocusedLabelColor = Color.Gray
                        )
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        dosageHistory.forEach { item ->
                            DropdownMenuItem(text = { Text(item, color = Color.Black) },
                                onClick = { dosage = item; expanded = false })
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Каждый день", color = Color.Black, modifier = Modifier.weight(1f))
                    Switch(checked = isEveryDayState, onCheckedChange = { isEveryDayState = it })
                }

                Spacer(Modifier.height(8.dp))

                if (isEveryDayState) {
                    Text("Дни недели", color = Color.Gray, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Weekdays.SHORT.forEachIndexed { i, name ->
                            val on = (daysMask and (1 shl i)) != 0
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (on) Color(0xFF4CAF50) else Color(0xFFE0E0E0))
                                    .clickable {
                                        val next = daysMask xor (1 shl i)
                                        // Хотя бы один день должен остаться выбранным
                                        if (next != 0) daysMask = next
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(name, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                    color = if (on) Color.White else Color.Black)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(Weekdays.label(daysMask), color = Color.Gray, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                }

                if (!isEveryDayState) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = "${dateFormat.format(selectedDate)} %02d:%02d".format(previewHour, previewMinute),
                            onValueChange = { }, readOnly = true,
                            label = { Text("Дата приёма (время — ниже)") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.Black, unfocusedTextColor = Color.Black,
                                focusedBorderColor = Color(0xFF4CAF50), unfocusedBorderColor = Color.Gray,
                                focusedLabelColor = Color.Gray, unfocusedLabelColor = Color.Gray
                            )
                        )
                        // Прозрачный слой поверх поля: само поле «съедает» нажатия,
                        // поэтому раньше календарь открывался только по тонкой рамке
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable(
                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                    indication = null
                                ) { showDatePicker = true }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = hourText,
                        onValueChange = {
                            val f = it.filter { c -> c.isDigit() }.take(2)
                            hourText = f
                            val h = f.toIntOrNull(); if (h != null && h > 23) hourText = "23"
                        },
                        label = { Text("Часы (0-23)") }, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.Black, unfocusedTextColor = Color.Black,
                            focusedLabelColor = Color.Gray, unfocusedLabelColor = Color.Gray
                        )
                    )
                    Spacer(Modifier.width(8.dp)); Text(":", color = Color.Black, fontSize = 20.sp); Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        value = minuteText,
                        onValueChange = {
                            val f = it.filter { c -> c.isDigit() }.take(2)
                            minuteText = f
                            val m = f.toIntOrNull(); if (m != null && m > 59) minuteText = "59"
                        },
                        label = { Text("Минуты (0-59)") }, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.Black, unfocusedTextColor = Color.Black,
                            focusedLabelColor = Color.Gray, unfocusedLabelColor = Color.Gray
                        )
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val h = hourText.toIntOrNull()?.coerceIn(0, 23) ?: 12
                val m = minuteText.toIntOrNull()?.coerceIn(0, 59) ?: 0
                onSave(initialName, dosage, h, m, if (isEveryDayState) 0L else selectedDate,
                    if (isEveryDayState) daysMask else Weekdays.ALL)
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

private fun getDosageHistory(context: Context): List<String> {
    val prefs = context.getSharedPreferences("dosage_history", Context.MODE_PRIVATE)
    return prefs.getStringSet("history", emptySet())?.toList()?.sorted() ?: emptyList()
}

private fun saveDosageToHistory(context: Context, dosage: String) {
    if (dosage.isBlank()) return
    val prefs = context.getSharedPreferences("dosage_history", Context.MODE_PRIVATE)
    val history = prefs.getStringSet("history", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
    history.remove(dosage); history.add(dosage)
    prefs.edit().putStringSet("history", history).apply()
}