package com.kairo.app.feature.lists.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import com.kairo.app.feature.sync.SyncManager
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import com.kairo.app.feature.lists.data.ListRepository
import com.kairo.app.feature.lists.model.ListIconCatalog
import com.kairo.app.feature.lists.model.ListIconDisplay
import com.kairo.app.feature.lists.model.ListItem
import com.kairo.app.feature.lists.model.LockedTargetInfo
import com.kairo.app.feature.lists.model.ShareTargetType
import com.kairo.app.feature.lists.model.SublistStyle
import com.kairo.app.feature.lists.ui.AddMultipleItemsDialog
import com.kairo.app.feature.lists.ui.AdjustParentListDialog
import com.kairo.app.ui.components.AppHeader
import com.kairo.app.ui.components.SettingsDialog
import com.kairo.app.ui.theme.KairoBackground
import com.kairo.app.ui.theme.KairoError
import com.kairo.app.ui.theme.KairoHighUrgent
import com.kairo.app.ui.theme.KairoOutlineVariant
import com.kairo.app.ui.theme.KairoPrimary
import com.kairo.app.ui.theme.KairoSecondary
import com.kairo.app.ui.theme.KairoSurfaceContainer
import com.kairo.app.ui.theme.KairoSurfaceContainerHigh
import com.kairo.app.ui.theme.KairoSurfaceContainerLow

