package com.kairo.app.feature.manage.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairo.app.data.model.Task
import com.kairo.app.data.model.TaskSection
import com.kairo.app.feature.manage.model.ManageStagedTask
import com.kairo.app.feature.manage.model.ManageTaskMove
import com.kairo.app.feature.manage.model.ManageTaskSection
import com.kairo.app.feature.tasks.alarm.AlarmScheduler
import com.kairo.app.ui.theme.KairoHighUrgent
import com.kairo.app.ui.theme.KairoOutlineVariant
import com.kairo.app.ui.theme.KairoPrimary
import com.kairo.app.ui.theme.KairoSecondary
import com.kairo.app.ui.theme.KairoSurfaceContainer
import com.kairo.app.ui.theme.KairoSurfaceContainerHigh
import com.kairo.app.ui.theme.KairoSurfaceContainerLow
import com.kairo.app.ui.utils.DateUtils
import java.util.Calendar

data class AndroidManageTaskRow(
    val id: String,
    val isStaged: Boolean,
    val staged: ManageStagedTask? = null,
    val existing: Task? = null,
    val title: String,
    val notes: String?,
    val dueDate: String,
    val dueDateMillis: Long?,
    val dueTime: String?,
    val section: ManageTaskSection,
    val isCompleted: Boolean,
    val subtaskCount: Int
)

private fun classifyExistingTaskSection(task: Task, now: Long): ManageTaskSection? {
    if (task.isCompleted) return null
    val snooze = task.snoozeUntilMillis
    if (snooze != null && snooze > now) return null
    if (task.dueDate.contains("Yesterday", ignoreCase = true)) return null
    if (task.dueDate.contains("Tomorrow", ignoreCase = true)) return ManageTaskSection.TOMORROW
    if (task.dueDate.contains("Today", ignoreCase = true)) return ManageTaskSection.TODAY

    val todayStart = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val tomorrowStart = todayStart + 86_400_000L
    val dayAfterStart = tomorrowStart + 86_400_000L

    if (!task.repeatType.isNullOrBlank() && !task.repeatType.equals("NONE", ignoreCase = true)) {
        val next = AlarmScheduler.calculateNextFutureTriggerMillis(
            task.dueTime, task.repeatType, task.repeatDays, task.repeatDates, now
        ) ?: return null
        return when {
            next in todayStart until tomorrowStart -> ManageTaskSection.TODAY
            next in tomorrowStart until dayAfterStart -> ManageTaskSection.TOMORROW
            else -> ManageTaskSection.UPCOMING
        }
    }

    val dueMs = task.dueDateMillis ?: DateUtils.parseDueDateMillis(task.dueDate, task.createdAt)
    val trigger = AlarmScheduler.calculateTriggerMillis(task.dueDate, task.dueTime, dueMs)
    if (trigger != null && trigger < now) return null
    if (dueMs < todayStart) return null

    return when {
        dueMs < tomorrowStart -> ManageTaskSection.TODAY
        dueMs < dayAfterStart -> ManageTaskSection.TOMORROW
        task.section == TaskSection.TODAY -> ManageTaskSection.TODAY
        else -> ManageTaskSection.UPCOMING
    }
}

