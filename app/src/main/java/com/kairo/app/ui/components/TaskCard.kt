package com.kairo.app.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Snooze
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairo.app.data.model.Priority
import com.kairo.app.data.model.Task
import com.kairo.app.data.model.TaskSection
import com.kairo.app.ui.theme.KairoError
import com.kairo.app.ui.theme.KairoErrorContainer
import com.kairo.app.ui.theme.KairoOnErrorContainer
import com.kairo.app.ui.theme.KairoOutlineVariant
import com.kairo.app.ui.theme.KairoPrimary
import com.kairo.app.ui.theme.KairoPrimaryContainer
import com.kairo.app.ui.theme.KairoSecondary
import com.kairo.app.ui.theme.KairoSurfaceContainerHigh
import com.kairo.app.ui.theme.KairoSurfaceContainerHighest
import com.kairo.app.ui.theme.KairoSurfaceContainerLowest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder

private const val SHOW_PRIORITY_CAPSULE = false
private const val SHOW_LOCATION_CAPSULE = false
private const val SHOW_ATTACHMENT_CAPSULE = false

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskCard(
    task: Task,
    onToggleCompletion: () -> Unit,
    onDeleteTask: () -> Unit = {},
    onShowDetails: () -> Unit = {},
    onEditTask: () -> Unit = {},
    onAddSubtask: () -> Unit = {},
    onAdjustParent: () -> Unit = {},
    hasSubtasks: Boolean = false,
    subtaskProgress: Pair<Int, Int>? = null,
    directSubtaskCount: Int = 0,
    parentTitle: String? = null,
    onDrillDown: () -> Unit = {},
    onNavigateToParent: (parentId: String) -> Unit = {},
    onReactivateForToday: (() -> Unit)? = null,
    dragHandleModifier: Modifier = Modifier,
    isBeingDragged: Boolean = false,
    dragOffsetY: Float = 0f,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onSelectionChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var menuExpanded by remember { mutableStateOf(false) }

    // Local animated state for instant tactile response
    var isLocallyCompleted by remember(task.id, task.isCompleted) { mutableStateOf(task.isCompleted) }
    val bounceScale = remember { Animatable(1f) }

    val isOverdue = task.section == TaskSection.OVERDUE && !isLocallyCompleted
    val borderColor = if (isOverdue) {
        KairoError.copy(alpha = 0.35f)
    } else {
        KairoOutlineVariant.copy(alpha = 0.18f)
    }

    val checkboxBg by animateColorAsState(
        targetValue = if (isLocallyCompleted) KairoPrimaryContainer else Color.Transparent,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
        label = "checkboxBg"
    )

    val textColor by animateColorAsState(
        targetValue = if (isLocallyCompleted) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f) else Color.White,
        animationSpec = tween(durationMillis = 200),
        label = "textColor"
    )

    fun handleToggle() {
        val nextCompleted = !isLocallyCompleted
        isLocallyCompleted = nextCompleted
        coroutineScope.launch {
            // Tactile squash, stretch, and spring bounce
            bounceScale.animateTo(
                targetValue = 1.35f,
                animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing)
            )
            bounceScale.animateTo(
                targetValue = 0.88f,
                animationSpec = tween(durationMillis = 80, easing = LinearOutSlowInEasing)
            )
            bounceScale.animateTo(
                targetValue = 1.0f,
                animationSpec = spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMedium)
            )
            // Visual settling window before section rearrangement
            delay(280)
            onToggleCompletion()
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isBeingDragged) {
                    Modifier
                        .zIndex(2f)
                        .offset { IntOffset(0, dragOffsetY.roundToInt()) }
                        .shadow(12.dp, RoundedCornerShape(16.dp))
                } else {
                    Modifier
                }
            )
            .then(
                if (hasSubtasks) {
                    Modifier.clickable { onDrillDown() }
                } else {
                    Modifier
                }
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isBeingDragged) KairoSurfaceContainerHigh else KairoSurfaceContainerLowest
        ),
        border = BorderStroke(1.dp, if (isBeingDragged) KairoPrimary else borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Left Column: Drag Handle + Checkbox under/next to it
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(end = 10.dp)
            ) {
                // Drag Handle (for reordering tasks up/down)
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .then(dragHandleModifier),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.DragIndicator,
                        contentDescription = "Drag to reorder",
                        tint = if (isBeingDragged) KairoPrimary else Color(0xFF918EA2),
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Direct subtasks indicator below drag handle (⋮⋮ -> ↳ N -> ☐)
                if (hasSubtasks) {
                    val displayDirectCount = if (directSubtaskCount > 0) directSubtaskCount else (subtaskProgress?.second ?: 0)
                    if (displayDirectCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SubdirectoryArrowRight,
                                contentDescription = "$displayDirectCount direct subtasks",
                                tint = KairoPrimary,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "$displayDirectCount",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = KairoPrimary,
                                lineHeight = 10.sp
                            )
                        }
                    }
                }

                // Small Selection Checkbox below grabbing icon when in select mode
                if (isSelectionMode) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (isSelected) KairoPrimary else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.05f))
                            .border(
                                1.dp,
                                if (isSelected) KairoPrimary else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.35f),
                                RoundedCornerShape(5.dp)
                            )
                            .clickable { onSelectionChange(!isSelected) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Done,
                                contentDescription = "Selected",
                                tint = androidx.compose.ui.graphics.Color.Black,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }

                // Completion Checkbox (21.dp matching habits)
                if (!isSelectionMode) {
                    Box(
                        modifier = Modifier
                            .size(21.dp)
                            .scale(bounceScale.value)
                            .background(checkboxBg, shape = RoundedCornerShape(6.dp))
                            .border(
                                1.5.dp,
                                if (isLocallyCompleted) Color.Transparent else Color.White.copy(alpha = 0.45f),
                                RoundedCornerShape(6.dp)
                            )
                            .clickable { handleToggle() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isLocallyCompleted) {
                            Icon(
                                imageVector = Icons.Default.Done,
                                contentDescription = "Completed",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // 2. Middle Content Column: Task Name, Notes, and Equal-Height Capsules
            Column(modifier = Modifier.weight(1f)) {
                // Task Name
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = textColor,
                    textDecoration = if (isLocallyCompleted) TextDecoration.LineThrough else TextDecoration.None
                )

                // Notes (directly under the task name if present)
                val displayNotes = task.notes
                if (!displayNotes.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = displayNotes,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color(0xFF918EA2),
                        maxLines = 2
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Bottom Metadata Chips: [Priority] [Time] [Location] [Files]
                // All items share the EXACT SAME capsule height (24.dp) and pill shape
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Snooze & Alarm Countdown Capsules
                    val snoozeMillis = task.snoozeUntilMillis
                    if (snoozeMillis != null && snoozeMillis > System.currentTimeMillis() && !isLocallyCompleted) {
                        val countdown = com.kairo.app.ui.utils.DateUtils.formatRemainingTime(snoozeMillis)
                        val ringTimeStr = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(snoozeMillis))
                        TaskCapsule(
                            icon = Icons.Default.Snooze,
                            iconTint = Color(0xFF130067),
                            text = if (countdown != null) "Snoozed • in $countdown" else "Snoozed • $ringTimeStr",
                            containerColor = Color(0xFFFFB77D),
                            contentColor = Color(0xFF130067)
                        )
                    } else if (!isLocallyCompleted) {
                        // Next Alarm countdown capsule for active tasks
                        val targetMillis = com.kairo.app.ui.utils.DateUtils.getTaskAlarmTargetMillis(task)
                        if (targetMillis != null) {
                            val countdown = com.kairo.app.ui.utils.DateUtils.formatRemainingTime(targetMillis)
                            if (countdown != null) {
                                TaskCapsule(
                                    icon = Icons.Default.Alarm,
                                    iconTint = Color(0xFF38BDF8),
                                    text = "In $countdown",
                                    containerColor = Color(0xFF0F172A),
                                    contentColor = Color(0xFF38BDF8),
                                    border = BorderStroke(1.dp, Color(0xFF0284C7).copy(alpha = 0.5f))
                                )
                            }
                        }
                    }

                    if (SHOW_PRIORITY_CAPSULE) {
                        // Priority Capsule
                        val priorityBg = when (task.priority) {
                            Priority.LOW -> Color(0xFF16A34A) // Green bg
                            Priority.MEDIUM -> Color(0xFF2563EB) // Blue bg
                            Priority.HIGH -> Color(0xFFDC2626) // Red bg
                            Priority.URGENT -> Color(0xFFDC2626) // Same as Red
                        }
                        val priorityText = Color.White // White text for all priorities
                        TaskCapsule(
                            text = task.priority.label,
                            containerColor = priorityBg,
                            contentColor = priorityText
                        )
                    }

                    // Date & Time Capsules
                    val formattedDate = com.kairo.app.ui.utils.DateUtils.formatDisplayDate(task.dueDate, task.dueDateMillis)
                    if (formattedDate.isNotBlank()) {
                        TaskCapsule(
                            icon = if (isOverdue) Icons.Default.Warning else Icons.Default.CalendarToday,
                            iconTint = if (isOverdue) KairoError else KairoPrimary,
                            text = formattedDate,
                            containerColor = KairoSurfaceContainerHigh,
                            contentColor = if (isOverdue) KairoError else Color(0xFFC8C4D9)
                        )
                    }

                    // Time Capsule (if due time is present)
                    if (!task.dueTime.isNullOrBlank()) {
                        TaskCapsule(
                            icon = Icons.Default.Schedule,
                            iconTint = KairoPrimary,
                            text = com.kairo.app.ui.utils.DateUtils.formatDisplayTime(task.dueTime) ?: task.dueTime,
                            containerColor = KairoSurfaceContainerHigh,
                            contentColor = Color(0xFFC8C4D9)
                        )
                    }

                    if (SHOW_LOCATION_CAPSULE) {
                        // Location Capsule: Sky blue bg with just location icon (similar to attachment icon)
                        val locationStr = task.location
                        if (!locationStr.isNullOrBlank()) {
                            TaskCapsule(
                                icon = Icons.Default.Place,
                                iconTint = Color.White,
                                text = null, // Only location icon inside capsule
                                containerColor = Color(0xFF0284C7), // Sky blue bg
                                contentColor = Color.White
                            )
                        }
                    }

                    if (SHOW_ATTACHMENT_CAPSULE) {
                        // Attachment Capsule: Yellow bg with attachment symbol
                        val fileStr = task.attachmentName
                        if (!fileStr.isNullOrBlank()) {
                            TaskCapsule(
                                icon = Icons.Default.AttachFile,
                                iconTint = Color(0xFF1A1A24),
                                text = null, // Only the attachment icon inside the capsule
                                containerColor = Color(0xFFEAB308), // Yellow bg
                                contentColor = Color(0xFF1A1A24)
                            )
                        }
                    }

                    // Subtask Progress Capsule (e.g. "3/10 done")
                    if (hasSubtasks && subtaskProgress != null && subtaskProgress.second > 0) {
                        TaskCapsule(
                            icon = Icons.Default.AccountTree,
                            iconTint = KairoPrimary,
                            text = "${subtaskProgress.first}/${subtaskProgress.second} done",
                            containerColor = KairoPrimary.copy(alpha = 0.12f),
                            contentColor = KairoPrimary
                        )
                    }

                    // Parent breadcrumb label (when shown in search / flat views) - Green bg with white text & clickable
                    if (!parentTitle.isNullOrBlank() && task.parentId != null) {
                        TaskCapsule(
                            icon = Icons.Default.Folder,
                            iconTint = Color.White,
                            text = "Under: $parentTitle",
                            containerColor = Color(0xFF16A34A), // Green bg
                            contentColor = Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .clickable { onNavigateToParent(task.parentId) }
                        )
                    }
                }
            }

            // 3. Copy + Three Dots Action Menu (`...`) on far right
            Row(verticalAlignment = Alignment.CenterVertically) {
                CopyIconButton(
                    textToCopy = task.title,
                    contentDescription = "Copy task title",
                    buttonSize = 28.dp,
                    iconSize = 15.dp,
                    tint = Color(0xFF918EA2)
                )
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "More options",
                            tint = Color(0xFF918EA2),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier.background(KairoSurfaceContainerHigh)
                ) {
                    DropdownMenuItem(
                        text = { Text("Details", color = Color.White) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "Details",
                                tint = KairoPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onShowDetails()
                        }
                    )
                    val isUpcomingRecurring = !task.repeatType.isNullOrBlank() &&
                        !task.repeatType.equals("NONE", ignoreCase = true) &&
                        task.section == TaskSection.UPCOMING
                    if (isUpcomingRecurring && onReactivateForToday != null) {
                        DropdownMenuItem(
                            text = { Text("Reactivate for Today", color = Color(0xFF38BDF8), fontWeight = FontWeight.SemiBold) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Today,
                                    contentDescription = "Reactivate for Today",
                                    tint = Color(0xFF38BDF8),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onReactivateForToday()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Edit", color = Color.White) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit",
                                tint = Color(0xFFFFB77D),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onEditTask()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Add subtask", color = Color.White) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.AddCircleOutline,
                                contentDescription = "Add subtask",
                                tint = Color(0xFFC8C4D9),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onAddSubtask()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Adjust parent", color = Color.White) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.AccountTree,
                                contentDescription = "Adjust parent",
                                tint = Color(0xFFC8C4D9),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onAdjustParent()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = KairoError) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete",
                                tint = KairoError,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDeleteTask()
                        }
                    )
                    }
                }
            }
        }
    }
}

/**
 * Standard uniform capsule badge ensuring Priority, Time, Location,
 * and Attachment chips all share the exact same height, padding, and pill geometry.
 */
@Composable
fun TaskCapsule(
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    text: String? = null,
    border: BorderStroke? = null
) {
    Row(
        modifier = modifier
            .height(24.dp)
            .then(if (border != null) Modifier.border(border, RoundedCornerShape(100.dp)) else Modifier)
            .background(containerColor, RoundedCornerShape(100.dp))
            .padding(horizontal = if (text == null) 8.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint ?: contentColor,
                modifier = Modifier.size(12.dp)
            )
        }
        if (!text.isNullOrBlank()) {
            Text(
                text = text,
                color = contentColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 11.sp
            )
        }
    }
}
