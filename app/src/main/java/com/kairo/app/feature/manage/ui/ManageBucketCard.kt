package com.kairo.app.feature.manage.ui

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MoveDown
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
import com.kairo.app.feature.lists.model.ListIconDisplay
import com.kairo.app.feature.lists.model.ListItem
import com.kairo.app.feature.lists.model.TaskList
import com.kairo.app.feature.manage.model.ManageBucket
import com.kairo.app.feature.manage.model.ManageStagedItem
import com.kairo.app.ui.theme.KairoHighUrgent
import com.kairo.app.ui.theme.KairoOutlineVariant
import com.kairo.app.ui.theme.KairoPrimary
import com.kairo.app.ui.theme.KairoSecondary
import com.kairo.app.ui.theme.KairoSurfaceContainer
import com.kairo.app.ui.theme.KairoSurfaceContainerHigh
import com.kairo.app.ui.theme.KairoSurfaceContainerLow

data class AndroidBucketRow(
    val id: String,
    val isStaged: Boolean,
    val staged: ManageStagedItem? = null,
    val existing: ListItem? = null,
    val title: String,
    val iconName: String,
    val isCompleted: Boolean,
    val notes: String?,
    val targetDate: String?,
    val subtaskCount: Int
)

@Composable
fun ManageBucketCard(
    bucket: ManageBucket,
    listObj: TaskList?,
    targetItemObj: ListItem?,
    breadcrumb: String?,
    allListItems: List<ListItem>,
    isDropTargetHighlighted: Boolean,
    selectedInboxTitle: String?,
    onBoundsChanged: (Rect) -> Unit,
    onTapDropHere: () -> Unit,
    onSaveBucket: (existingDirectChildren: List<ListItem>) -> Unit,
    onDiscardBucket: () -> Unit,
    onReorderRows: (orderedIds: List<String>) -> Unit,
    onToggleCompletion: (AndroidBucketRow) -> Unit,
    onShowDetails: (AndroidBucketRow) -> Unit,
    onEditRow: (AndroidBucketRow) -> Unit,
    onAddSubtasksToRow: (AndroidBucketRow) -> Unit,
    onAdjustParentRow: (AndroidBucketRow) -> Unit,
    onDeleteRow: (AndroidBucketRow) -> Unit,
    onStartCrossDrag: (row: AndroidBucketRow, bucketId: String, initialRootPos: Offset) -> Unit,
    onUpdateCrossDrag: (delta: Offset) -> Unit,
    onEndCrossDrag: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expandedParents by remember { mutableStateOf<Set<String>>(emptySet()) }
    val rootParentId = if (bucket.targetType == "item") bucket.targetId else null

    val existingDirectChildren = remember(allListItems, bucket.listId, rootParentId) {
        allListItems
            .filter { it.listId == bucket.listId && it.parentId == rootParentId }
            .sortedBy { it.position }
    }

    fun getChildrenForRow(rowId: String): List<AndroidBucketRow> {
        val stChildren = bucket.stagedItems
            .filter { it.parentId == rowId }
            .map { s ->
                AndroidBucketRow(
                    id = s.id,
                    isStaged = true,
                    staged = s,
                    title = s.title,
                    iconName = s.iconName,
                    isCompleted = s.isCompleted,
                    notes = s.notes,
                    targetDate = s.targetDate,
                    subtaskCount = bucket.stagedItems.count { it.parentId == s.id }
                )
            }
        val exChildren = allListItems
            .filter { it.parentId == rowId }
            .sortedBy { it.position }
            .map { e ->
                AndroidBucketRow(
                    id = e.id,
                    isStaged = false,
                    existing = e,
                    title = e.title,
                    iconName = e.iconName,
                    isCompleted = e.isCompleted,
                    notes = e.notes,
                    targetDate = e.targetDate,
                    subtaskCount = allListItems.count { it.parentId == e.id } +
                        bucket.stagedItems.count { it.parentId == e.id }
                )
            }
        return stChildren + exChildren
    }

    val orderedRows = remember(bucket.stagedItems, bucket.orderedItemIds, existingDirectChildren, allListItems) {
        val byId = LinkedHashMap<String, AndroidBucketRow>()
        bucket.stagedItems.filter { it.parentId == null }.forEach { s ->
            byId[s.id] = AndroidBucketRow(
                id = s.id,
                isStaged = true,
                staged = s,
                title = s.title,
                iconName = s.iconName,
                isCompleted = s.isCompleted,
                notes = s.notes,
                targetDate = s.targetDate,
                subtaskCount = bucket.stagedItems.count { it.parentId == s.id }
            )
        }
        existingDirectChildren.forEach { e ->
            byId[e.id] = AndroidBucketRow(
                id = e.id,
                isStaged = false,
                existing = e,
                title = e.title,
                iconName = e.iconName,
                isCompleted = e.isCompleted,
                notes = e.notes,
                targetDate = e.targetDate,
                subtaskCount = allListItems.count { it.parentId == e.id } +
                    bucket.stagedItems.count { it.parentId == e.id }
            )
        }

        val ordered = mutableListOf<AndroidBucketRow>()
        val seen = mutableSetOf<String>()
        bucket.orderedItemIds.forEach { id ->
            byId[id]?.let {
                ordered.add(it)
                seen.add(id)
            }
        }
        byId.values.filter { !seen.contains(it.id) && it.isStaged }.forEach {
            ordered.add(it)
            seen.add(it.id)
        }
        byId.values.filter { !seen.contains(it.id) }.forEach {
            ordered.add(it)
            seen.add(it.id)
        }
        ordered
    }

    val cardTitle = if (bucket.targetType == "item") {
        targetItemObj?.title ?: "Parent Item"
    } else {
        listObj?.name ?: "List"
    }
    val cardIcon = if (bucket.targetType == "item") {
        targetItemObj?.iconName ?: "list"
    } else {
        listObj?.iconName ?: "list"
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isDropTargetHighlighted) Color(0xFF15162B) else KairoSurfaceContainer,
        border = BorderStroke(
            width = if (isDropTargetHighlighted) 1.6.dp else 1.dp,
            color = if (isDropTargetHighlighted) KairoPrimary else KairoOutlineVariant.copy(alpha = 0.25f)
        ),
        modifier = modifier
            .width(296.dp)
            .fillMaxHeight()
            .onGloballyPositioned { coords ->
                onBoundsChanged(coords.boundsInRoot())
            }
    ) {
        Column(modifier = Modifier.fillMaxHeight()) {
            // Card Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(KairoPrimary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    ListIconDisplay(cardIcon, Modifier.size(17.dp), KairoPrimary, 16.sp)
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = cardTitle,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            if (!breadcrumb.isNullOrBlank()) append("$breadcrumb • ")
                            append("${bucket.stagedItems.size} new · ${existingDirectChildren.size} saved")
                        },
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Save Button
                Surface(
                    onClick = { onSaveBucket(existingDirectChildren) },
                    shape = RoundedCornerShape(8.dp),
                    color = KairoSecondary.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, KairoSecondary.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.Default.Check, null, tint = KairoSecondary, modifier = Modifier.size(13.dp))
                        Text("Save", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = KairoSecondary)
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Discard (X) Button
                Surface(
                    onClick = onDiscardBucket,
                    shape = RoundedCornerShape(8.dp),
                    color = KairoHighUrgent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, KairoHighUrgent.copy(alpha = 0.35f)),
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Close, "Discard", tint = KairoHighUrgent, modifier = Modifier.size(14.dp))
                    }
                }
            }

            HorizontalDivider(color = KairoOutlineVariant.copy(alpha = 0.16f))

            // Quick tap-to-drop pill when a top chip is selected
            if (!selectedInboxTitle.isNullOrBlank()) {
                Surface(
                    onClick = onTapDropHere,
                    shape = RoundedCornerShape(10.dp),
                    color = KairoPrimary.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, KairoPrimary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Default.MoveDown, null, tint = KairoPrimary, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Tap to move \"$selectedInboxTitle\" here",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KairoPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Vertically Scrollable Items List inside Card
            if (orderedRows.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Long-press & drag tasks here",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "or tap a top chip then tap here",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(orderedRows, key = { _, r -> r.id }) { idx, row ->
                        BucketItemRowCard(
                            row = row,
                            index = idx,
                            totalCount = orderedRows.size,
                            isExpanded = expandedParents.contains(row.id),
                            onToggleExpand = {
                                expandedParents = if (expandedParents.contains(row.id)) {
                                    expandedParents - row.id
                                } else {
                                    expandedParents + row.id
                                }
                            },
                            onMoveUp = {
                                if (idx > 0) {
                                    val ids = orderedRows.map { it.id }.toMutableList()
                                    val moved = ids.removeAt(idx)
                                    ids.add(idx - 1, moved)
                                    onReorderRows(ids)
                                }
                            },
                            onMoveDown = {
                                if (idx < orderedRows.lastIndex) {
                                    val ids = orderedRows.map { it.id }.toMutableList()
                                    val moved = ids.removeAt(idx)
                                    ids.add(idx + 1, moved)
                                    onReorderRows(ids)
                                }
                            },
                            onToggleCompletion = { onToggleCompletion(row) },
                            onShowDetails = { onShowDetails(row) },
                            onEdit = { onEditRow(row) },
                            onAddSubtask = { onAddSubtasksToRow(row) },
                            onAdjustParent = { onAdjustParentRow(row) },
                            onDelete = { onDeleteRow(row) },
                            onStartCrossDrag = { pos ->
                                if (row.isStaged) onStartCrossDrag(row, bucket.bucketId, pos)
                            },
                            onUpdateCrossDrag = onUpdateCrossDrag,
                            onEndCrossDrag = onEndCrossDrag,
                            childRows = if (row.subtaskCount > 0 && expandedParents.contains(row.id)) {
                                getChildrenForRow(row.id)
                            } else emptyList(),
                            onToggleChildCompletion = onToggleCompletion,
                            onShowChildDetails = onShowDetails,
                            onEditChild = onEditRow,
                            onAddSubtaskChild = onAddSubtasksToRow,
                            onAdjustParentChild = onAdjustParentRow,
                            onDeleteChild = onDeleteRow
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BucketItemRowCard(
    row: AndroidBucketRow,
    index: Int,
    totalCount: Int,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleCompletion: () -> Unit,
    onShowDetails: () -> Unit,
    onEdit: () -> Unit,
    onAddSubtask: () -> Unit,
    onAdjustParent: () -> Unit,
    onDelete: () -> Unit,
    onStartCrossDrag: (Offset) -> Unit,
    onUpdateCrossDrag: (Offset) -> Unit,
    onEndCrossDrag: () -> Unit,
    childRows: List<AndroidBucketRow>,
    onToggleChildCompletion: (AndroidBucketRow) -> Unit,
    onShowChildDetails: (AndroidBucketRow) -> Unit,
    onEditChild: (AndroidBucketRow) -> Unit,
    onAddSubtaskChild: (AndroidBucketRow) -> Unit,
    onAdjustParentChild: (AndroidBucketRow) -> Unit,
    onDeleteChild: (AndroidBucketRow) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var rowRootPos by remember { mutableStateOf(Offset.Zero) }
    val isParent = row.subtaskCount > 0

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (row.isStaged) Color(0xFF171826) else KairoSurfaceContainerLow,
            border = BorderStroke(
                1.dp,
                if (row.isStaged) KairoPrimary.copy(alpha = 0.35f) else KairoOutlineVariant.copy(alpha = 0.16f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { rowRootPos = it.positionInRoot() }
                .then(
                    if (row.isStaged) {
                        Modifier.pointerInput(row.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { offset -> onStartCrossDrag(rowRootPos + offset) },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    onUpdateCrossDrag(dragAmount)
                                },
                                onDragEnd = { onEndCrossDrag() },
                                onDragCancel = { onEndCrossDrag() }
                            )
                        }
                    } else Modifier
                )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (row.isStaged) {
                    Icon(
                        imageVector = Icons.Default.DragIndicator,
                        contentDescription = "Long-press drag across lists",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                }

                // Checkbox
                Surface(
                    onClick = onToggleCompletion,
                    shape = RoundedCornerShape(5.dp),
                    color = if (row.isCompleted) KairoPrimary else Color.Transparent,
                    border = BorderStroke(
                        1.4.dp,
                        if (row.isCompleted) KairoPrimary else Color.White.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.size(18.dp)
                ) {
                    if (row.isCompleted) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Check, null, tint = Color(0xFF1E1F26), modifier = Modifier.size(12.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                if (isParent) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(KairoPrimary.copy(alpha = 0.14f))
                            .clickable(onClick = onToggleExpand),
                        contentAlignment = Alignment.Center
                    ) {
                        ListIconDisplay(row.iconName, Modifier.size(13.dp), KairoPrimary, 12.sp)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = row.title,
                            fontSize = 12.sp,
                            fontWeight = if (isParent) FontWeight.Bold else FontWeight.Medium,
                            color = if (row.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            textDecoration = if (row.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (row.isStaged) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFF38BDF8).copy(alpha = 0.15f),
                                border = BorderStroke(0.8.dp, Color(0xFF38BDF8).copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "New",
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF38BDF8),
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    if (isParent) {
                        Text(
                            text = "${row.subtaskCount} subtask(s)",
                            fontSize = 9.5.sp,
                            color = KairoPrimary
                        )
                    }
                }

                if (isParent) {
                    IconButton(onClick = onToggleExpand, modifier = Modifier.size(22.dp)) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = KairoPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                // 3-dots Menu matching Lists Tab (with Reorder Up/Down)
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(24.dp)) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Item Actions",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        modifier = Modifier.background(KairoSurfaceContainerHigh)
                    ) {
                        DropdownMenuItem(
                            text = { Text("Details") },
                            leadingIcon = { Icon(Icons.Default.Info, null, tint = KairoPrimary) },
                            onClick = {
                                menuExpanded = false
                                onShowDetails()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Edit") },
                            leadingIcon = { Icon(Icons.Default.Edit, null, tint = KairoPrimary) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Add Subtask") },
                            leadingIcon = { Icon(Icons.Default.Add, null, tint = KairoPrimary) },
                            onClick = {
                                menuExpanded = false
                                onAddSubtask()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Adjust Parent") },
                            leadingIcon = { Icon(Icons.Default.AccountTree, null, tint = KairoPrimary) },
                            onClick = {
                                menuExpanded = false
                                onAdjustParent()
                            }
                        )
                        if (index > 0) {
                            DropdownMenuItem(
                                text = { Text("Move Up") },
                                leadingIcon = { Icon(Icons.Default.ArrowUpward, null, tint = KairoPrimary) },
                                onClick = {
                                    menuExpanded = false
                                    onMoveUp()
                                }
                            )
                        }
                        if (index < totalCount - 1) {
                            DropdownMenuItem(
                                text = { Text("Move Down") },
                                leadingIcon = { Icon(Icons.Default.ArrowDownward, null, tint = KairoPrimary) },
                                onClick = {
                                    menuExpanded = false
                                    onMoveDown()
                                }
                            )
                        }
                        HorizontalDivider(color = KairoOutlineVariant.copy(alpha = 0.2f))
                        DropdownMenuItem(
                            text = { Text("Delete", color = KairoHighUrgent) },
                            leadingIcon = { Icon(Icons.Default.DeleteOutline, null, tint = KairoHighUrgent) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }

        // Expanded nested subtasks inside this bucket
        if (isExpanded && childRows.isNotEmpty()) {
            Column(
                modifier = Modifier.padding(start = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                childRows.forEachIndexed { cIdx, child ->
                    BucketItemRowCard(
                        row = child,
                        index = cIdx,
                        totalCount = childRows.size,
                        isExpanded = false,
                        onToggleExpand = {},
                        onMoveUp = {},
                        onMoveDown = {},
                        onToggleCompletion = { onToggleChildCompletion(child) },
                        onShowDetails = { onShowChildDetails(child) },
                        onEdit = { onEditChild(child) },
                        onAddSubtask = { onAddSubtaskChild(child) },
                        onAdjustParent = { onAdjustParentChild(child) },
                        onDelete = { onDeleteChild(child) },
                        onStartCrossDrag = {},
                        onUpdateCrossDrag = {},
                        onEndCrossDrag = {},
                        childRows = emptyList(),
                        onToggleChildCompletion = onToggleChildCompletion,
                        onShowChildDetails = onShowChildDetails,
                        onEditChild = onEditChild,
                        onAddSubtaskChild = onAddSubtaskChild,
                        onAdjustParentChild = onAdjustParentChild,
                        onDeleteChild = onDeleteChild
                    )
                }
            }
        }
    }
}
