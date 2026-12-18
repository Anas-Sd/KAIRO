package com.kairo.app.feature.tasks.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import com.kairo.app.MainActivity
import com.kairo.app.data.model.Task
import com.kairo.app.data.repository.TaskRepository
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

internal object AlarmScheduler {

    private const val TAG = "AlarmScheduler"
    private val armedTriggerCache = ConcurrentHashMap<String, Long>()
    private val armedExactModeCache = ConcurrentHashMap<String, Boolean>()
    private val firedTriggerCache = ConcurrentHashMap<String, Long>()

    fun markAlarmTriggered(taskId: String, triggerMillis: Long? = null) {
        if (taskId.isBlank()) return
        armedTriggerCache.remove(taskId)
        armedExactModeCache.remove(taskId)
        firedTriggerCache[taskId] = triggerMillis ?: System.currentTimeMillis()
    }

    fun isAlarmScheduled(context: Context, taskId: String): Boolean {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_ALARM
            data = Uri.parse("kairo://task/$taskId")
        }
        return PendingIntent.getBroadcast(
            context,
            taskId.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) != null
    }

    fun resolveEffectiveTriggerMillis(task: Task, now: Long = System.currentTimeMillis()): Long? {
        if (task.isCompleted || task.id.startsWith("snapshot_")) return null

        val snooze = task.snoozeUntilMillis
        if (snooze != null && snooze > now - 60_000L) {
            return snooze
        }

        var triggerTime = calculateTriggerMillis(task.dueDate, task.dueTime, task.dueDateMillis)
        if ((triggerTime == null || triggerTime <= now - 60_000L) &&
            !task.repeatType.isNullOrBlank() &&
            !task.repeatType.equals("NONE", ignoreCase = true)
        ) {
            triggerTime = calculateNextFutureTriggerMillis(
                task.dueTime, task.repeatType, task.repeatDays, task.repeatDates, now
            )
        }
        return triggerTime
    }

    fun reconcileActiveAlarms(context: Context, tasks: List<Task>) {
        val now = System.currentTimeMillis()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val canUseExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager?.canScheduleExactAlarms() == true
        } else {
            true
        }
        var armedCount = 0
        for (task in tasks) {
            if (task.isCompleted || task.id.startsWith("snapshot_")) continue
            val triggerTime = resolveEffectiveTriggerMillis(task, now) ?: continue
            if (triggerTime <= now - 60_000L) continue
            // Never double-ring an occurrence that already fired in this minute window
            if (triggerTime <= now && firedTriggerCache[task.id] == triggerTime) continue

            val cachedTrigger = armedTriggerCache[task.id]
            val cachedExact = armedExactModeCache[task.id]
            if (cachedTrigger != triggerTime || cachedExact != canUseExact || !isAlarmScheduled(context, task.id)) {
                scheduleAlarm(context, task, triggerTime)
                armedCount++
            }
        }
        if (armedCount > 0) {
            Log.i(TAG, "Reconciled and armed $armedCount pending task alarm(s).")
        }
    }

    fun parseTimeHourMinute(dueTime: String?): Pair<Int, Int> {
        var targetHour = 9
        var targetMinute = 0

        if (!dueTime.isNullOrBlank()) {
            val cleanTime = dueTime.trim()
            val formats = listOf(
                SimpleDateFormat("hh:mm a", Locale.US),
                SimpleDateFormat("h:mm a", Locale.US),
                SimpleDateFormat("hh:mm a", Locale.getDefault()),
                SimpleDateFormat("h:mm a", Locale.getDefault()),
                SimpleDateFormat("HH:mm", Locale.US),
                SimpleDateFormat("H:mm", Locale.US),
                SimpleDateFormat("HH:mm", Locale.getDefault()),
                SimpleDateFormat("H:mm", Locale.getDefault())
            )
            var parsed = false
            for (fmt in formats) {
                try {
                    val timeDate = fmt.parse(cleanTime)
                    if (timeDate != null) {
                        val timeCal = Calendar.getInstance().apply { time = timeDate }
                        targetHour = timeCal.get(Calendar.HOUR_OF_DAY)
                        targetMinute = timeCal.get(Calendar.MINUTE)
                        parsed = true
                        break
                    }
                } catch (_: Exception) {}
            }
            if (!parsed) {
                val upper = cleanTime.uppercase(Locale.US)
                val isPM = upper.contains("PM")
                val isAM = upper.contains("AM")
                val digitsOnly = cleanTime.replace("[^0-9:]".toRegex(), "")
                val parts = digitsOnly.split(":")
                if (parts.size >= 2) {
                    var h = parts[0].toIntOrNull() ?: 9
                    val m = parts[1].toIntOrNull() ?: 0
                    if (isPM && h < 12) h += 12
                    else if (isAM && h == 12) h = 0
                    targetHour = h
                    targetMinute = m
                }
            }
        }
        return Pair(targetHour, targetMinute)
    }

    fun calculateTriggerMillis(dueDate: String, dueTime: String?, dueDateMillis: Long?): Long? {
        val calendar = Calendar.getInstance()

        // 1. Determine base date using DateUtils
        val baseMillis = dueDateMillis ?: com.kairo.app.ui.utils.DateUtils.parseDueDateMillis(dueDate)
        val dueCal = Calendar.getInstance().apply { timeInMillis = baseMillis }
        val targetYear = dueCal.get(Calendar.YEAR)
        val targetMonth = dueCal.get(Calendar.MONTH)
        val targetDay = dueCal.get(Calendar.DAY_OF_MONTH)

        // 2. Parse time (e.g. "09:41", "10:45 AM", "7:30 PM", "21:30")
        val (targetHour, targetMinute) = parseTimeHourMinute(dueTime)

        val targetCalendar = Calendar.getInstance().apply {
            set(Calendar.YEAR, targetYear)
            set(Calendar.MONTH, targetMonth)
            set(Calendar.DAY_OF_MONTH, targetDay)
            set(Calendar.HOUR_OF_DAY, targetHour)
            set(Calendar.MINUTE, targetMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        return targetCalendar.timeInMillis
    }

    /**
     * Determines whether a specific calendar day matches a task's recurrence definition.
     * Supports: EVERYDAY, DAILY, DAYS (specific weekdays), DATES (specific dates),
     * MONTHLY_DATES (dates repeated every month), BOTH (weekdays + specific dates),
     * and BOTH_MONTHLY (weekdays + monthly dates).
     */
    fun isCalendarDayMatchingRecurrence(
        cal: Calendar,
        repeatType: String?,
        repeatDays: String?,
        repeatDates: String?
    ): Boolean {
        if (repeatType.isNullOrBlank() || repeatType.equals("NONE", ignoreCase = true)) return false

        val type = repeatType.trim().uppercase(Locale.US)
        if (type == "EVERYDAY" || type == "DAILY") return true

        val hasDays = type.contains("DAYS") || type.contains("BOTH") || !repeatDays.isNullOrBlank()
        val hasDates = type.contains("DATES") || type.contains("BOTH") || !repeatDates.isNullOrBlank()

        var daysMatch = false
        if (hasDays && !repeatDays.isNullOrBlank()) {
            val dayMap = mapOf(
                "SUN" to Calendar.SUNDAY,
                "MON" to Calendar.MONDAY,
                "TUE" to Calendar.TUESDAY,
                "WED" to Calendar.WEDNESDAY,
                "THU" to Calendar.THURSDAY,
                "FRI" to Calendar.FRIDAY,
                "SAT" to Calendar.SATURDAY
            )
            val targetDays = repeatDays.split(",")
                .map { it.trim().uppercase(Locale.US) }
                .mapNotNull { dayMap[it] }
                .toSet()
            if (targetDays.contains(cal.get(Calendar.DAY_OF_WEEK))) {
                daysMatch = true
            }
        }

        var datesMatch = false
        if (hasDates && !repeatDates.isNullOrBlank()) {
            val rawDateList = repeatDates.split(",").map { it.trim() }.filter { it.isNotBlank() }
            val currentDayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
            val currentMonth = cal.get(Calendar.MONTH)
            val currentYear = cal.get(Calendar.YEAR)

            val formats = listOf(
                SimpleDateFormat("MMM d, yyyy", Locale.US),
                SimpleDateFormat("MMM d, yyyy", Locale.getDefault()),
                SimpleDateFormat("MMM dd, yyyy", Locale.US),
                SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()),
                SimpleDateFormat("MMM d", Locale.US),
                SimpleDateFormat("MMM d", Locale.getDefault()),
                SimpleDateFormat("MMM dd", Locale.US),
                SimpleDateFormat("MMM dd", Locale.getDefault()),
                SimpleDateFormat("yyyy-MM-dd", Locale.US),
                SimpleDateFormat("dd/MM/yyyy", Locale.US)
            )

            val targetCal = Calendar.getInstance()
            for (dateStr in rawDateList) {
                // If it's purely a day-of-month number (e.g. "5", "19", "24")
                if (dateStr.all { it.isDigit() }) {
                    val dayNum = dateStr.toIntOrNull()
                    if (dayNum != null && dayNum == currentDayOfMonth) {
                        datesMatch = true
                        break
                    }
                } else {
                    // Specific date with month (e.g. "Oct 24", "Nov 7", "2026-10-24")
                    for (fmt in formats) {
                        try {
                            val parsed = fmt.parse(dateStr)
                            if (parsed != null) {
                                targetCal.time = parsed
                                val hasYearInStr = dateStr.contains(Regex("\\b20\\d\\d\\b"))
                                val yearMatch = !hasYearInStr || targetCal.get(Calendar.YEAR) == currentYear
                                val sameMonth = targetCal.get(Calendar.MONTH) == currentMonth
                                val sameDay = targetCal.get(Calendar.DAY_OF_MONTH) == currentDayOfMonth
                                if (yearMatch && sameMonth && sameDay) {
                                    datesMatch = true
                                    break
                                }
                            }
                        } catch (_: Exception) {}
                    }
                    if (datesMatch) break
                }
            }
        }

        return when {
            hasDays && hasDates -> daysMatch || datesMatch
            hasDays -> daysMatch
            hasDates -> datesMatch
            else -> false
        }
    }

    /**
     * Calculates the next upcoming occurrence strictly in the future for a recurring task.
     * Searches day-by-day up to 366 days for the earliest valid occurrence day matching the pattern.
     */
    fun calculateNextFutureTriggerMillis(
        dueTime: String?,
        repeatType: String?,
        repeatDays: String?,
        repeatDates: String?,
        now: Long = System.currentTimeMillis()
    ): Long? {
        if (repeatType.isNullOrBlank() || repeatType.equals("NONE", ignoreCase = true)) return null

        val (targetHour, targetMinute) = parseTimeHourMinute(dueTime)

        val candidate = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, targetHour)
            set(Calendar.MINUTE, targetMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        // If today's scheduled time has already elapsed, start checking from tomorrow
        if (candidate.timeInMillis <= now) {
            candidate.add(Calendar.DAY_OF_YEAR, 1)
        }

        // Search day-by-day up to 366 days forward for the next valid occurrence
        for (i in 0..366) {
            if (isCalendarDayMatchingRecurrence(candidate, repeatType, repeatDays, repeatDates)) {
                return candidate.timeInMillis
            }
            candidate.add(Calendar.DAY_OF_YEAR, 1)
        }

        return null
    }

    fun scheduleAlarm(context: Context, task: Task, overrideTriggerMillis: Long? = null) {
        if (task.isCompleted || task.id.startsWith("snapshot_")) {
            cancelAlarm(context, task.id)
            return
        }

        val now = System.currentTimeMillis()
        var triggerTime = overrideTriggerMillis ?: resolveEffectiveTriggerMillis(task, now)
        if (triggerTime == null) {
            Log.w(TAG, "Cannot determine trigger time for task: ${task.title}")
            return
        }

        if (triggerTime <= now - 60_000L) {
            if (!task.repeatType.isNullOrBlank() && !task.repeatType.equals("NONE", ignoreCase = true)) {
                val nextFuture = calculateNextFutureTriggerMillis(task.dueTime, task.repeatType, task.repeatDays, task.repeatDates, now)
                if (nextFuture != null && nextFuture > now - 60_000L) {
                    triggerTime = nextFuture
                    Log.i(TAG, "Recurring task '${task.title}' past scheduled time; auto-arming next future occurrence at $triggerTime")
                } else {
                    Log.d(TAG, "Alarm time already passed for task: ${task.title}, skipping.")
                    return
                }
            } else {
                Log.d(TAG, "Alarm time already passed for task: ${task.title}, skipping.")
                return
            }
        }

        if (overrideTriggerMillis == null && triggerTime <= now && firedTriggerCache[task.id] == triggerTime) {
            Log.d(TAG, "Alarm for '${task.title}' at $triggerTime already fired in this minute; skipping duplicate ring.")
            return
        }
        if (triggerTime > now) {
            firedTriggerCache.remove(task.id)
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val canScheduleExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (!canScheduleExact) {
            Log.w(TAG, "Exact alarm permission not granted yet. Will attempt fallback exact alarm.")
        }

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_ALARM
            data = Uri.parse("kairo://task/${task.id}")
            putExtra(AlarmReceiver.EXTRA_TASK_ID, task.id)
            putExtra(AlarmReceiver.EXTRA_TASK_TITLE, task.title)
            putExtra(AlarmReceiver.EXTRA_TASK_NOTES, task.notes)
            putExtra(AlarmReceiver.EXTRA_TASK_PRIORITY, task.priority.name)
            putExtra(AlarmReceiver.EXTRA_TASK_DUE_DATE, task.dueDate)
            putExtra(AlarmReceiver.EXTRA_TASK_DUE_TIME, task.dueTime ?: "")
            putExtra(AlarmReceiver.EXTRA_TASK_LOCATION, task.location ?: "")
            putExtra(AlarmReceiver.EXTRA_TASK_ATTACHMENT, task.attachmentName ?: "")
            putExtra(AlarmReceiver.EXTRA_ALARM_URI, task.alarmToneUri)
            putExtra(AlarmReceiver.EXTRA_EXPECTED_TRIGGER_MILLIS, triggerTime)
        }

        val requestCode = task.id.hashCode()
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Intent opening MainActivity when user taps the status bar alarm icon (distinct requestCode from AlarmActivity FSI)
        val showIntent = Intent(context, MainActivity::class.java).apply {
            data = Uri.parse("kairo://task_show/${task.id}")
        }
        val showPendingIntent = PendingIntent.getActivity(
            context,
            ("show_${task.id}").hashCode(),
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (!canScheduleExact) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                Log.i(TAG, "Scheduled alarm with setAndAllowWhileIdle for '${task.title}' at $triggerTime")
            } else {
                val alarmClockInfo = AlarmManager.AlarmClockInfo(triggerTime, showPendingIntent)
                alarmManager.setAlarmClock(alarmClockInfo, pendingIntent)
                Log.i(TAG, "Successfully scheduled alarm clock for '${task.title}' at $triggerTime")
            }
            armedTriggerCache[task.id] = triggerTime
            armedExactModeCache[task.id] = canScheduleExact
            DirectBootAlarmStore.saveAlarm(context, task, triggerTime)
        } catch (e: SecurityException) {
            Log.w(TAG, "SecurityException on setAlarmClock, falling back to setAndAllowWhileIdle", e)
            try {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                armedTriggerCache[task.id] = triggerTime
                armedExactModeCache[task.id] = false
                DirectBootAlarmStore.saveAlarm(context, task, triggerTime)
            } catch (ex: Exception) {
                Log.e(TAG, "Failed fallback alarm scheduling", ex)
            }
        } catch (ex: Exception) {
            Log.e(TAG, "Failed to schedule alarm", ex)
        }
    }

    fun cancelAlarm(context: Context, taskId: String) {
        armedTriggerCache.remove(taskId)
        armedExactModeCache.remove(taskId)
        firedTriggerCache.remove(taskId)
        DirectBootAlarmStore.removeAlarm(context, taskId)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val requestCode = taskId.hashCode()

        // 1. Cancel exact matching PendingIntent (Standard format)
        val standardIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_ALARM
            data = Uri.parse("kairo://task/$taskId")
        }
        val standardPendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            standardIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(standardPendingIntent)
        standardPendingIntent.cancel()

        // 2. Cancel legacy / fallback format (where data was null)
        val legacyIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_ALARM
        }
        val legacyPendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            legacyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(legacyPendingIntent)
        legacyPendingIntent.cancel()

        // 3. Cancel if task had custom alarmToneUri as intent data (legacy format)
        runCatching {
            val task = TaskRepository.getTaskById(taskId)
            if (!task?.alarmToneUri.isNullOrBlank() && task?.alarmToneUri != "NONE") {
                val toneIntent = Intent(context, AlarmReceiver::class.java).apply {
                    action = AlarmReceiver.ACTION_TRIGGER_ALARM
                    data = Uri.parse(task.alarmToneUri)
                }
                val tonePendingIntent = PendingIntent.getBroadcast(
                    context,
                    requestCode,
                    toneIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.cancel(tonePendingIntent)
                tonePendingIntent.cancel()
            }
        }

        // 4. Cancel showPendingIntent (MainActivity status bar alarm icon)
        val showIntent = Intent(context, MainActivity::class.java).apply {
            data = Uri.parse("kairo://task_show/$taskId")
        }
        val showPendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(showPendingIntent)
        showPendingIntent.cancel()

        val legacyShowIntent = Intent(context, MainActivity::class.java)
        val legacyShowPendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            legacyShowIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(legacyShowPendingIntent)
        legacyShowPendingIntent.cancel()

        Log.d(TAG, "Cancelled all alarm intent variations for task id: $taskId")
    }
}
