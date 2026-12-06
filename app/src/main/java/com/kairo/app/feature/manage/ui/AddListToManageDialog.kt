package com.kairo.app.feature.manage.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddReaction
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.kairo.app.feature.lists.data.ListRepository
import com.kairo.app.feature.lists.model.ListIconCatalog
import com.kairo.app.feature.lists.model.ListIconDisplay
import com.kairo.app.feature.lists.model.ListItem
import com.kairo.app.feature.lists.model.TaskList
import com.kairo.app.ui.theme.KairoOutlineVariant
import com.kairo.app.ui.theme.KairoPrimary
import com.kairo.app.ui.theme.KairoSurfaceContainer
import com.kairo.app.ui.theme.KairoSurfaceContainerLow

data class ManageTargetOption(
    val targetType: String, // "list" | "item"
    val targetId: String,
    val listId: String,
    val title: String,
    val iconName: String,
    val subtitle: String
)

@Composable
fun AddListToManageDialog(
    lists: List<TaskList>,
    items: List<ListItem>,
    alreadyOpenKeys: Set<String>,
    onDismiss: () -> Unit,
    onPickExisting: (targetType: String, targetId: String, listId: String) -> Unit,
    onCreateNew: (name: String, iconName: String, isUnderParent: Boolean, parentListId: String?, parentItemId: String?) -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) } // 0 = Existing, 1 = Create New
    var searchQuery by remember { mutableStateOf("") }

    var newName by remember { mutableStateOf("") }
    var selectedIcon by remember { mutableStateOf("list") }
    var isUnderParent by remember { mutableStateOf(false) }
    var parentSearch by remember { mutableStateOf("") }
    var selectedPlacementKey by remember { mutableStateOf<String?>(null) }
    var showCustomEmojiDialog by remember { mutableStateOf(false) }
    var customEmojiInput by remember { mutableStateOf("") }

    val listCounts = remember(items) { items.groupingBy { it.listId }.eachCount() }
    val itemChildCounts = remember(items) {
        items.mapNotNull { it.parentId }.groupingBy { it }.eachCount()
    }

    val existingOptions = remember(lists, items, listCounts, itemChildCounts) {
        buildList {
            lists.forEach { l ->
                val count = listCounts[l.id] ?: 0
                add(
                    ManageTargetOption(
                        targetType = "list",
                        targetId = l.id,
                        listId = l.id,
                        title = l.name,
                        iconName = l.iconName,
                        subtitle = "Root List • $count item(s)"
                    )
                )
            }
            items.forEach { it ->
                val subCount = itemChildCounts[it.id] ?: 0
                if (subCount > 0) {
                    val bc = ListRepository.getBreadcrumbPath(it.id, items).joinToString(" › ")
                    add(
                        ManageTargetOption(
                            targetType = "item",
                            targetId = it.id,
                            listId = it.listId,
                            title = it.title,
                            iconName = it.iconName,
                            subtitle = if (bc.isNotBlank()) "$bc • $subCount subtask(s)" else "$subCount subtask(s)"
                        )
                    )
                }
            }
        }
    }

    val filteredExisting = remember(existingOptions, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) existingOptions
        else existingOptions.filter {
            it.title.contains(q, ignoreCase = true) || it.subtitle.contains(q, ignoreCase = true)
        }
    }

    val filteredPlacements = remember(existingOptions, parentSearch) {
        val q = parentSearch.trim()
        if (q.isBlank()) existingOptions
        else existingOptions.filter {
            it.title.contains(q, ignoreCase = true) || it.subtitle.contains(q, ignoreCase = true)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = KairoSurfaceContainer,
            border = BorderStroke(1.dp, KairoOutlineVariant.copy(alpha = 0.22f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(KairoPrimary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Layers,
                                contentDescription = null,
                                tint = KairoPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = "Add List to Manage",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Close, "Close", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Tab Toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(KairoSurfaceContainerLow)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("Pick Existing", "Create New").forEachIndexed { idx, label ->
                        val active = selectedTab == idx
                        Surface(
                            onClick = { selectedTab = idx },
                            shape = RoundedCornerShape(9.dp),
                            color = if (active) KairoPrimary else Color.Transparent,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) Color(0xFF1E1F26) else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (selectedTab == 0) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search lists or nested parents...", fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = KairoPrimary,
                            unfocusedContainerColor = KairoSurfaceContainerLow,
                            focusedContainerColor = KairoSurfaceContainerLow
                        )
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filteredExisting, key = { "${it.targetType}:${it.targetId}" }) { opt ->
                            val key = "${opt.targetType}:${opt.targetId}"
                            val isOpen = alreadyOpenKeys.contains(key)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = KairoSurfaceContainerLow,
                                border = BorderStroke(1.dp, KairoOutlineVariant.copy(alpha = 0.16f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = !isOpen) {
                                        onPickExisting(opt.targetType, opt.targetId, opt.listId)
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(KairoPrimary.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        ListIconDisplay(opt.iconName, Modifier.size(16.dp), KairoPrimary, 14.sp)
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = opt.title,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isOpen) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = opt.subtitle,
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = if (isOpen) "Added" else "Add",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isOpen) MaterialTheme.colorScheme.onSurfaceVariant else KairoPrimary
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(KairoPrimary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                ListIconDisplay(selectedIcon, Modifier.size(20.dp), KairoPrimary, 18.sp)
                            }
                            OutlinedTextField(
                                value = newName,
                                onValueChange = { newName = it },
                                label = { Text("List / Parent Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = KairoPrimary,
                                    unfocusedContainerColor = KairoSurfaceContainerLow,
                                    focusedContainerColor = KairoSurfaceContainerLow
                                )
                            )
                        }

                        // Placement selector: Root vs Under a Parent
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                onClick = { isUnderParent = false },
                                shape = RoundedCornerShape(10.dp),
                                color = if (!isUnderParent) KairoPrimary.copy(alpha = 0.18f) else KairoSurfaceContainerLow,
                                border = BorderStroke(1.dp, if (!isUnderParent) KairoPrimary else KairoOutlineVariant.copy(alpha = 0.2f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Root List",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (!isUnderParent) KairoPrimary else MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 9.dp)
                                )
                            }
                            Surface(
                                onClick = { isUnderParent = true },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isUnderParent) KairoPrimary.copy(alpha = 0.18f) else KairoSurfaceContainerLow,
                                border = BorderStroke(1.dp, if (isUnderParent) KairoPrimary else KairoOutlineVariant.copy(alpha = 0.2f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Under Parent",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isUnderParent) KairoPrimary else MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 9.dp)
                                )
                            }
                        }

                        if (isUnderParent) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = KairoSurfaceContainerLow,
                                border = BorderStroke(1.dp, KairoOutlineVariant.copy(alpha = 0.2f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Default.AccountTree, null, tint = KairoPrimary, modifier = Modifier.size(14.dp))
                                        Text("Select parent location:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = KairoPrimary)
                                    }
                                    OutlinedTextField(
                                        value = parentSearch,
                                        onValueChange = { parentSearch = it },
                                        placeholder = { Text("Search parent...", fontSize = 11.sp) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 120.dp)
                                            .verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        filteredPlacements.forEach { cand ->
                                            val key = "${cand.targetType}:${cand.targetId}"
                                            val selected = selectedPlacementKey == key
                                            Surface(
                                                onClick = { selectedPlacementKey = key },
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (selected) KairoPrimary.copy(alpha = 0.18f) else KairoSurfaceContainer,
                                                border = BorderStroke(1.dp, if (selected) KairoPrimary else KairoOutlineVariant.copy(alpha = 0.15f))
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    ListIconDisplay(cand.iconName, Modifier.size(14.dp), KairoPrimary, 13.sp)
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = cand.title,
                                                        fontSize = 12.sp,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        modifier = Modifier.weight(1f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (selected) {
                                                        Icon(Icons.Default.Check, null, tint = KairoPrimary, modifier = Modifier.size(14.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Icon Picker Row
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                Surface(
                                    shape = CircleShape,
                                    color = KairoSurfaceContainerLow,
                                    border = BorderStroke(1.dp, KairoOutlineVariant.copy(alpha = 0.25f)),
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clickable {
                                            customEmojiInput = ""
                                            showCustomEmojiDialog = true
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.AddReaction, "Custom Emoji", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            items(ListIconCatalog.popularEmojis) { emoji ->
                                val key = "emoji:$emoji"
                                val active = selectedIcon == key || selectedIcon == emoji
                                Surface(
                                    shape = CircleShape,
                                    color = if (active) KairoPrimary else KairoSurfaceContainerLow,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clickable { selectedIcon = key }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(emoji, fontSize = 17.sp)
                                    }
                                }
                            }
                            items(ListIconCatalog.icons) { opt ->
                                val active = selectedIcon.equals(opt.key, ignoreCase = true)
                                Surface(
                                    shape = CircleShape,
                                    color = if (active) KairoPrimary else KairoSurfaceContainerLow,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clickable { selectedIcon = opt.key }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            opt.icon,
                                            opt.label,
                                            tint = if (active) Color(0xFF1E1F26) else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Cancel", fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    val clean = newName.trim()
                                    if (clean.isBlank()) return@Button
                                    val chosen = if (isUnderParent) {
                                        existingOptions.find { "${it.targetType}:${it.targetId}" == selectedPlacementKey }
                                    } else null
                                    if (isUnderParent && chosen == null) return@Button
                                    onCreateNew(
                                        clean,
                                        selectedIcon,
                                        isUnderParent,
                                        chosen?.listId,
                                        if (chosen?.targetType == "item") chosen.targetId else null
                                    )
                                    onDismiss()
                                },
                                enabled = newName.trim().isNotBlank() && (!isUnderParent || selectedPlacementKey != null),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = KairoPrimary, contentColor = Color(0xFF1E1F26))
                            ) {
                                Icon(Icons.Default.Add, null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Create", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomEmojiDialog) {
        AlertDialog(
            onDismissRequest = { showCustomEmojiDialog = false },
            containerColor = KairoSurfaceContainer,
            title = { Text("Custom Emoji", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = customEmojiInput,
                    onValueChange = { customEmojiInput = it },
                    placeholder = { Text("e.g. 🎯, 🚀, 📦") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = customEmojiInput.trim()
                    if (trimmed.isNotBlank()) selectedIcon = "emoji:$trimmed"
                    showCustomEmojiDialog = false
                }) { Text("Use") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showCustomEmojiDialog = false }) { Text("Cancel") }
            }
        )
    }
}
