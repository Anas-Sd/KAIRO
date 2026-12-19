package com.kairo.app.feature.manage.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kairo.app.data.model.Priority
import com.kairo.app.data.model.Task
import com.kairo.app.data.model.TaskSection
import com.kairo.app.data.repository.TaskRepository
import com.kairo.app.feature.lists.data.ListRepository
import com.kairo.app.feature.lists.model.ListItem
import com.kairo.app.feature.lists.ui.AddMultipleItemsDialog
import com.kairo.app.feature.lists.ui.AddSubtasksToLeafDialog
import com.kairo.app.feature.lists.ui.AdjustParentListItemDialog
import com.kairo.app.feature.lists.ui.EditListItemDialog
import com.kairo.app.feature.lists.ui.ListItemDetailsBottomSheet
import com.kairo.app.feature.manage.data.ManageRepository
import com.kairo.app.feature.manage.model.ManageInboxItem
import com.kairo.app.feature.manage.model.ManageTaskSection
import com.kairo.app.ui.components.AdjustParentDialog
import com.kairo.app.ui.components.AppHeader
import com.kairo.app.ui.components.CreateTaskDialog
import com.kairo.app.ui.components.DeleteTaskConfirmDialog
import com.kairo.app.ui.components.EditTaskDialog
import com.kairo.app.ui.components.SettingsDialog
import com.kairo.app.ui.components.TaskDetailsBottomSheet
import com.kairo.app.ui.theme.KairoBackground
import com.kairo.app.ui.theme.KairoHighUrgent
import com.kairo.app.ui.theme.KairoOutlineVariant
import com.kairo.app.ui.theme.KairoPrimary
import com.kairo.app.ui.theme.KairoSurfaceContainer
import com.kairo.app.ui.theme.KairoSurfaceContainerHigh
import com.kairo.app.ui.theme.KairoSurfaceContainerLow
import com.kairo.app.ui.utils.DateUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.UUID
import kotlin.math.roundToInt

private sealed class ActiveDragPayload {
    data class InboxChip(val item: ManageInboxItem) : ActiveDragPayload()
    data class StagedRow(val row: AndroidBucketRow, val fromBucketId: String) : ActiveDragPayload()
    data class TaskRow(val row: AndroidManageTaskRow) : ActiveDragPayload()
}