@Composable
fun ListDetailScreen(
    listId: String,
    initialDrillDownItemId: String? = null,
    onBack: () -> Unit
) {
    val allListsWithStats by ListRepository.listsWithStats.collectAsState()
    val allItems by ListRepository.items.collectAsState()
    val lockedListPins by ListRepository.lockedListPins.collectAsState()
    val unlockedListIds by ListRepository.unlockedListIds.collectAsState()

    val isListLocked = lockedListPins.containsKey(listId) && !unlockedListIds.contains(listId)
    val hasPin = lockedListPins.containsKey(listId)
    var detailPinDialogMode by remember { mutableStateOf<PinDialogMode?>(null) }
    var detailPinTarget by remember { mutableStateOf<LockedTargetInfo?>(null) }
    var detailPinPendingExpandId by remember { mutableStateOf<String?>(null) }
    var detailPinPendingDrillItem by remember { mutableStateOf<ListItem?>(null) }
    var shareTarget by remember { mutableStateOf<ShareTargetInfo?>(null) }

    val currentListStats = allListsWithStats.find { it.list.id == listId }
    val currentList = currentListStats?.list

    if (currentList == null) {
        onBack()
        return
    }

    val listItems = remember(allItems, listId) {
        allItems.filter { it.listId == listId }
    }

    // Breadcrumb navigation stack for infinite hierarchy drill-down
    val breadcrumbStack = remember { mutableStateListOf<ListItem>() }

    // Keep breadcrumb stack synchronized with updated items state
    LaunchedEffect(listItems) {
        if (listItems.isNotEmpty()) {
            val validIds = listItems.map { it.id }.toSet()
            val iter = breadcrumbStack.listIterator()
            while (iter.hasNext()) {
                if (!validIds.contains(iter.next().id)) {
                    iter.remove()
                }
            }
        }
    }

    // Support deep-linking to an item (from global search or external link)
    LaunchedEffect(initialDrillDownItemId, listItems) {
        if (initialDrillDownItemId != null && breadcrumbStack.isEmpty()) {
            val target = listItems.find { it.id == initialDrillDownItemId }
            if (target != null) {
                val ancestors = ListRepository.getAncestorItems(target.id, listItems)
                breadcrumbStack.addAll(ancestors)
                val hasSubtasks = listItems.any { it.parentId == target.id }
                if (hasSubtasks) {
                    breadcrumbStack.add(target)
                }
            }
        }
    }

    val currentParent = remember(breadcrumbStack.toList(), listItems) {
        breadcrumbStack.lastOrNull()?.let { last -> listItems.find { it.id == last.id } }
    }

    val activeDetailLockTarget = remember(currentList, breadcrumbStack.toList(), lockedListPins, unlockedListIds) {
        if (isListLocked) {
            LockedTargetInfo(isList = true, id = currentList.id, title = currentList.name, listId = currentList.id)
        } else {
            breadcrumbStack.firstOrNull { crumb ->
                lockedListPins.containsKey(crumb.id) && !unlockedListIds.contains(crumb.id)
            }?.let { lockedCrumb ->
                LockedTargetInfo(isList = false, id = lockedCrumb.id, title = lockedCrumb.title, listId = lockedCrumb.listId)
            }
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var isSearchActive by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val activeItems = remember(listItems) {
        listItems.filter { !it.isCompleted }
    }

    val completedItems = remember(listItems) {
        listItems.filter { it.isCompleted }
    }

    // Items scoped to current level (root if breadcrumbs empty, or children of currentParent)
    // When searching, recursively searches all items in the list!
    // Parent items (items that have subtasks) automatically float to the top above leaf items
    val scopedActiveItems = remember(activeItems, listItems, currentParent, searchQuery, lockedListPins, unlockedListIds) {
        val base = if (searchQuery.isNotBlank()) {
            activeItems
        } else if (currentParent == null) {
            activeItems.filter { it.parentId == null }
        } else {
            activeItems.filter { it.parentId == currentParent.id }
        }
        val searched = if (searchQuery.isBlank()) {
            base
        } else {
            base.filter {
                !ListRepository.hasLockedStrictAncestor(it) &&
                    !ListRepository.isItemDirectlyLocked(it.id) &&
                    (it.title.contains(searchQuery, ignoreCase = true) ||
                        (it.notes?.contains(searchQuery, ignoreCase = true) == true))
            }
        }
        val (parents, leaves) = searched.partition { item ->
            listItems.any { it.parentId == item.id }
        }
        parents.sortedBy { it.position } + leaves.sortedBy { it.position }
    }

    val scopedCompletedItems = remember(completedItems, listItems, currentParent, searchQuery, lockedListPins, unlockedListIds) {
        val base = if (searchQuery.isNotBlank()) {
            completedItems
        } else if (currentParent == null) {
            completedItems.filter { it.parentId == null }
        } else {
            completedItems.filter { it.parentId == currentParent.id }
        }
        val searched = if (searchQuery.isBlank()) {
            base
        } else {
            base.filter {
                !ListRepository.hasLockedStrictAncestor(it) &&
                    !ListRepository.isItemDirectlyLocked(it.id) &&
                    (it.title.contains(searchQuery, ignoreCase = true) ||
                        (it.notes?.contains(searchQuery, ignoreCase = true) == true))
            }
        }
        val (parents, leaves) = searched.partition { item ->
            listItems.any { it.parentId == item.id }
        }
        parents.sortedBy { it.position } + leaves.sortedBy { it.position }
    }

    // Two sections: Active (expanded) and Completed (collapsed by default)
    var isCompletedSectionExpanded by remember { mutableStateOf(false) }

    // Inline sublist expansion state
    var expandedInlineIds by remember(listId) { mutableStateOf(emptySet<String>()) }
    var expandedInlineCompletedIds by remember(listId) { mutableStateOf(emptySet<String>()) }

    fun toggleInlineExpand(itemId: String) {
        if (ListRepository.isItemDirectlyLocked(itemId)) {
            val target = listItems.find { it.id == itemId }
            if (target != null) {
                detailPinTarget = LockedTargetInfo(isList = false, id = target.id, title = target.title, listId = target.listId)
                detailPinPendingExpandId = target.id
                detailPinPendingDrillItem = null
                detailPinDialogMode = PinDialogMode.UNLOCK_TEMPORARY
            }
            return
        }
        expandedInlineIds = if (expandedInlineIds.contains(itemId)) {
            expandedInlineIds - itemId
        } else {
            expandedInlineIds + itemId
        }
    }

    fun handleLockItemAction(item: ListItem, action: String) {
        when (action) {
            "LOCK_NOW" -> {
                ListRepository.lockListAgain(item.id)
                expandedInlineIds = expandedInlineIds - item.id
            }
            "SET_PIN" -> {
                detailPinTarget = LockedTargetInfo(isList = false, id = item.id, title = item.title, listId = item.listId)
                detailPinPendingExpandId = null
                detailPinPendingDrillItem = null
                detailPinDialogMode = PinDialogMode.SET_PIN
            }
            "REMOVE_PIN" -> {
                detailPinTarget = LockedTargetInfo(isList = false, id = item.id, title = item.title, listId = item.listId)
                detailPinPendingExpandId = null
                detailPinPendingDrillItem = null
                detailPinDialogMode = PinDialogMode.REMOVE_PIN
            }
            else -> { // UNLOCK
                detailPinTarget = LockedTargetInfo(isList = false, id = item.id, title = item.title, listId = item.listId)
                detailPinPendingExpandId = if (item.sublistStyle == SublistStyle.INLINE) item.id else null
                detailPinPendingDrillItem = if (item.sublistStyle != SublistStyle.INLINE) item else null
                detailPinDialogMode = PinDialogMode.UNLOCK_TEMPORARY
            }
        }
    }

    fun handleShareItem(item: ListItem) {
        shareTarget = ShareTargetInfo(
            targetType = ShareTargetType.ITEM,
            targetId = item.id,
            listId = item.listId,
            title = item.title,
            iconName = item.iconName,
            hasPinLock = ListRepository.hasPin(item.id) || ListRepository.hasPin(item.listId)
        )
    }

    fun toggleInlineCompleted(parentId: String) {
        expandedInlineCompletedIds = if (expandedInlineCompletedIds.contains(parentId)) {
            expandedInlineCompletedIds - parentId
        } else {
            expandedInlineCompletedIds + parentId
        }
    }

    fun toggleItemSublistStyle(item: ListItem) {
        val nextStyle = if (item.sublistStyle == SublistStyle.INLINE) SublistStyle.PAGE else SublistStyle.INLINE
        ListRepository.updateListItem(item.copy(sublistStyle = nextStyle))
        if (nextStyle == SublistStyle.INLINE) {
            expandedInlineIds = expandedInlineIds + item.id
        }
    }

    // Drag-to-reorder state for list items
    var draggingItemId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var localReorderItems by remember { mutableStateOf<List<ListItem>?>(null) }

    fun buildItemDragHandleModifier(item: ListItem, sectionItems: List<ListItem>): Modifier {
        return Modifier.pointerInput(item.id, sectionItems.map { it.id }) {
            detectDragGestures(
                onDragStart = {
                    draggingItemId = item.id
                    dragOffsetY = 0f
                    localReorderItems = sectionItems
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    dragOffsetY += dragAmount.y
                    val current = localReorderItems
                    val currentId = draggingItemId
                    if (current != null && currentId != null) {
                        val currentIndex = current.indexOfFirst { it.id == currentId }
                        val itemThreshold = 100f
                        if (dragOffsetY > itemThreshold && currentIndex in 0 until current.lastIndex) {
                            val mutable = current.toMutableList()
                            val targetIndex = currentIndex + 1
                            val itm = mutable.removeAt(currentIndex)
                            mutable.add(targetIndex, itm)
                            localReorderItems = mutable
                            dragOffsetY -= itemThreshold
                        } else if (dragOffsetY < -itemThreshold && currentIndex > 0) {
                            val mutable = current.toMutableList()
                            val targetIndex = currentIndex - 1
                            val itm = mutable.removeAt(currentIndex)
                            mutable.add(targetIndex, itm)
                            localReorderItems = mutable
                            dragOffsetY += itemThreshold
                        }
                    }
                },
                onDragEnd = {
                    localReorderItems?.let { reordered ->
                        ListRepository.reorderItems(currentList.id, reordered)
                    }
                    draggingItemId = null
                    dragOffsetY = 0f
                    localReorderItems = null
                },
                onDragCancel = {
                    draggingItemId = null
                    dragOffsetY = 0f
                    localReorderItems = null
                }
            )
        }
    }

    val context = LocalContext.current
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedItemIds by remember { mutableStateOf(emptySet<String>()) }
    var showCompleteConfirmDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showAdjustParentGroupDialog by remember { mutableStateOf(false) }
    var showCopyItemsGroupDialog by remember { mutableStateOf(false) }

    // Dialog states
    var showEditListDialog by remember { mutableStateOf(false) }
    var showAdjustParentListDialog by remember { mutableStateOf(false) }
    var showDeleteListDialog by remember { mutableStateOf(false) }
    var showListDetailsSheet by remember { mutableStateOf(false) }

    var selectedItemForDetails by remember { mutableStateOf<ListItem?>(null) }
    var selectedItemForEdit by remember { mutableStateOf<ListItem?>(null) }
    var selectedItemForAdjustParent by remember { mutableStateOf<ListItem?>(null) }
    var selectedItemForDelete by remember { mutableStateOf<ListItem?>(null) }
    var targetParentForMultiAdd by remember { mutableStateOf<ListItem?>(null) }
    var leafItemForAddSubtasks by remember { mutableStateOf<ListItem?>(null) }
    var showMultiAddDialog by remember { mutableStateOf(false) }

    // Back handling:
    // 0. If search active, close search
    // 1. If in selection mode, exit selection mode
    // 2. If inside breadcrumbs, pop one level
    // 3. Otherwise, exit to lists overview (onBack)
    BackHandler(enabled = true) {
        if (isSelectionMode) {
            isSelectionMode = false
            selectedItemIds = emptySet()
        } else if (isSearchActive) {
            isSearchActive = false
            searchQuery = ""
        } else if (breadcrumbStack.isNotEmpty()) {
            breadcrumbStack.removeLast()
        } else {
            onBack()
        }
    }

    fun computeVisibleItemIds(): Set<String> {
        if (activeDetailLockTarget != null) return emptySet()
        val base = scopedActiveItems + scopedCompletedItems
        if (searchQuery.isNotBlank()) return base.map { it.id }.toSet()

        val childrenByParent = listItems.filter { it.parentId != null }.groupBy { it.parentId!! }
        val result = linkedSetOf<String>()
        val visited = hashSetOf<String>()

        fun collect(nodes: List<ListItem>) {
            for (node in nodes) {
                if (!visited.add(node.id)) continue
                result.add(node.id)
                val isNodeLocked = lockedListPins.containsKey(node.id) && !unlockedListIds.contains(node.id)
                if (node.sublistStyle == SublistStyle.INLINE && expandedInlineIds.contains(node.id) && !isNodeLocked) {
                    val direct = childrenByParent[node.id].orEmpty()
                    val active = direct.filter { !it.isCompleted }
                    val completed = if (expandedInlineCompletedIds.contains(node.id)) {
                        direct.filter { it.isCompleted }
                    } else emptyList()
                    collect(active + completed)
                }
            }
        }
        collect(base)
        return result
    }

    LaunchedEffect(
        isSelectionMode,
        scopedActiveItems,
        scopedCompletedItems,
        expandedInlineIds,
        expandedInlineCompletedIds,
        listItems
    ) {
        if (isSelectionMode) {
            val visibleIds = computeVisibleItemIds()
            val pruned = selectedItemIds.intersect(visibleIds)
            if (pruned != selectedItemIds) {
                selectedItemIds = pruned
            }
        }
    }

    val headerTitle = currentParent?.title ?: currentList.name
    val headerIcon = currentParent?.iconName?.ifBlank { "list" } ?: currentList.iconName

    val headerCompletedCount: Int
    val headerTotalCount: Int
    val headerPercentage: Int
    val headerProgressFloat: Float

    if (currentParent != null) {
        val directChildren = listItems.filter { it.parentId == currentParent.id }
        headerCompletedCount = directChildren.count { it.isCompleted }
        headerTotalCount = directChildren.size
        headerPercentage = if (headerTotalCount > 0) (headerCompletedCount * 100) / headerTotalCount else 0
        headerProgressFloat = if (headerTotalCount > 0) headerCompletedCount.toFloat() / headerTotalCount.toFloat() else 0f
    } else {
        headerCompletedCount = currentListStats.completedCount
        headerTotalCount = currentListStats.totalCount
        headerPercentage = currentListStats.progressPercentage
        headerProgressFloat = if (headerTotalCount > 0) headerCompletedCount.toFloat() / headerTotalCount.toFloat() else 0f
    }

    Scaffold(
        topBar = {
            var headerMoreMenuExpanded by remember { mutableStateOf(false) }

            Surface(
                color = KairoSurfaceContainer,
                border = BorderStroke(1.dp, KairoOutlineVariant.copy(alpha = 0.2f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                ) {
                    if (isSelectionMode) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    IconButton(onClick = {
                                        isSelectionMode = false
                                        selectedItemIds = emptySet()
                                    }) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Cancel selection",
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Text(
                                        text = if (selectedItemIds.isEmpty()) "Select items" else "${selectedItemIds.size} selected",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                val visibleItemIds = computeVisibleItemIds()
                                val allVisibleSelected = visibleItemIds.isNotEmpty() && visibleItemIds.all { selectedItemIds.contains(it) }
                                TextButton(onClick = {
                                    selectedItemIds = if (allVisibleSelected) {
                                        emptySet()
                                    } else {
                                        visibleItemIds
                                    }
                                }) {
                                    Text(
                                        text = if (allVisibleSelected) "Deselect All" else "Select All",
                                        color = KairoPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp
                                    )
                                }
                            }

                            if (searchQuery.isNotBlank()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Search: \"$searchQuery\"",
                                        fontSize = 12.sp,
                                        color = KairoPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            searchQuery = ""
                                            isSearchActive = false
                                        }
                                    ) {
                                        Text("Clear Search", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    } else {
                        // Single Unified List Detail Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                if (breadcrumbStack.isNotEmpty()) {
                                    breadcrumbStack.removeLast()
                                } else {
                                    onBack()
                                }
                            }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(KairoPrimary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                ListIconDisplay(
                                    iconKey = headerIcon,
                                    tint = KairoPrimary,
                                    modifier = Modifier.size(18.dp),
                                    emojiSize = 18.sp
                                )
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = headerTitle,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (headerTotalCount > 0) {
                                    Text(
                                        text = "$headerCompletedCount of $headerTotalCount completed ($headerPercentage%)",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // 1. Search toggle button (if not locked)
                            if (!isListLocked) {
                                IconButton(onClick = {
                                    isSearchActive = !isSearchActive
                                    if (!isSearchActive) searchQuery = ""
                                }) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = "Search",
                                        tint = if (isSearchActive) KairoPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // 2. Plus (+) button to add items/subtasks (hidden if locked)
                            if (!isListLocked) {
                                IconButton(onClick = {
                                    targetParentForMultiAdd = currentParent
                                    showMultiAddDialog = true
                                }) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = if (currentParent != null) "Add Subtasks" else "Add Items",
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            // 3. Header 3-dots Menu
                            Box {
                                IconButton(onClick = { headerMoreMenuExpanded = true }) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "List Options",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                DropdownMenu(
                                    expanded = headerMoreMenuExpanded,
                                    onDismissRequest = { headerMoreMenuExpanded = false },
                                    modifier = Modifier.background(KairoSurfaceContainerHigh)
                                ) {
                                    if (currentParent != null && activeDetailLockTarget == null) {
                                        DropdownMenuItem(
                                            text = { Text("Edit Parent") },
                                            leadingIcon = { Icon(Icons.Default.Edit, null, tint = KairoPrimary) },
                                            onClick = {
                                                headerMoreMenuExpanded = false
                                                selectedItemForEdit = currentParent
                                            }
                                        )
                                    }

                                    DropdownMenuItem(
                                        text = { Text(if (currentParent != null) "Share Folder" else "Share List") },
                                        leadingIcon = { Icon(Icons.Default.Share, null, tint = KairoSecondary) },
                                        onClick = {
                                            headerMoreMenuExpanded = false
                                            if (currentParent != null) {
                                                handleShareItem(currentParent)
                                            } else {
                                                shareTarget = ShareTargetInfo(
                                                    targetType = ShareTargetType.LIST,
                                                    targetId = currentList.id,
                                                    listId = currentList.id,
                                                    title = currentList.name,
                                                    iconName = currentList.iconName,
                                                    hasPinLock = hasPin
                                                )
                                            }
                                        }
                                    )

                                    DropdownMenuItem(
                                        text = { Text("Details") },
                                        leadingIcon = { Icon(Icons.Default.Info, null, tint = KairoPrimary) },
                                        onClick = {
                                            headerMoreMenuExpanded = false
                                            showListDetailsSheet = true
                                        }
                                    )

                                    DropdownMenuItem(
                                        text = { Text("Adjust Parent") },
                                        leadingIcon = { Icon(Icons.Default.AccountTree, null, tint = KairoPrimary) },
                                        onClick = {
                                            headerMoreMenuExpanded = false
                                            showAdjustParentListDialog = true
                                        }
                                    )

                                    val scopeTarget = if (currentParent != null) {
                                        LockedTargetInfo(isList = false, id = currentParent.id, title = currentParent.title, listId = currentParent.listId)
                                    } else {
                                        LockedTargetInfo(isList = true, id = currentList.id, title = currentList.name, listId = currentList.id)
                                    }
                                    val scopeHasPin = lockedListPins.containsKey(scopeTarget.id)
                                    val scopeIsLocked = scopeHasPin && !unlockedListIds.contains(scopeTarget.id)
                                    val scopeNoun = if (scopeTarget.isList) "List" else "Folder"

                                    if (scopeIsLocked) {
                                        DropdownMenuItem(
                                            text = { Text("Unlock $scopeNoun") },
                                            leadingIcon = { Icon(Icons.Default.LockOpen, null, tint = KairoPrimary) },
                                            onClick = {
                                                headerMoreMenuExpanded = false
                                                detailPinTarget = scopeTarget
                                                detailPinPendingExpandId = null
                                                detailPinPendingDrillItem = null
                                                detailPinDialogMode = PinDialogMode.UNLOCK_TEMPORARY
                                            }
                                        )
                                    } else if (scopeHasPin) {
                                        DropdownMenuItem(
                                            text = { Text("Lock Now") },
                                            leadingIcon = { Icon(Icons.Default.Lock, null, tint = KairoPrimary) },
                                            onClick = {
                                                headerMoreMenuExpanded = false
                                                ListRepository.lockListAgain(scopeTarget.id)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Unlock Permanently") },
                                            leadingIcon = { Icon(Icons.Default.LockOpen, null, tint = KairoHighUrgent) },
                                            onClick = {
                                                headerMoreMenuExpanded = false
                                                detailPinTarget = scopeTarget
                                                detailPinPendingExpandId = null
                                                detailPinPendingDrillItem = null
                                                detailPinDialogMode = PinDialogMode.REMOVE_PIN
                                            }
                                        )
                                    } else {
                                        DropdownMenuItem(
                                            text = { Text("Lock $scopeNoun") },
                                            leadingIcon = { Icon(Icons.Default.Lock, null, tint = KairoPrimary) },
                                            onClick = {
                                                headerMoreMenuExpanded = false
                                                detailPinTarget = scopeTarget
                                                detailPinPendingExpandId = null
                                                detailPinPendingDrillItem = null
                                                detailPinDialogMode = PinDialogMode.SET_PIN
                                            }
                                        )
                                    }

                                    DropdownMenuItem(
                                        text = { Text("Refresh") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Refresh,
                                                contentDescription = null,
                                                tint = KairoPrimary
                                            )
                                        },
                                        onClick = {
                                            headerMoreMenuExpanded = false
                                            coroutineScope.launch {
                                                SyncManager.performSync(forceCheckNetwork = true)
                                                ListRepository.fetchFromSupabase()
                                            }
                                        }
                                    )

                                    if (activeDetailLockTarget == null) {
                                        DropdownMenuItem(
                                            text = { Text("Select") },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Default.SelectAll,
                                                    contentDescription = null,
                                                    tint = KairoPrimary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            },
                                            onClick = {
                                                headerMoreMenuExpanded = false
                                                isSelectionMode = true
                                                selectedItemIds = emptySet()
                                            }
                                        )
                                    }

                                    if (!hasPin) {
                                        HorizontalDivider(color = KairoOutlineVariant.copy(alpha = 0.2f))
                                        DropdownMenuItem(
                                            text = { Text("Delete List", color = KairoHighUrgent) },
                                            leadingIcon = { Icon(Icons.Default.DeleteOutline, null, tint = KairoHighUrgent) },
                                            onClick = {
                                                headerMoreMenuExpanded = false
                                                showDeleteListDialog = true
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Expandable Search Bar inside the list header
                        androidx.compose.animation.AnimatedVisibility(visible = isSearchActive) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = {
                                        Text(
                                            text = if (currentParent != null) "Search in ${currentParent.title}..." else "Search in ${currentList.name}...",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                            fontSize = 13.sp
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Search,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    trailingIcon = {
                                        IconButton(onClick = {
                                            if (searchQuery.isNotEmpty()) {
                                                searchQuery = ""
                                            } else {
                                                isSearchActive = false
                                            }
                                        }) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Close search",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = KairoPrimary,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        // No progress bar in header
                    }
                }
            }
        },
        containerColor = KairoBackground
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (activeDetailLockTarget != null) {
                val lockTarget = activeDetailLockTarget
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(KairoPrimary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = KairoPrimary,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = "${lockTarget.title} is Locked",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Enter the PIN to view subtasks and manage items in this ${if (lockTarget.isList) "list" else "folder"}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = {
                            detailPinTarget = lockTarget
                            detailPinPendingExpandId = null
                            detailPinPendingDrillItem = null
                            detailPinDialogMode = PinDialogMode.UNLOCK_TEMPORARY
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = KairoPrimary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Lock, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (lockTarget.isList) "Unlock List" else "Unlock Folder", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .then(if (isSelectionMode) Modifier.padding(bottom = 112.dp) else Modifier)
                ) {
            // Breadcrumbs Navigation Bar (shown when drilled into subtasks)
            if (breadcrumbStack.isNotEmpty()) {
                ListBreadcrumbBar(
                    listName = currentList.name,
                    listIcon = currentList.iconName,
                    breadcrumbStack = breadcrumbStack,
                    onNavigateToCrumb = { index ->
                        if (index < 0) {
                            breadcrumbStack.clear()
                        } else {
                            val targetCount = index + 1
                            while (breadcrumbStack.size > targetCount) {
                                breadcrumbStack.removeLast()
                            }
                        }
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Main Scrollable Items List
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Active items
                val displayActiveItems = if (draggingItemId != null && scopedActiveItems.any { it.id == draggingItemId }) {
                    localReorderItems ?: scopedActiveItems
                } else {
                    scopedActiveItems
                }

                val displayCompletedItems = if (draggingItemId != null && scopedCompletedItems.any { it.id == draggingItemId }) {
                    localReorderItems ?: scopedCompletedItems
                } else {
                    scopedCompletedItems
                }

                if (displayActiveItems.isEmpty() && displayCompletedItems.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = KairoSurfaceContainerLow,
                            border = BorderStroke(1.dp, KairoOutlineVariant.copy(alpha = 0.15f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (currentParent != null) "No subtasks yet" else "List is empty",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (currentParent != null) "Click + at the top to add subtasks" else "Click + at the top to add items",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(displayActiveItems, key = { _, item -> item.id }) { _, item ->
                        ListItemNodeRow(
                            item = item,
                            listName = currentList.name,
                            allListItems = listItems,
                            siblingItems = displayActiveItems,
                            searchQuery = searchQuery,
                            draggingItemId = draggingItemId,
                            dragOffsetY = dragOffsetY,
                            localReorderItems = localReorderItems,
                            isSelectionMode = isSelectionMode,
                            selectedItemIds = selectedItemIds,
                            expandedInlineIds = expandedInlineIds,
                            expandedInlineCompletedIds = expandedInlineCompletedIds,
                            lockedListPins = lockedListPins,
                            unlockedListIds = unlockedListIds,
                            onLockAction = ::handleLockItemAction,
                            onShareItem = ::handleShareItem,
                            buildDragHandleModifier = { itm, sec -> buildItemDragHandleModifier(itm, sec) },
                            onToggleSelect = { id ->
                                selectedItemIds = if (selectedItemIds.contains(id)) selectedItemIds - id else selectedItemIds + id
                            },
                            onToggleInlineExpand = ::toggleInlineExpand,
                            onToggleInlineCompleted = ::toggleInlineCompleted,
                            onToggleSublistStyle = ::toggleItemSublistStyle,
                            onQuickAddChild = { parentId, title ->
                                ListRepository.addListItem(
                                    listId = currentList.id,
                                    title = title,
                                    parentId = parentId
                                )
                            },
                            onToggleCompleted = { ListRepository.toggleItemCompleted(it) },
                            onDrillDown = { target ->
                                if (draggingItemId == null) {
                                    if (ListRepository.isItemDirectlyLocked(target.id)) {
                                        handleLockItemAction(target, "UNLOCK")
                                    } else if (searchQuery.isNotBlank()) {
                                        val ancestors = ListRepository.getAncestorItems(target.id, listItems)
                                        breadcrumbStack.clear()
                                        breadcrumbStack.addAll(ancestors)
                                        breadcrumbStack.add(target)
                                        searchQuery = ""
                                        isSearchActive = false
                                    } else {
                                        breadcrumbStack.add(target)
                                    }
                                }
                            },
                            onNavigateToLocation = { target, includeSelfInBreadcrumbs ->
                                val ancestors = ListRepository.getAncestorItems(target.id, listItems)
                                breadcrumbStack.clear()
                                breadcrumbStack.addAll(ancestors)
                                if (includeSelfInBreadcrumbs) {
                                    breadcrumbStack.add(target)
                                }
                                searchQuery = ""
                                isSearchActive = false
                            },
                            onShowDetails = { target ->
                                if (draggingItemId == null) {
                                    selectedItemForDetails = target
                                }
                            },
                            onAddSubtaskToParent = { parentId ->
                                val target = listItems.find { it.id == parentId } ?: item
                                targetParentForMultiAdd = target
                                showMultiAddDialog = true
                            },
                            onAddSubtaskToLeaf = { parentId ->
                                val target = listItems.find { it.id == parentId } ?: item
                                leafItemForAddSubtasks = target
                            },
                            onAdjustParent = { selectedItemForAdjustParent = it },
                            onEdit = { selectedItemForEdit = it },
                            onDelete = { selectedItemForDelete = it },
                            modifier = Modifier.animateItem()
                        )
                    }

                    // 5. COMPLETED ITEMS SECTION (Collapsed by default)
                    if (displayCompletedItems.isNotEmpty()) {
                        val shouldExpandCompleted = isCompletedSectionExpanded || searchQuery.isNotBlank()
                        item {
                            Spacer(modifier = Modifier.height(10.dp))

                            val chevronRotation by animateFloatAsState(
                                targetValue = if (shouldExpandCompleted) 180f else 0f,
                                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                label = "completed_chevron"
                            )

                            // Collapsible Section Header
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = KairoSurfaceContainer,
                                border = BorderStroke(1.dp, KairoOutlineVariant.copy(alpha = 0.18f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { isCompletedSectionExpanded = !shouldExpandCompleted }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = Color(0xFF10B981),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Completed (${displayCompletedItems.size})",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }

                                    Icon(
                                        imageVector = Icons.Default.ExpandMore,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .rotate(chevronRotation)
                                    )
                                }
                            }
                        }

                        if (shouldExpandCompleted) {
                            itemsIndexed(displayCompletedItems, key = { _, completedItem -> completedItem.id }) { _, completedItem ->
                                ListItemNodeRow(
                                    item = completedItem,
                                    listName = currentList.name,
                                    allListItems = listItems,
                                    siblingItems = displayCompletedItems,
                                    searchQuery = searchQuery,
                                    draggingItemId = draggingItemId,
                                    dragOffsetY = dragOffsetY,
                                    localReorderItems = localReorderItems,
                                    isSelectionMode = isSelectionMode,
                                    selectedItemIds = selectedItemIds,
                                    expandedInlineIds = expandedInlineIds,
                                    expandedInlineCompletedIds = expandedInlineCompletedIds,
                                    lockedListPins = lockedListPins,
                                    unlockedListIds = unlockedListIds,
                                    onLockAction = ::handleLockItemAction,
                                    onShareItem = ::handleShareItem,
                                    buildDragHandleModifier = { itm, sec -> buildItemDragHandleModifier(itm, sec) },
                                    onToggleSelect = { id ->
                                        selectedItemIds = if (selectedItemIds.contains(id)) selectedItemIds - id else selectedItemIds + id
                                    },
                                    onToggleInlineExpand = ::toggleInlineExpand,
                                    onToggleInlineCompleted = ::toggleInlineCompleted,
                                    onToggleSublistStyle = ::toggleItemSublistStyle,
                                    onQuickAddChild = { parentId, title ->
                                        ListRepository.addListItem(
                                            listId = currentList.id,
                                            title = title,
                                            parentId = parentId
                                        )
                                    },
                                    onToggleCompleted = { ListRepository.toggleItemCompleted(it) },
                                    onDrillDown = { target ->
                                        if (draggingItemId == null) {
                                            if (ListRepository.isItemDirectlyLocked(target.id)) {
                                                handleLockItemAction(target, "UNLOCK")
                                            } else if (searchQuery.isNotBlank()) {
                                                val ancestors = ListRepository.getAncestorItems(target.id, listItems)
                                                breadcrumbStack.clear()
                                                breadcrumbStack.addAll(ancestors)
                                                breadcrumbStack.add(target)
                                                searchQuery = ""
                                                isSearchActive = false
                                            } else {
                                                breadcrumbStack.add(target)
                                            }
                                        }
                                    },
                                    onNavigateToLocation = { target, includeSelfInBreadcrumbs ->
                                        val ancestors = ListRepository.getAncestorItems(target.id, listItems)
                                        breadcrumbStack.clear()
                                        breadcrumbStack.addAll(ancestors)
                                        if (includeSelfInBreadcrumbs) {
                                            breadcrumbStack.add(target)
                                        }
                                        searchQuery = ""
                                        isSearchActive = false
                                    },
                                    onShowDetails = { target ->
                                        if (draggingItemId == null) {
                                            selectedItemForDetails = target
                                        }
                                    },
                                    onAddSubtaskToParent = { parentId ->
                                        val target = listItems.find { it.id == parentId } ?: completedItem
                                        targetParentForMultiAdd = target
                                        showMultiAddDialog = true
                                    },
                                    onAddSubtaskToLeaf = { parentId ->
                                        val target = listItems.find { it.id == parentId } ?: completedItem
                                        leafItemForAddSubtasks = target
                                    },
                                    onAdjustParent = { selectedItemForAdjustParent = it },
                                    onEdit = { selectedItemForEdit = it },
                                    onDelete = { selectedItemForDelete = it },
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    }
                }
            }
        }

        // Selection Bottom Action Bar (Complete, Adjust, Copy & Delete)
        if (isSelectionMode) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                shape = RoundedCornerShape(20.dp),
                color = KairoSurfaceContainerHigh,
                tonalElevation = 8.dp,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Top Row: Selected count badge
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selectedItemIds.isNotEmpty()) KairoPrimary.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (selectedItemIds.isNotEmpty()) KairoPrimary.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.1f)
                            )
                        ) {
                            Text(
                                text = "${selectedItemIds.size}",
                                color = if (selectedItemIds.isNotEmpty()) KairoPrimary else Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = "selected",
                            color = Color.White.copy(alpha = 0.85f),
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp
                        )
                    }

                    // Bottom Row: Actions (Complete, Adjust, Copy & Delete)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Complete Button
                        Surface(
                            onClick = {
                                if (selectedItemIds.isEmpty()) {
                                    Toast.makeText(context, "No items selected", Toast.LENGTH_SHORT).show()
                                } else {
                                    showCompleteConfirmDialog = true
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = KairoSecondary.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, KairoSecondary.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = KairoSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "Complete",
                                    color = KairoSecondary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        // Adjust Parent Button
                        Surface(
                            onClick = {
                                if (selectedItemIds.isEmpty()) {
                                    Toast.makeText(context, "No items selected", Toast.LENGTH_SHORT).show()
                                } else {
                                    showAdjustParentGroupDialog = true
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = KairoPrimary.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, KairoPrimary.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AccountTree,
                                    contentDescription = null,
                                    tint = KairoPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "Adjust",
                                    color = KairoPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        // Copy Button
                        Surface(
                            onClick = {
                                if (selectedItemIds.isEmpty()) {
                                    Toast.makeText(context, "No items selected", Toast.LENGTH_SHORT).show()
                                } else {
                                    showCopyItemsGroupDialog = true
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF38BDF8).copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = null,
                                    tint = Color(0xFF38BDF8),
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "Copy",
                                    color = Color(0xFF38BDF8),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        // Delete Button
                        Surface(
                            onClick = {
                                if (selectedItemIds.isEmpty()) {
                                    Toast.makeText(context, "No items selected", Toast.LENGTH_SHORT).show()
                                } else {
                                    showDeleteConfirmDialog = true
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = KairoError.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, KairoError.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = KairoError,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "Delete",
                                    color = KairoError,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false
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

// Batch Complete Confirmation Dialog
if (showCompleteConfirmDialog) {
    AlertDialog(
        onDismissRequest = { showCompleteConfirmDialog = false },
        title = {
            Text(
                text = "Complete ${selectedItemIds.size} item${if (selectedItemIds.size > 1) "s" else ""}?",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Text(
                text = "This will mark all ${selectedItemIds.size} selected item(s) as completed.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val count = selectedItemIds.size
                    ListRepository.completeListItems(selectedItemIds)
                    isSelectionMode = false
                    selectedItemIds = emptySet()
                    showCompleteConfirmDialog = false
                    Toast.makeText(context, "$count item(s) completed", Toast.LENGTH_SHORT).show()
                }
            ) {
                Text(
                    text = "Yes, Complete",
                    color = KairoSecondary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = { showCompleteConfirmDialog = false }
            ) {
                Text(
                    text = "Cancel",
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        containerColor = KairoSurfaceContainerHigh,
        shape = RoundedCornerShape(20.dp)
    )
}

// Batch Delete Confirmation Dialog
if (showDeleteConfirmDialog) {
    AlertDialog(
        onDismissRequest = { showDeleteConfirmDialog = false },
        title = {
            Text(
                text = "Delete ${selectedItemIds.size} item${if (selectedItemIds.size > 1) "s" else ""}?",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Text(
                text = "You are deleting ${selectedItemIds.size} item${if (selectedItemIds.size > 1) "s" else ""}. Are you sure you want to delete them permanently?",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val count = selectedItemIds.size
                    ListRepository.deleteListItems(selectedItemIds)
                    isSelectionMode = false
                    selectedItemIds = emptySet()
                    showDeleteConfirmDialog = false
                    Toast.makeText(context, "$count item(s) deleted", Toast.LENGTH_SHORT).show()
                }
            ) {
                Text(
                    text = "Yes, Delete",
                    color = KairoError,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = { showDeleteConfirmDialog = false }
            ) {
                Text(
                    text = "Cancel",
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        containerColor = KairoSurfaceContainerHigh,
        shape = RoundedCornerShape(20.dp)
    )
}

    // ==========================================
    // DIALOGS & BOTTOM SHEETS
    // ==========================================

    // Edit List Dialog
    if (showEditListDialog) {
        CreateListDialog(
            initialList = currentList,
            onDismiss = { showEditListDialog = false },
            onConfirm = { name, iconName, _ ->
                ListRepository.updateList(currentList.id, name, iconName)
                showEditListDialog = false
            }
        )
    }

    // Delete List Confirmation Dialog
    if (showDeleteListDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteListDialog = false },
            containerColor = KairoSurfaceContainer,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = "Delete '${currentList.name}'?",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to delete this list and all its items? This action cannot be undone.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        ListRepository.deleteList(currentList.id)
                        showDeleteListDialog = false
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = KairoHighUrgent),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Delete List", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showDeleteListDialog = false },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, KairoOutlineVariant.copy(alpha = 0.35f))
                ) {
                    Text("Cancel", fontSize = 13.sp)
                }
            }
        )
    }

    // Item Details Bottom Sheet (Strictly View-Only)
    if (selectedItemForDetails != null) {
        ListItemDetailsBottomSheet(
            item = selectedItemForDetails!!,
            allItemsInList = listItems,
            listName = currentList.name,
            onDismiss = { selectedItemForDetails = null }
        )
    }

    // List Details Bottom Sheet (Strictly View-Only)
    if (showListDetailsSheet) {
        TaskListDetailsBottomSheet(
            list = currentList,
            listStats = currentListStats,
            onDismiss = { showListDetailsSheet = false }
        )
    }

    // Edit Item Dialog
    if (selectedItemForEdit != null) {
        val itemToEdit = selectedItemForEdit!!
        val hasSubtasks = listItems.any { it.parentId == itemToEdit.id }
        EditListItemDialog(
            item = itemToEdit,
            hasSubtasks = hasSubtasks,
            onDismiss = { selectedItemForEdit = null },
            onConfirm = { updatedTitle, updatedIconName, updatedNotes, updatedTargetDate, updatedTargetDateMillis, updatedSublistStyle ->
                ListRepository.updateListItem(
                    itemToEdit.copy(
                        title = updatedTitle,
                        iconName = updatedIconName,
                        notes = updatedNotes,
                        targetDate = updatedTargetDate,
                        targetDateMillis = updatedTargetDateMillis,
                        sublistStyle = updatedSublistStyle
                    )
                )
                if (updatedSublistStyle == SublistStyle.INLINE) {
                    expandedInlineIds = expandedInlineIds + itemToEdit.id
                }
                selectedItemForEdit = null
            }
        )
    }

    // Adjust Parent Dialog (Works for BOTH root items and subtasks!)
    if (selectedItemForAdjustParent != null) {
        AdjustParentListItemDialog(
            item = selectedItemForAdjustParent!!,
            allItemsInList = listItems,
            onDismiss = { selectedItemForAdjustParent = null },
            onMoveConfirmed = { newParentId, moveSubtasks ->
                ListRepository.adjustItemParent(selectedItemForAdjustParent!!.id, newParentId, moveSubtasks)
                selectedItemForAdjustParent = null
            },
            onConvertToStandalone = {
                val target = selectedItemForAdjustParent!!
                val wasInBreadcrumbs = breadcrumbStack.any { it.id == target.id }
                ListRepository.convertItemToStandaloneList(target.id)
                if (wasInBreadcrumbs) {
                    val idx = breadcrumbStack.indexOfFirst { it.id == target.id }
                    if (idx != -1) {
                        while (breadcrumbStack.size > idx) {
                            breadcrumbStack.removeLast()
                        }
                    }
                }
                selectedItemForAdjustParent = null
            }
        )
    }

    // Adjust Parent Group Dialog (Batch Move)
    if (showAdjustParentGroupDialog) {
        val selectedItems = remember(selectedItemIds, listItems) {
            listItems.filter { selectedItemIds.contains(it.id) }
        }
        AdjustParentGroupDialog(
            items = selectedItems,
            allItemsInList = listItems,
            onDismiss = { showAdjustParentGroupDialog = false },
            onMoveConfirmed = { newParentId, moveSubtasks ->
                val count = selectedItemIds.size
                ListRepository.adjustItemsParent(selectedItemIds, newParentId, moveSubtasks)
                val affectedInBreadcrumbs = breadcrumbStack.indexOfFirst { selectedItemIds.contains(it.id) }
                if (affectedInBreadcrumbs != -1) {
                    while (breadcrumbStack.size > affectedInBreadcrumbs) {
                        breadcrumbStack.removeLast()
                    }
                }
                isSelectionMode = false
                selectedItemIds = emptySet()
                showAdjustParentGroupDialog = false
                Toast.makeText(context, "$count item(s) moved", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Copy Items Group Dialog (Batch Copy via Selection)
    if (showCopyItemsGroupDialog) {
        val selectedItems = remember(selectedItemIds, listItems) {
            listItems.filter { selectedItemIds.contains(it.id) }
        }
        AdjustParentGroupDialog(
            items = selectedItems,
            allItemsInList = listItems,
            isCopyMode = true,
            currentListId = currentList.id,
            allLists = allListsWithStats.map { it.list },
            allItems = allItems,
            onDismiss = { showCopyItemsGroupDialog = false },
            onMoveConfirmed = { _, _ -> },
            onCopyConfirmed = { targetListId, newParentId, copySubtasks ->
                val count = selectedItemIds.size
                ListRepository.copyItemsToParent(selectedItemIds, targetListId, newParentId, copySubtasks)
                isSelectionMode = false
                selectedItemIds = emptySet()
                showCopyItemsGroupDialog = false
                Toast.makeText(context, "$count item(s) copied", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Delete Item Confirm Dialog
    if (selectedItemForDelete != null) {
        val hasSubtasks = listItems.any { it.parentId == selectedItemForDelete!!.id }
        DeleteListItemConfirmDialog(
            item = selectedItemForDelete!!,
            hasSubtasks = hasSubtasks,
            onDismiss = { selectedItemForDelete = null },
            onConfirmDelete = { deleteSubtasks ->
                val deletedId = selectedItemForDelete!!.id
                ListRepository.deleteListItem(deletedId, deleteSubtasks)
                // If deleted item was in breadcrumbs stack, pop it
                val idx = breadcrumbStack.indexOfFirst { it.id == deletedId }
                if (idx != -1) {
                    while (breadcrumbStack.size > idx) {
                        breadcrumbStack.removeLast()
                    }
                }
                selectedItemForDelete = null
            }
        )
    }

    // Add Multiple Items / Subtasks Dialog
    if (showMultiAddDialog) {
        AddMultipleItemsDialog(
            parentItem = targetParentForMultiAdd,
            listName = currentList.name,
            onDismiss = {
                showMultiAddDialog = false
                targetParentForMultiAdd = null
            },
            onConfirm = { items ->
                if (items.isNotEmpty()) {
                    ListRepository.addMultipleListItems(
                        listId = listId,
                        titles = items,
                        parentId = targetParentForMultiAdd?.id
                    )
                }
                showMultiAddDialog = false
                targetParentForMultiAdd = null
            }
        )
    }

    // Adjust Parent List Dialog
    if (showAdjustParentListDialog) {
        AdjustParentListDialog(
            currentList = currentList,
            allLists = allListsWithStats.map { it.list },
            onDismiss = { showAdjustParentListDialog = false },
            onConfirmMove = { targetListId ->
                ListRepository.moveListIntoList(currentList.id, targetListId)
                showAdjustParentListDialog = false
                onBack()
            }
        )
    }

    // Add Subtasks to Leaf Node Dialog (Promoting to Parent with icon & subtasks)
    if (leafItemForAddSubtasks != null) {
        val targetLeaf = leafItemForAddSubtasks!!
        AddSubtasksToLeafDialog(
            leafItem = targetLeaf,
            onDismiss = { leafItemForAddSubtasks = null },
            onConfirm = { updatedTitle, updatedIconName, subtasks, sublistStyle ->
                ListRepository.convertLeafToParentWithSubtasks(
                    itemId = targetLeaf.id,
                    updatedTitle = updatedTitle,
                    updatedIconName = updatedIconName,
                    subtaskTitles = subtasks,
                    sublistStyle = sublistStyle
                )
                if (sublistStyle == SublistStyle.INLINE) {
                    expandedInlineIds = expandedInlineIds + targetLeaf.id
                }
                leafItemForAddSubtasks = null
                Toast.makeText(context, "Added ${subtasks.size} subtask(s)", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // List Details View-Only Bottom Sheet
    if (showListDetailsSheet) {
        TaskListDetailsBottomSheet(
            list = currentList,
            listStats = currentListStats,
            onDismiss = { showListDetailsSheet = false }
        )
    }

    // PIN Dialog for lock / unlock operations (root list OR nested parent folder)
    if (detailPinDialogMode != null) {
        val mode = detailPinDialogMode!!
        val target = detailPinTarget ?: LockedTargetInfo(isList = true, id = currentList.id, title = currentList.name, listId = currentList.id)
        ListPinDialog(
            listName = target.title,
            mode = mode,
            targetNoun = if (target.isList) "List" else "Folder",
            onDismiss = {
                detailPinDialogMode = null
                detailPinTarget = null
                detailPinPendingExpandId = null
                detailPinPendingDrillItem = null
            },
            onConfirm = { pin ->
                when (mode) {
                    PinDialogMode.SET_PIN -> {
                        ListRepository.setListPin(target.id, pin)
                        detailPinDialogMode = null
                        detailPinTarget = null
                        Toast.makeText(context, "'${target.title}' locked with PIN", Toast.LENGTH_SHORT).show()
                        true
                    }
                    PinDialogMode.UNLOCK_TEMPORARY -> {
                        if (ListRepository.verifyPin(target.id, pin)) {
                            ListRepository.unlockListTemporarily(target.id)
                            detailPinPendingExpandId?.let { expId ->
                                expandedInlineIds = expandedInlineIds + expId
                            }
                            detailPinPendingDrillItem?.let { drillItem ->
                                if (searchQuery.isNotBlank()) {
                                    val ancestors = ListRepository.getAncestorItems(drillItem.id, listItems)
                                    breadcrumbStack.clear()
                                    breadcrumbStack.addAll(ancestors)
                                    breadcrumbStack.add(drillItem)
                                    searchQuery = ""
                                    isSearchActive = false
                                } else {
                                    breadcrumbStack.add(drillItem)
                                }
                            }
                            detailPinDialogMode = null
                            detailPinTarget = null
                            detailPinPendingExpandId = null
                            detailPinPendingDrillItem = null
                            true
                        } else {
                            false
                        }
                    }
                    PinDialogMode.REMOVE_PIN -> {
                        if (ListRepository.verifyPin(target.id, pin)) {
                            ListRepository.removeListPin(target.id)
                            detailPinDialogMode = null
                            detailPinTarget = null
                            Toast.makeText(context, "Protection removed from '${target.title}'", Toast.LENGTH_SHORT).show()
                            true
                        } else {
                            false
                        }
                    }
                }
            }
        )
    }

    if (shareTarget != null) {
        ShareListDialog(
            target = shareTarget!!,
            onDismiss = { shareTarget = null }
        )
    }

    if (showSettingsDialog) {
        SettingsDialog(onDismissRequest = { showSettingsDialog = false })
    }
}

/**
 * Scrollable Breadcrumbs Navigation Bar (Drill-down like Tasks)
 */
@Composable
fun ListBreadcrumbBar(
    listName: String,
    listIcon: String,
    breadcrumbStack: List<ListItem>,
    onNavigateToCrumb: (index: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Surface(
        color = KairoSurfaceContainerHigh.copy(alpha = 0.5f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, KairoOutlineVariant.copy(alpha = 0.18f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Root crumb: List Name
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onNavigateToCrumb(-1) }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                ListIconDisplay(
                    iconKey = listIcon,
                    tint = KairoPrimary,
                    modifier = Modifier.size(14.dp),
                    emojiSize = 14.sp
                )
                Text(
                    text = listName,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = KairoPrimary
                )
            }

            breadcrumbStack.forEachIndexed { index, parentItem ->
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = Color(0xFF6B687C),
                    modifier = Modifier.size(14.dp)
                )

                val isLast = (index == breadcrumbStack.lastIndex)
                Text(
                    text = parentItem.title,
                    fontSize = 12.sp,
                    fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                    color = if (isLast) MaterialTheme.colorScheme.onSurface else KairoPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onNavigateToCrumb(index) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Parent List Item Card (Matches Pic 1 List Overview Card):
 * - Reorder handle on the very left
 * - Checkbox to toggle parent and all subtasks
 * - 42.dp Icon container Box
 * - Bold title (16.sp)
 * - Subtitle: "X of Y completed"
 * - Progress percentage pill badge
 * - 3-dots menu: Add Subtask, Adjust Parent, Details, Edit, Delete
 * - Chevron drill-down indicator
 * - 6.dp linear progress indicator
 * - Tapping drills down into subtasks
 */
@Composable
private fun ParentListItemCard(
    item: ListItem,
    completedSubtasks: Int,
    totalSubtasks: Int,
    directSubtasksCount: Int = totalSubtasks,
    breadcrumbPath: List<String>? = null,
    isBeingDragged: Boolean = false,
    dragOffsetY: Float = 0f,
    dragHandleModifier: Modifier = Modifier,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    isExpanded: Boolean = false,
    onToggleExpand: (() -> Unit)? = null,
    onToggleSublistStyle: ((ListItem) -> Unit)? = null,
    isLocked: Boolean = false,
    hasPin: Boolean = false,
    onLockAction: ((ListItem, String) -> Unit)? = null,
    onShareItem: ((ListItem) -> Unit)? = null,
    inlineContent: (@Composable () -> Unit)? = null,
    onToggleCompleted: (id: String) -> Unit,
    onDrillDown: () -> Unit,
    onNavigateToLocation: (() -> Unit)? = null,
    onShowDetails: () -> Unit,
    onAddSubtask: (parentId: String) -> Unit,
    onAdjustParent: (item: ListItem) -> Unit,
    onEdit: (item: ListItem) -> Unit,
    onDelete: (item: ListItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var itemMenuExpanded by remember { mutableStateOf(false) }
    val isInlineStyle = item.sublistStyle == SublistStyle.INLINE
    val percentage = if (totalSubtasks > 0) (completedSubtasks * 100) / totalSubtasks else 0
    val progressFloat = if (totalSubtasks > 0) completedSubtasks.toFloat() / totalSubtasks.toFloat() else 0f

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) KairoPrimary.copy(alpha = 0.08f) else if (isBeingDragged) KairoSurfaceContainerHigh else KairoSurfaceContainer,
        border = BorderStroke(
            1.2.dp,
            if (isSelected) KairoPrimary else if (isBeingDragged) KairoPrimary else KairoOutlineVariant.copy(alpha = 0.22f)
        ),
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
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = {
                if (!isBeingDragged) {
                    when {
                        isSelectionMode -> onToggleSelect()
                        isLocked && onLockAction != null -> onLockAction(item, "UNLOCK")
                        onNavigateToLocation != null -> onNavigateToLocation()
                        isInlineStyle && onToggleExpand != null -> onToggleExpand()
                        else -> onDrillDown()
                    }
                }
            })
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            var isLocallyCompleted by remember(item.isCompleted) { mutableStateOf(item.isCompleted) }

            // Left Column: 6-dots Drag Indicator on top + ↳ N direct subtasks + Squircle Checkbox below it
            ListCardLeadingControl(
                isCompleted = if (isSelectionMode) isSelected else isLocallyCompleted,
                onToggleCompleted = {
                    if (isSelectionMode) {
                        onToggleSelect()
                    } else {
                        isLocallyCompleted = !isLocallyCompleted
                        onToggleCompleted(item.id)
                    }
                },
                isBeingDragged = isBeingDragged,
                dragHandleModifier = if (isSelectionMode) Modifier else dragHandleModifier,
                directSubtasksCount = directSubtasksCount
            )

            // Middle block: Icon + Name + % on top, progress bar below them
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KairoPrimary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        ListIconDisplay(
                            iconKey = item.iconName,
                            tint = KairoPrimary,
                            modifier = Modifier.size(22.dp),
                            emojiSize = 20.sp
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = item.title,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isLocallyCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                textDecoration = if (isLocallyCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isLocked) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = "Locked",
                                    tint = KairoPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }

                        if (!breadcrumbPath.isNullOrEmpty()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(KairoPrimary.copy(alpha = 0.08f))
                                    .clickable { onNavigateToLocation?.invoke() ?: onDrillDown() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AccountTree,
                                    contentDescription = null,
                                    tint = KairoPrimary,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = breadcrumbPath.joinToString("  ›  "),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = KairoPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isLocked) "Locked with PIN" else "$completedSubtasks/$totalSubtasks completed",
                                fontSize = 12.sp,
                                color = if (isLocked) KairoPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!isLocked && isInlineStyle) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = KairoPrimary.copy(alpha = 0.14f),
                                    border = BorderStroke(0.5.dp, KairoPrimary.copy(alpha = 0.3f))
                                ) {
                                    Text(
                                        text = "Inline",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = KairoPrimary,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = if (percentage == 100) Color(0xFF10B981).copy(alpha = 0.15f) else KairoPrimary.copy(alpha = 0.12f),
                        border = BorderStroke(
                            1.dp,
                            if (percentage == 100) Color(0xFF10B981).copy(alpha = 0.4f) else KairoPrimary.copy(alpha = 0.35f)
                        )
                    ) {
                        Text(
                            text = "$percentage%",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (percentage == 100) Color(0xFF10B981) else KairoPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Inline chevron + Copy + 3-dots Menu for Parent Subtask Card on the far right
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!isLocked && isInlineStyle && breadcrumbPath.isNullOrEmpty() && onToggleExpand != null) {
                    val inlineChevronRotation by animateFloatAsState(
                        targetValue = if (isExpanded) 180f else 0f,
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                        label = "inline_chevron_${item.id}"
                    )
                    IconButton(
                        onClick = onToggleExpand,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ExpandMore,
                            contentDescription = if (isExpanded) "Collapse inline items" else "Expand inline items",
                            tint = if (isExpanded) KairoPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(18.dp)
                                .rotate(inlineChevronRotation)
                        )
                    }
                }
                com.kairo.app.ui.components.CopyIconButton(
                    textToCopy = item.title,
                    contentDescription = "Copy item title",
                    buttonSize = 28.dp,
                    iconSize = 15.dp
                )
                Box {
                    IconButton(
                        onClick = { itemMenuExpanded = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Item Actions",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                DropdownMenu(
                    expanded = itemMenuExpanded,
                    onDismissRequest = { itemMenuExpanded = false },
                    modifier = Modifier.background(KairoSurfaceContainerHigh)
                ) {
                    if (!isLocked) {
                        DropdownMenuItem(
                            text = { Text("Add Subtask") },
                            leadingIcon = { Icon(Icons.Default.Add, null, tint = KairoPrimary) },
                            onClick = {
                                itemMenuExpanded = false
                                onAddSubtask(item.id)
                            }
                        )
                    }

                    DropdownMenuItem(
                        text = { Text("Adjust Parent") },
                        leadingIcon = { Icon(Icons.Default.AccountTree, null, tint = KairoPrimary) },
                        onClick = {
                            itemMenuExpanded = false
                            onAdjustParent(item)
                        }
                    )

                    DropdownMenuItem(
                        text = { Text("Details") },
                        leadingIcon = { Icon(Icons.Default.Info, null, tint = KairoPrimary) },
                        onClick = {
                            itemMenuExpanded = false
                            onShowDetails()
                        }
                    )

                    if (onShareItem != null) {
                        DropdownMenuItem(
                            text = { Text("Share Link") },
                            leadingIcon = { Icon(Icons.Default.Share, null, tint = KairoSecondary) },
                            onClick = {
                                itemMenuExpanded = false
                                onShareItem(item)
                            }
                        )
                    }

                    if (onLockAction != null) {
                        if (isLocked) {
                            DropdownMenuItem(
                                text = { Text("Unlock Folder") },
                                leadingIcon = { Icon(Icons.Default.LockOpen, null, tint = KairoPrimary) },
                                onClick = {
                                    itemMenuExpanded = false
                                    onLockAction(item, "UNLOCK")
                                }
                            )
                        } else if (hasPin) {
                            DropdownMenuItem(
                                text = { Text("Lock Now") },
                                leadingIcon = { Icon(Icons.Default.Lock, null, tint = KairoPrimary) },
                                onClick = {
                                    itemMenuExpanded = false
                                    onLockAction(item, "LOCK_NOW")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Unlock Permanently") },
                                leadingIcon = { Icon(Icons.Default.LockOpen, null, tint = KairoHighUrgent) },
                                onClick = {
                                    itemMenuExpanded = false
                                    onLockAction(item, "REMOVE_PIN")
                                }
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text("Lock Folder") },
                                leadingIcon = { Icon(Icons.Default.Lock, null, tint = KairoPrimary) },
                                onClick = {
                                    itemMenuExpanded = false
                                    onLockAction(item, "SET_PIN")
                                }
                            )
                        }
                    }

                    DropdownMenuItem(
                        text = { Text("Edit") },
                        leadingIcon = { Icon(Icons.Default.Edit, null, tint = KairoPrimary) },
                        onClick = {
                            itemMenuExpanded = false
                            onEdit(item)
                        }
                    )

                    if (!isLocked && onToggleSublistStyle != null) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (isInlineStyle) "Switch to Page View" else "Switch to Inline Expand"
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isInlineStyle) Icons.Default.ChevronRight else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = KairoPrimary
                                )
                            },
                            onClick = {
                                itemMenuExpanded = false
                                onToggleSublistStyle(item)
                            }
                        )
                    }

                    if (!isLocked) {
                        HorizontalDivider(color = KairoOutlineVariant.copy(alpha = 0.2f))

                        DropdownMenuItem(
                            text = { Text("Delete", color = KairoHighUrgent) },
                            leadingIcon = { Icon(Icons.Default.DeleteOutline, null, tint = KairoHighUrgent) },
                            onClick = {
                                itemMenuExpanded = false
                                onDelete(item)
                            }
                        )
                    }
                }
                }
            }
        }

        AnimatedVisibility(
            visible = !isLocked && isInlineStyle && isExpanded && breadcrumbPath.isNullOrEmpty() && inlineContent != null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 10.dp, bottom = 10.dp)
            ) {
                HorizontalDivider(color = KairoOutlineVariant.copy(alpha = 0.2f))
                Spacer(modifier = Modifier.height(10.dp))
                inlineContent?.invoke()
            }
        }
        }
    }
}

/**
 * Leaf List Item Card (For items with no subtasks):
 * - Reorder handle on the very left
 * - Checkbox + Title + Notes/Date
 * - 3-dots Menu: Details, Add Subtask, Adjust Parent, Edit, Delete
 * - Clicking the card opens details sheet
 */
@Composable
private fun LeafListItemCard(
    item: ListItem,
    breadcrumbPath: List<String>? = null,
    isBeingDragged: Boolean = false,
    dragOffsetY: Float = 0f,
    dragHandleModifier: Modifier = Modifier,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onToggleCompleted: (id: String) -> Unit,
    onNavigateToLocation: (() -> Unit)? = null,
    onShowDetails: () -> Unit,
    onAddSubtask: (parentId: String) -> Unit,
    onAdjustParent: (item: ListItem) -> Unit,
    onEdit: (item: ListItem) -> Unit,
    onDelete: (item: ListItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var itemMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) KairoPrimary.copy(alpha = 0.08f) else if (isBeingDragged) KairoSurfaceContainerHigh else KairoSurfaceContainer,
        border = BorderStroke(
            1.2.dp,
            if (isSelected) KairoPrimary else if (isBeingDragged) KairoPrimary else KairoOutlineVariant.copy(alpha = 0.2f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isBeingDragged) {
                    Modifier
                        .zIndex(2f)
                        .offset { IntOffset(0, dragOffsetY.roundToInt()) }
                        .shadow(12.dp, RoundedCornerShape(12.dp))
                } else {
                    Modifier
                }
            )
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = {
                if (!isBeingDragged) {
                    if (isSelectionMode) {
                        onToggleSelect()
                    } else if (onNavigateToLocation != null) {
                        onNavigateToLocation()
                    } else {
                        onShowDetails()
                    }
                }
            })
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            var isLocallyCompleted by remember(item.isCompleted) { mutableStateOf(item.isCompleted) }

            // Left Column: 6-dots Drag Indicator on top + Squircle Checkbox below it
            ListCardLeadingControl(
                isCompleted = if (isSelectionMode) isSelected else isLocallyCompleted,
                onToggleCompleted = {
                    if (isSelectionMode) {
                        onToggleSelect()
                    } else {
                        isLocallyCompleted = !isLocallyCompleted
                        onToggleCompleted(item.id)
                    }
                },
                isBeingDragged = isBeingDragged,
                dragHandleModifier = if (isSelectionMode) Modifier else dragHandleModifier
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isLocallyCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (isLocallyCompleted) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (!breadcrumbPath.isNullOrEmpty()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(KairoPrimary.copy(alpha = 0.08f))
                            .clickable { onNavigateToLocation?.invoke() ?: onShowDetails() }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountTree,
                            contentDescription = null,
                            tint = KairoPrimary,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = breadcrumbPath.joinToString("  ›  "),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = KairoPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!item.notes.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.notes,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!item.targetDate.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = null,
                            tint = KairoPrimary,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = item.targetDate,
                            fontSize = 10.sp,
                            color = KairoPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Copy + 3-dots Menu for every leaf item
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.kairo.app.ui.components.CopyIconButton(
                    textToCopy = item.title,
                    contentDescription = "Copy item title",
                    buttonSize = 28.dp,
                    iconSize = 14.dp
                )
                Box {
                    IconButton(
                        onClick = { itemMenuExpanded = true },
                        modifier = Modifier.size(28.dp)
                    ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Item Actions",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }

                DropdownMenu(
                    expanded = itemMenuExpanded,
                    onDismissRequest = { itemMenuExpanded = false },
                    modifier = Modifier.background(KairoSurfaceContainerHigh)
                ) {
                    DropdownMenuItem(
                        text = { Text("Details") },
                        leadingIcon = { Icon(Icons.Default.Info, null, tint = KairoPrimary) },
                        onClick = {
                            itemMenuExpanded = false
                            onShowDetails()
                        }
                    )

                    DropdownMenuItem(
                        text = { Text("Add Subtask") },
                        leadingIcon = { Icon(Icons.Default.Add, null, tint = KairoPrimary) },
                        onClick = {
                            itemMenuExpanded = false
                            onAddSubtask(item.id)
                        }
                    )

                    DropdownMenuItem(
                        text = { Text("Adjust Parent") },
                        leadingIcon = { Icon(Icons.Default.AccountTree, null, tint = KairoPrimary) },
                        onClick = {
                            itemMenuExpanded = false
                            onAdjustParent(item)
                        }
                    )

                    DropdownMenuItem(
                        text = { Text("Edit") },
                        leadingIcon = { Icon(Icons.Default.Edit, null, tint = KairoPrimary) },
                        onClick = {
                            itemMenuExpanded = false
                            onEdit(item)
                        }
                    )

                    HorizontalDivider(color = KairoOutlineVariant.copy(alpha = 0.2f))

                    DropdownMenuItem(
                        text = { Text("Delete", color = KairoHighUrgent) },
                        leadingIcon = { Icon(Icons.Default.DeleteOutline, null, tint = KairoHighUrgent) },
                        onClick = {
                            itemMenuExpanded = false
                            onDelete(item)
                        }
                    )
                }
                }
            }
        }
    }
}

@Composable
private fun ListItemNodeRow(
    item: ListItem,
    listName: String,
    allListItems: List<ListItem>,
    siblingItems: List<ListItem>,
    searchQuery: String,
    draggingItemId: String?,
    dragOffsetY: Float,
    localReorderItems: List<ListItem>?,
    isSelectionMode: Boolean,
    selectedItemIds: Set<String>,
    expandedInlineIds: Set<String>,
    expandedInlineCompletedIds: Set<String>,
    lockedListPins: Map<String, String>,
    unlockedListIds: Set<String>,
    onLockAction: (ListItem, String) -> Unit,
    onShareItem: (ListItem) -> Unit,
    buildDragHandleModifier: (ListItem, List<ListItem>) -> Modifier,
    onToggleSelect: (String) -> Unit,
    onToggleInlineExpand: (String) -> Unit,
    onToggleInlineCompleted: (String) -> Unit,
    onToggleSublistStyle: (ListItem) -> Unit,
    onQuickAddChild: (parentId: String, title: String) -> Unit,
    onToggleCompleted: (String) -> Unit,
    onDrillDown: (ListItem) -> Unit,
    onNavigateToLocation: (item: ListItem, includeSelfInBreadcrumbs: Boolean) -> Unit,
    onShowDetails: (ListItem) -> Unit,
    onAddSubtaskToParent: (parentId: String) -> Unit,
    onAddSubtaskToLeaf: (parentId: String) -> Unit,
    onAdjustParent: (ListItem) -> Unit,
    onEdit: (ListItem) -> Unit,
    onDelete: (ListItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val isBeingDragged = (item.id == draggingItemId)
    val childSubtasks = remember(item.id, allListItems) {
        allListItems.filter { it.parentId == item.id }
    }
    val hasSubtasks = childSubtasks.isNotEmpty()
    val descendantItems = remember(item.id, allListItems, hasSubtasks) {
        if (!hasSubtasks) emptyList()
        else {
            val descIds = ListRepository.getDescendantIds(item.id, allListItems)
            allListItems.filter { descIds.contains(it.id) }
        }
    }
    val completedSubtasks = descendantItems.count { it.isCompleted }
    val breadcrumbPath = if (searchQuery.isNotBlank()) {
        ListRepository.getBreadcrumbPath(item.id, allListItems, listName)
    } else null

    if (hasSubtasks) {
        val isExpanded = expandedInlineIds.contains(item.id)
        val itemHasPin = lockedListPins.containsKey(item.id)
        val itemIsLocked = itemHasPin && !unlockedListIds.contains(item.id)
        ParentListItemCard(
            item = item,
            completedSubtasks = completedSubtasks,
            totalSubtasks = descendantItems.size,
            directSubtasksCount = childSubtasks.size,
            breadcrumbPath = breadcrumbPath,
            isBeingDragged = isBeingDragged,
            dragOffsetY = if (isBeingDragged) dragOffsetY else 0f,
            dragHandleModifier = buildDragHandleModifier(item, siblingItems),
            isSelectionMode = isSelectionMode,
            isSelected = selectedItemIds.contains(item.id),
            onToggleSelect = { onToggleSelect(item.id) },
            isExpanded = isExpanded,
            onToggleExpand = { onToggleInlineExpand(item.id) },
            onToggleSublistStyle = onToggleSublistStyle,
            isLocked = itemIsLocked,
            hasPin = itemHasPin,
            onLockAction = onLockAction,
            onShareItem = onShareItem,
            inlineContent = if (!itemIsLocked && item.sublistStyle == SublistStyle.INLINE && isExpanded && breadcrumbPath.isNullOrEmpty()) {
                {
                    InlineSublistBranch(
                        parentItem = item,
                        listName = listName,
                        allListItems = allListItems,
                        draggingItemId = draggingItemId,
                        dragOffsetY = dragOffsetY,
                        localReorderItems = localReorderItems,
                        isSelectionMode = isSelectionMode,
                        selectedItemIds = selectedItemIds,
                        expandedInlineIds = expandedInlineIds,
                        expandedInlineCompletedIds = expandedInlineCompletedIds,
                        lockedListPins = lockedListPins,
                        unlockedListIds = unlockedListIds,
                        onLockAction = onLockAction,
                        onShareItem = onShareItem,
                        buildDragHandleModifier = buildDragHandleModifier,
                        onToggleSelect = onToggleSelect,
                        onToggleInlineExpand = onToggleInlineExpand,
                        onToggleInlineCompleted = onToggleInlineCompleted,
                        onToggleSublistStyle = onToggleSublistStyle,
                        onQuickAddChild = onQuickAddChild,
                        onToggleCompleted = onToggleCompleted,
                        onDrillDown = onDrillDown,
                        onNavigateToLocation = onNavigateToLocation,
                        onShowDetails = onShowDetails,
                        onAddSubtaskToParent = onAddSubtaskToParent,
                        onAddSubtaskToLeaf = onAddSubtaskToLeaf,
                        onAdjustParent = onAdjustParent,
                        onEdit = onEdit,
                        onDelete = onDelete
                    )
                }
            } else null,
            onToggleCompleted = onToggleCompleted,
            onDrillDown = { onDrillDown(item) },
            onNavigateToLocation = if (breadcrumbPath != null) {
                { onNavigateToLocation(item, true) }
            } else null,
            onShowDetails = { onShowDetails(item) },
            onAddSubtask = onAddSubtaskToParent,
            onAdjustParent = onAdjustParent,
            onEdit = onEdit,
            onDelete = onDelete,
            modifier = modifier
        )
    } else {
        LeafListItemCard(
            item = item,
            breadcrumbPath = breadcrumbPath,
            isBeingDragged = isBeingDragged,
            dragOffsetY = if (isBeingDragged) dragOffsetY else 0f,
            dragHandleModifier = buildDragHandleModifier(item, siblingItems),
            isSelectionMode = isSelectionMode,
            isSelected = selectedItemIds.contains(item.id),
            onToggleSelect = { onToggleSelect(item.id) },
            onToggleCompleted = onToggleCompleted,
            onNavigateToLocation = if (breadcrumbPath != null) {
                { onNavigateToLocation(item, false) }
            } else null,
            onShowDetails = { onShowDetails(item) },
            onAddSubtask = onAddSubtaskToLeaf,
            onAdjustParent = onAdjustParent,
            onEdit = onEdit,
            onDelete = onDelete,
            modifier = modifier
        )
    }
}

@Composable
private fun InlineSublistBranch(
    parentItem: ListItem,
    listName: String,
    allListItems: List<ListItem>,
    draggingItemId: String?,
    dragOffsetY: Float,
    localReorderItems: List<ListItem>?,
    isSelectionMode: Boolean,
    selectedItemIds: Set<String>,
    expandedInlineIds: Set<String>,
    expandedInlineCompletedIds: Set<String>,
    lockedListPins: Map<String, String>,
    unlockedListIds: Set<String>,
    onLockAction: (ListItem, String) -> Unit,
    onShareItem: (ListItem) -> Unit,
    buildDragHandleModifier: (ListItem, List<ListItem>) -> Modifier,
    onToggleSelect: (String) -> Unit,
    onToggleInlineExpand: (String) -> Unit,
    onToggleInlineCompleted: (String) -> Unit,
    onToggleSublistStyle: (ListItem) -> Unit,
    onQuickAddChild: (parentId: String, title: String) -> Unit,
    onToggleCompleted: (String) -> Unit,
    onDrillDown: (ListItem) -> Unit,
    onNavigateToLocation: (item: ListItem, includeSelfInBreadcrumbs: Boolean) -> Unit,
    onShowDetails: (ListItem) -> Unit,
    onAddSubtaskToParent: (parentId: String) -> Unit,
    onAddSubtaskToLeaf: (parentId: String) -> Unit,
    onAdjustParent: (ListItem) -> Unit,
    onEdit: (ListItem) -> Unit,
    onDelete: (ListItem) -> Unit
) {
    var quickTitle by remember(parentItem.id) { mutableStateOf("") }

    val directChildren = remember(parentItem.id, allListItems) {
        allListItems.filter { it.parentId == parentItem.id }
    }
    val activeChildren = remember(directChildren, allListItems) {
        val (parents, leaves) = directChildren
            .filter { !it.isCompleted }
            .partition { ch -> allListItems.any { it.parentId == ch.id } }
        parents.sortedBy { it.position } + leaves.sortedBy { it.position }
    }
    val completedChildren = remember(directChildren, allListItems) {
        val (parents, leaves) = directChildren
            .filter { it.isCompleted }
            .partition { ch -> allListItems.any { it.parentId == ch.id } }
        parents.sortedBy { it.position } + leaves.sortedBy { it.position }
    }

    val displayActiveChildren = if (draggingItemId != null && activeChildren.any { it.id == draggingItemId }) {
        localReorderItems ?: activeChildren
    } else {
        activeChildren
    }
    val displayCompletedChildren = if (draggingItemId != null && completedChildren.any { it.id == draggingItemId }) {
        localReorderItems ?: completedChildren
    } else {
        completedChildren
    }

    fun submitQuickAdd() {
        val clean = quickTitle.trim()
        if (clean.isNotBlank()) {
            onQuickAddChild(parentItem.id, clean)
            quickTitle = ""
        }
    }

    Row(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .height(36.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(KairoPrimary.copy(alpha = 0.4f))
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = quickTitle,
                    onValueChange = { quickTitle = it },
                    placeholder = {
                        Text(
                            text = "Add subtask under \"${parentItem.title}\"...",
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions.Default.copy(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitQuickAdd() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = KairoPrimary,
                        unfocusedBorderColor = KairoOutlineVariant.copy(alpha = 0.25f),
                        cursorColor = KairoPrimary,
                        unfocusedContainerColor = KairoSurfaceContainerLow,
                        focusedContainerColor = KairoSurfaceContainerLow
                    ),
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    onClick = { submitQuickAdd() },
                    enabled = quickTitle.isNotBlank(),
                    shape = RoundedCornerShape(10.dp),
                    color = if (quickTitle.isNotBlank()) KairoPrimary else KairoSurfaceContainerLow,
                    border = BorderStroke(
                        1.dp,
                        if (quickTitle.isNotBlank()) KairoPrimary else KairoOutlineVariant.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add subtask",
                            tint = if (quickTitle.isNotBlank()) Color(0xFF1E1F26) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (displayActiveChildren.isEmpty() && displayCompletedChildren.isEmpty()) {
                Text(
                    text = "No subtasks yet",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else {
                displayActiveChildren.forEach { child ->
                    ListItemNodeRow(
                        item = child,
                        listName = listName,
                        allListItems = allListItems,
                        siblingItems = displayActiveChildren,
                        searchQuery = "",
                        draggingItemId = draggingItemId,
                        dragOffsetY = dragOffsetY,
                        localReorderItems = localReorderItems,
                        isSelectionMode = isSelectionMode,
                        selectedItemIds = selectedItemIds,
                        expandedInlineIds = expandedInlineIds,
                        expandedInlineCompletedIds = expandedInlineCompletedIds,
                        lockedListPins = lockedListPins,
                        unlockedListIds = unlockedListIds,
                        onLockAction = onLockAction,
                        onShareItem = onShareItem,
                        buildDragHandleModifier = buildDragHandleModifier,
                        onToggleSelect = onToggleSelect,
                        onToggleInlineExpand = onToggleInlineExpand,
                        onToggleInlineCompleted = onToggleInlineCompleted,
                        onToggleSublistStyle = onToggleSublistStyle,
                        onQuickAddChild = onQuickAddChild,
                        onToggleCompleted = onToggleCompleted,
                        onDrillDown = onDrillDown,
                        onNavigateToLocation = onNavigateToLocation,
                        onShowDetails = onShowDetails,
                        onAddSubtaskToParent = onAddSubtaskToParent,
                        onAddSubtaskToLeaf = onAddSubtaskToLeaf,
                        onAdjustParent = onAdjustParent,
                        onEdit = onEdit,
                        onDelete = onDelete
                    )
                }

                if (displayCompletedChildren.isNotEmpty()) {
                    val isInlineCompExpanded = expandedInlineCompletedIds.contains(parentItem.id)
                    val compChevronRot by animateFloatAsState(
                        targetValue = if (isInlineCompExpanded) 180f else 0f,
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                        label = "inline_comp_${parentItem.id}"
                    )

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = KairoSurfaceContainerLow,
                        border = BorderStroke(1.dp, KairoOutlineVariant.copy(alpha = 0.16f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onToggleInlineCompleted(parentItem.id) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF10B981),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Completed (${displayCompletedChildren.size})",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(16.dp)
                                    .rotate(compChevronRot)
                            )
                        }
                    }

                    AnimatedVisibility(visible = isInlineCompExpanded) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            displayCompletedChildren.forEach { child ->
                                ListItemNodeRow(
                                    item = child,
                                    listName = listName,
                                    allListItems = allListItems,
                                    siblingItems = displayCompletedChildren,
                                    searchQuery = "",
                                    draggingItemId = draggingItemId,
                                    dragOffsetY = dragOffsetY,
                                    localReorderItems = localReorderItems,
                                    isSelectionMode = isSelectionMode,
                                    selectedItemIds = selectedItemIds,
                                    expandedInlineIds = expandedInlineIds,
                                    expandedInlineCompletedIds = expandedInlineCompletedIds,
                                    lockedListPins = lockedListPins,
                                    unlockedListIds = unlockedListIds,
                                    onLockAction = onLockAction,
                                    onShareItem = onShareItem,
                                    buildDragHandleModifier = buildDragHandleModifier,
                                    onToggleSelect = onToggleSelect,
                                    onToggleInlineExpand = onToggleInlineExpand,
                                    onToggleInlineCompleted = onToggleInlineCompleted,
                                    onToggleSublistStyle = onToggleSublistStyle,
                                    onQuickAddChild = onQuickAddChild,
                                    onToggleCompleted = onToggleCompleted,
                                    onDrillDown = onDrillDown,
                                    onNavigateToLocation = onNavigateToLocation,
                                    onShowDetails = onShowDetails,
                                    onAddSubtaskToParent = onAddSubtaskToParent,
                                    onAddSubtaskToLeaf = onAddSubtaskToLeaf,
                                    onAdjustParent = onAdjustParent,
                                    onEdit = onEdit,
                                    onDelete = onDelete
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
