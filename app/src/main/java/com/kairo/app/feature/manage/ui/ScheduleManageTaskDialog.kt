package com.kairo.app.feature.manage.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.kairo.app.feature.manage.model.ManageTaskSection
import com.kairo.app.ui.theme.KairoOutlineVariant
import com.kairo.app.ui.theme.KairoPrimary
import com.kairo.app.ui.theme.KairoSurfaceContainer
import com.kairo.app.ui.theme.KairoSurfaceContainerLow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class AndroidScheduleResult(
    val section: ManageTaskSection,
    val dueDate: String,
    val dueDateMillis: Long,
    val dueTime: String?
)

private data class TimePreset(val label: String, val time24: String, val display: String)

private val TIME_PRESETS = listOf(
    TimePreset("Morning", "09:00", "9:00 AM"),
    TimePreset("Afternoon", "14:00", "2:00 PM"),
    TimePreset("Evening", "18:00", "6:00 PM"),
    TimePreset("Night", "21:00", "9:00 PM")
)

fun buildAndroidSectionScheduleKeepTime(
    section: ManageTaskSection,
    dueTime: String?
): AndroidScheduleResult {
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return when (section) {
        ManageTaskSection.TODAY -> AndroidScheduleResult(
            section = ManageTaskSection.TODAY,
            dueDate = "Today",
            dueDateMillis = cal.timeInMillis,
            dueTime = dueTime
        )
        ManageTaskSection.TOMORROW -> {
            cal.add(Calendar.DAY_OF_YEAR, 1)
            AndroidScheduleResult(
                section = ManageTaskSection.TOMORROW,
                dueDate = "Tomorrow",
                dueDateMillis = cal.timeInMillis,
                dueTime = dueTime
            )
        }
        ManageTaskSection.UPCOMING -> {
            cal.add(Calendar.DAY_OF_YEAR, 2)
            val label = SimpleDateFormat("MMM d", Locale.getDefault()).format(cal.time)
            AndroidScheduleResult(
                section = ManageTaskSection.UPCOMING,
                dueDate = label,
                dueDateMillis = cal.timeInMillis,
                dueTime = dueTime
            )
        }
    }
}

fun formatDueTimeDisplay(dueTime: String?): String? {
    if (dueTime.isNullOrBlank()) return null
    val parts = dueTime.split(":")
    if (parts.size != 2) return dueTime
    val h = parts[0].toIntOrNull() ?: return dueTime
    val m = parts[1].toIntOrNull() ?: return dueTime
    val suffix = if (h >= 12) "PM" else "AM"
    val h12 = if (h % 12 == 0) 12 else h % 12
    return "$h12:${m.toString().padStart(2, '0')} $suffix"
}

@Composable
fun ScheduleManageTaskDialog(
    taskTitle: String,
    initialSection: ManageTaskSection = ManageTaskSection.TODAY,
    initialDueDateMillis: Long? = null,
    initialTime: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (AndroidScheduleResult) -> Unit
) {
    val context = LocalContext.current
    var dateMode by remember(initialSection) { mutableStateOf(initialSection) }
    var customDateMillis by remember(initialDueDateMillis) {
        mutableLongStateOf(
            initialDueDateMillis ?: Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 2)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        )
    }
    var dueTime by remember(initialTime) { mutableStateOf(initialTime) }

    fun resolveResult(chosenTime: String?): AndroidScheduleResult {
        if (dateMode == ManageTaskSection.TODAY || dateMode == ManageTaskSection.TOMORROW) {
            return buildAndroidSectionScheduleKeepTime(dateMode, chosenTime)
        }
        val todayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val tomorrowStart = todayStart + 86_400_000L
        val dayAfterStart = tomorrowStart + 86_400_000L

        return when {
            customDateMillis < tomorrowStart -> buildAndroidSectionScheduleKeepTime(ManageTaskSection.TODAY, chosenTime)
            customDateMillis < dayAfterStart -> buildAndroidSectionScheduleKeepTime(ManageTaskSection.TOMORROW, chosenTime)
            else -> AndroidScheduleResult(
                section = ManageTaskSection.UPCOMING,
                dueDate = SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(customDateMillis)),
                dueDateMillis = customDateMillis,
                dueTime = chosenTime
            )
        }
    }

    fun openDatePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = customDateMillis }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                val chosen = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, day)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                customDateMillis = chosen.timeInMillis
                dateMode = ManageTaskSection.UPCOMING
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).apply {
            datePicker.minDate = System.currentTimeMillis() - 1000L
        }.show()
    }

    fun openTimePicker() {
        val cal = Calendar.getInstance()
        val initHour = dueTime?.split(":")?.getOrNull(0)?.toIntOrNull() ?: cal.get(Calendar.HOUR_OF_DAY)
        val initMin = dueTime?.split(":")?.getOrNull(1)?.toIntOrNull() ?: cal.get(Calendar.MINUTE)
        TimePickerDialog(
            context,
            { _, hour, minute ->
                dueTime = String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
            },
            initHour,
            initMin,
            false
        ).show()
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = KairoSurfaceContainer,
            border = BorderStroke(1.dp, KairoOutlineVariant.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = KairoPrimary.copy(alpha = 0.14f),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.CalendarToday, null, tint = KairoPrimary, modifier = Modifier.size(16.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Schedule Task", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text(taskTitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, "Close", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = KairoOutlineVariant.copy(alpha = 0.16f))
                Spacer(modifier = Modifier.height(12.dp))

                Text("DATE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        ManageTaskSection.TODAY to "Today",
                        ManageTaskSection.TOMORROW to "Tomorrow",
                        ManageTaskSection.UPCOMING to SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(customDateMillis))
                    ).forEach { (sec, label) ->
                        val selected = dateMode == sec
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) KairoPrimary.copy(alpha = 0.18f) else KairoSurfaceContainerLow,
                            border = BorderStroke(1.dp, if (selected) KairoPrimary else KairoOutlineVariant.copy(alpha = 0.22f)),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    if (sec == ManageTaskSection.UPCOMING) {
                                        openDatePicker()
                                    } else {
                                        dateMode = sec
                                    }
                                }
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (sec == ManageTaskSection.UPCOMING && dateMode != ManageTaskSection.UPCOMING) "Pick Date" else label,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) KairoPrimary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text("TIME (TAP PRESET OR PICK TIME)", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(6.dp))

                TIME_PRESETS.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        pair.forEach { preset ->
                            val selected = dueTime == preset.time24
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) KairoPrimary.copy(alpha = 0.2f) else KairoSurfaceContainerLow,
                                border = BorderStroke(1.dp, if (selected) KairoPrimary else KairoOutlineVariant.copy(alpha = 0.22f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        onConfirm(resolveResult(preset.time24))
                                        onDismiss()
                                    }
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                    Text(preset.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                    Text(preset.display, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        onClick = { openTimePicker() },
                        shape = RoundedCornerShape(10.dp),
                        color = KairoSurfaceContainerLow,
                        border = BorderStroke(1.dp, KairoOutlineVariant.copy(alpha = 0.28f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.Schedule, null, tint = KairoPrimary, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = formatDueTimeDisplay(dueTime) ?: "Custom Time",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = KairoPrimary
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            onConfirm(resolveResult(null))
                            onDismiss()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = KairoSurfaceContainerLow,
                        border = BorderStroke(1.dp, KairoOutlineVariant.copy(alpha = 0.22f))
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("No Time", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                        Text("Cancel", fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            onConfirm(resolveResult(dueTime))
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = KairoPrimary, contentColor = Color(0xFF1E1F26))
                    ) {
                        Icon(Icons.Default.Check, null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Task", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