@Composable
fun ManageTaskZone(
    allTasks: List<Task>,
    stagedTasks: List<ManageStagedTask>,
    stagedTaskMoves: List<ManageTaskMove>,
    openedTaskSections: List<ManageTaskSection>,
    expandedTaskSection: ManageTaskSection?,
    savingTaskSections: Set<ManageTaskSection>,
    selectedInboxTitle: String?,
    isDropBoxHighlighted: Boolean,
    hoveredSection: ManageTaskSection?,
    isDraggingTask: Boolean,
    isDraggingAnySchedulable: Boolean,
    onDropBoxBoundsChanged: (Rect) -> Unit,
    onSectionBoundsChanged: (ManageTaskSection, Rect) -> Unit,
    onQuickTargetBoundsChanged: (ManageTaskSection, Rect) -> Unit,
    onTapDropBox: () -> Unit,
    onToggleSection: (ManageTaskSection) -> Unit,
    onSaveSection: (ManageTaskSection) -> Unit,
    onDiscardSection: (ManageTaskSection) -> Unit,
    onToggleCompletion: (AndroidManageTaskRow) -> Unit,
    onQuickScheduleRow: (AndroidManageTaskRow) -> Unit,
    onShowDetails: (AndroidManageTaskRow) -> Unit,
    onEditRow: (AndroidManageTaskRow) -> Unit,
    onAddSubtaskRow: (AndroidManageTaskRow) -> Unit,
    onAdjustParentRow: (AndroidManageTaskRow) -> Unit,
    onReturnStagedToInbox: (String) -> Unit,
    onDeleteRow: (AndroidManageTaskRow) -> Unit,
    onStartTaskDrag: (AndroidManageTaskRow, Offset) -> Unit,
    onUpdateTaskDrag: (Offset) -> Unit,
    onEndTaskDrag: () -> Unit,
    modifier: Modifier = Modifier
) {
    val moveByTaskId = remember(stagedTaskMoves) { stagedTaskMoves.associateBy { it.taskId } }

    val rowsBySection = remember(allTasks, stagedTasks, moveByTaskId) {
        val grouped = mutableMapOf<ManageTaskSection, MutableList<AndroidManageTaskRow>>(
            ManageTaskSection.TODAY to mutableListOf(),
            ManageTaskSection.TOMORROW to mutableListOf(),
            ManageTaskSection.UPCOMING to mutableListOf()
        )
        val now = System.currentTimeMillis()

        stagedTasks.filter { it.parentId == null }.forEach { s ->
            val subCount = stagedTasks.count { it.parentId == s.id }
            grouped[s.section]?.add(
                AndroidManageTaskRow(
                    id = s.id,
                    isStaged = true,
                    staged = s,
                    title = s.title,
                    notes = s.notes,
                    dueDate = s.dueDate,
                    dueDateMillis = s.dueDateMillis,
                    dueTime = s.dueTime,
                    section = s.section,
                    isCompleted = s.isCompleted,
                    subtaskCount = subCount
                )
            )
        }

        allTasks.filter { !it.isCompleted && it.parentId == null }.forEach { t ->
            val move = moveByTaskId[t.id]
            val effectiveSec = move?.targetSection ?: classifyExistingTaskSection(t, now)
            if (effectiveSec != null) {
                val subCount = allTasks.count { it.parentId == t.id } + stagedTasks.count { it.parentId == t.id }
                grouped[effectiveSec]?.add(
                    AndroidManageTaskRow(
                        id = t.id,
                        isStaged = false,
                        existing = t,
                        title = t.title,
                        notes = t.notes,
                        dueDate = move?.dueDate ?: t.dueDate,
                        dueDateMillis = move?.dueDateMillis ?: t.dueDateMillis,
                        dueTime = move?.dueTime ?: t.dueTime,
                        section = effectiveSec,
                        isCompleted = t.isCompleted,
                        subtaskCount = subCount
                    )
                )
            }
        }
        grouped
    }

    val hasOpenSections = openedTaskSections.isNotEmpty() || stagedTasks.isNotEmpty() || stagedTaskMoves.isNotEmpty()
    val visibleSections = remember(openedTaskSections, stagedTasks, stagedTaskMoves) {
        ManageTaskSection.entries.filter { sec ->
            openedTaskSections.contains(sec) ||
                stagedTasks.any { it.section == sec } ||
                stagedTaskMoves.any { it.targetSection == sec }
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = KairoSurfaceContainerLow,
        border = BorderStroke(1.dp, KairoOutlineVariant.copy(alpha = 0.22f)),
        modifier = modifier.fillMaxHeight()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Tasks",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (stagedTasks.isNotEmpty() || stagedTaskMoves.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = KairoPrimary.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "${stagedTasks.size + stagedTaskMoves.size}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = KairoPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Pinned Drop Box
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = when {
                    isDropBoxHighlighted || isDraggingAnySchedulable -> KairoPrimary.copy(alpha = 0.14f)
                    !selectedInboxTitle.isNullOrBlank() -> Color(0xFF38BDF8).copy(alpha = 0.12f)
                    else -> KairoSurfaceContainer
                },
                border = BorderStroke(
                    width = if (isDropBoxHighlighted || isDraggingAnySchedulable) 1.5.dp else 1.dp,
                    color = when {
                        isDropBoxHighlighted || isDraggingAnySchedulable -> KairoPrimary
                        !selectedInboxTitle.isNullOrBlank() -> Color(0xFF38BDF8).copy(alpha = 0.6f)
                        else -> KairoOutlineVariant.copy(alpha = 0.28f)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (hasOpenSections) Modifier else Modifier.weight(1f))
                    .onGloballyPositioned { onDropBoxBoundsChanged(it.boundsInRoot()) }
                    .clickable(enabled = !selectedInboxTitle.isNullOrBlank()) { onTapDropBox() }
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = if (hasOpenSections) 10.dp else 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.CalendarToday, null, tint = KairoPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (!selectedInboxTitle.isNullOrBlank()) "Tap: \"$selectedInboxTitle\"" else "Drop task here",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Date & Time",
                        fontSize = 9.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Quick section targets revealed while dragging a task so Today -> Tomorrow works immediately
            if (isDraggingTask) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ManageTaskSection.entries.forEach { sec ->
                        val isOver = hoveredSection == sec
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isOver) KairoPrimary.copy(alpha = 0.25f) else KairoSurfaceContainerHigh,
                            border = BorderStroke(1.dp, if (isOver) KairoPrimary else KairoOutlineVariant.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .weight(1f)
                                .onGloballyPositioned { onQuickTargetBoundsChanged(sec, it.boundsInRoot()) }
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = sec.label,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isOver) KairoPrimary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            if (hasOpenSections) {
                Spacer(modifier = Modifier.height(6.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(visibleSections, key = { it.name }) { sec ->
                        val isExpanded = expandedTaskSection == sec
                        val isSaving = savingTaskSections.contains(sec)
                        val rows = rowsBySection[sec].orEmpty()
                        val stagedCount = rows.count { it.isStaged }

                        AnimatedVisibility(
                            visible = !isSaving,
                            exit = fadeOut(tween(180)) + shrinkVertically(tween(180))
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (hoveredSection == sec) Color(0xFF15162B) else KairoSurfaceContainer,
                                border = BorderStroke(
                                    width = if (hoveredSection == sec) 1.5.dp else 1.dp,
                                    color = if (hoveredSection == sec) KairoPrimary else KairoOutlineVariant.copy(alpha = 0.22f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onGloballyPositioned { onSectionBoundsChanged(sec, it.boundsInRoot()) }
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onToggleSection(sec) }
                                            .padding(horizontal = 8.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(sec.label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                            Text(
                                                text = "$stagedCount new · ${rows.size - stagedCount} saved",
                                                fontSize = 9.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                        Surface(
                                            onClick = { onSaveSection(sec) },
                                            shape = RoundedCornerShape(6.dp),
                                            color = KairoSecondary.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, KairoSecondary.copy(alpha = 0.45f)),
                                            modifier = Modifier.size(22.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.Default.Check, "Save", tint = KairoSecondary, modifier = Modifier.size(13.dp))
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Surface(
                                            onClick = { onDiscardSection(sec) },
                                            shape = RoundedCornerShape(6.dp),
                                            color = KairoHighUrgent.copy(alpha = 0.14f),
                                            border = BorderStroke(1.dp, KairoHighUrgent.copy(alpha = 0.35f)),
                                            modifier = Modifier.size(22.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.Default.Close, "Discard", tint = KairoHighUrgent, modifier = Modifier.size(12.dp))
                                            }
                                        }
                                    }

                                    if (isExpanded) {
                                        HorizontalDivider(color = KairoOutlineVariant.copy(alpha = 0.15f))
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 260.dp)
                                                .padding(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            if (rows.isEmpty()) {
                                                Text(
                                                    text = "No tasks in ${sec.label}",
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(8.dp)
                                                )
                                            } else {
                                                rows.forEach { row ->
                                                    var rowRootPos by remember(row.id) { mutableStateOf(Offset.Zero) }
                                                    var menuExpanded by remember(row.id) { mutableStateOf(false) }
                                                    val timeDisplay = formatDueTimeDisplay(row.dueTime)
                                                    val isMoved = !row.isStaged && moveByTaskId.containsKey(row.id)

                                                    Surface(
                                                        shape = RoundedCornerShape(9.dp),
                                                        color = if (row.isStaged || isMoved) Color(0xFF171726) else KairoSurfaceContainerLow,
                                                        border = BorderStroke(
                                                            1.dp,
                                                            if (row.isStaged || isMoved) KairoPrimary.copy(alpha = 0.35f) else KairoOutlineVariant.copy(alpha = 0.18f)
                                                        ),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .onGloballyPositioned { rowRootPos = it.positionInRoot() }
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(18.dp)
                                                                    .pointerInput(row.id, row.isStaged, row.section, row.dueTime) {
                                                                        detectDragGesturesAfterLongPress(
                                                                            onDragStart = { offset ->
                                                                                onStartTaskDrag(row, rowRootPos + offset)
                                                                            },
                                                                            onDrag = { change, dragAmount ->
                                                                                change.consume()
                                                                                onUpdateTaskDrag(dragAmount)
                                                                            },
                                                                            onDragEnd = { onEndTaskDrag() },
                                                                            onDragCancel = { onEndTaskDrag() }
                                                                        )
                                                                    },
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Icon(
                                                                    Icons.Default.DragIndicator,
                                                                    "Drag task",
                                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                                                    modifier = Modifier.size(13.dp)
                                                                )
                                                            }

                                                            Box(
                                                                modifier = Modifier
                                                                    .size(15.dp)
                                                                    .clip(RoundedCornerShape(4.dp))
                                                                    .background(if (row.isCompleted) KairoPrimary else Color.Transparent)
                                                                    .clickable { onToggleCompletion(row) },
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Surface(
                                                                    shape = RoundedCornerShape(4.dp),
                                                                    color = Color.Transparent,
                                                                    border = BorderStroke(1.2.dp, if (row.isCompleted) KairoPrimary else Color.White.copy(alpha = 0.45f)),
                                                                    modifier = Modifier.fillMaxSize()
                                                                ) {
                                                                    if (row.isCompleted) {
                                                                        Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(11.dp))
                                                                    }
                                                                }
                                                            }

                                                            Spacer(modifier = Modifier.width(6.dp))

                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(
                                                                    text = row.title,
                                                                    fontSize = 11.sp,
                                                                    fontWeight = FontWeight.Medium,
                                                                    color = if (row.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                                                    textDecoration = if (row.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                                Row(
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                                ) {
                                                                    Surface(
                                                                        onClick = { onQuickScheduleRow(row) },
                                                                        shape = RoundedCornerShape(4.dp),
                                                                        color = KairoPrimary.copy(alpha = 0.14f)
                                                                    ) {
                                                                        Row(
                                                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                                                            verticalAlignment = Alignment.CenterVertically
                                                                        ) {
                                                                            Icon(Icons.Default.Schedule, null, tint = KairoPrimary, modifier = Modifier.size(9.dp))
                                                                            Spacer(modifier = Modifier.width(2.dp))
                                                                            Text(
                                                                                text = if (sec == ManageTaskSection.UPCOMING) {
                                                                                    "${row.dueDate}${if (timeDisplay != null) " · $timeDisplay" else ""}"
                                                                                } else {
                                                                                    timeDisplay ?: "No time"
                                                                                },
                                                                                fontSize = 8.5.sp,
                                                                                color = KairoPrimary,
                                                                                maxLines = 1
                                                                            )
                                                                        }
                                                                    }
                                                                    if (row.isStaged) {
                                                                        Text("New", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                                                                    } else if (isMoved) {
                                                                        Text("Moved", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFB77D))
                                                                    }
                                                                }
                                                            }

                                                            Box {
                                                                IconButton(
                                                                    onClick = { menuExpanded = true },
                                                                    modifier = Modifier.size(22.dp)
                                                                ) {
                                                                    Icon(Icons.Default.MoreVert, "Task options", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
                                                                }
                                                                DropdownMenu(
                                                                    expanded = menuExpanded,
                                                                    onDismissRequest = { menuExpanded = false },
                                                                    modifier = Modifier.background(KairoSurfaceContainerHigh)
                                                                ) {
                                                                    DropdownMenuItem(
                                                                        text = { Text("Details", fontSize = 12.sp) },
                                                                        leadingIcon = { Icon(Icons.Default.Info, null, tint = KairoPrimary, modifier = Modifier.size(16.dp)) },
                                                                        onClick = { menuExpanded = false; onShowDetails(row) }
                                                                    )
                                                                    DropdownMenuItem(
                                                                        text = { Text("Edit", fontSize = 12.sp) },
                                                                        leadingIcon = { Icon(Icons.Default.Edit, null, tint = KairoSecondary, modifier = Modifier.size(16.dp)) },
                                                                        onClick = { menuExpanded = false; onEditRow(row) }
                                                                    )
                                                                    DropdownMenuItem(
                                                                        text = { Text("Reschedule", fontSize = 12.sp) },
                                                                        leadingIcon = { Icon(Icons.Default.Schedule, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp)) },
                                                                        onClick = { menuExpanded = false; onQuickScheduleRow(row) }
                                                                    )
                                                                    DropdownMenuItem(
                                                                        text = { Text("Add Subtask", fontSize = 12.sp) },
                                                                        leadingIcon = { Icon(Icons.Default.Add, null, tint = Color(0xFFFFB77D), modifier = Modifier.size(16.dp)) },
                                                                        onClick = { menuExpanded = false; onAddSubtaskRow(row) }
                                                                    )
                                                                    DropdownMenuItem(
                                                                        text = { Text("Adjust Parent", fontSize = 12.sp) },
                                                                        leadingIcon = { Icon(Icons.Default.AccountTree, null, modifier = Modifier.size(16.dp)) },
                                                                        onClick = { menuExpanded = false; onAdjustParentRow(row) }
                                                                    )
                                                                    if (row.isStaged) {
                                                                        DropdownMenuItem(
                                                                            text = { Text("Return to Brain Dump", fontSize = 12.sp, color = Color(0xFF38BDF8)) },
                                                                            leadingIcon = { Icon(Icons.Default.ArrowUpward, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp)) },
                                                                            onClick = { menuExpanded = false; onReturnStagedToInbox(row.id) }
                                                                        )
                                                                    }
                                                                    HorizontalDivider(color = KairoOutlineVariant.copy(alpha = 0.2f))
                                                                    DropdownMenuItem(
                                                                        text = { Text("Delete", fontSize = 12.sp, color = KairoHighUrgent) },
                                                                        leadingIcon = { Icon(Icons.Default.DeleteOutline, null, tint = KairoHighUrgent, modifier = Modifier.size(16.dp)) },
                                                                        onClick = { menuExpanded = false; onDeleteRow(row) }
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
