package com.kairo.app.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kairo.app.feature.lists.data.ListRepository
import com.kairo.app.feature.lists.model.ListIconCatalog
import com.kairo.app.feature.lists.model.ListIconDisplay
import com.kairo.app.feature.lists.model.ListWithStats
import com.kairo.app.feature.lists.model.LockedTargetInfo
import com.kairo.app.feature.lists.model.ShareTargetType
import com.kairo.app.feature.lists.model.TaskList
import com.kairo.app.feature.lists.ui.AdjustParentGroupDialog
import com.kairo.app.feature.lists.ui.AdjustParentListDialog
import com.kairo.app.feature.lists.ui.AdjustParentListsDialog
import com.kairo.app.feature.lists.ui.CreateListDialog
import com.kairo.app.feature.lists.ui.ListCardLeadingControl
import com.kairo.app.feature.lists.ui.ListDetailScreen
import com.kairo.app.feature.lists.ui.ListPinDialog
import com.kairo.app.feature.lists.ui.PinDialogMode
import com.kairo.app.feature.lists.ui.ShareListDialog
import com.kairo.app.feature.lists.ui.ShareTargetInfo
import com.kairo.app.feature.lists.ui.TaskListDetailsBottomSheet
import kotlin.math.roundToInt
import com.kairo.app.ui.components.AppHeader
import com.kairo.app.ui.components.SectionHeader
import com.kairo.app.ui.components.SectionType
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
private fun SearchSectionHeader(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title.uppercase(),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 0.8.sp
        )
        Text(
            text = "$count found",
            fontSize = 12.sp,
            color = KairoPrimary,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun ListsScreen(
    resetTrigger: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        ListRepository.fetchFromSupabase()
    }

    var searchQuery by remember { mutableStateOf("") }
    var isSearchActive by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    // Multi-selection state
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedListIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedItemIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var completedExpanded by remember { mutableStateOf(false) }
    var showDeleteWarningDialog by remember { mutableStateOf(false) }
    var showCompleteWarningDialog by remember { mutableStateOf(false) }
    var showAdjustParentListsDialog by remember { mutableStateOf(false) }
    var showCopyListsDialog by remember { mutableStateOf(false) }
    var showAdjustSearchedItemsDialog by remember { mutableStateOf(false) }
    var showCopySearchedItemsDialog by remember { mutableStateOf(false) }

    // Navigation state to Dedicated List Details Page
    var selectedListId by remember { mutableStateOf<String?>(null) }
    var initialDrillDownItemId by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()

    LaunchedEffect(resetTrigger) {
        if (resetTrigger > 0) {
            selectedListId = null
            initialDrillDownItemId = null
            isSearchActive = false
            searchQuery = ""
            isSelectionMode = false
            selectedListIds = emptySet()
            selectedItemIds = emptySet()
            showAdjustParentListsDialog = false
            showCopyListsDialog = false
            showAdjustSearchedItemsDialog = false
            showCopySearchedItemsDialog = false
            listState.scrollToItem(0)
        }
    }

    // Dialog state for creating / editing list
    var showCreateDialog by remember { mutableStateOf(false) }
    var listForDetails by remember { mutableStateOf<ListWithStats?>(null) }
    var listToEdit by remember { mutableStateOf<TaskList?>(null) }
    var listToAdjustParent by remember { mutableStateOf<TaskList?>(null) }
    var listToDelete by remember { mutableStateOf<TaskList?>(null) }

    // PIN lock dialog state
    var pinTargetList by remember { mutableStateOf<TaskList?>(null) }
    var pinTargetOverride by remember { mutableStateOf<LockedTargetInfo?>(null) }
    var pinDialogMode by remember { mutableStateOf<PinDialogMode?>(null) }
    var shareTarget by remember { mutableStateOf<ShareTargetInfo?>(null) }

    val allListsWithStats by ListRepository.listsWithStats.collectAsState()
    val allItems by ListRepository.items.collectAsState()
    val lockedListPins by ListRepository.lockedListPins.collectAsState()
    val unlockedListIds by ListRepository.unlockedListIds.collectAsState()

    BackHandler(enabled = isSelectionMode) {
        isSelectionMode = false
        selectedListIds = emptySet()
        selectedItemIds = emptySet()
        showAdjustParentListsDialog = false
        showCopyListsDialog = false
        showAdjustSearchedItemsDialog = false
        showCopySearchedItemsDialog = false
    }

    BackHandler(enabled = !isSelectionMode && isSearchActive) {
        isSearchActive = false
        searchQuery = ""
    }

    // If a list is selected, display dedicated ListDetailScreen
    if (selectedListId != null) {
        ListDetailScreen(
            listId = selectedListId!!,
            initialDrillDownItemId = initialDrillDownItemId,
            onBack = {
                val currentId = selectedListId
                if (currentId != null) {
                    ListRepository.lockAllInList(currentId)
                }
                selectedListId = null
                initialDrillDownItemId = null
            }
        )
        return
    }

    val matchingLists = remember(allListsWithStats, searchQuery) {
        if (searchQuery.isBlank()) {
            allListsWithStats
        } else {
            val q = searchQuery.trim()
            allListsWithStats.filter { stats ->
                stats.list.name.contains(q, ignoreCase = true)
            }
        }
    }

    val matchingItems = remember(allItems, searchQuery, lockedListPins, unlockedListIds) {
        if (searchQuery.isBlank()) {
            emptyList()
        } else {
            allItems.filter {
                !ListRepository.hasLockedStrictAncestor(it) &&
                    !ListRepository.isItemDirectlyLocked(it.id) &&
                    (it.title.contains(searchQuery, ignoreCase = true) ||
                        (it.notes?.contains(searchQuery, ignoreCase = true) == true))
            }
        }
    }

    LaunchedEffect(isSelectionMode, searchQuery, matchingLists, matchingItems) {
        if (isSelectionMode) {
            val validListIds = matchingLists.map { it.list.id }.toSet()
            val validItemIds = matchingItems.map { it.id }.toSet()
            val prunedLists = selectedListIds.intersect(validListIds)
            val prunedItems = selectedItemIds.intersect(validItemIds)
            if (prunedLists != selectedListIds) selectedListIds = prunedLists
            if (prunedItems != selectedItemIds) selectedItemIds = prunedItems
        }
    }

    // Drag-to-reorder state for main lists
    var draggingListId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var localReorderLists by remember { mutableStateOf<List<ListWithStats>?>(null) }

    fun buildListDragHandleModifier(stats: ListWithStats, currentLists: List<ListWithStats>): Modifier {
        return Modifier.pointerInput(stats.list.id) {
            detectDragGestures(
                onDragStart = {
                    draggingListId = stats.list.id
                    dragOffsetY = 0f
                    localReorderLists = currentLists
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    dragOffsetY += dragAmount.y
                    val current = localReorderLists
                    val currentId = draggingListId
                    if (current != null && currentId != null) {
                        val currentIndex = current.indexOfFirst { it.list.id == currentId }
                        val itemThreshold = 100f
                        if (dragOffsetY > itemThreshold && currentIndex in 0 until current.lastIndex) {
                            val mutable = current.toMutableList()
                            val targetIndex = currentIndex + 1
                            val item = mutable.removeAt(currentIndex)
                            mutable.add(targetIndex, item)
                            localReorderLists = mutable
                            dragOffsetY -= itemThreshold
                        } else if (dragOffsetY < -itemThreshold && currentIndex > 0) {
                            val mutable = current.toMutableList()
                            val targetIndex = currentIndex - 1
                            val item = mutable.removeAt(currentIndex)
                            mutable.add(targetIndex, item)
                            localReorderLists = mutable
                            dragOffsetY += itemThreshold
                        }
                    }
                },
                onDragEnd = {
                    localReorderLists?.let { reordered ->
                        ListRepository.reorderLists(reordered.map { it.list })
                    }
                    draggingListId = null
                    dragOffsetY = 0f
                    localReorderLists = null
                },
                onDragCancel = {
                    draggingListId = null
                    dragOffsetY = 0f
                    localReorderLists = null
                }
            )
        }
    }

    Scaffold(
        topBar = {
            if (isSelectionMode) {
                val totalSelectedCount = selectedListIds.size + selectedItemIds.size
                val visibleListIds = remember(matchingLists) { matchingLists.map { it.list.id }.toSet() }
                val visibleItemIds = remember(matchingItems) { matchingItems.map { it.id }.toSet() }
                val allVisibleSelected = (visibleListIds.isNotEmpty() || visibleItemIds.isNotEmpty()) &&
                    visibleListIds.all { selectedListIds.contains(it) } &&
                    visibleItemIds.all { selectedItemIds.contains(it) }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(KairoBackground)
                ) {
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
                                selectedListIds = emptySet()
                                selectedItemIds = emptySet()
                            }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cancel selection",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = if (totalSelectedCount == 0) {
                                    if (searchQuery.isNotBlank()) "Select results" else "Select lists"
                                } else {
                                    "$totalSelectedCount selected"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        // Select All / Deselect All scoped strictly to visible lists/search results
                        TextButton(onClick = {
                            if (allVisibleSelected) {
                                selectedListIds = emptySet()
                                selectedItemIds = emptySet()
                            } else {
                                selectedListIds = visibleListIds
                                selectedItemIds = visibleItemIds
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
                                    selectedListIds = emptySet()
                                    selectedItemIds = emptySet()
                                }
                            ) {
                                Text("Clear Search", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            } else {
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
                    searchPlaceholder = "Search lists & items...",
                    onSettingsClick = { showSettingsDialog = true },
                    moreMenuContent = { dismissMenu ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Select",
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.SelectAll,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                dismissMenu()
                                isSelectionMode = true
                                selectedListIds = emptySet()
                                selectedItemIds = emptySet()
                            }
                        )
                    }
                )
            }
        },
        floatingActionButton = {
            if (!isSelectionMode) {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = KairoPrimary,
                    contentColor = Color(0xFF1E1F26),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.padding(bottom = 12.dp, end = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "New List",
                        modifier = Modifier.size(24.dp)
                    )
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
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                val isSearching = searchQuery.isNotBlank()
                val hasSearchMatches = matchingLists.isNotEmpty() || matchingItems.isNotEmpty()

                if (isSearching && !hasSearchMatches) {
                    // Empty search results state
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(KairoPrimary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                                    contentDescription = null,
                                    tint = KairoPrimary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Text(
                                text = "No matching lists or items found",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = "Try searching for a different keyword",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp
                            )
                        }
                    }
                } else if (!isSearching && allListsWithStats.isEmpty()) {
                    // Empty lists state
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(KairoPrimary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                                    contentDescription = null,
                                    tint = KairoPrimary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Text(
                                text = "No lists yet",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = "Create your first list to organize projects, packing, or groceries.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp
                            )

                            Spacer(modifier = Modifier.height(20.dp))
                            Button(
                                onClick = { showCreateDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = KairoPrimary, contentColor = Color(0xFF1E1F26))
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Create List", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                } else if (isSearching) {
                    // Search Results: Both matching lists and matching items
                    if (matchingLists.isEmpty() && matchingItems.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "No lists or items matching \"$searchQuery\"",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Try searching with a different term",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (matchingLists.isNotEmpty()) {
                                item(key = "section_search_lists_header") {
                                    SearchSectionHeader(
                                        title = "Lists",
                                        count = matchingLists.size
                                    )
                                }
                                itemsIndexed(matchingLists, key = { _, stats -> "search_list_${stats.list.id}" }) { _, stats ->
                                    val isLocked = ListRepository.isListLocked(stats.list.id)
                                    val hasPin = ListRepository.hasPin(stats.list.id)
                                    ListOverviewCard(
                                        stats = stats,
                                        isBeingDragged = false,
                                        dragOffsetY = 0f,
                                        dragHandleModifier = Modifier,
                                        isSelectionMode = isSelectionMode,
                                        isSelected = selectedListIds.contains(stats.list.id),
                                        isLocked = isLocked,
                                        hasPin = hasPin,
                                        onSelectionChange = { checked ->
                                            selectedListIds = if (checked) selectedListIds + stats.list.id else selectedListIds - stats.list.id
                                        },
                                        onToggleComplete = {
                                            ListRepository.setListCompleted(stats.list.id, !stats.isCompleted)
                                        },
                                        onClick = {
                                            if (isLocked) {
                                                pinTargetList = stats.list
                                                pinDialogMode = PinDialogMode.UNLOCK_TEMPORARY
                                            } else {
                                                selectedListId = stats.list.id
                                            }
                                        },
                                        onDetails = { listForDetails = stats },
                                        onEdit = { listToEdit = stats.list },
                                        onAdjustParent = { listToAdjustParent = stats.list },
                                        onToggleLock = {
                                            pinTargetList = stats.list
                                            pinDialogMode = if (hasPin) PinDialogMode.REMOVE_PIN else PinDialogMode.SET_PIN
                                        },
                                        onShare = {
                                            shareTarget = ShareTargetInfo(
                                                targetType = ShareTargetType.LIST,
                                                targetId = stats.list.id,
                                                listId = stats.list.id,
                                                title = stats.list.name,
                                                iconName = stats.list.iconName,
                                                hasPinLock = hasPin
                                            )
                                        },
                                        onDelete = { listToDelete = stats.list }
                                    )
                                }
                            }

                            if (matchingItems.isNotEmpty()) {
                                item(key = "section_search_items_header") {
                                    SearchSectionHeader(
                                        title = "Items",
                                        count = matchingItems.size
                                    )
                                }
                                itemsIndexed(matchingItems, key = { _, item -> "search_item_${item.id}" }) { _, item ->
                                    val breadcrumbPath = remember(item.id, allItems) {
                                        ListRepository.getBreadcrumbPath(item.id, allItems)
                                    }

                                    SearchListItemRow(
                                        item = item,
                                        breadcrumbPath = breadcrumbPath,
                                        isSelectionMode = isSelectionMode,
                                        isSelected = selectedItemIds.contains(item.id),
                                        onSelectionChange = { checked ->
                                            selectedItemIds = if (checked) selectedItemIds + item.id else selectedItemIds - item.id
                                        },
                                        onClick = {
                                            val firstLocked = ListRepository.getFirstLockedTargetForItem(item.id)
                                            if (firstLocked != null) {
                                                pinTargetOverride = firstLocked
                                                pinDialogMode = PinDialogMode.UNLOCK_TEMPORARY
                                                initialDrillDownItemId = item.id
                                            } else {
                                                selectedListId = item.listId
                                                initialDrillDownItemId = item.id
                                            }
                                        }
                                    )
                                }
                            }

                            item {
                                Spacer(modifier = Modifier.height(72.dp))
                            }
                        }
                    }
                } else {
                    // Main List View: Active Lists (with drag reorder) + Collapsed Completed Lists
                    val activeLists = remember(matchingLists) { matchingLists.filter { !it.isCompleted } }
                    val completedLists = remember(matchingLists) { matchingLists.filter { it.isCompleted } }
                    val displayActiveLists = if (draggingListId != null) (localReorderLists ?: activeLists) else activeLists

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (displayActiveLists.isNotEmpty()) {
                            itemsIndexed(displayActiveLists, key = { _, stats -> stats.list.id }) { index, stats ->
                                val isBeingDragged = (stats.list.id == draggingListId)
                                val isLocked = ListRepository.isListLocked(stats.list.id)
                                val hasPin = ListRepository.hasPin(stats.list.id)
                                ListOverviewCard(
                                    stats = stats,
                                    isBeingDragged = isBeingDragged,
                                    dragOffsetY = if (isBeingDragged) dragOffsetY else 0f,
                                    dragHandleModifier = if (!isSelectionMode) buildListDragHandleModifier(stats, displayActiveLists) else Modifier,
                                    isSelectionMode = isSelectionMode,
                                    isSelected = selectedListIds.contains(stats.list.id),
                                    isLocked = isLocked,
                                    hasPin = hasPin,
                                    onSelectionChange = { checked ->
                                        selectedListIds = if (checked) selectedListIds + stats.list.id else selectedListIds - stats.list.id
                                    },
                                    onToggleComplete = {
                                        ListRepository.setListCompleted(stats.list.id, !stats.isCompleted)
                                    },
                                    onClick = {
                                        if (draggingListId == null) {
                                            if (isLocked) {
                                                pinTargetList = stats.list
                                                pinDialogMode = PinDialogMode.UNLOCK_TEMPORARY
                                            } else {
                                                selectedListId = stats.list.id
                                            }
                                        }
                                    },
                                    onDetails = { listForDetails = stats },
                                    onEdit = { listToEdit = stats.list },
                                    onAdjustParent = { listToAdjustParent = stats.list },
                                    onToggleLock = {
                                        pinTargetList = stats.list
                                        pinDialogMode = if (hasPin) PinDialogMode.REMOVE_PIN else PinDialogMode.SET_PIN
                                    },
                                    onShare = {
                                        shareTarget = ShareTargetInfo(
                                            targetType = ShareTargetType.LIST,
                                            targetId = stats.list.id,
                                            listId = stats.list.id,
                                            title = stats.list.name,
                                            iconName = stats.list.iconName,
                                            hasPinLock = hasPin
                                        )
                                    },
                                    onDelete = { listToDelete = stats.list },
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }

                        if (completedLists.isNotEmpty()) {
                            val isCompletedAllSelected = completedLists.all { selectedListIds.contains(it.list.id) }
                            item(key = "section_completed_lists_header") {
                                SectionHeader(
                                    title = "Completed",
                                    countText = "${completedLists.size} completed",
                                    sectionType = SectionType.COMPLETED,
                                    isExpanded = completedExpanded,
                                    onToggle = { completedExpanded = !completedExpanded },
                                    showCheckbox = isSelectionMode,
                                    isChecked = isCompletedAllSelected,
                                    onCheckedChange = { checked ->
                                        val ids = completedLists.map { it.list.id }.toSet()
                                        selectedListIds = if (checked) selectedListIds + ids else selectedListIds - ids
                                    }
                                )
                            }

                            if (completedExpanded) {
                                itemsIndexed(completedLists, key = { _, stats -> stats.list.id }) { _, stats ->
                                    val isLocked = ListRepository.isListLocked(stats.list.id)
                                    val hasPin = ListRepository.hasPin(stats.list.id)
                                    ListOverviewCard(
                                        stats = stats,
                                        isBeingDragged = false,
                                        dragOffsetY = 0f,
                                        dragHandleModifier = Modifier,
                                        isSelectionMode = isSelectionMode,
                                        isSelected = selectedListIds.contains(stats.list.id),
                                        isLocked = isLocked,
                                        hasPin = hasPin,
                                        onSelectionChange = { checked ->
                                            selectedListIds = if (checked) selectedListIds + stats.list.id else selectedListIds - stats.list.id
                                        },
                                        onToggleComplete = {
                                            ListRepository.setListCompleted(stats.list.id, !stats.isCompleted)
                                        },
                                        onClick = {
                                            if (isLocked) {
                                                pinTargetList = stats.list
                                                pinDialogMode = PinDialogMode.UNLOCK_TEMPORARY
                                            } else {
                                                selectedListId = stats.list.id
                                            }
                                        },
                                        onDetails = { listForDetails = stats },
                                        onEdit = { listToEdit = stats.list },
                                        onAdjustParent = { listToAdjustParent = stats.list },
                                        onToggleLock = {
                                            pinTargetList = stats.list
                                            pinDialogMode = if (hasPin) PinDialogMode.REMOVE_PIN else PinDialogMode.SET_PIN
                                        },
                                        onShare = {
                                            shareTarget = ShareTargetInfo(
                                                targetType = ShareTargetType.LIST,
                                                targetId = stats.list.id,
                                                listId = stats.list.id,
                                                title = stats.list.name,
                                                iconName = stats.list.iconName,
                                                hasPinLock = hasPin
                                            )
                                        },
                                        onDelete = { listToDelete = stats.list },
                                        modifier = Modifier.animateItem()
                                    )
                                }
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(80.dp))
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
                        val totalSelectedCount = selectedListIds.size + selectedItemIds.size
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (totalSelectedCount > 0) KairoPrimary.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (totalSelectedCount > 0) KairoPrimary.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.1f)
                                )
                            ) {
                                Text(
                                    text = "$totalSelectedCount",
                                    color = if (totalSelectedCount > 0) KairoPrimary else Color.White,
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
                                    if (totalSelectedCount == 0) {
                                        Toast.makeText(context, "Nothing selected", Toast.LENGTH_SHORT).show()
                                    } else {
                                        showCompleteWarningDialog = true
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
                                    if (totalSelectedCount == 0) {
                                        Toast.makeText(context, "Nothing selected", Toast.LENGTH_SHORT).show()
                                    } else if (selectedListIds.isNotEmpty() && selectedItemIds.isNotEmpty()) {
                                        Toast.makeText(context, "Select either lists or items to adjust", Toast.LENGTH_SHORT).show()
                                    } else if (selectedItemIds.isNotEmpty()) {
                                        showAdjustSearchedItemsDialog = true
                                    } else {
                                        showAdjustParentListsDialog = true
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
                                    if (totalSelectedCount == 0) {
                                        Toast.makeText(context, "Nothing selected", Toast.LENGTH_SHORT).show()
                                    } else if (selectedListIds.isNotEmpty() && selectedItemIds.isNotEmpty()) {
                                        Toast.makeText(context, "Select either lists or items to copy", Toast.LENGTH_SHORT).show()
                                    } else if (selectedItemIds.isNotEmpty()) {
                                        showCopySearchedItemsDialog = true
                                    } else {
                                        showCopyListsDialog = true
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
                                    if (totalSelectedCount == 0) {
                                        Toast.makeText(context, "Nothing selected", Toast.LENGTH_SHORT).show()
                                    } else {
                                        showDeleteWarningDialog = true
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

    // Settings Modal
    if (showSettingsDialog) {
        SettingsDialog(onDismissRequest = { showSettingsDialog = false })
    }

    // List Details Bottom Sheet (Strictly View-Only)
    if (listForDetails != null) {
        TaskListDetailsBottomSheet(
            list = listForDetails!!.list,
            listStats = listForDetails!!,
            onDismiss = { listForDetails = null }
        )
    }

    // Create List Dialog
    if (showCreateDialog) {
        CreateListDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, iconName, initialSubtasks ->
                val newList = ListRepository.createList(name, iconName, initialSubtasks)
                showCreateDialog = false
                // Seamlessly open the new list!
                selectedListId = newList.id
            }
        )
    }

    // Edit List Dialog
    if (listToEdit != null) {
        CreateListDialog(
            initialList = listToEdit,
            onDismiss = { listToEdit = null },
            onConfirm = { name, iconName, _ ->
                ListRepository.updateList(listToEdit!!.id, name, iconName)
                listToEdit = null
            }
        )
    }

    // Adjust Parent List Dialog (Single list via card action)
    if (listToAdjustParent != null) {
        AdjustParentListDialog(
            currentList = listToAdjustParent!!,
            allLists = allListsWithStats.map { it.list },
            onDismiss = { listToAdjustParent = null },
            onConfirmMove = { targetListId ->
                ListRepository.moveListIntoList(listToAdjustParent!!.id, targetListId)
                listToAdjustParent = null
            }
        )
    }

    // Adjust Parent for Selected Lists Dialog (Batch Move via Selection)
    if (showAdjustParentListsDialog) {
        val selectedLists = allListsWithStats
            .filter { selectedListIds.contains(it.list.id) }
            .map { it.list }
        AdjustParentListsDialog(
            selectedLists = selectedLists,
            allLists = allListsWithStats.map { it.list },
            onDismiss = { showAdjustParentListsDialog = false },
            onConfirmMove = { targetListId ->
                val count = selectedListIds.size
                val targetList = allListsWithStats.find { it.list.id == targetListId }?.list
                ListRepository.moveListsIntoList(selectedListIds, targetListId)
                selectedListIds = emptySet()
                isSelectionMode = false
                showAdjustParentListsDialog = false
                val targetName = targetList?.name ?: "target list"
                Toast.makeText(context, "$count list(s) moved under $targetName", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Copy Selected Lists into Target List Dialog (Batch Copy via Selection)
    if (showCopyListsDialog) {
        val selectedLists = allListsWithStats
            .filter { selectedListIds.contains(it.list.id) }
            .map { it.list }
        AdjustParentListsDialog(
            selectedLists = selectedLists,
            allLists = allListsWithStats.map { it.list },
            isCopyMode = true,
            onDismiss = { showCopyListsDialog = false },
            onConfirmMove = { targetListId ->
                val count = selectedListIds.size
                val targetList = allListsWithStats.find { it.list.id == targetListId }?.list
                ListRepository.copyListsIntoList(selectedListIds, targetListId)
                selectedListIds = emptySet()
                selectedItemIds = emptySet()
                isSelectionMode = false
                showCopyListsDialog = false
                val targetName = targetList?.name ?: "target list"
                Toast.makeText(context, "$count list(s) copied into $targetName", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Adjust Parent for Selected Searched Items Dialog (Cross-List)
    if (showAdjustSearchedItemsDialog) {
        val selectedItems = remember(selectedItemIds, allItems) {
            allItems.filter { selectedItemIds.contains(it.id) }
        }
        AdjustParentGroupDialog(
            items = selectedItems,
            allItemsInList = selectedItems.firstOrNull()?.let { first ->
                allItems.filter { it.listId == first.listId }
            } ?: emptyList(),
            currentListId = selectedItems.firstOrNull()?.listId,
            allLists = allListsWithStats.filter { !ListRepository.isListLocked(it.list.id) }.map { it.list },
            allItems = allItems.filter { !ListRepository.isListLocked(it.listId) },
            onDismiss = { showAdjustSearchedItemsDialog = false },
            onMoveConfirmed = { newParentId, moveSubtasks ->
                val count = selectedItemIds.size
                ListRepository.adjustItemsParent(selectedItemIds, newParentId, moveSubtasks)
                selectedItemIds = emptySet()
                selectedListIds = emptySet()
                isSelectionMode = false
                showAdjustSearchedItemsDialog = false
                Toast.makeText(context, "$count item(s) moved", Toast.LENGTH_SHORT).show()
            },
            onMoveCrossListConfirmed = { targetListId, newParentId, moveSubtasks ->
                val count = selectedItemIds.size
                ListRepository.adjustItemsParent(selectedItemIds, newParentId, moveSubtasks, targetListId)
                selectedItemIds = emptySet()
                selectedListIds = emptySet()
                isSelectionMode = false
                showAdjustSearchedItemsDialog = false
                Toast.makeText(context, "$count item(s) moved", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Copy Selected Searched Items Dialog (Cross-List)
    if (showCopySearchedItemsDialog) {
        val selectedItems = remember(selectedItemIds, allItems) {
            allItems.filter { selectedItemIds.contains(it.id) }
        }
        AdjustParentGroupDialog(
            items = selectedItems,
            allItemsInList = emptyList(),
            isCopyMode = true,
            currentListId = selectedItems.firstOrNull()?.listId,
            allLists = allListsWithStats.filter { !ListRepository.isListLocked(it.list.id) }.map { it.list },
            allItems = allItems.filter { !ListRepository.isListLocked(it.listId) },
            onDismiss = { showCopySearchedItemsDialog = false },
            onMoveConfirmed = { _, _ -> },
            onCopyConfirmed = { targetListId, newParentId, copySubtasks ->
                val count = selectedItemIds.size
                ListRepository.copyItemsToParent(selectedItemIds, targetListId, newParentId, copySubtasks)
                selectedItemIds = emptySet()
                selectedListIds = emptySet()
                isSelectionMode = false
                showCopySearchedItemsDialog = false
                Toast.makeText(context, "$count item(s) copied", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Delete List Confirmation Dialog
    if (listToDelete != null) {
        AlertDialog(
            onDismissRequest = { listToDelete = null },
            containerColor = KairoSurfaceContainer,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = "Delete '${listToDelete!!.name}'?",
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
                        ListRepository.deleteList(listToDelete!!.id)
                        listToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = KairoHighUrgent),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Delete List", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { listToDelete = null },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, KairoOutlineVariant.copy(alpha = 0.35f))
                ) {
                    Text("Cancel", fontSize = 13.sp)
                }
            }
        )
    }

    // Batch Delete Confirmation Dialog
    // Batch Delete Warning Dialog (Lists and/or Searched Items)
    if (showDeleteWarningDialog) {
        val listCount = selectedListIds.size
        val itemCount = selectedItemIds.size
        val deleteTitle = when {
            listCount > 0 && itemCount > 0 -> "Delete $listCount list(s) & $itemCount item(s)?"
            itemCount > 0 -> "Delete $itemCount item${if (itemCount > 1) "s" else ""}?"
            else -> "Delete $listCount list${if (listCount > 1) "s" else ""}?"
        }
        val deleteBody = when {
            listCount > 0 && itemCount > 0 -> "You are deleting $listCount selected list(s) and $itemCount selected item(s) permanently."
            itemCount > 0 -> "You are deleting $itemCount selected item${if (itemCount > 1) "s" else ""} permanently."
            else -> "You are deleting $listCount list${if (listCount > 1) "s" else ""} and all their items. Are you sure you want to delete them permanently?"
        }
        AlertDialog(
            onDismissRequest = { showDeleteWarningDialog = false },
            title = {
                Text(
                    text = deleteTitle,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = deleteBody,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val lockedCount = selectedListIds.count { ListRepository.isListLocked(it) || ListRepository.hasPin(it) }
                        val deletableListIds = selectedListIds.filter { !ListRepository.isListLocked(it) && !ListRepository.hasPin(it) }.toSet()
                        if (deletableListIds.isNotEmpty()) {
                            ListRepository.deleteLists(deletableListIds)
                        }
                        if (selectedItemIds.isNotEmpty()) {
                            ListRepository.deleteListItems(selectedItemIds)
                        }
                        val msgParts = buildList {
                            if (deletableListIds.isNotEmpty()) add("${deletableListIds.size} list(s)")
                            if (selectedItemIds.isNotEmpty()) add("${selectedItemIds.size} item(s)")
                        }
                        if (msgParts.isNotEmpty()) {
                            val extra = if (lockedCount > 0) " ($lockedCount locked list(s) protected)" else ""
                            Toast.makeText(context, "Deleted ${msgParts.joinToString(" & ")}$extra", Toast.LENGTH_SHORT).show()
                        } else if (lockedCount > 0) {
                            Toast.makeText(context, "Locked lists cannot be deleted", Toast.LENGTH_SHORT).show()
                        }
                        isSelectionMode = false
                        selectedListIds = emptySet()
                        selectedItemIds = emptySet()
                        showDeleteWarningDialog = false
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
                    onClick = { showDeleteWarningDialog = false }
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

    // Batch Complete Confirmation Dialog (Lists and/or Searched Items)
    if (showCompleteWarningDialog) {
        val listCount = selectedListIds.size
        val itemCount = selectedItemIds.size
        val completeTitle = when {
            listCount > 0 && itemCount > 0 -> "Complete $listCount list(s) & $itemCount item(s)?"
            itemCount > 0 -> "Complete $itemCount item${if (itemCount > 1) "s" else ""}?"
            else -> "Complete $listCount list${if (listCount > 1) "s" else ""}?"
        }
        val completeBody = when {
            listCount > 0 && itemCount > 0 -> "This will mark all selected lists and items as completed."
            itemCount > 0 -> "This will mark all $itemCount selected item(s) as completed."
            else -> "This will mark all $listCount selected list(s) and their items as completed."
        }
        AlertDialog(
            onDismissRequest = { showCompleteWarningDialog = false },
            title = {
                Text(
                    text = completeTitle,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = completeBody,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (selectedListIds.isNotEmpty()) {
                            ListRepository.completeLists(selectedListIds)
                        }
                        if (selectedItemIds.isNotEmpty()) {
                            ListRepository.completeListItems(selectedItemIds)
                        }
                        isSelectionMode = false
                        selectedListIds = emptySet()
                        selectedItemIds = emptySet()
                        showCompleteWarningDialog = false
                        Toast.makeText(context, "Completed selected items", Toast.LENGTH_SHORT).show()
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
                    onClick = { showCompleteWarningDialog = false }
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

    // PIN Lock / Unlock Dialog
    val activePinInfo = pinTargetOverride ?: pinTargetList?.let {
        LockedTargetInfo(isList = true, id = it.id, title = it.name, listId = it.id)
    }
    if (pinDialogMode != null && activePinInfo != null) {
        val mode = pinDialogMode!!
        ListPinDialog(
            listName = activePinInfo.title,
            mode = mode,
            targetNoun = if (activePinInfo.isList) "List" else "Folder",
            onDismiss = {
                pinDialogMode = null
                pinTargetList = null
                pinTargetOverride = null
            },
            onConfirm = { pin ->
                when (mode) {
                    PinDialogMode.SET_PIN -> {
                        ListRepository.setListPin(activePinInfo.id, pin)
                        pinDialogMode = null
                        pinTargetList = null
                        pinTargetOverride = null
                        Toast.makeText(context, "'${activePinInfo.title}' locked with PIN", Toast.LENGTH_SHORT).show()
                        true
                    }
                    PinDialogMode.UNLOCK_TEMPORARY -> {
                        if (ListRepository.verifyPin(activePinInfo.id, pin)) {
                            ListRepository.unlockListTemporarily(activePinInfo.id)
                            selectedListId = activePinInfo.listId
                            pinDialogMode = null
                            pinTargetList = null
                            pinTargetOverride = null
                            true
                        } else {
                            false
                        }
                    }
                    PinDialogMode.REMOVE_PIN -> {
                        if (ListRepository.verifyPin(activePinInfo.id, pin)) {
                            ListRepository.removeListPin(activePinInfo.id)
                            pinDialogMode = null
                            pinTargetList = null
                            pinTargetOverride = null
                            Toast.makeText(context, "Protection removed from '${activePinInfo.title}'", Toast.LENGTH_SHORT).show()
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
}

@Composable
private fun ListOverviewCard(
    stats: ListWithStats,
    isBeingDragged: Boolean = false,
    dragOffsetY: Float = 0f,
    dragHandleModifier: Modifier = Modifier,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    isLocked: Boolean = false,
    hasPin: Boolean = false,
    onSelectionChange: (Boolean) -> Unit = {},
    onToggleComplete: () -> Unit,
    onClick: () -> Unit,
    onDetails: () -> Unit = {},
    onEdit: () -> Unit,
    onAdjustParent: () -> Unit,
    onToggleLock: () -> Unit = {},
    onShare: () -> Unit = {},
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val isAllCompleted = stats.isCompleted
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isBeingDragged) KairoSurfaceContainerHigh else KairoSurfaceContainer,
        border = BorderStroke(
            1.dp,
            if (isBeingDragged) KairoPrimary
            else if (isSelectionMode && isSelected) KairoPrimary.copy(alpha = 0.5f)
            else KairoOutlineVariant.copy(alpha = 0.22f)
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
            .clickable {
                if (isSelectionMode) {
                    onSelectionChange(!isSelected)
                } else {
                    onClick()
                }
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Column: 6-dots Drag Indicator on top + ↳ N direct subtasks + Squircle Checkbox below it (or Selection checkbox)
            ListCardLeadingControl(
                isCompleted = isAllCompleted,
                onToggleCompleted = onToggleComplete,
                isBeingDragged = isBeingDragged,
                dragHandleModifier = dragHandleModifier,
                directSubtasksCount = stats.directSubtaskCount,
                isSelectionMode = isSelectionMode,
                isSelected = isSelected,
                onSelectionChange = onSelectionChange
            )

            // Main content block with Icon + Text + % on top, and progress bar below them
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
                            iconKey = stats.list.iconName,
                            tint = KairoPrimary,
                            modifier = Modifier.size(22.dp),
                            emojiSize = 20.sp
                        )
                        if (isLocked) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 2.dp, y = (-2).dp)
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(KairoPrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = "Locked",
                                    tint = Color(0xFF1E1F26),
                                    modifier = Modifier.size(9.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stats.list.name,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isAllCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            textDecoration = if (isAllCompleted) TextDecoration.LineThrough else TextDecoration.None,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isLocked) "Protected • Locked" else "${stats.completedCount}/${stats.totalCount} completed · ${stats.progressPercentage}%",
                            fontSize = 12.sp,
                            color = if (isLocked) KairoPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Copy + 3-dots Menu on the far right (hidden in selection mode)
            if (!isSelectionMode) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    com.kairo.app.ui.components.CopyIconButton(
                        textToCopy = stats.list.name,
                        contentDescription = "Copy list name",
                        buttonSize = 28.dp,
                        iconSize = 15.dp
                    )
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(32.dp)
                        ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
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
                                onDetails()
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Edit List") },
                            leadingIcon = { Icon(Icons.Default.Edit, null, tint = KairoPrimary) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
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

                        DropdownMenuItem(
                            text = { Text(if (hasPin) "Unlock Permanently" else "Lock List") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (hasPin) Icons.Default.LockOpen else Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = if (hasPin) KairoHighUrgent else KairoPrimary
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleLock()
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Share Link") },
                            leadingIcon = { Icon(Icons.Default.Share, null, tint = KairoSecondary) },
                            onClick = {
                                menuExpanded = false
                                onShare()
                            }
                        )

                        if (!hasPin) {
                            DropdownMenuItem(
                                text = { Text("Delete List", color = KairoHighUrgent) },
                                leadingIcon = { Icon(Icons.Default.Delete, null, tint = KairoHighUrgent) },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                }
                            )
                        }
                    }
                    }
                }
            }
        }
    }
}

@Composable
fun SearchListItemRow(
    item: com.kairo.app.feature.lists.model.ListItem,
    breadcrumbPath: List<String>,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onSelectionChange: (Boolean) -> Unit = {},
    onClick: () -> Unit
) {
    var isLocallyCompleted by remember(item.isCompleted) { mutableStateOf(item.isCompleted) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = KairoSurfaceContainer,
        border = BorderStroke(
            width = if (isSelectionMode && isSelected) 1.5.dp else 1.dp,
            color = if (isSelectionMode && isSelected) KairoPrimary.copy(alpha = 0.55f) else KairoOutlineVariant.copy(alpha = 0.2f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                if (isSelectionMode) {
                    onSelectionChange(!isSelected)
                } else {
                    onClick()
                }
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ListCardLeadingControl(
                isCompleted = isLocallyCompleted,
                onToggleCompleted = {
                    isLocallyCompleted = !isLocallyCompleted
                    ListRepository.toggleItemCompleted(item.id)
                },
                isSelectionMode = isSelectionMode,
                isSelected = isSelected,
                onSelectionChange = onSelectionChange
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isLocallyCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (isLocallyCompleted) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (breadcrumbPath.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = breadcrumbPath.joinToString("  ›  "),
                        fontSize = 11.sp,
                        color = KairoPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!isSelectionMode) {
                com.kairo.app.ui.components.CopyIconButton(
                    textToCopy = item.title,
                    contentDescription = "Copy item title",
                    buttonSize = 28.dp,
                    iconSize = 15.dp
                )
            }
        }
    }
}
