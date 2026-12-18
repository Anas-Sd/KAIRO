package com.kairo.app.ui.utils

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateUtils {

    fun getTodayDisplayDate(): String {
        return SimpleDateFormat("MMM d", Locale.getDefault()).format(Date())
    }

    /**
     * Parses any natural or formatted date string into accurate epoch milliseconds.
     */
    fun parseDueDateMillis(dueDateStr: String?, fallback: Long = System.currentTimeMillis()): Long {
        val raw = dueDateStr?.trim().orEmpty()
        if (raw.isBlank()) return fallback

        // Strip any appended time portions, e.g. "Nov 24 at 19:56", "Nov 24 @ 7:00 PM"
        val clean = raw.split(" at ", ignoreCase = true).first()
            .split("@").first()
            .trim()

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        return when {
            clean.contains("Today", ignoreCase = true) -> cal.timeInMillis
            clean.contains("Tomorrow", ignoreCase = true) -> {
                cal.add(Calendar.DAY_OF_YEAR, 1)
                cal.timeInMillis
            }
            clean.contains("Yesterday", ignoreCase = true) -> {
                cal.add(Calendar.DAY_OF_YEAR, -1)
                cal.timeInMillis
            }
            clean.contains("day after tomorrow", ignoreCase = true) -> {
                cal.add(Calendar.DAY_OF_YEAR, 2)
                cal.timeInMillis
            }
            else -> {
                // Check if user specified a day of the week (e.g. "Monday", "Friday")
                val daysOfWeek = mapOf(
                    "sunday" to Calendar.SUNDAY,
                    "monday" to Calendar.MONDAY,
                    "tuesday" to Calendar.TUESDAY,
                    "wednesday" to Calendar.WEDNESDAY,
                    "thursday" to Calendar.THURSDAY,
                    "friday" to Calendar.FRIDAY,
                    "saturday" to Calendar.SATURDAY
                )
                val targetDay = daysOfWeek.entries.find { clean.contains(it.key, ignoreCase = true) }?.value
                if (targetDay != null) {
                    val currentDay = cal.get(Calendar.DAY_OF_WEEK)
                    var daysToAdd = targetDay - currentDay
                    if (daysToAdd <= 0) daysToAdd += 7
                    cal.add(Calendar.DAY_OF_YEAR, daysToAdd)
                    return cal.timeInMillis
                }

                val formats = arrayOf(
                    "MMM d", "MMM dd", "MMMM d", "yyyy-MM-dd", "dd/MM/yyyy", "dd-MM-yyyy",
                    "MMM dd, yyyy", "dd MMM yyyy", "EEE, MMM d", "d MMM", "d/M/yyyy"
                )
                for (fmt in formats) {
                    for (loc in listOf(Locale.US, Locale.getDefault())) {
                        try {
                            val parsed = SimpleDateFormat(fmt, loc).parse(clean)
                            if (parsed != null) {
                                val pCal = Calendar.getInstance().apply { time = parsed }
                                if (pCal.get(Calendar.YEAR) <= 1970) {
                                    pCal.set(Calendar.YEAR, Calendar.getInstance().get(Calendar.YEAR))
                                }
                                pCal.set(Calendar.HOUR_OF_DAY, 12)
                                pCal.set(Calendar.MINUTE, 0)
                                pCal.set(Calendar.SECOND, 0)
                                pCal.set(Calendar.MILLISECOND, 0)
                                return pCal.timeInMillis
                            }
                        } catch (_: Exception) {}
                    }
                }
                fallback
            }
        }
    }

    /**
     * Resolves and formats any date input into a clean date representation (e.g. "Oct 3").
     * Replaces relative day references like "Today", "Tomorrow", "Yesterday" with actual dates.
     */
    fun formatDisplayDate(dueDate: String?, dueDateMillis: Long? = null): String {
        if (dueDateMillis != null && dueDateMillis > 0) {
            return SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(dueDateMillis))
        }

        val raw = dueDate?.trim() ?: ""
        if (raw.isEmpty()) {
            return getTodayDisplayDate()
        }

        val millis = parseDueDateMillis(raw)
        return SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(millis))
    }

    /**
     * Calculates the next recurring due date and epoch millis for a task.
     * Supports "DAYS" (with repeatDays e.g. "MON,TUE,WED,THU,FRI,SAT,SUN" or "MON,WED"),
     * "EVERYDAY", "DAILY", "MONTHLY_DATES", and "BOTH_MONTHLY".
     */
    fun calculateNextRepeatDueDate(
        currentDueDateMillis: Long?,
        currentDueDateStr: String?,
        repeatType: String?,
        repeatDays: String?,
        repeatDates: String?,
        dueTime: String? = null
    ): Pair<String, Long>? {
        if (repeatType.isNullOrBlank() || repeatType.equals("NONE", ignoreCase = true)) {
            return null
        }

        val baseMillis = currentDueDateMillis ?: parseDueDateMillis(currentDueDateStr)
        val (targetHour, targetMinute) = com.kairo.app.feature.tasks.alarm.AlarmScheduler.parseTimeHourMinute(dueTime)

        val candidate = Calendar.getInstance().apply {
            timeInMillis = baseMillis
            set(Calendar.HOUR_OF_DAY, targetHour)
            set(Calendar.MINUTE, targetMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val now = System.currentTimeMillis()
        if (candidate.timeInMillis <= now) {
            candidate.timeInMillis = now
            candidate.set(Calendar.HOUR_OF_DAY, targetHour)
            candidate.set(Calendar.MINUTE, targetMinute)
            candidate.set(Calendar.SECOND, 0)
            candidate.set(Calendar.MILLISECOND, 0)
            if (candidate.timeInMillis <= now) {
                candidate.add(Calendar.DAY_OF_YEAR, 1)
            }
        } else {
            candidate.add(Calendar.DAY_OF_YEAR, 1)
        }

        for (i in 0..366) {
            if (com.kairo.app.feature.tasks.alarm.AlarmScheduler.isCalendarDayMatchingRecurrence(
                    candidate, repeatType, repeatDays, repeatDates
                )
            ) {
                val nextMillis = candidate.timeInMillis
                return Pair(formatDisplayDate(null, nextMillis), nextMillis)
            }
            candidate.add(Calendar.DAY_OF_YEAR, 1)
        }

        return null
    }

    /**
     * Calculates the rollover due date when advancing an overdue recurring master task.
     * Lands on Today if Today matches the recurrence pattern (unless skipToday is true),
     * even if Today's dueTime has already passed, so Today's task stays in TODAY until midnight.
     */
    fun calculateRolloverDueDate(
        repeatType: String?,
        repeatDays: String?,
        repeatDates: String?,
        dueTime: String? = null,
        skipToday: Boolean = false,
        now: Long = System.currentTimeMillis()
    ): Pair<String, Long>? {
        if (repeatType.isNullOrBlank() || repeatType.equals("NONE", ignoreCase = true)) {
            return null
        }

        val (targetHour, targetMinute) = com.kairo.app.feature.tasks.alarm.AlarmScheduler.parseTimeHourMinute(dueTime)
        val candidate = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, targetHour)
            set(Calendar.MINUTE, targetMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (skipToday) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        for (i in 0..366) {
            if (com.kairo.app.feature.tasks.alarm.AlarmScheduler.isCalendarDayMatchingRecurrence(
                    candidate, repeatType, repeatDays, repeatDates
                )
            ) {
                val nextMillis = candidate.timeInMillis
                return Pair(formatDisplayDate(null, nextMillis), nextMillis)
            }
            candidate.add(Calendar.DAY_OF_YEAR, 1)
        }

        return null
    }

    /**
     * Formats the remaining time until targetMillis with a maximum of 2 units:
     * - "X min" if < 60 minutes
     * - "X hrs : Y min" (or "X hrs") if < 24 hours
     * - "X days : Y hrs" (or "X days") if >= 24 hours (no minutes when days are present)
     */
    fun formatRemainingTime(targetMillis: Long, now: Long = System.currentTimeMillis()): String? {
        val diffMs = targetMillis - now
        if (diffMs <= 0) return null

        val totalMinutes = (diffMs + 59999L) / 60000L
        if (totalMinutes < 60L) {
            val mins = totalMinutes.coerceAtLeast(1L)
            return "$mins min"
        }

        val totalHours = totalMinutes / 60L
        val remainingMins = totalMinutes % 60L

        if (totalHours < 24L) {
            val hrUnit = if (totalHours == 1L) "hr" else "hrs"
            return if (remainingMins > 0L) {
                "$totalHours $hrUnit : $remainingMins min"
            } else {
                "$totalHours $hrUnit"
            }
        }

        val days = totalHours / 24L
        val remainingHours = totalHours % 24L
        val dayUnit = if (days == 1L) "day" else "days"
        val hrUnit = if (remainingHours == 1L) "hr" else "hrs"

        return if (remainingHours > 0L) {
            "$days $dayUnit : $remainingHours $hrUnit"
        } else {
            "$days $dayUnit"
        }
    }

    /**
     * Computes the next active alarm trigger millis for a task.
     * Evaluates active snooze time first, then scheduled trigger time.
     * Returns null if completed or already in the past.
     */
    fun getTaskAlarmTargetMillis(task: com.kairo.app.data.model.Task, now: Long = System.currentTimeMillis()): Long? {
        if (task.isCompleted) return null
        val snooze = task.snoozeUntilMillis
        if (snooze != null && snooze > now) {
            return snooze
        }
        val trigger = com.kairo.app.alarm.AlarmScheduler.calculateTriggerMillis(task.dueDate, task.dueTime, task.dueDateMillis)
        if (trigger != null && trigger > now) {
            return trigger
        }
        if (!task.repeatType.isNullOrBlank() && !task.repeatType.equals("NONE", ignoreCase = true)) {
            val nextFuture = com.kairo.app.feature.tasks.alarm.TaskAlarmFacade.calculateNextFutureTriggerMillis(
                task.dueTime, task.repeatType, task.repeatDays, task.repeatDates, now
            )
            if (nextFuture != null && nextFuture > now) {
                return nextFuture
            }
        }
        return null
    }

    /**
     * Finds the active task with the closest upcoming alarm across a list of tasks.
     */
    fun getNextUpcomingAlarmTask(tasks: List<com.kairo.app.data.model.Task>, now: Long = System.currentTimeMillis()): Pair<com.kairo.app.data.model.Task, Long>? {
        return tasks
            .filter { !it.isCompleted }
            .mapNotNull { task ->
                val target = getTaskAlarmTargetMillis(task, now)
                if (target != null) task to target else null
            }
            .minByOrNull { it.second }
    }

    /**
     * Normalizes any 12-hour or 24-hour time string into a clean 24-hour format "HH:mm".
     * Examples:
     * - "5:30 PM" / "5:30 pm" -> "17:30"
     * - "5:30 AM" / "5:30 am" -> "05:30"
     * - "5 PM" / "5 pm" -> "17:00"
     * - "12 AM" / "12:00 AM" -> "00:00"
     * - "12 PM" / "12:00 PM" -> "12:00"
     * - "17:30" -> "17:30"
     * - "9:15" -> "09:15"
     */
    fun normalizeTo24HourTime(timeStr: String?): String? {
        if (timeStr.isNullOrBlank()) return null
        val clean = timeStr.trim()

        val formats = listOf(
            SimpleDateFormat("hh:mm a", Locale.US),
            SimpleDateFormat("h:mm a", Locale.US),
            SimpleDateFormat("hh:mma", Locale.US),
            SimpleDateFormat("h:mma", Locale.US),
            SimpleDateFormat("h a", Locale.US),
            SimpleDateFormat("ha", Locale.US),
            SimpleDateFormat("HH:mm", Locale.US),
            SimpleDateFormat("H:mm", Locale.US),
            SimpleDateFormat("HH:mm", Locale.getDefault()),
            SimpleDateFormat("H:mm", Locale.getDefault()),
            SimpleDateFormat("hh:mm a", Locale.getDefault()),
            SimpleDateFormat("h:mm a", Locale.getDefault())
        )

        for (fmt in formats) {
            try {
                val parsed = fmt.parse(clean)
                if (parsed != null) {
                    val cal = Calendar.getInstance().apply { time = parsed }
                    return String.format(Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
                }
            } catch (_: Exception) {}
        }

        // Regex fallback for loose formats
        try {
            val upper = clean.uppercase(Locale.US)
            val isPM = upper.contains("PM")
            val isAM = upper.contains("AM")
            val digitsOnly = clean.replace("[^0-9:]".toRegex(), "")
            val parts = digitsOnly.split(":")
            if (parts.isNotEmpty()) {
                var h = parts[0].toIntOrNull() ?: return clean
                val m = if (parts.size >= 2) parts[1].toIntOrNull() ?: 0 else 0
                if (isPM && h < 12) h += 12
                else if (isAM && h == 12) h = 0
                return String.format(Locale.US, "%02d:%02d", h, m)
            }
        } catch (_: Exception) {}

        return clean
    }

    /**
     * Formats dueTime for display, always guaranteeing 24-hour format.
     */
    fun formatDisplayTime(dueTime: String?): String? {
        return normalizeTo24HourTime(dueTime)
    }
}

