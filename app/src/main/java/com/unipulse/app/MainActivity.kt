package com.unipulse.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

private val Navy = Color(0xFF0B1220)
private val Panel = Color(0xFF151F31)
private val WarnPanel = Color(0xFF3A2228)
private val Cyan = Color(0xFF35D0C3)
private val Muted = Color(0xFF9AA9BC)
private val Danger = Color(0xFFFF8A8A)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
        }
        // Re-register every lecture's alarms on launch, which repairs a force-stop or a missed reschedule.
        loadLectures(this).forEach { scheduleLecture(this, it) }
        setContent { MaduApp() }
    }
}

@Composable
fun MaduApp() {
    val context = LocalContext.current
    var lectures by remember { mutableStateOf(loadLectures(context)) }
    var showDialog by remember { mutableStateOf(false) }
    // Non-null while the dialog edits an existing lecture; null while it adds a new one.
    var editing by remember { mutableStateOf<Lecture?>(null) }
    var selectedSound by remember { mutableStateOf<Uri?>(null) }

    // Re-check permissions every time the screen resumes, e.g. after returning from Settings.
    var resumeCount by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeCount++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val notificationsOff = remember(resumeCount) { !NotificationManagerCompat.from(context).areNotificationsEnabled() }
    val exactAlarmsOff = remember(resumeCount) { !canUseExactAlarms(context) }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: SecurityException) {
                // Some providers refuse persistable grants; the sound may stop working after a restart.
            }
            selectedSound = uri
        }
    }

    val sorted = lectures.sortedWith(compareBy<Lecture> { it.day }.thenBy { it.hour }.thenBy { it.minute })
    val next = nextLecture(lectures)

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Cyan, background = Navy, surface = Panel,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Scaffold(
            containerColor = Navy,
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        editing = null
                        selectedSound = null
                        showDialog = true
                    },
                    containerColor = Cyan,
                    contentColor = Navy
                ) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = "إضافة محاضرة")
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(20.dp)) {
                Text("مادو · Madu", color = Cyan, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("نبض محاضراتك", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                Text("جدولك الجامعي، وتنبيهاتك في مكان واحد", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(22.dp))

                if (notificationsOff || exactAlarmsOff) {
                    PermissionWarning(notificationsOff = notificationsOff)
                    Spacer(Modifier.height(14.dp))
                }

                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(R.drawable.ic_notifications), null, tint = Cyan)
                            Spacer(Modifier.width(8.dp))
                            Text("المحاضرة القادمة", color = Muted)
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(next?.title ?: "أضف أول محاضرة لك", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        Text(next?.let { lectureSummary(it) } ?: "اضغط + لإضافة محاضرات الأسبوع", color = Muted)
                    }
                }
                Spacer(Modifier.height(22.dp))
                Text("جدول المحاضرات", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                if (lectures.isEmpty()) {
                    Text("لا توجد محاضرات بعد. أضف محاضراتك الخمس وخصص صوتاً لكل واحدة.", color = Muted)
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 80.dp)
                    ) {
                        items(sorted) { item ->
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            editing = item
                                            selectedSound = item.soundUri.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                                            showDialog = true
                                        }
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(item.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                        Text(lectureSummary(item), color = Muted, fontSize = 12.sp)
                                    }
                                    Icon(
                                        painterResource(R.drawable.ic_music_note),
                                        null,
                                        tint = if (item.soundUri.isNotBlank()) Cyan else Muted
                                    )
                                    TextButton(onClick = {
                                        lectures = lectures.filterNot { it.id == item.id }
                                        saveLectures(context, lectures)
                                        cancelAlarm(context, item.id)
                                    }) { Text("حذف", color = Danger) }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "اضغط أي محاضرة لتعديلها. التنبيه: قبل المحاضرة بـ 30 دقيقة و10 دقائق وعند بدايتها.",
                    color = Muted,
                    fontSize = 11.sp
                )
            }
        }

        if (showDialog) {
            AddLectureDialog(
                initial = editing,
                onDismiss = {
                    showDialog = false
                    editing = null
                    selectedSound = null
                },
                onPickSound = { audioPicker.launch(arrayOf("audio/*")) },
                soundName = selectedSound?.lastPathSegment ?: "لم يتم اختيار صوت",
                onSave = { title, day, hour, minute, room ->
                    val current = editing
                    val soundUri = selectedSound?.toString().orEmpty()
                    val saved = if (current == null) {
                        Lecture(
                            id = (lectures.maxOfOrNull { it.id } ?: 0) + 1,
                            title = title,
                            day = day,
                            hour = hour,
                            minute = minute,
                            room = room,
                            soundUri = soundUri
                        )
                    } else {
                        current.copy(
                            title = title,
                            day = day,
                            hour = hour,
                            minute = minute,
                            room = room,
                            soundUri = soundUri
                        )
                    }
                    lectures = if (current == null) {
                        lectures + saved
                    } else {
                        lectures.map { if (it.id == saved.id) saved else it }
                    }
                    saveLectures(context, lectures)
                    // Drop the old alarms first, so a changed time or day does not leave a stale reminder behind.
                    if (current != null) cancelAlarm(context, current.id)
                    scheduleLecture(context, saved)
                    selectedSound = null
                    editing = null
                    showDialog = false
                }
            )
        }
    }
}