private sealed class PendingScheduleTarget {
    data class FromInbox(val item: ManageInboxItem, val preferredSection: ManageTaskSection) : PendingScheduleTarget()
    data class FromListStaged(val bucketId: String, val row: AndroidBucketRow, val preferredSection: ManageTaskSection) : PendingScheduleTarget()
    data class RescheduleTask(val row: AndroidManageTaskRow, val preferredSection: ManageTaskSection) : PendingScheduleTarget()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageScreen(
    resetTrigger: Int = 0,
    onDragActiveChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val inboxItems by ManageRepository.inboxItems.collectAsState()
    val buckets by ManageRepository.buckets.collectAsState()
    val stagedTasks by ManageRepository.stagedTasks.collectAsState()
    val stagedTaskMoves by ManageRepository.stagedTaskMoves.collectAsState()
    val openedTaskSections by ManageRepository.openedTaskSections.collectAsState()
    val expandedTaskSection by ManageRepository.expandedTaskSection.collectAsState()
    val savingTaskSections by ManageRepository.savingTaskSections.collectAsState()
    val allTasks by TaskRepository.tasks.collectAsState(initial = emptyList())
    val allListsWithStats by ListRepository.listsWithStats.collectAsState()
    val allListItems by ListRepository.items.collectAsState()
    val allLists = remember(allListsWithStats) { allListsWithStats.map { it.list } }

    var splitRatio by remember { mutableFloatStateOf(ManageRepository.getSplitRatio()) }
    var isDraggingDivider by remember { mutableStateOf(false) }

    var showSettingsDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearchActive by remember { mutableStateOf(false) }

    var showMultiAddInboxDialog by remember { mutableStateOf(false) }
    var showAddBucketDialog by remember { mutableStateOf(false) }
    var selectedInboxId by remember { mutableStateOf<String?>(null) }

    // Top chip edit dialog
    var editingInboxChip by remember { mutableStateOf<ManageInboxItem?>(null) }
    var editChipTitle by remember { mutableStateOf("") }
    var editChipNotes by remember { mutableStateOf("") }

    // Floating drag state (works across top tray, left Tasks zone, and right Lists zone)
    var activeDrag by remember { mutableStateOf<ActiveDragPayload?>(null) }
    var dragFingerRoot by remember { mutableStateOf(Offset.Zero) }
    var containerRootOffset by remember { mutableStateOf(Offset.Zero) }
    val bucketBoundsMap = remember { mutableStateMapOf<String, Rect>() }
    var taskDropBoxBounds by remember { mutableStateOf<Rect?>(null) }
    val taskSectionBoundsMap = remember { mutableStateMapOf<ManageTaskSection, Rect>() }
    val taskQuickTargetBoundsMap = remember { mutableStateMapOf<ManageTaskSection, Rect>() }

    // Smooth exit animation state when saving a bucket
    var savingAnimatingBucketIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Task Schedule Date & Time modal + Task 3-dots dialogs for Left Tasks Zone
    var pendingScheduleTarget by remember { mutableStateOf<PendingScheduleTarget?>(null) }
    var taskDetailsRow by remember { mutableStateOf<AndroidManageTaskRow?>(null) }
    var editTaskRow by remember { mutableStateOf<AndroidManageTaskRow?>(null) }
    var addSubtaskParentTaskRow by remember { mutableStateOf<AndroidManageTaskRow?>(null) }
    var adjustTaskParentRow by remember { mutableStateOf<AndroidManageTaskRow?>(null) }
    var deleteTaskModalRow by remember { mutableStateOf<AndroidManageTaskRow?>(null) }

    // Item 3-dots dialogs inside Manage bottom buckets
    var detailsTarget by remember { mutableStateOf<Pair<String, AndroidBucketRow>?>(null) }
    var editTarget by remember { mutableStateOf<Pair<String, AndroidBucketRow>?>(null) }
    var promoteTarget by remember { mutableStateOf<Pair<String, AndroidBucketRow>?>(null) }
    var multiAddStagedTarget by remember { mutableStateOf<Pair<String, AndroidBucketRow>?>(null) }
    var adjustExistingTarget by remember { mutableStateOf<ListItem?>(null) }
    var adjustStagedTarget by remember { mutableStateOf<Pair<String, AndroidBucketRow>?>(null) }

    LaunchedEffect(resetTrigger) {
        if (resetTrigger > 0) {
            selectedInboxId = null
            isSearchActive = false
            searchQuery = ""
        }
    }

    LaunchedEffect(Unit) {
        ManageRepository.fetchFromSupabase()
        ListRepository.fetchFromSupabase()
    }

    val listById = remember(allLists) { allLists.associateBy { it.id } }
    val itemById = remember(allListItems) { allListItems.associateBy { it.id } }
    val alreadyOpenKeys = remember(buckets) {
        buckets.map { "${it.targetType}:${it.targetId}" }.toSet()
    }
    val selectedInboxItem = remember(inboxItems, selectedInboxId) {
        inboxItems.find { it.id == selectedInboxId }
    }

    val filteredBuckets = remember(buckets, searchQuery, listById, itemById) {
        val q = searchQuery.trim()
        if (q.isBlank()) buckets
        else buckets.filter { b ->
            val title = if (b.targetType == "item") itemById[b.targetId]?.title.orEmpty() else listById[b.targetId]?.name.orEmpty()
            title.contains(q, ignoreCase = true) || b.stagedItems.any { it.title.contains(q, ignoreCase = true) }
        }
    }

    val hoveredBucketId = remember(activeDrag, dragFingerRoot, bucketBoundsMap.toMap()) {
        if (activeDrag == null) null
        else bucketBoundsMap.entries.firstOrNull { (_, rect) -> rect.contains(dragFingerRoot) }?.key
    }

    val isHoveringTaskDropBox = remember(activeDrag, dragFingerRoot, taskDropBoxBounds) {
        activeDrag != null && taskDropBoxBounds?.contains(dragFingerRoot) == true
    }

    val hoveredTaskSection = remember(
        activeDrag,
        dragFingerRoot,
        taskQuickTargetBoundsMap.toMap(),
        taskSectionBoundsMap.toMap()
    ) {
        if (activeDrag == null) null
        else {
            taskQuickTargetBoundsMap.entries.firstOrNull { (_, rect) -> rect.contains(dragFingerRoot) }?.key
                ?: taskSectionBoundsMap.entries.firstOrNull { (_, rect) -> rect.contains(dragFingerRoot) }?.key
        }
    }

    fun toSyntheticTask(row: AndroidManageTaskRow): Task {
        row.existing?.let { return it }
        val p = Priority.entries.find { it.name.equals(row.staged?.priority, ignoreCase = true) } ?: Priority.LOW
        val sec = if (row.section == ManageTaskSection.TODAY) TaskSection.TODAY else TaskSection.UPCOMING
        return Task(
            id = row.id,
            title = row.title,
            notes = row.notes,
            priority = p,
            dueDate = row.dueDate,
            dueDateMillis = row.dueDateMillis,
            dueTime = row.dueTime,
            isCompleted = row.isCompleted,
            section = sec,
            createdAt = row.staged?.createdAt ?: System.currentTimeMillis(),
            updatedAt = row.staged?.updatedAt ?: System.currentTimeMillis(),
            parentId = row.staged?.parentId
        )
    }

    fun finishDrag() {
        val payload = activeDrag
        val dropTaskSec = hoveredTaskSection
        val dropOnTaskBox = isHoveringTaskDropBox
        val dropTargetId = hoveredBucketId

        if (payload != null) {
            if (dropTaskSec != null) {
                when (payload) {
                    is ActiveDragPayload.InboxChip -> {
                        pendingScheduleTarget = PendingScheduleTarget.FromInbox(payload.item, dropTaskSec)
                    }
                    is ActiveDragPayload.StagedRow -> {
                        pendingScheduleTarget = PendingScheduleTarget.FromListStaged(payload.fromBucketId, payload.row, dropTaskSec)
                    }
                    is ActiveDragPayload.TaskRow -> {
                        if (dropTaskSec == ManageTaskSection.TODAY || dropTaskSec == ManageTaskSection.TOMORROW) {
                            val sched = buildAndroidSectionScheduleKeepTime(dropTaskSec, payload.row.dueTime)
                            ManageRepository.moveTaskBetweenManageSections(
                                taskId = payload.row.id,
                                isStaged = payload.row.isStaged,
                                targetSection = sched.section,
                                dueDate = sched.dueDate,
                                dueDateMillis = sched.dueDateMillis,
                                dueTime = sched.dueTime
                            )
                        } else {
                            pendingScheduleTarget = PendingScheduleTarget.RescheduleTask(payload.row, ManageTaskSection.UPCOMING)
                        }
                    }
                }
            } else if (dropOnTaskBox) {
                val pref = expandedTaskSection ?: ManageTaskSection.TODAY
                when (payload) {
                    is ActiveDragPayload.InboxChip -> {
                        pendingScheduleTarget = PendingScheduleTarget.FromInbox(payload.item, pref)
                    }
                    is ActiveDragPayload.StagedRow -> {
                        pendingScheduleTarget = PendingScheduleTarget.FromListStaged(payload.fromBucketId, payload.row, pref)
                    }
                    is ActiveDragPayload.TaskRow -> {
                        pendingScheduleTarget = PendingScheduleTarget.RescheduleTask(payload.row, payload.row.section)
                    }
                }
            } else if (dropTargetId != null) {
                when (payload) {
                    is ActiveDragPayload.InboxChip -> {
                        ManageRepository.transferInboxToBucket(payload.item.id, dropTargetId)
                        if (selectedInboxId == payload.item.id) selectedInboxId = null
                    }
                    is ActiveDragPayload.StagedRow -> {
                        if (payload.fromBucketId != dropTargetId) {
                            ManageRepository.moveStagedBetweenBuckets(
                                stagedId = payload.row.id,
                                fromBucketId = payload.fromBucketId,
                                toBucketId = dropTargetId
                            )
                        }
                    }
                    is ActiveDragPayload.TaskRow -> {
                        if (payload.row.isStaged) {
                            ManageRepository.moveStagedTaskToListBucket(payload.row.id, dropTargetId)
                        }
                    }
                }
            }
        }
        activeDrag = null
        onDragActiveChange(false)
    }

    fun toSyntheticItem(bucketId: String, row: AndroidBucketRow): ListItem {
        row.existing?.let { return it }
        val bucket = buckets.find { it.bucketId == bucketId }
        return ListItem(
            id = row.id,
            listId = bucket?.listId.orEmpty(),
            parentId = row.staged?.parentId,
            title = row.title,
            iconName = row.iconName,
            notes = row.notes,
            targetDate = row.targetDate,
            targetDateMillis = row.staged?.targetDateMillis,
            isCompleted = row.isCompleted,
            createdAt = row.staged?.createdAt ?: System.currentTimeMillis(),
            updatedAt = row.staged?.updatedAt ?: System.currentTimeMillis()
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(KairoBackground)
            .onGloballyPositioned { containerRootOffset = it.positionInRoot() }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AppHeader(
                searchQuery = searchQuery,
                isSearchActive = isSearchActive,
                onSearchQueryChange = { searchQuery = it },
                onToggleSearch = {
                    isSearchActive = !isSearchActive
                    if (!isSearchActive) searchQuery = ""
                },
                onCloseSearch = {
                    isSearchActive = false
                    searchQuery = ""
                },
                searchPlaceholder = "Search lists in Manage...",
                onSettingsClick = { showSettingsDialog = true }
            )

            // =================================================================
            // TOP SECTION: BRAIN DUMP (2-ROW HORIZONTALLY SCROLLABLE SCRATCHPAD)
            // =================================================================
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = KairoSurfaceContainer,
                border = BorderStroke(1.dp, KairoOutlineVariant.copy(alpha = 0.22f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column(modifier = Modifier.padding(vertical = 10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Brain Dump",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                shape = RoundedCornerShape(100.dp),
                                color = KairoPrimary.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, KairoPrimary.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = "${inboxItems.size}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = KairoPrimary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                                )
                            }
                        }

                        Surface(
                            onClick = { showMultiAddInboxDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            color = KairoPrimary,
                            modifier = Modifier.height(32.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Add, null, tint = Color(0xFF1E1F26), modifier = Modifier.size(16.dp))
                                Text("Add", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E1F26))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (inboxItems.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp)
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Tap + Add to dump all thoughts on paper first",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyHorizontalGrid(
                            rows = GridCells.Fixed(2),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(92.dp)
                        ) {
                            items(inboxItems, key = { it.id }) { chip ->
                                val isSelected = selectedInboxId == chip.id
                                var chipRootPos by remember { mutableStateOf(Offset.Zero) }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) KairoPrimary.copy(alpha = 0.2f) else KairoSurfaceContainerLow,
                                    border = BorderStroke(
                                        if (isSelected) 1.5.dp else 1.dp,
                                        if (isSelected) KairoPrimary else KairoOutlineVariant.copy(alpha = 0.22f)
                                    ),
                                    modifier = Modifier
                                        .height(42.dp)
                                        .widthIn(min = 120.dp, max = 230.dp)
                                        .onGloballyPositioned { chipRootPos = it.positionInRoot() }
                                        .clickable {
                                            selectedInboxId = if (isSelected) null else chip.id
                                        }
                                        .pointerInput(chip.id) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { offset ->
                                                    onDragActiveChange(true)
                                                    activeDrag = ActiveDragPayload.InboxChip(chip)
                                                    dragFingerRoot = chipRootPos + offset
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragFingerRoot += dragAmount
                                                },
                                                onDragEnd = { finishDrag() },
                                                onDragCancel = {
                                                    activeDrag = null
                                                    onDragActiveChange(false)
                                                }
                                            )
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.DragIndicator,
                                            null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = chip.title,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (isSelected) KairoPrimary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        IconButton(
                                            onClick = {
                                                editingInboxChip = chip
                                                editChipTitle = chip.title
                                                editChipNotes = chip.notes.orEmpty()
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(Icons.Default.Edit, "Edit", tint = KairoPrimary, modifier = Modifier.size(13.dp))
                                        }
                                        IconButton(
                                            onClick = {
                                                if (selectedInboxId == chip.id) selectedInboxId = null
                                                ManageRepository.deleteInboxItem(chip.id)
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(Icons.Default.Close, "Delete", tint = KairoHighUrgent, modifier = Modifier.size(13.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // =================================================================
            // BOTTOM SECTION: SPLIT TASKS ZONE (LEFT) | DRAGGABLE DIVIDER | LISTS (RIGHT)
            // =================================================================
            val density = LocalDensity.current
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .padding(bottom = 8.dp)
            ) {
                val containerMaxWidth = maxWidth
                val totalWidthPx = with(density) { containerMaxWidth.toPx() }.coerceAtLeast(1f)

                Row(modifier = Modifier.fillMaxSize()) {
                    // LEFT PANE: TASKS DROP BOX & ACCORDION SECTIONS
                    ManageTaskZone(
                        allTasks = allTasks,
                        stagedTasks = stagedTasks,
                        stagedTaskMoves = stagedTaskMoves,
                        openedTaskSections = openedTaskSections,
                        expandedTaskSection = expandedTaskSection,
                        savingTaskSections = savingTaskSections,
                        selectedInboxTitle = selectedInboxItem?.title,
                        isDropBoxHighlighted = isHoveringTaskDropBox,
                        hoveredSection = hoveredTaskSection,
                        isDraggingTask = activeDrag is ActiveDragPayload.TaskRow,
                        isDraggingAnySchedulable = activeDrag != null,
                        onDropBoxBoundsChanged = { taskDropBoxBounds = it },
                        onSectionBoundsChanged = { sec, rect -> taskSectionBoundsMap[sec] = rect },
                        onQuickTargetBoundsChanged = { sec, rect -> taskQuickTargetBoundsMap[sec] = rect },
                        onTapDropBox = {
                            selectedInboxItem?.let {
                                pendingScheduleTarget = PendingScheduleTarget.FromInbox(
                                    it,
                                    expandedTaskSection ?: ManageTaskSection.TODAY
                                )
                            }
                        },
                        onToggleSection = { ManageRepository.toggleExpandedTaskSection(it) },
                        onSaveSection = { sec ->
                            scope.launch {
                                val ok = ManageRepository.saveTaskSection(sec)
                                if (ok) {
                                    Toast.makeText(context, "Saved ${sec.label} tasks", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onDiscardSection = { sec ->
                            ManageRepository.discardTaskSection(sec)
                            Toast.makeText(context, "Discarded unsaved ${sec.label} tasks", Toast.LENGTH_SHORT).show()
                        },
                        onToggleCompletion = { row ->
                            if (row.isStaged) {
                                ManageRepository.updateStagedTask(row.id, isCompleted = !row.isCompleted)
                            } else {
                                TaskRepository.toggleTaskCompletion(row.id)
                            }
                        },
                        onQuickScheduleRow = { row ->
                            pendingScheduleTarget = PendingScheduleTarget.RescheduleTask(row, row.section)
                        },
                        onShowDetails = { taskDetailsRow = it },
                        onEditRow = { editTaskRow = it },
                        onAddSubtaskRow = { addSubtaskParentTaskRow = it },
                        onAdjustParentRow = { adjustTaskParentRow = it },
                        onReturnStagedToInbox = { ManageRepository.returnStagedTaskToInbox(it) },
                        onDeleteRow = { deleteTaskModalRow = it },
                        onStartTaskDrag = { row, initialPos ->
                            onDragActiveChange(true)
                            activeDrag = ActiveDragPayload.TaskRow(row)
                            dragFingerRoot = initialPos
                        },
                        onUpdateTaskDrag = { delta -> dragFingerRoot += delta },
                        onEndTaskDrag = { finishDrag() },
                        modifier = Modifier
                            .width(containerMaxWidth * splitRatio)
                            .fillMaxHeight()
                    )

                    // DRAGGABLE VERTICAL DIVIDER (Red-circled handle)
                    Box(
                        modifier = Modifier
                            .width(14.dp)
                            .fillMaxHeight()
                            .pointerInput(totalWidthPx) {
                                detectHorizontalDragGestures(
                                    onDragStart = { isDraggingDivider = true },
                                    onDragEnd = {
                                        isDraggingDivider = false
                                        ManageRepository.saveSplitRatio(splitRatio)
                                    },
                                    onDragCancel = { isDraggingDivider = false },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        splitRatio = (splitRatio + dragAmount / totalWidthPx).coerceIn(0.25f, 0.72f)
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(if (isDraggingDivider) 72.dp else 48.dp)
                                .clip(RoundedCornerShape(100.dp))
                                .background(
                                    if (isDraggingDivider) KairoPrimary
                                    else KairoOutlineVariant.copy(alpha = 0.55f)
                                )
                        )
                    }

                    // RIGHT PANE: NORMAL TARGET LISTS HORIZONTAL WORKSPACE
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Layers, null, tint = KairoPrimary, modifier = Modifier.size(15.dp))
                                Text(
                                    text = "Lists (${buckets.size})",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = {
                                        isSearchActive = !isSearchActive
                                        if (!isSearchActive) searchQuery = ""
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Search,
                                        "Search",
                                        tint = if (isSearchActive) KairoPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                Surface(
                                    onClick = { showAddBucketDialog = true },
                                    shape = RoundedCornerShape(9.dp),
                                    color = KairoPrimary.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, KairoPrimary.copy(alpha = 0.45f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(Icons.Default.Add, null, tint = KairoPrimary, modifier = Modifier.size(14.dp))
                                        Text("Add", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = KairoPrimary)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        if (filteredBuckets.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = KairoSurfaceContainerLow,
                                    border = BorderStroke(1.dp, KairoOutlineVariant.copy(alpha = 0.2f)),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(14.dp)) {
                                        Text(
                                            text = if (buckets.isEmpty()) "Tap + Add to pick lists from Lists tab"
                                            else "No open lists match \"$searchQuery\"",
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            ) {
                    items(filteredBuckets, key = { it.bucketId }) { bucket ->
                        val listObj = listById[bucket.listId]
                        val targetItemObj = if (bucket.targetType == "item") itemById[bucket.targetId] else null
                        val breadcrumb = if (targetItemObj != null) {
                            ListRepository.getBreadcrumbPath(targetItemObj.id, allListItems).joinToString(" › ")
                        } else null
                        val isSavingAnim = savingAnimatingBucketIds.contains(bucket.bucketId)

                        AnimatedVisibility(
                            visible = !isSavingAnim,
                            exit = fadeOut(tween(220)) + shrinkHorizontally(tween(220)) + scaleOut(tween(220))
                        ) {
                            ManageBucketCard(
                                bucket = bucket,
                                listObj = listObj,
                                targetItemObj = targetItemObj,
                                breadcrumb = breadcrumb,
                                allListItems = allListItems,
                                isDropTargetHighlighted = hoveredBucketId == bucket.bucketId,
                                selectedInboxTitle = selectedInboxItem?.title,
                                onBoundsChanged = { rect -> bucketBoundsMap[bucket.bucketId] = rect },
                                onTapDropHere = {
                                    selectedInboxItem?.let {
                                        ManageRepository.transferInboxToBucket(it.id, bucket.bucketId)
                                        selectedInboxId = null
                                    }
                                },
                                onSaveBucket = { existingDirectChildren ->
                                    if (!savingAnimatingBucketIds.contains(bucket.bucketId)) {
                                        val label = if (bucket.targetType == "item") targetItemObj?.title ?: "Parent" else listObj?.name ?: "List"
                                        savingAnimatingBucketIds = savingAnimatingBucketIds + bucket.bucketId
                                        scope.launch {
                                            delay(230L)
                                            val saved = ManageRepository.saveBucket(bucket.bucketId, existingDirectChildren)
                                            bucketBoundsMap.remove(bucket.bucketId)
                                            savingAnimatingBucketIds = savingAnimatingBucketIds - bucket.bucketId
                                            if (saved) {
                                                Toast.makeText(context, "Saved \"$label\" to Lists tab", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                },
                                onDiscardBucket = {
                                    ManageRepository.discardBucket(bucket.bucketId)
                                    bucketBoundsMap.remove(bucket.bucketId)
                                    Toast.makeText(context, "Discarded & returned tasks to Brain Dump", Toast.LENGTH_SHORT).show()
                                },
                                onReorderRows = { orderedIds ->
                                    ManageRepository.reorderBucketItems(bucket.bucketId, orderedIds)
                                },
                                onToggleCompletion = { row ->
                                    if (row.isStaged) {
                                        ManageRepository.updateStagedItem(
                                            bucketId = bucket.bucketId,
                                            stagedId = row.id,
                                            isCompleted = !row.isCompleted
                                        )
                                    } else {
                                        ListRepository.toggleItemCompleted(row.id)
                                    }
                                },
                                onShowDetails = { row -> detailsTarget = bucket.bucketId to row },
                                onEditRow = { row -> editTarget = bucket.bucketId to row },
                                onAddSubtasksToRow = { row ->
                                    if (row.subtaskCount == 0) {
                                        promoteTarget = bucket.bucketId to row
                                    } else {
                                        multiAddStagedTarget = bucket.bucketId to row
                                    }
                                },
                                onAdjustParentRow = { row ->
                                    if (row.isStaged) {
                                        adjustStagedTarget = bucket.bucketId to row
                                    } else if (row.existing != null) {
                                        adjustExistingTarget = row.existing
                                    }
                                },
                                onDeleteRow = { row ->
                                    if (row.isStaged) {
                                        ManageRepository.deleteStagedItem(bucket.bucketId, row.id)
                                    } else {
                                        ListRepository.deleteListItem(row.id, deleteSubtasks = true)
                                    }
                                },
                                onStartCrossDrag = { row, bId, initialPos ->
                                    onDragActiveChange(true)
                                    activeDrag = ActiveDragPayload.StagedRow(row, bId)
                                    dragFingerRoot = initialPos
                                },
                                onUpdateCrossDrag = { delta -> dragFingerRoot += delta },
                                onEndCrossDrag = { finishDrag() },
                                modifier = Modifier.fillMaxHeight()
                            )
                        }
                    }
                }
            }
                    }
                }
            }
        }

        // Floating Drag Preview Overlay
        activeDrag?.let { payload ->
            val dragTitle = when (payload) {
                is ActiveDragPayload.InboxChip -> payload.item.title
                is ActiveDragPayload.StagedRow -> payload.row.title
                is ActiveDragPayload.TaskRow -> payload.row.title
            }
            val localOffset = dragFingerRoot - containerRootOffset
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = KairoPrimary,
                shadowElevation = 14.dp,
                modifier = Modifier
                    .zIndex(50f)
                    .offset {
                        IntOffset(
                            (localOffset.x - 110f).roundToInt(),
                            (localOffset.y - 60f).roundToInt()
                        )
                    }
                    .shadow(12.dp, RoundedCornerShape(12.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.DragIndicator, null, tint = Color(0xFF1E1F26), modifier = Modifier.size(15.dp))
                    Text(
                        text = dragTitle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E1F26),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    // ==================== DIALOGS ====================

    if (showSettingsDialog) {
        SettingsDialog(onDismissRequest = { showSettingsDialog = false })
    }

    if (showMultiAddInboxDialog) {
        AddMultipleItemsDialog(
            parentItem = null,
            listName = "Brain Dump",
            onDismiss = { showMultiAddInboxDialog = false },
            onConfirm = { titles ->
                ManageRepository.addInboxItems(titles)
                showMultiAddInboxDialog = false
            }
        )
    }

    if (editingInboxChip != null) {
        AlertDialog(
            onDismissRequest = { editingInboxChip = null },
            containerColor = KairoSurfaceContainer,
            title = { Text("Edit Brain Dump Item", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editChipTitle,
                        onValueChange = { editChipTitle = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editChipNotes,
                        onValueChange = { editChipNotes = it },
                        label = { Text("Notes (Optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        editingInboxChip?.let {
                            ManageRepository.updateInboxItem(it.id, editChipTitle, editChipNotes)
                        }
                        editingInboxChip = null
                    },
                    enabled = editChipTitle.trim().isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                OutlinedButton(onClick = { editingInboxChip = null }) { Text("Cancel") }
            }
        )
    }

    if (showAddBucketDialog) {
        AddListToManageDialog(
            lists = allLists,
            items = allListItems,
            alreadyOpenKeys = alreadyOpenKeys,
            onDismiss = { showAddBucketDialog = false },
            onPickExisting = { targetType, targetId, listId ->
                ManageRepository.openBucket(targetType, targetId, listId, isNewlyCreated = false)
            },
            onCreateNew = { name, iconName, isUnderParent, parentListId, parentItemId ->
                if (!isUnderParent) {
                    val created = ListRepository.createList(name, iconName)
                    ManageRepository.openBucket("list", created.id, created.id, isNewlyCreated = true)
                } else if (parentListId != null) {
                    val createdItem = ListRepository.addListItem(
                        listId = parentListId,
                        title = name,
                        iconName = iconName,
                        parentId = parentItemId
                    )
                    ManageRepository.openBucket("item", createdItem.id, parentListId, isNewlyCreated = true)
                }
            }
        )
    }

    detailsTarget?.let { (bucketId, row) ->
        val synthetic = toSyntheticItem(bucketId, row)
        val ownerName = listById[synthetic.listId]?.name ?: "List"
        ListItemDetailsBottomSheet(
            item = synthetic,
            allItemsInList = allListItems.filter { it.listId == synthetic.listId },
            listName = ownerName,
            onDismiss = { detailsTarget = null }
        )
    }

    editTarget?.let { (bucketId, row) ->
        val synthetic = toSyntheticItem(bucketId, row)
        EditListItemDialog(
            item = synthetic,
            hasSubtasks = row.subtaskCount > 0,
            onDismiss = { editTarget = null },
            onConfirm = { updatedTitle, updatedIconName, updatedNotes, updatedTargetDate, updatedTargetDateMillis, updatedSublistStyle ->
                if (row.isStaged) {
                    ManageRepository.updateStagedItem(
                        bucketId = bucketId,
                        stagedId = row.id,
                        title = updatedTitle,
                        iconName = updatedIconName,
                        notes = updatedNotes
                    )
                } else {
                    ListRepository.updateListItem(
                        synthetic.copy(
                            title = updatedTitle,
                            iconName = updatedIconName,
                            notes = updatedNotes,
                            targetDate = updatedTargetDate,
                            targetDateMillis = updatedTargetDateMillis,
                            sublistStyle = updatedSublistStyle
                        )
                    )
                }
                editTarget = null
            }
        )
    }

    promoteTarget?.let { (bucketId, row) ->
        val synthetic = toSyntheticItem(bucketId, row)
        AddSubtasksToLeafDialog(
            leafItem = synthetic,
            onDismiss = { promoteTarget = null },
            onConfirm = { updatedTitle, updatedIconName, subtasks, sublistStyle ->
                if (row.isStaged) {
                    ManageRepository.promoteStagedItemWithSubtasks(
                        bucketId = bucketId,
                        stagedId = row.id,
                        updatedTitle = updatedTitle,
                        updatedIconName = updatedIconName,
                        subtaskTitles = subtasks
                    )
                } else {
                    ListRepository.convertLeafToParentWithSubtasks(
                        itemId = row.id,
                        updatedTitle = updatedTitle,
                        updatedIconName = updatedIconName,
                        subtaskTitles = subtasks,
                        sublistStyle = sublistStyle
                    )
                }
                promoteTarget = null
            }
        )
    }

    multiAddStagedTarget?.let { (bucketId, row) ->
        val synthetic = toSyntheticItem(bucketId, row)
        AddMultipleItemsDialog(
            parentItem = synthetic,
            listName = listById[synthetic.listId]?.name ?: "List",
            onDismiss = { multiAddStagedTarget = null },
            onConfirm = { titles ->
                if (row.isStaged) {
                    ManageRepository.addSubtasksToStagedParent(bucketId, row.id, titles)
                } else {
                    ManageRepository.addStagedSubtaskToExistingParent(bucketId, row.id, titles)
                }
                multiAddStagedTarget = null
            }
        )
    }

    adjustExistingTarget?.let { existingItem ->
        AdjustParentListItemDialog(
            item = existingItem,
            allItemsInList = allListItems.filter { it.listId == existingItem.listId },
            onDismiss = { adjustExistingTarget = null },
            onMoveConfirmed = { newParentId, moveSubtasks ->
                ListRepository.adjustItemParent(existingItem.id, newParentId, moveSubtasks)
                adjustExistingTarget = null
            },
            onConvertToStandalone = {
                ListRepository.convertItemToStandaloneList(existingItem.id)
                adjustExistingTarget = null
            }
        )
    }

    adjustStagedTarget?.let { (bucketId, row) ->
        AlertDialog(
            onDismissRequest = { adjustStagedTarget = null },
            containerColor = KairoSurfaceContainerHigh,
            title = { Text("Move \"${row.title}\"", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        Surface(
                            onClick = {
                                ManageRepository.returnStagedToInbox(bucketId, row.id)
                                adjustStagedTarget = null
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = KairoSurfaceContainerLow,
                            border = BorderStroke(1.dp, KairoPrimary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.ArrowUpward, null, tint = KairoPrimary, modifier = Modifier.size(16.dp))
                                Text("Return to Brain Dump (Top Tray)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = KairoPrimary)
                            }
                        }
                    }
                    items(buckets.filter { it.bucketId != bucketId }, key = { it.bucketId }) { other ->
                        val title = if (other.targetType == "item") itemById[other.targetId]?.title ?: "Parent" else listById[other.targetId]?.name ?: "List"
                        Surface(
                            onClick = {
                                ManageRepository.moveStagedBetweenBuckets(row.id, bucketId, other.bucketId)
                                adjustStagedTarget = null
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = KairoSurfaceContainerLow,
                            border = BorderStroke(1.dp, KairoOutlineVariant.copy(alpha = 0.2f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.AccountTree, null, tint = KairoPrimary, modifier = Modifier.size(16.dp))
                                Text("Move to $title", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                OutlinedButton(onClick = { adjustStagedTarget = null }) { Text("Cancel") }
            }
        )
    }

    // ==================== TASKS ZONE DIALOGS ====================

    pendingScheduleTarget?.let { target ->
        val (titleText, initSec, initMs, initTime) = when (target) {
            is PendingScheduleTarget.FromInbox -> listOf(target.item.title, target.preferredSection, null, null)
            is PendingScheduleTarget.FromListStaged -> listOf(target.row.title, target.preferredSection, null, null)
            is PendingScheduleTarget.RescheduleTask -> listOf(target.row.title, target.preferredSection, target.row.dueDateMillis, target.row.dueTime)
        }
        ScheduleManageTaskDialog(
            taskTitle = titleText as String,
            initialSection = initSec as ManageTaskSection,
            initialDueDateMillis = initMs as Long?,
            initialTime = initTime as String?,
            onDismiss = { pendingScheduleTarget = null },
            onConfirm = { sched ->
                when (target) {
                    is PendingScheduleTarget.FromInbox -> {
                        ManageRepository.transferInboxToTaskSection(
                            inboxId = target.item.id,
                            section = sched.section,
                            dueDate = sched.dueDate,
                            dueDateMillis = sched.dueDateMillis,
                            dueTime = sched.dueTime
                        )
                        if (selectedInboxId == target.item.id) selectedInboxId = null
                    }
                    is PendingScheduleTarget.FromListStaged -> {
                        ManageRepository.transferListStagedToTaskSection(
                            fromBucketId = target.bucketId,
                            stagedId = target.row.id,
                            section = sched.section,
                            dueDate = sched.dueDate,
                            dueDateMillis = sched.dueDateMillis,
                            dueTime = sched.dueTime
                        )
                    }
                    is PendingScheduleTarget.RescheduleTask -> {
                        ManageRepository.moveTaskBetweenManageSections(
                            taskId = target.row.id,
                            isStaged = target.row.isStaged,
                            targetSection = sched.section,
                            dueDate = sched.dueDate,
                            dueDateMillis = sched.dueDateMillis,
                            dueTime = sched.dueTime
                        )
                    }
                }
                pendingScheduleTarget = null
            }
        )
    }

    taskDetailsRow?.let { row ->
        val synthetic = toSyntheticTask(row)
        TaskDetailsBottomSheet(
            task = synthetic,
            onDismiss = { taskDetailsRow = null },
            onEditClicked = {
                taskDetailsRow = null
                editTaskRow = row
            }
        )
    }

    editTaskRow?.let { row ->
        val synthetic = toSyntheticTask(row)
        EditTaskDialog(
            task = synthetic,
            onDismiss = { editTaskRow = null },
            onConfirm = { title, notes, priority, dueDate, dueDateMillis, dueTime, location, attachmentName, attachmentUri, alarmToneUri, alarmToneTitle, repeatType, repeatDays, repeatDates, latitude, longitude, locationRadius ->
                if (row.isStaged) {
                    val lower = dueDate.lowercase()
                    val sec = when {
                        lower.contains("tomorrow") -> ManageTaskSection.TOMORROW
                        lower.contains("today") -> ManageTaskSection.TODAY
                        else -> ManageTaskSection.UPCOMING
                    }
                    ManageRepository.updateStagedTask(
                        stagedTaskId = row.id,
                        title = title,
                        notes = notes,
                        priority = priority.name,
                        dueDate = dueDate,
                        dueDateMillis = dueDateMillis,
                        dueTime = dueTime,
                        section = sec,
                        clearDueTime = dueTime == null
                    )
                } else {
                    TaskRepository.updateTask(
                        synthetic.copy(
                            title = title,
                            notes = notes,
                            priority = priority,
                            dueDate = dueDate,
                            dueDateMillis = dueDateMillis,
                            dueTime = dueTime,
                            location = location,
                            attachmentName = attachmentName,
                            attachmentUri = attachmentUri,
                            alarmToneUri = alarmToneUri,
                            alarmToneTitle = alarmToneTitle,
                            repeatType = repeatType,
                            repeatDays = repeatDays,
                            repeatDates = repeatDates,
                            latitude = latitude,
                            longitude = longitude,
                            locationRadius = locationRadius,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
                editTaskRow = null
            }
        )
    }

    addSubtaskParentTaskRow?.let { parentRow ->
        val parentSynthetic = toSyntheticTask(parentRow)
        CreateTaskDialog(
            parentTask = parentSynthetic,
            onDismiss = { addSubtaskParentTaskRow = null },
            onConfirm = { title, notes, priority, dueDate, dueDateMillis, dueTime, location, attachmentName, attachmentUri, alarmToneUri, alarmToneTitle, repeatType, repeatDays, repeatDates, parentId, latitude, longitude, locationRadius ->
                if (parentRow.isStaged) {
                    ManageRepository.addSubtaskToStagedTask(
                        parentStagedTaskId = parentRow.id,
                        title = title,
                        notes = notes,
                        priority = priority.name,
                        dueDate = dueDate.ifBlank { parentRow.dueDate },
                        dueDateMillis = dueDateMillis ?: parentRow.dueDateMillis,
                        dueTime = dueTime,
                        section = parentRow.section
                    )
                } else {
                    val now = System.currentTimeMillis()
                    TaskRepository.addTask(
                        Task(
                            id = UUID.randomUUID().toString(),
                            title = title,
                            notes = notes,
                            priority = priority,
                            dueDate = dueDate,
                            dueDateMillis = dueDateMillis ?: DateUtils.parseDueDateMillis(dueDate, now),
                            dueTime = dueTime,
                            location = location,
                            attachmentName = attachmentName,
                            attachmentUri = attachmentUri,
                            alarmToneUri = alarmToneUri,
                            alarmToneTitle = alarmToneTitle,
                            repeatType = repeatType,
                            repeatDays = repeatDays,
                            repeatDates = repeatDates,
                            parentId = parentId ?: parentRow.id,
                            latitude = latitude,
                            longitude = longitude,
                            locationRadius = locationRadius
                        )
                    )
                }
                addSubtaskParentTaskRow = null
            }
        )
    }

    adjustTaskParentRow?.let { row ->
        if (!row.isStaged && row.existing != null) {
            AdjustParentDialog(
                task = row.existing,
                allTasks = allTasks,
                onDismiss = { adjustTaskParentRow = null },
                onMoveConfirmed = { newParentId, moveSubtasks ->
                    TaskRepository.moveTask(row.existing.id, newParentId, moveSubtasks)
                    adjustTaskParentRow = null
                }
            )
        } else {
            AlertDialog(
                onDismissRequest = { adjustTaskParentRow = null },
                containerColor = KairoSurfaceContainerHigh,
                title = { Text("Move \"${row.title}\"", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            onClick = {
                                ManageRepository.returnStagedTaskToInbox(row.id)
                                adjustTaskParentRow = null
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = KairoSurfaceContainerLow,
                            border = BorderStroke(1.dp, KairoPrimary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.ArrowUpward, null, tint = KairoPrimary, modifier = Modifier.size(16.dp))
                                Text("Return to Brain Dump", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = KairoPrimary)
                            }
                        }
                        ManageTaskSection.entries.forEach { sec ->
                            Surface(
                                onClick = {
                                    if (sec == ManageTaskSection.UPCOMING) {
                                        adjustTaskParentRow = null
                                        pendingScheduleTarget = PendingScheduleTarget.RescheduleTask(row, sec)
                                    } else {
                                        val sched = buildAndroidSectionScheduleKeepTime(sec, row.dueTime)
                                        ManageRepository.moveTaskBetweenManageSections(
                                            taskId = row.id,
                                            isStaged = true,
                                            targetSection = sched.section,
                                            dueDate = sched.dueDate,
                                            dueDateMillis = sched.dueDateMillis,
                                            dueTime = sched.dueTime
                                        )
                                        adjustTaskParentRow = null
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = KairoSurfaceContainerLow,
                                border = BorderStroke(1.dp, KairoOutlineVariant.copy(alpha = 0.2f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.AccountTree, null, tint = KairoPrimary, modifier = Modifier.size(16.dp))
                                    Text("Move to ${sec.label}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    OutlinedButton(onClick = { adjustTaskParentRow = null }) { Text("Cancel") }
                }
            )
        }
    }

    deleteTaskModalRow?.let { row ->
        if (!row.isStaged && row.existing != null) {
            DeleteTaskConfirmDialog(
                task = row.existing,
                hasSubtasks = row.subtaskCount > 0,
                onDismiss = { deleteTaskModalRow = null },
                onConfirmDelete = { cascade ->
                    TaskRepository.deleteTaskWithSubtasks(row.existing.id, cascade)
                    deleteTaskModalRow = null
                }
            )
        } else {
            AlertDialog(
                onDismissRequest = { deleteTaskModalRow = null },
                containerColor = KairoSurfaceContainerHigh,
                title = { Text("Delete staged task?", fontWeight = FontWeight.Bold) },
                text = { Text("Remove \"${row.title}\" from Manage?") },
                confirmButton = {
                    Button(
                        onClick = {
                            ManageRepository.deleteStagedTask(row.id)
                            deleteTaskModalRow = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = KairoHighUrgent)
                    ) { Text("Delete", color = Color.White) }
                },
                dismissButton = {
                    OutlinedButton(onClick = { deleteTaskModalRow = null }) { Text("Cancel") }
                }
            )
        }
    }
}