@Composable
private fun PermissionWarning(notificationsOff: Boolean) {
    val context = LocalContext.current
    Card(colors = CardDefaults.cardColors(containerColor = WarnPanel), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_warning), null, tint = Danger)
                Spacer(Modifier.width(8.dp))
                Text("التنبيهات غير مكتملة", color = Danger, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                if (notificationsOff) "الإشعارات معطّلة، ولن تظهر التنبيهات. فعّلها من إعدادات التطبيق."
                else "فعّل صلاحية «Alarms & reminders» ليصل التنبيه في وقته بالضبط.",
                color = Muted,
                fontSize = 12.sp
            )
            TextButton(onClick = {
                val intent = if (notificationsOff) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                } else {
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                }
                context.startActivity(intent)
            }) { Text("فتح الإعدادات", color = Cyan) }
        }
    }
}

/** Adds a lecture when [initial] is null, otherwise edits it; the fields start filled with its values. */
@Composable
private fun AddLectureDialog(
    initial: Lecture?,
    onDismiss: () -> Unit, onPickSound: () -> Unit, soundName: String,
    onSave: (String, Int, Int, Int, String) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var day by remember { mutableIntStateOf(initial?.day ?: 1) }
    var hour by remember { mutableStateOf(initial?.let { "%02d".format(it.hour) } ?: "09") }
    var minute by remember { mutableStateOf(initial?.let { "%02d".format(it.minute) } ?: "00") }
    var room by remember { mutableStateOf(initial?.room.orEmpty()) }
    val hourValue = hour.toIntOrNull()
    val minuteValue = minute.toIntOrNull()
    val hourError = hourValue == null || hourValue !in 0..23
    val minuteError = minuteValue == null || minuteValue !in 0..59

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "إضافة محاضرة" else "تعديل المحاضرة") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("اسم المادة") }, singleLine = true)
                Text("اليوم")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    (1..7).forEach { d ->
                        FilterChip(selected = day == d, onClick = { day = d }, label = { Text(dayName(d)) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hour,
                        onValueChange = { hour = it.filter(Char::isDigit).take(2) },
                        label = { Text("الساعة") },
                        isError = hourError,
                        supportingText = { if (hourError) Text("من 0 إلى 23") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minute,
                        onValueChange = { minute = it.filter(Char::isDigit).take(2) },
                        label = { Text("الدقيقة") },
                        isError = minuteError,
                        supportingText = { if (minuteError) Text("من 0 إلى 59") },
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(room, { room = it }, label = { Text("القاعة / المكان") }, singleLine = true)
                OutlinedButton(onClick = onPickSound, modifier = Modifier.fillMaxWidth()) {
                    Icon(painterResource(R.drawable.ic_music_note), null)
                    Spacer(Modifier.width(6.dp))
                    Text("اختيار أغنية أو نغمة")
                }
                Text(soundName, color = Muted, fontSize = 11.sp)
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank() && !hourError && !minuteError,
                onClick = {
                    // Enabled only when hour and minute parse, so toInt() cannot fail here.
                    onSave(title.trim(), day, hour.toInt(), minute.toInt(), room.trim())
                }
            ) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

private fun lectureSummary(l: Lecture): String =
    "${dayName(l.day)} • ${"%02d:%02d".format(l.hour, l.minute)} • ${l.room}"
