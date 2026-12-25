package com.kairo.app.feature.lists.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.kairo.app.KairoApplication
import com.kairo.app.data.auth.AuthManager
import com.kairo.app.feature.lists.model.ListItem
import com.kairo.app.feature.lists.model.ListShareRecord
import com.kairo.app.feature.lists.model.ListWithStats
import com.kairo.app.feature.lists.model.LockedTargetInfo
import com.kairo.app.feature.lists.model.ShareTargetType
import com.kairo.app.feature.lists.model.SublistStyle
import com.kairo.app.feature.lists.model.TaskList
import com.kairo.app.feature.sync.SupabaseClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.UUID

object ListRepository {

    private const val TAG = "ListRepository"
    private const val PREFS_NAME = "kairo_lists_prefs"
    private const val KEY_LISTS = "saved_task_lists"
    private const val KEY_ITEMS = "saved_list_items"
    private const val KEY_COMPLETED_EMPTY_LISTS = "saved_completed_empty_lists"
    private const val KEY_LIST_PINS = "saved_list_pins"
    private const val KEY_LIST_SHARES = "saved_list_shares"
    const val CANONICAL_SHARE_ORIGIN = "https://kairo-manager.vercel.app"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _completedEmptyListIds = mutableSetOf<String>()
    @Volatile
    private var lastFetchedAtMillis: Long = 0L
    @Volatile
    private var isFetchInFlight: Boolean = false
    private const val FETCH_COOLDOWN_MS = 15_000L

    private val prefs: SharedPreferences? by lazy {
        if (KairoApplication.isInitialized) {
            KairoApplication.instance.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        } else null
    }

    private val _lists = MutableStateFlow<List<TaskList>>(emptyList())
    val lists: StateFlow<List<TaskList>> = _lists.asStateFlow()

    private val _items = MutableStateFlow<List<ListItem>>(emptyList())
    val items: StateFlow<List<ListItem>> = _items.asStateFlow()

    private val _listsWithStats = MutableStateFlow<List<ListWithStats>>(emptyList())
    val listsWithStats: StateFlow<List<ListWithStats>> = _listsWithStats.asStateFlow()

    // PIN lock management: Map of listId -> 4-digit PIN
    private val _lockedListPins = MutableStateFlow<Map<String, String>>(emptyMap())
    val lockedListPins: StateFlow<Map<String, String>> = _lockedListPins.asStateFlow()

    // Session-based temporarily unlocked lists & nested folders
    private val _unlockedListIds = MutableStateFlow<Set<String>>(emptySet())
    val unlockedListIds: StateFlow<Set<String>> = _unlockedListIds.asStateFlow()

    // Active share links: Map of targetId -> ListShareRecord
    private val _sharedLinks = MutableStateFlow<Map<String, ListShareRecord>>(emptyMap())
    val sharedLinks: StateFlow<Map<String, ListShareRecord>> = _sharedLinks.asStateFlow()

    init {
        if (KairoApplication.isInitialized) {
            scope.launch {
                loadFromDisk()
                fetchFromSupabase()
            }
        }
    }

    private const val IMAGES_MARKER = "\n__IMAGES__:"
    private const val STYLE_INLINE_TOKEN = "__SUBLIST_STYLE__:INLINE"
    private const val STYLE_MARKER = "\n$STYLE_INLINE_TOKEN"

    internal data class ParsedItemMetadata(
        val notes: String?,
        val images: List<String>,
        val sublistStyle: SublistStyle
    )

    internal fun parseItemMetadata(rawNotes: String?): ParsedItemMetadata {
        if (rawNotes.isNullOrBlank()) return ParsedItemMetadata(null, emptyList(), SublistStyle.PAGE)

        var working = rawNotes
        var images: List<String> = emptyList()

        val imgIdx = working.indexOf(IMAGES_MARKER)
        if (imgIdx != -1) {
            val jsonStr = working.substring(imgIdx + IMAGES_MARKER.length).trim()
            working = working.substring(0, imgIdx)
            images = try {
                val array = JSONArray(jsonStr)
                (0 until array.length()).map { array.getString(it) }
            } catch (_: Exception) {
                emptyList()
            }
        } else if (working.startsWith("__IMAGES__:")) {
            val jsonStr = working.removePrefix("__IMAGES__:").trim()
            working = ""
            images = try {
                val array = JSONArray(jsonStr)
                (0 until array.length()).map { array.getString(it) }
            } catch (_: Exception) {
                emptyList()
            }
        }

        var sublistStyle = SublistStyle.PAGE
        val styleIdx = working.indexOf(STYLE_MARKER)
        if (styleIdx != -1) {
            sublistStyle = SublistStyle.INLINE
            working = (working.substring(0, styleIdx) + working.substring(styleIdx + STYLE_MARKER.length)).trim()
        } else if (working.trim() == STYLE_INLINE_TOKEN) {
            sublistStyle = SublistStyle.INLINE
            working = ""
        } else if (working.contains(STYLE_INLINE_TOKEN)) {
            sublistStyle = SublistStyle.INLINE
            working = working.replace(STYLE_INLINE_TOKEN, "").trim()
        }

        val cleanNotes = working.trim().takeIf { it.isNotBlank() }
        return ParsedItemMetadata(cleanNotes, images, sublistStyle)
    }

    internal fun serializeItemMetadata(notes: String?, images: List<String>, sublistStyle: SublistStyle): String? {
        var out = notes?.trim() ?: ""
        if (sublistStyle == SublistStyle.INLINE) {
            out = if (out.isNotBlank()) "$out$STYLE_MARKER" else STYLE_INLINE_TOKEN
        }
        if (images.isEmpty()) {
            return out.takeIf { it.isNotBlank() }
        }
        val array = JSONArray()
        images.forEach { array.put(it) }
        return if (out.isNotBlank()) {
            out + IMAGES_MARKER + array.toString()
        } else {
            "__IMAGES__:" + array.toString()
        }
    }

    private fun getUserCodeSafe(): String {
        return runCatching { AuthManager.getUserCode() }.getOrNull()?.takeIf { it.isNotBlank() } ?: "DEFAULT"
    }

    private fun TaskList.toDto(): TaskListDto = TaskListDto(
        id = id,
        userCode = if (userCode.isNotBlank() && userCode != "DEFAULT") userCode else getUserCodeSafe(),
        name = name,
        iconName = iconName,
        position = position,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun ListItem.toDto(): ListItemDto = ListItemDto(
        id = id,
        userCode = if (userCode.isNotBlank() && userCode != "DEFAULT") userCode else getUserCodeSafe(),
        listId = listId,
        parentId = parentId,
        title = title,
        iconName = iconName,
        notes = serializeItemMetadata(notes, images, sublistStyle),
        targetDate = targetDate,
        targetDateMillis = targetDateMillis,
        isCompleted = isCompleted,
        position = position,
        completedAt = completedAt,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    fun fetchFromSupabase(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (isFetchInFlight) return
        if (!force && (_lists.value.isNotEmpty() || _items.value.isNotEmpty()) && now - lastFetchedAtMillis < FETCH_COOLDOWN_MS) {
            return
        }
        isFetchInFlight = true
        scope.launch {
            try {
                val userCode = getUserCodeSafe()
                val listsResult = SupabaseClient.getTaskLists(userCode)
                val itemsResult = SupabaseClient.getListItems(userCode)

                var hasChanges = false
                if (listsResult.isSuccess) {
                    val dtoList = listsResult.getOrNull().orEmpty()
                    val remoteLists = dtoList.map { dto ->
                        val existing = _lists.value.find { it.id == dto.id }
                        TaskList(
                            id = dto.id,
                            userCode = dto.userCode,
                            name = dto.name,
                            iconName = dto.iconName,
                            position = dto.position,
                            createdAt = dto.createdAt,
                            updatedAt = dto.updatedAt,
                            images = existing?.images ?: emptyList()
                        )
                    }.sortedBy { it.position }

                    if (remoteLists.isNotEmpty()) {
                        _lists.value = remoteLists
                        hasChanges = true
                    } else if (_lists.value.isNotEmpty()) {
                        _lists.value.forEach { SupabaseClient.upsertTaskList(it.toDto()) }
                    }
                } else {
                    Log.w(TAG, "Could not fetch lists from Supabase: ${listsResult.exceptionOrNull()?.message}")
                }

                if (itemsResult.isSuccess) {
                    val dtoList = itemsResult.getOrNull().orEmpty()
                    val remoteItems = dtoList.map { dto ->
                        val parsedMeta = parseItemMetadata(dto.notes)
                        val existing = _items.value.find { it.id == dto.id }
                        val finalImages = (existing?.images.orEmpty() + parsedMeta.images).distinct()
                        ListItem(
                            id = dto.id,
                            userCode = dto.userCode,
                            listId = dto.listId,
                            parentId = dto.parentId,
                            title = dto.title,
                            iconName = dto.iconName,
                            sublistStyle = parsedMeta.sublistStyle,
                            notes = parsedMeta.notes,
                            images = finalImages,
                            targetDate = dto.targetDate,
                            targetDateMillis = dto.targetDateMillis,
                            isCompleted = dto.isCompleted,
                            position = dto.position,
                            completedAt = dto.completedAt,
                            createdAt = dto.createdAt,
                            updatedAt = dto.updatedAt
                        )
                    }.sortedBy { it.position }

                    if (remoteItems.isNotEmpty()) {
                        _items.value = remoteItems
                        hasChanges = true
                    } else if (_items.value.isNotEmpty()) {
                        SupabaseClient.upsertListItems(_items.value.map { it.toDto() })
                    }
                } else {
                    Log.w(TAG, "Could not fetch list items from Supabase: ${itemsResult.exceptionOrNull()?.message}")
                }

                lastFetchedAtMillis = System.currentTimeMillis()
                if (hasChanges) {
                    recalculateStats()
                    saveToDisk()
                }

                fetchPinsFromSupabase(userCode)
                fetchSharesFromSupabase(userCode)
            } finally {
                isFetchInFlight = false
            }
        }
    }

    private fun loadFromDisk() {
        try {
            val listsJson = prefs?.getString(KEY_LISTS, null)
            val itemsJson = prefs?.getString(KEY_ITEMS, null)
            val pinsJson = prefs?.getString(KEY_LIST_PINS, null)
            val sharesJson = prefs?.getString(KEY_LIST_SHARES, null)

            if (!pinsJson.isNullOrBlank()) {
                val pinsMap = mutableMapOf<String, String>()
                val pinsObj = JSONObject(pinsJson)
                val keys = pinsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    pinsMap[k] = pinsObj.getString(k)
                }
                _lockedListPins.value = pinsMap
            }

            if (!sharesJson.isNullOrBlank()) {
                _sharedLinks.value = parseSharesJson(sharesJson)
            }

            val loadedLists = mutableListOf<TaskList>()
            if (!listsJson.isNullOrBlank()) {
                val array = JSONArray(listsJson)
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val imgArray = obj.optJSONArray("images")
                    val listImages = if (imgArray != null) (0 until imgArray.length()).map { imgArray.getString(it) } else emptyList()
                    loadedLists.add(
                        TaskList(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            iconName = obj.optString("icon_name", "list"),
                            position = obj.optInt("position", i),
                            createdAt = obj.optLong("created_at", System.currentTimeMillis()),
                            updatedAt = obj.optLong("updated_at", System.currentTimeMillis()),
                            images = listImages
                        )
                    )
                }
            }

            val loadedItems = mutableListOf<ListItem>()
            if (!itemsJson.isNullOrBlank()) {
                val array = JSONArray(itemsJson)
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val rawNotes = if (obj.has("notes") && !obj.isNull("notes")) obj.getString("notes") else null
                    val parsedMeta = parseItemMetadata(rawNotes)
                    val diskStyle = if (obj.optString("sublist_style", "") == "INLINE") SublistStyle.INLINE else parsedMeta.sublistStyle
                    val itemImgArray = obj.optJSONArray("images")
                    val diskImages = if (itemImgArray != null) (0 until itemImgArray.length()).map { itemImgArray.getString(it) } else emptyList()
                    val allItemImages = (diskImages + parsedMeta.images).distinct()

                    loadedItems.add(
                        ListItem(
                            id = obj.getString("id"),
                            listId = obj.getString("list_id"),
                            parentId = if (obj.has("parent_id") && !obj.isNull("parent_id")) obj.getString("parent_id") else null,
                            title = obj.getString("title"),
                            iconName = obj.optString("icon_name", "list"),
                            sublistStyle = diskStyle,
                            notes = parsedMeta.notes,
                            images = allItemImages,
                            targetDate = if (obj.has("target_date") && !obj.isNull("target_date")) obj.getString("target_date") else null,
                            targetDateMillis = if (obj.has("target_date_millis") && !obj.isNull("target_date_millis")) obj.getLong("target_date_millis") else null,
                            isCompleted = obj.optBoolean("is_completed", false),
                            position = obj.optInt("position", i),
                            completedAt = if (obj.has("completed_at") && !obj.isNull("completed_at")) obj.getLong("completed_at") else null,
                            createdAt = obj.optLong("created_at", System.currentTimeMillis()),
                            updatedAt = obj.optLong("updated_at", System.currentTimeMillis())
                        )
                    )
                }
            }

            val completedEmptyJson = prefs?.getString(KEY_COMPLETED_EMPTY_LISTS, null)
            _completedEmptyListIds.clear()
            if (!completedEmptyJson.isNullOrBlank()) {
                val array = JSONArray(completedEmptyJson)
                for (i in 0 until array.length()) {
                    _completedEmptyListIds.add(array.getString(i))
                }
            }

            _lists.value = loadedLists.sortedBy { it.position }
            _items.value = loadedItems.sortedBy { it.position }
            recalculateStats()
        } catch (e: Exception) {
            Log.e(TAG, "Error loading lists from disk: ${e.message}", e)
        }
    }

    private fun saveToDisk() {
        scope.launch {
            try {
                val currentLists = _lists.value
                val listsArray = JSONArray()
                currentLists.forEach { list ->
                    listsArray.put(
                        JSONObject().apply {
                            put("id", list.id)
                            put("name", list.name)
                            put("icon_name", list.iconName)
                            put("position", list.position)
                            put("created_at", list.createdAt)
                            put("updated_at", list.updatedAt)
                            val imgArr = JSONArray()
                            list.images.forEach { imgArr.put(it) }
                            put("images", imgArr)
                        }
                    )
                }

                val currentItems = _items.value
                val itemsArray = JSONArray()
                currentItems.forEach { item ->
                    itemsArray.put(
                        JSONObject().apply {
                            put("id", item.id)
                            put("list_id", item.listId)
                            put("parent_id", item.parentId)
                            put("title", item.title)
                            put("icon_name", item.iconName)
                            put("sublist_style", item.sublistStyle.name)
                            put("notes", item.notes)
                            put("target_date", item.targetDate)
                            put("target_date_millis", item.targetDateMillis)
                            put("is_completed", item.isCompleted)
                            put("position", item.position)
                            put("completed_at", item.completedAt)
                            put("created_at", item.createdAt)
                            put("updated_at", item.updatedAt)
                            val imgArr = JSONArray()
                            item.images.forEach { imgArr.put(it) }
                            put("images", imgArr)
                        }
                    )
                }

                val emptyArray = JSONArray()
                _completedEmptyListIds.forEach { emptyArray.put(it) }

                val pinsObj = JSONObject()
                _lockedListPins.value.forEach { (k, v) ->
                    pinsObj.put(k, v)
                }

                val sharesObj = serializeSharesJson(_sharedLinks.value)

                prefs?.edit()
                    ?.putString(KEY_LISTS, listsArray.toString())
                    ?.putString(KEY_ITEMS, itemsArray.toString())
                    ?.putString(KEY_COMPLETED_EMPTY_LISTS, emptyArray.toString())
                    ?.putString(KEY_LIST_PINS, pinsObj.toString())
                    ?.putString(KEY_LIST_SHARES, sharesObj.toString())
                    ?.apply()
            } catch (e: Exception) {
                Log.e(TAG, "Error saving lists to disk: ${e.message}", e)
            }
        }
    }

    private fun recalculateStats() {
        val currentLists = _lists.value
        val currentItems = _items.value
        val allItemsByList = currentItems.groupBy { it.listId }
        val rootItemsByList = currentItems
            .filter { it.parentId == null }
            .groupBy { it.listId }

        val stats = currentLists.map { list ->
            val allListItems = allItemsByList[list.id].orEmpty()
            val rootItems = rootItemsByList[list.id].orEmpty()
            val total = allListItems.size
            val completed = allListItems.count { it.isCompleted }
            val active = total - completed
            val isCompleted = (total > 0 && completed == total) || (total == 0 && _completedEmptyListIds.contains(list.id))
            val percentage = if (total > 0) {
                ((completed.toDouble() / total.toDouble()) * 100).toInt()
            } else if (isCompleted) {
                100
            } else {
                0
            }

            ListWithStats(
                list = list,
                totalCount = total,
                completedCount = completed,
                activeCount = active,
                progressPercentage = percentage,
                directSubtaskCount = rootItems.size,
                isCompleted = isCompleted
            )
        }

        _listsWithStats.value = stats
    }

    // ==========================================
    // LIST OPERATIONS
    // ==========================================

    fun createList(name: String, iconName: String, initialSubtasks: List<String> = emptyList()): TaskList {
        val cleanName = name.trim()
        val current = _lists.value
        val userCode = getUserCodeSafe()
        val newList = TaskList(
            id = UUID.randomUUID().toString(),
            userCode = userCode,
            name = cleanName,
            iconName = iconName,
            position = current.size,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        val updatedLists = current + newList
        _lists.value = updatedLists

        var newItemsList: List<ListItem> = emptyList()
        // If initial subtasks were entered, add them directly
        if (initialSubtasks.isNotEmpty()) {
            newItemsList = initialSubtasks
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .mapIndexed { index, subtaskTitle ->
                    ListItem(
                        id = UUID.randomUUID().toString(),
                        userCode = userCode,
                        listId = newList.id,
                        parentId = null,
                        title = subtaskTitle,
                        position = index,
                        createdAt = System.currentTimeMillis() + index,
                        updatedAt = System.currentTimeMillis() + index
                    )
                }
            _items.value = _items.value + newItemsList
        }

        recalculateStats()
        saveToDisk()

        // Sync to Supabase
        scope.launch {
            SupabaseClient.upsertTaskList(newList.toDto())
            if (newItemsList.isNotEmpty()) {
                SupabaseClient.upsertListItems(newItemsList.map { it.toDto() })
            }
        }

        return newList
    }

    fun updateList(id: String, name: String, iconName: String) {
        val cleanName = name.trim()
        var updatedList: TaskList? = null
        val updated = _lists.value.map {
            if (it.id == id) {
                val list = it.copy(name = cleanName, iconName = iconName, updatedAt = System.currentTimeMillis())
                updatedList = list
                list
            } else it
        }
        _lists.value = updated
        recalculateStats()
        saveToDisk()

        scope.launch {
            updatedList?.let { SupabaseClient.upsertTaskList(it.toDto()) }
        }
    }

    fun deleteList(id: String) {
        if (isListLocked(id)) {
            Log.w(TAG, "Cannot delete locked list $id")
            return
        }
        _lists.value = _lists.value.filter { it.id != id }
        _items.value = _items.value.filter { it.listId != id }
        _completedEmptyListIds.remove(id)
        if (_lockedListPins.value.containsKey(id)) {
            removeListPin(id)
        }
        recalculateStats()
        saveToDisk()

        scope.launch {
            SupabaseClient.deleteTaskList(id)
        }
    }

    fun deleteLists(listIds: Set<String>) {
        if (listIds.isEmpty()) return
        // Do not allow deleting locked lists
        val deletableIds = listIds.filter { !isListLocked(it) }.toSet()
        if (deletableIds.isEmpty()) return

        _lists.value = _lists.value.filter { !deletableIds.contains(it.id) }
        _items.value = _items.value.filter { !deletableIds.contains(it.listId) }
        _completedEmptyListIds.removeAll(deletableIds)
        deletableIds.forEach { id ->
            if (_lockedListPins.value.containsKey(id)) {
                removeListPin(id)
            }
        }
        recalculateStats()
        saveToDisk()

        scope.launch {
            deletableIds.forEach { id ->
                SupabaseClient.deleteTaskList(id)
            }
        }
    }

    // ==========================================
    // PIN LOCK OPERATIONS
    // ==========================================

    fun fetchPinsFromSupabase(userCode: String = getUserCodeSafe()) {
        scope.launch {
            val configId = "sys_kairo_list_pins_$userCode"
            val result = SupabaseClient.getSystemTaskNotes(configId)
            if (result.isSuccess) {
                val notes = result.getOrNull()
                if (!notes.isNullOrBlank()) {
                    try {
                        val obj = JSONObject(notes)
                        val remotePins = mutableMapOf<String, String>()
                        val keys = obj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            remotePins[k] = obj.getString(k)
                        }
                        _lockedListPins.value = remotePins
                        saveToDisk()
                    } catch (e: Exception) {
                        Log.w(TAG, "Error parsing cloud list pins: ${e.message}")
                    }
                }
            }
        }
    }

    fun setListPin(listId: String, pin: String) {
        val current = _lockedListPins.value.toMutableMap()
        current[listId] = pin
        _lockedListPins.value = current
        _unlockedListIds.value = _unlockedListIds.value - listId
        saveToDisk()

        val userCode = getUserCodeSafe()
        scope.launch {
            val configId = "sys_kairo_list_pins_$userCode"
            val pinsObj = JSONObject()
            current.forEach { (k, v) -> pinsObj.put(k, v) }
            SupabaseClient.saveSystemTaskNotes(
                taskId = configId,
                userCode = userCode,
                title = "__SYSTEM_LIST_PINS__",
                notesJson = pinsObj.toString()
            )
        }
    }

    fun removeListPin(listId: String) {
        val current = _lockedListPins.value.toMutableMap()
        current.remove(listId)
        _lockedListPins.value = current
        _unlockedListIds.value = _unlockedListIds.value - listId
        saveToDisk()

        val userCode = getUserCodeSafe()
        scope.launch {
            val configId = "sys_kairo_list_pins_$userCode"
            val pinsObj = JSONObject()
            current.forEach { (k, v) -> pinsObj.put(k, v) }
            SupabaseClient.saveSystemTaskNotes(
                taskId = configId,
                userCode = userCode,
                title = "__SYSTEM_LIST_PINS__",
                notesJson = pinsObj.toString()
            )
        }
    }

    fun unlockListTemporarily(listId: String) {
        _unlockedListIds.value = _unlockedListIds.value + listId
    }

    fun lockListAgain(listId: String) {
        _unlockedListIds.value = _unlockedListIds.value - listId
    }

    fun lockAllInList(listId: String) {
        val itemIds = _items.value.filter { it.listId == listId }.map { it.id }.toSet()
        _unlockedListIds.value = _unlockedListIds.value - listId - itemIds
    }

    fun isListLocked(listId: String): Boolean {
        val hasPin = _lockedListPins.value.containsKey(listId)
        return hasPin && !_unlockedListIds.value.contains(listId)
    }

    fun isItemDirectlyLocked(itemId: String): Boolean {
        val hasPin = _lockedListPins.value.containsKey(itemId)
        return hasPin && !_unlockedListIds.value.contains(itemId)
    }

    fun hasLockedStrictAncestor(item: ListItem): Boolean {
        if (isListLocked(item.listId)) return true
        val parentId = item.parentId ?: return false
        val listItemsById = _items.value.filter { it.listId == item.listId }.associateBy { it.id }
        var currId: String? = parentId
        val visited = mutableSetOf<String>()
        while (currId != null && visited.add(currId)) {
            if (isItemDirectlyLocked(currId)) return true
            currId = listItemsById[currId]?.parentId
        }
        return false
    }

    fun getFirstLockedTargetForItem(itemId: String): LockedTargetInfo? {
        val allItems = _items.value
        val byId = allItems.associateBy { it.id }
        val target = byId[itemId] ?: return null
        if (isListLocked(target.listId)) {
            val rootList = _lists.value.find { it.id == target.listId }
            return LockedTargetInfo(
                isList = true,
                id = target.listId,
                title = rootList?.name ?: "List",
                listId = target.listId
            )
        }
        val chain = mutableListOf<ListItem>()
        var curr: ListItem? = target
        val visited = mutableSetOf<String>()
        while (curr != null && visited.add(curr.id)) {
            chain.add(0, curr)
            curr = curr.parentId?.let { byId[it] }
        }
        for (node in chain) {
            if (isItemDirectlyLocked(node.id)) {
                return LockedTargetInfo(
                    isList = false,
                    id = node.id,
                    title = node.title,
                    listId = node.listId
                )
            }
        }
        return null
    }

    fun hasPin(listId: String): Boolean {
        return _lockedListPins.value.containsKey(listId)
    }

    fun verifyPin(listId: String, pin: String): Boolean {
        return _lockedListPins.value[listId] == pin
    }

    // ==========================================
    // SHARE LINK OPERATIONS
    // ==========================================

    fun getCanonicalShareUrl(token: String): String = "$CANONICAL_SHARE_ORIGIN/share/$token"

    private fun generateRandomHexToken(byteLength: Int = 16): String {
        val bytes = ByteArray(byteLength)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun parseSharesJson(raw: String): Map<String, ListShareRecord> {
        val result = mutableMapOf<String, ListShareRecord>()
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val targetId = keys.next()
                val rec = obj.optJSONObject(targetId) ?: continue
                val token = rec.optString("token", "")
                val secret = rec.optString("secret", "")
                val targetTypeStr = rec.optString("targetType", "LIST")
                val listId = rec.optString("listId", "")
                val createdAt = rec.optLong("createdAt", System.currentTimeMillis())
                if (token.isNotBlank() && secret.isNotBlank() && listId.isNotBlank()) {
                    val tType = runCatching { ShareTargetType.valueOf(targetTypeStr) }.getOrDefault(ShareTargetType.LIST)
                    result[targetId] = ListShareRecord(
                        token = token,
                        secret = secret,
                        targetType = tType,
                        targetId = targetId,
                        listId = listId,
                        createdAt = createdAt
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error parsing shares json: ${e.message}")
        }
        return result
    }

    private fun serializeSharesJson(shares: Map<String, ListShareRecord>): JSONObject {
        val obj = JSONObject()
        shares.forEach { (targetId, rec) ->
            obj.put(
                targetId,
                JSONObject().apply {
                    put("token", rec.token)
                    put("secret", rec.secret)
                    put("targetType", rec.targetType.name)
                    put("targetId", rec.targetId)
                    put("listId", rec.listId)
                    put("createdAt", rec.createdAt)
                }
            )
        }
        return obj
    }

    fun fetchSharesFromSupabase(userCode: String = getUserCodeSafe()) {
        scope.launch {
            val configId = "sys_kairo_list_shares_$userCode"
            val result = SupabaseClient.getSystemTaskNotes(configId)
            if (result.isSuccess) {
                val notes = result.getOrNull()
                if (!notes.isNullOrBlank()) {
                    _sharedLinks.value = parseSharesJson(notes)
                    saveToDisk()
                }
            }
        }
    }

    fun createOrGetShareLink(
        targetType: ShareTargetType,
        targetId: String,
        listId: String
    ): ListShareRecord {
        val userCode = getUserCodeSafe()
        val existing = _sharedLinks.value[targetId]
        val record = if (existing != null && existing.token.isNotBlank() && existing.secret.isNotBlank()) {
            existing
        } else {
            val now = System.currentTimeMillis()
            ListShareRecord(
                token = generateRandomHexToken(16),
                secret = generateRandomHexToken(16),
                targetType = targetType,
                targetId = targetId,
                listId = listId,
                createdAt = now
            ).also { created ->
                _sharedLinks.value = _sharedLinks.value + (targetId to created)
                saveToDisk()
            }
        }

        val updatedIndex = _sharedLinks.value
        scope.launch {
            val tokenPayload = JSONObject().apply {
                put("token", record.token)
                put("secret", record.secret)
                put("targetType", record.targetType.name)
                put("targetId", record.targetId)
                put("listId", record.listId)
                put("userCode", userCode)
                put("createdAt", record.createdAt)
            }
            SupabaseClient.saveSystemTaskNotes(
                taskId = "sys_kairo_share_${record.token}",
                userCode = userCode,
                title = "__SYSTEM_SHARE_TOKEN__",
                notesJson = tokenPayload.toString()
            )
            SupabaseClient.saveSystemTaskNotes(
                taskId = "sys_kairo_list_shares_$userCode",
                userCode = userCode,
                title = "__SYSTEM_LIST_SHARES__",
                notesJson = serializeSharesJson(updatedIndex).toString()
            )
        }
        return record
    }

    fun revokeShareLink(targetId: String) {
        val userCode = getUserCodeSafe()
        val existing = _sharedLinks.value[targetId]
        val updated = _sharedLinks.value.toMutableMap()
        updated.remove(targetId)
        _sharedLinks.value = updated
        saveToDisk()

        scope.launch {
            if (existing != null) {
                SupabaseClient.deleteTask("sys_kairo_share_${existing.token}")
            }
            SupabaseClient.saveSystemTaskNotes(
                taskId = "sys_kairo_list_shares_$userCode",
                userCode = userCode,
                title = "__SYSTEM_LIST_SHARES__",
                notesJson = serializeSharesJson(updated).toString()
            )
        }
    }

    fun reorderLists(newOrder: List<TaskList>) {
        val updatedMap = newOrder.mapIndexed { index, list -> list.id to index }.toMap()
        val currentLists = _lists.value
        val updated = currentLists.map { list ->
            if (updatedMap.containsKey(list.id)) {
                list.copy(position = updatedMap[list.id]!!)
            } else list
        }.sortedBy { it.position }
        _lists.value = updated
        recalculateStats()
        saveToDisk()

        scope.launch {
            val touched = updated.filter { updatedMap.containsKey(it.id) }
            touched.forEach { SupabaseClient.upsertTaskList(it.toDto()) }
        }
    }

    fun moveListUp(listId: String) {
        val current = _lists.value.sortedBy { it.position }.toMutableList()
        val index = current.indexOfFirst { it.id == listId }
        if (index > 0) {
            val item = current.removeAt(index)
            current.add(index - 1, item)
            reorderLists(current)
        }
    }

    fun moveListDown(listId: String) {
        val current = _lists.value.sortedBy { it.position }.toMutableList()
        val index = current.indexOfFirst { it.id == listId }
        if (index != -1 && index < current.size - 1) {
            val item = current.removeAt(index)
            current.add(index + 1, item)
            reorderLists(current)
        }
    }

    fun moveListToTop(listId: String) {
        val current = _lists.value.sortedBy { it.position }.toMutableList()
        val index = current.indexOfFirst { it.id == listId }
        if (index > 0) {
            val item = current.removeAt(index)
            current.add(0, item)
            reorderLists(current)
        }
    }

    fun moveListToBottom(listId: String) {
        val current = _lists.value.sortedBy { it.position }.toMutableList()
        val index = current.indexOfFirst { it.id == listId }
        if (index != -1 && index < current.size - 1) {
            val item = current.removeAt(index)
            current.add(item)
            reorderLists(current)
        }
    }

    fun moveListsIntoList(sourceListIds: Set<String>, targetListId: String) {
        val validSourceIds = sourceListIds.filter { it != targetListId }.toSet()
        if (validSourceIds.isEmpty()) return
        val currentLists = _lists.value
        val targetList = currentLists.find { it.id == targetListId } ?: return
        val sourceLists = currentLists.filter { validSourceIds.contains(it.id) }
        if (sourceLists.isEmpty()) return

        val currentItems = _items.value
        val targetItems = currentItems.filter { it.listId == targetListId }
        var nextPosition = targetItems.size
        val now = System.currentTimeMillis()

        val allNewParentItems = mutableListOf<ListItem>()
        val allMigratedItems = mutableListOf<ListItem>()

        sourceLists.forEach { sourceList ->
            val sourceItems = currentItems.filter { it.listId == sourceList.id }
            val parentItem = ListItem(
                id = UUID.randomUUID().toString(),
                listId = targetListId,
                parentId = null,
                title = sourceList.name,
                iconName = sourceList.iconName,
                position = nextPosition++,
                createdAt = now,
                updatedAt = now
            )
            allNewParentItems.add(parentItem)

            val migrated = sourceItems.map { item ->
                val newParentId = if (item.parentId == null) parentItem.id else item.parentId
                item.copy(
                    listId = targetListId,
                    parentId = newParentId,
                    updatedAt = now
                )
            }
            allMigratedItems.addAll(migrated)
        }

        // Remove source lists from _lists
        _lists.value = currentLists.filter { !validSourceIds.contains(it.id) }

        // Update _items: remove old source items, add new parent items and migrated items
        val remainingItems = currentItems.filter { !validSourceIds.contains(it.listId) }
        _items.value = remainingItems + allNewParentItems + allMigratedItems
        _completedEmptyListIds.removeAll(validSourceIds)

        recalculateStats()
        saveToDisk()

        scope.launch {
            validSourceIds.forEach { SupabaseClient.deleteTaskList(it) }
            SupabaseClient.upsertListItems((allNewParentItems + allMigratedItems).map { it.toDto() })
        }
    }

    fun moveListIntoList(sourceListId: String, targetListId: String) {
        moveListsIntoList(setOf(sourceListId), targetListId)
    }

    fun copyListsIntoList(sourceListIds: Set<String>, targetListId: String) {
        val validSourceIds = sourceListIds.filter { it != targetListId }.toSet()
        if (validSourceIds.isEmpty()) return
        val currentLists = _lists.value
        val targetList = currentLists.find { it.id == targetListId } ?: return
        val sourceLists = currentLists.filter { validSourceIds.contains(it.id) }
        if (sourceLists.isEmpty()) return

        val currentItems = _items.value
        val targetItems = currentItems.filter { it.listId == targetListId }
        var nextPosition = targetItems.size
        val now = System.currentTimeMillis()
        val userCode = targetList.userCode.ifBlank { getUserCodeSafe() }

        val allNewParentItems = mutableListOf<ListItem>()
        val allClonedItems = mutableListOf<ListItem>()

        sourceLists.forEachIndexed { idx, sourceList ->
            val sourceItems = currentItems
                .filter { it.listId == sourceList.id }
                .sortedBy { it.position }

            val parentItem = ListItem(
                id = UUID.randomUUID().toString(),
                userCode = userCode,
                listId = targetListId,
                parentId = null,
                title = sourceList.name,
                iconName = sourceList.iconName,
                position = nextPosition++,
                createdAt = now + idx,
                updatedAt = now + idx
            )
            allNewParentItems.add(parentItem)

            val idMap = sourceItems.associate { it.id to UUID.randomUUID().toString() }
            val visited = mutableSetOf<String>()
            val queue = ArrayDeque<ListItem>()
            sourceItems.filter { it.parentId == null || !idMap.containsKey(it.parentId) }
                .forEach { queue.add(it) }

            while (queue.isNotEmpty()) {
                val src = queue.removeFirst()
                if (!visited.add(src.id)) continue
                val newId = idMap[src.id] ?: continue
                val newParentId = if (src.parentId != null && idMap.containsKey(src.parentId)) {
                    idMap[src.parentId]
                } else {
                    parentItem.id
                }
                allClonedItems.add(
                    src.copy(
                        id = newId,
                        userCode = userCode,
                        listId = targetListId,
                        parentId = newParentId,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                sourceItems.filter { it.parentId == src.id && !visited.contains(it.id) }
                    .forEach { queue.add(it) }
            }
        }

        _items.value = currentItems + allNewParentItems + allClonedItems
        recalculateStats()
        saveToDisk()

        scope.launch {
            if (allNewParentItems.isNotEmpty()) {
                SupabaseClient.upsertListItems(allNewParentItems.map { it.toDto() })
            }
            if (allClonedItems.isNotEmpty()) {
                SupabaseClient.upsertListItems(allClonedItems.map { it.toDto() })
            }
        }
    }

    // ==========================================
    // ITEM OPERATIONS
    // ==========================================

    fun addListItem(
        listId: String,
        title: String,
        iconName: String = "list",
        notes: String? = null,
        targetDate: String? = null,
        targetDateMillis: Long? = null,
        parentId: String? = null
    ): ListItem {
        val cleanTitle = title.trim()
        val userCode = getUserCodeSafe()
        val now = System.currentTimeMillis()

        // LIFO: shift all existing active same-scope items up by 1
        val shifted = _items.value.map { item ->
            if (item.listId == listId && item.parentId == parentId && !item.isCompleted)
                item.copy(position = item.position + 1)
            else item
        }

        val newItem = ListItem(
            id = UUID.randomUUID().toString(),
            userCode = userCode,
            listId = listId,
            parentId = parentId,
            title = cleanTitle,
            iconName = iconName,
            notes = notes?.trim()?.takeIf { it.isNotBlank() },
            targetDate = targetDate,
            targetDateMillis = targetDateMillis,
            isCompleted = false,
            position = 0,
            createdAt = now,
            updatedAt = now
        )

        _items.value = shifted + newItem
        recalculateStats()
        saveToDisk()

        scope.launch {
            // Persist position bumps for shifted items
            val bumped = shifted.filter { it.listId == listId && it.parentId == parentId && !it.isCompleted }
            bumped.forEach { SupabaseClient.upsertListItem(it.toDto()) }
            SupabaseClient.upsertListItem(newItem.toDto())
        }

        return newItem
    }

    fun addMultipleListItems(
        listId: String,
        titles: List<String>,
        parentId: String? = null
    ) {
        val existingItems = _items.value.filter { it.listId == listId }
        var currentPos = existingItems.size
        val newItems = mutableListOf<ListItem>()
        val userCode = getUserCodeSafe()

        titles.map { it.trim() }.filter { it.isNotBlank() }.forEach { title ->
            newItems.add(
                ListItem(
                    id = UUID.randomUUID().toString(),
                    userCode = userCode,
                    listId = listId,
                    parentId = parentId,
                    title = title,
                    position = currentPos++,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }

        if (newItems.isNotEmpty()) {
            _items.value = _items.value + newItems
            recalculateStats()
            saveToDisk()

            scope.launch {
                SupabaseClient.upsertListItems(newItems.map { it.toDto() })
            }
        }
    }

    fun convertLeafToParentWithSubtasks(
        itemId: String,
        updatedTitle: String,
        updatedIconName: String,
        subtaskTitles: List<String>,
        sublistStyle: SublistStyle? = null
    ) {
        val all = _items.value.toMutableList()
        val index = all.indexOfFirst { it.id == itemId }
        if (index == -1) return
        val current = all[index]

        // 1. Update the item itself with new title, icon, and chosen sublist style
        val resolvedStyle = sublistStyle ?: current.sublistStyle
        val updatedItem = current.copy(
            title = updatedTitle.trim(),
            iconName = updatedIconName,
            sublistStyle = resolvedStyle,
            updatedAt = System.currentTimeMillis()
        )
        all[index] = updatedItem

        // 2. Add subtask items
        val listId = current.listId
        val existingItems = all.filter { it.listId == listId }
        var currentPos = existingItems.size
        val userCode = getUserCodeSafe()
        val newSubtasks = mutableListOf<ListItem>()

        subtaskTitles.map { it.trim() }.filter { it.isNotBlank() }.forEach { title ->
            newSubtasks.add(
                ListItem(
                    id = UUID.randomUUID().toString(),
                    userCode = userCode,
                    listId = listId,
                    parentId = current.id,
                    title = title,
                    position = currentPos++,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }

        all.addAll(newSubtasks)
        _items.value = all
        recalculateStats()
        saveToDisk()

        scope.launch {
            val dtoList = listOf(updatedItem.toDto()) + newSubtasks.map { it.toDto() }
            SupabaseClient.upsertListItems(dtoList)
        }
    }

    fun updateListItem(item: ListItem) {
        val updated = _items.value.map {
            if (it.id == item.id) {
                item.copy(updatedAt = System.currentTimeMillis())
            } else it
        }
        _items.value = updated
        recalculateStats()
        saveToDisk()

        scope.launch {
            SupabaseClient.upsertListItem(item.toDto())
        }
    }

    fun toggleItemCompleted(itemId: String) {
        val allItems = _items.value
        val target = allItems.find { it.id == itemId } ?: return
        val listId = target.listId
        val itemsInList = allItems.filter { it.listId == listId }
        val now = System.currentTimeMillis()
        val affectedIds = mutableSetOf<String>()

        if (!target.isCompleted) {
            // 1. Target and all recursive descendants become COMPLETED
            val toComplete = mutableSetOf(itemId)
            toComplete.addAll(getDescendantIds(itemId, itemsInList))

            // 2. Cascade upward: A parent becomes completed if ALL its direct children are completed
            val byId = itemsInList.associateBy { it.id }.toMutableMap()
            for (id in toComplete) {
                byId[id]?.let {
                    byId[id] = it.copy(isCompleted = true, completedAt = now, updatedAt = now)
                }
            }

            var currentParentId = target.parentId
            val visited = mutableSetOf<String>()
            while (currentParentId != null && visited.add(currentParentId)) {
                val parentItem = byId[currentParentId] ?: break
                val siblings = byId.values.filter { it.parentId == currentParentId }
                val allSiblingsDone = siblings.isNotEmpty() && siblings.all { it.isCompleted || toComplete.contains(it.id) }
                if (allSiblingsDone) {
                    toComplete.add(currentParentId)
                    byId[currentParentId] = parentItem.copy(
                        isCompleted = true,
                        completedAt = now,
                        updatedAt = now
                    )
                    currentParentId = parentItem.parentId
                } else {
                    break
                }
            }

            affectedIds.addAll(toComplete)
            _items.value = allItems.map {
                if (toComplete.contains(it.id)) {
                    it.copy(isCompleted = true, completedAt = now, updatedAt = now)
                } else it
            }
        } else {
            // Reopening (UNTICKING)
            val toReopen = mutableSetOf(itemId)

            // Rule 1: Unticking a parent -> all its recursive descendants become not done
            toReopen.addAll(getDescendantIds(itemId, itemsInList))

            // Rule 2: Unticking a subtask -> parent & all done ancestors become not done
            toReopen.addAll(getAncestorIds(itemId, itemsInList))

            affectedIds.addAll(toReopen)
            _items.value = allItems.map {
                if (toReopen.contains(it.id)) {
                    it.copy(
                        isCompleted = false,
                        completedAt = null,
                        updatedAt = now
                    )
                } else it
            }
        }

        recalculateStats()
        saveToDisk()

        val changedItems = _items.value.filter { affectedIds.contains(it.id) }
        scope.launch {
            SupabaseClient.upsertListItems(changedItems.map { it.toDto() })
        }
    }

    fun setListCompleted(listId: String, completed: Boolean) {
        if (completed) {
            _completedEmptyListIds.add(listId)
        } else {
            _completedEmptyListIds.remove(listId)
        }
        val itemsInList = _items.value.filter { it.listId == listId }
        if (itemsInList.isNotEmpty()) {
            checkAllItems(listId, completed)
        } else {
            recalculateStats()
            saveToDisk()
        }
    }

    fun completeLists(listIds: Set<String>) {
        if (listIds.isEmpty()) return
        val now = System.currentTimeMillis()
        val updated = _items.value.map {
            if (listIds.contains(it.listId)) {
                it.copy(isCompleted = true, completedAt = now, updatedAt = now)
            } else it
        }
        _items.value = updated
        _completedEmptyListIds.addAll(listIds)
        recalculateStats()
        saveToDisk()

        val affected = updated.filter { listIds.contains(it.listId) }
        scope.launch {
            if (affected.isNotEmpty()) {
                SupabaseClient.upsertListItems(affected.map { it.toDto() })
            }
        }
    }

    fun checkAllItems(listId: String, completed: Boolean) {
        if (completed) {
            _completedEmptyListIds.add(listId)
        } else {
            _completedEmptyListIds.remove(listId)
        }
        val timestamp = if (completed) System.currentTimeMillis() else null
        val updated = _items.value.map {
            if (it.listId == listId) {
                it.copy(isCompleted = completed, completedAt = timestamp, updatedAt = System.currentTimeMillis())
            } else it
        }
        _items.value = updated
        recalculateStats()
        saveToDisk()

        val affected = updated.filter { it.listId == listId }
        scope.launch {
            SupabaseClient.upsertListItems(affected.map { it.toDto() })
        }
    }

    fun deleteListItem(itemId: String, deleteSubtasks: Boolean) {
        val allCurrent = _items.value
        val target = allCurrent.find { it.id == itemId } ?: return
        val idsToDelete = mutableSetOf<String>()
        val itemsToUpdate = mutableListOf<ListItem>()

        if (deleteSubtasks) {
            val descendantIds = getDescendantIds(itemId, allCurrent)
            idsToDelete.addAll(descendantIds)
            idsToDelete.add(itemId)
            _items.value = allCurrent.filter { !idsToDelete.contains(it.id) }
        } else {
            // Reparent direct children to target's parent
            idsToDelete.add(itemId)
            val updated = allCurrent.map {
                if (it.parentId == itemId) {
                    val reparented = it.copy(parentId = target.parentId, updatedAt = System.currentTimeMillis())
                    itemsToUpdate.add(reparented)
                    reparented
                } else it
            }.filter { it.id != itemId }
            _items.value = updated
        }

        recalculateStats()
        saveToDisk()

        scope.launch {
            if (itemsToUpdate.isNotEmpty()) {
                SupabaseClient.upsertListItems(itemsToUpdate.map { it.toDto() })
            }
            idsToDelete.forEach { id ->
                SupabaseClient.deleteListItem(id)
            }
        }
    }

    fun completeListItems(itemIds: Set<String>) {
        if (itemIds.isEmpty()) return
        val allItems = _items.value
        val now = System.currentTimeMillis()
        val toComplete = mutableSetOf<String>()
        toComplete.addAll(itemIds)

        // 1. For each item, add all its recursive descendants
        for (id in itemIds) {
            toComplete.addAll(getDescendantIds(id, allItems))
        }

        // 2. Cascade upward: A parent becomes completed if ALL its direct children are completed
        val byId = allItems.associateBy { it.id }.toMutableMap()
        for (id in toComplete) {
            byId[id]?.let {
                byId[id] = it.copy(isCompleted = true, completedAt = now, updatedAt = now)
            }
        }

        // Check parents iteratively
        for (id in itemIds) {
            var currentParentId = byId[id]?.parentId
            val visited = mutableSetOf<String>()
            while (currentParentId != null && visited.add(currentParentId)) {
                val parentItem = byId[currentParentId] ?: break
                val siblings = byId.values.filter { it.parentId == currentParentId }
                val allSiblingsDone = siblings.isNotEmpty() && siblings.all { it.isCompleted || toComplete.contains(it.id) }
                if (allSiblingsDone) {
                    toComplete.add(currentParentId)
                    byId[currentParentId] = parentItem.copy(isCompleted = true, completedAt = now, updatedAt = now)
                    currentParentId = parentItem.parentId
                } else {
                    break
                }
            }
        }

        _items.value = allItems.map {
            if (toComplete.contains(it.id)) {
                it.copy(isCompleted = true, completedAt = now, updatedAt = now)
            } else it
        }

        recalculateStats()
        saveToDisk()

        val changedItems = _items.value.filter { toComplete.contains(it.id) }
        scope.launch {
            SupabaseClient.upsertListItems(changedItems.map { it.toDto() })
        }
    }

    fun deleteListItems(itemIds: Set<String>, deleteSubtasks: Boolean = true) {
        if (itemIds.isEmpty()) return
        val allCurrent = _items.value
        val idsToDelete = mutableSetOf<String>()
        idsToDelete.addAll(itemIds)

        if (deleteSubtasks) {
            for (id in itemIds) {
                idsToDelete.addAll(getDescendantIds(id, allCurrent))
            }
            _items.value = allCurrent.filter { !idsToDelete.contains(it.id) }
        } else {
            val byId = allCurrent.associateBy { it.id }
            val itemsToUpdate = mutableListOf<ListItem>()
            val updated = allCurrent.map { itm ->
                if (itm.parentId != null && itemIds.contains(itm.parentId)) {
                    val targetParent = byId[itm.parentId]?.parentId
                    val reparented = itm.copy(parentId = targetParent, updatedAt = System.currentTimeMillis())
                    itemsToUpdate.add(reparented)
                    reparented
                } else itm
            }.filter { !idsToDelete.contains(it.id) }
            _items.value = updated
            if (itemsToUpdate.isNotEmpty()) {
                scope.launch {
                    SupabaseClient.upsertListItems(itemsToUpdate.map { it.toDto() })
                }
            }
        }

        recalculateStats()
        saveToDisk()

        scope.launch {
            idsToDelete.forEach { id ->
                SupabaseClient.deleteListItem(id)
            }
        }
    }

    fun adjustItemsParent(
        itemIds: Set<String>,
        newParentId: String?,
        moveSubtasks: Boolean,
        targetListId: String? = null
    ) {
        if (itemIds.isEmpty()) return
        val allCurrent = _items.value
        val targets = allCurrent.filter { itemIds.contains(it.id) }
        if (targets.isEmpty()) return
        val byId = allCurrent.associateBy { it.id }

        // Prevent cycle: newParentId cannot be in any target's descendants, nor can it be any target itself
        if (newParentId != null) {
            val allForbidden = itemIds + itemIds.flatMap { getDescendantIds(it, allCurrent) }
            if (allForbidden.contains(newParentId)) {
                Log.w(TAG, "Cannot reparent item to one of itself or its descendants")
                return
            }
        }

        // Determine top-most selected items (whose ancestors are not also selected)
        val topRootIds = targets.filter { item ->
            var curr = item.parentId
            val seen = mutableSetOf(item.id)
            var hasSelectedAncestor = false
            while (curr != null && seen.add(curr)) {
                if (itemIds.contains(curr)) {
                    hasSelectedAncestor = true
                    break
                }
                curr = byId[curr]?.parentId
            }
            !hasSelectedAncestor
        }.map { it.id }.toSet()

        val allDescendantIds = if (moveSubtasks) {
            itemIds.flatMap { getDescendantIds(it, allCurrent) }.toSet()
        } else {
            emptySet()
        }

        val affectedItems = mutableListOf<ListItem>()
        val now = System.currentTimeMillis()

        if (moveSubtasks) {
            // Move topRoots under (targetListId, newParentId); descendants (including selected ones) remain attached under their selected ancestor and follow targetListId
            val updated = allCurrent.map { item ->
                if (topRootIds.contains(item.id)) {
                    val destList = targetListId ?: item.listId
                    val itm = item.copy(listId = destList, parentId = newParentId, updatedAt = now)
                    affectedItems.add(itm)
                    itm
                } else if (itemIds.contains(item.id) || allDescendantIds.contains(item.id)) {
                    val destList = targetListId ?: item.listId
                    if (destList != item.listId) {
                        val itm = item.copy(listId = destList, updatedAt = now)
                        affectedItems.add(itm)
                        itm
                    } else item
                } else item
            }
            _items.value = updated
        } else {
            // Climb past any selected ancestors to keep non-selected children attached cleanly
            val updated = allCurrent.map { item ->
                if (itemIds.contains(item.id)) {
                    val destList = targetListId ?: item.listId
                    val itm = item.copy(listId = destList, parentId = newParentId, updatedAt = now)
                    affectedItems.add(itm)
                    itm
                } else if (item.parentId != null && itemIds.contains(item.parentId)) {
                    var fallbackParent: String? = byId[item.parentId]?.parentId
                    val seen = mutableSetOf(item.id, item.parentId!!)
                    while (fallbackParent != null && itemIds.contains(fallbackParent) && seen.add(fallbackParent)) {
                        fallbackParent = byId[fallbackParent]?.parentId
                    }
                    val itm = item.copy(parentId = fallbackParent, updatedAt = now)
                    affectedItems.add(itm)
                    itm
                } else item
            }
            _items.value = updated
        }

        recalculateStats()
        saveToDisk()

        scope.launch {
            SupabaseClient.upsertListItems(affectedItems.map { it.toDto() })
        }
    }

    fun adjustItemParent(itemId: String, newParentId: String?, moveSubtasks: Boolean) {
        adjustItemsParent(setOf(itemId), newParentId, moveSubtasks)
    }

    fun copyItemsToParent(
        itemIds: Set<String>,
        targetListId: String,
        newParentId: String?,
        copySubtasks: Boolean
    ) {
        if (itemIds.isEmpty()) return
        val allCurrent = _items.value
        val byId = allCurrent.associateBy { it.id }
        val userCode = _lists.value.find { it.id == targetListId }?.userCode?.ifBlank { getUserCodeSafe() }
            ?: getUserCodeSafe()

        val topRoots = allCurrent.filter { item ->
            if (!itemIds.contains(item.id)) return@filter false
            if (!copySubtasks) return@filter true
            var curr = item.parentId
            val visited = mutableSetOf(item.id)
            while (curr != null && visited.add(curr)) {
                if (itemIds.contains(curr)) return@filter false
                curr = byId[curr]?.parentId
            }
            true
        }.sortedBy { it.position }

        if (topRoots.isEmpty()) return

        val existingSiblings = allCurrent.filter {
            it.listId == targetListId && it.parentId == newParentId
        }
        var nextRootPos = (existingSiblings.maxOfOrNull { it.position } ?: -1) + 1
        val now = System.currentTimeMillis()

        val topRootIds = topRoots.map { it.id }.toSet()
        val idMap = mutableMapOf<String, String>()
        val waves = mutableListOf<List<ListItem>>()

        var currentWave = topRoots
        val collected = mutableSetOf<String>()
        while (currentWave.isNotEmpty()) {
            currentWave.forEach { src ->
                collected.add(src.id)
                idMap[src.id] = UUID.randomUUID().toString()
            }

            val clonedWave = currentWave.mapIndexed { idx, src ->
                val isRoot = topRootIds.contains(src.id)
                src.copy(
                    id = idMap[src.id]!!,
                    userCode = userCode,
                    listId = targetListId,
                    parentId = if (isRoot) newParentId else (idMap[src.parentId] ?: newParentId),
                    position = if (isRoot) nextRootPos++ else src.position,
                    createdAt = now + idx,
                    updatedAt = now + idx
                )
            }
            waves.add(clonedWave)

            if (!copySubtasks) break
            val parentWaveIds = currentWave.map { it.id }.toSet()
            currentWave = allCurrent
                .filter { it.parentId != null && parentWaveIds.contains(it.parentId) && !collected.contains(it.id) }
                .sortedBy { it.position }
        }

        val allCloned = waves.flatten()
        _items.value = allCurrent + allCloned
        recalculateStats()
        saveToDisk()

        scope.launch {
            waves.forEach { wave ->
                if (wave.isNotEmpty()) {
                    SupabaseClient.upsertListItems(wave.map { it.toDto() })
                }
            }
        }
    }

    fun getDescendantIds(itemId: String, allItems: List<ListItem> = _items.value): Set<String> {
        val result = mutableSetOf<String>()
        val queue = ArrayDeque<String>()
        queue.add(itemId)
        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            val children = allItems.filter { it.parentId == curr }
            for (c in children) {
                if (c.id != itemId && result.add(c.id)) {
                    queue.add(c.id)
                }
            }
        }
        return result
    }

    fun getAncestorIds(itemId: String, allItems: List<ListItem> = _items.value): List<String> {
        val byId = allItems.associateBy { it.id }
        val ancestors = mutableListOf<String>()
        var curr = byId[itemId]?.parentId
        val visited = mutableSetOf(itemId)
        while (curr != null && visited.add(curr)) {
            ancestors.add(curr)
            curr = byId[curr]?.parentId
        }
        return ancestors
    }

    fun getAncestorItems(itemId: String, allItems: List<ListItem> = _items.value): List<ListItem> {
        val byId = allItems.associateBy { it.id }
        val ancestors = mutableListOf<ListItem>()
        var curr = byId[itemId]?.parentId
        val visited = mutableSetOf(itemId)
        while (curr != null && visited.add(curr)) {
            val parent = byId[curr] ?: break
            ancestors.add(0, parent)
            curr = parent.parentId
        }
        return ancestors
    }

    fun getBreadcrumbPath(
        itemId: String,
        allItems: List<ListItem> = _items.value,
        listName: String? = null
    ): List<String> {
        val item = allItems.find { it.id == itemId }
        val resolvedListName = listName ?: item?.let { itm -> _lists.value.find { it.id == itm.listId }?.name }
        val ancestors = getAncestorItems(itemId, allItems)
        val names = mutableListOf<String>()
        if (!resolvedListName.isNullOrBlank()) {
            names.add(resolvedListName)
        }
        names.addAll(ancestors.map { it.title })
        return names
    }


    fun reorderItems(listId: String, newOrder: List<ListItem>) {
        val updatedMap = newOrder.mapIndexed { index, item -> item.id to index }.toMap()
        val updated = _items.value.map { item ->
            if (item.listId == listId && updatedMap.containsKey(item.id)) {
                item.copy(position = updatedMap[item.id]!!)
            } else item
        }
        _items.value = updated
        saveToDisk()

        val reordered = updated.filter { it.listId == listId && updatedMap.containsKey(it.id) }
        scope.launch {
            SupabaseClient.upsertListItems(reordered.map { it.toDto() })
        }
    }

    fun moveItemUp(itemId: String) {
        val allItems = _items.value
        val target = allItems.find { it.id == itemId } ?: return
        val siblings = allItems.filter { it.listId == target.listId && it.parentId == target.parentId }
        val hasSubtasks = allItems.any { it.parentId == itemId }
        val peers = siblings.filter { (allItems.any { child -> child.parentId == it.id }) == hasSubtasks }
            .sortedBy { it.position }
            .toMutableList()
        val index = peers.indexOfFirst { it.id == itemId }
        if (index > 0) {
            val item = peers.removeAt(index)
            peers.add(index - 1, item)
            val updatedMap = peers.mapIndexed { idx, itm -> itm.id to idx }.toMap()
            val updated = allItems.map { itm ->
                if (updatedMap.containsKey(itm.id)) itm.copy(position = updatedMap[itm.id]!!) else itm
            }
            _items.value = updated
            saveToDisk()

            val changed = updated.filter { updatedMap.containsKey(it.id) }
            scope.launch {
                SupabaseClient.upsertListItems(changed.map { it.toDto() })
            }
        }
    }

    fun moveItemDown(itemId: String) {
        val allItems = _items.value
        val target = allItems.find { it.id == itemId } ?: return
        val siblings = allItems.filter { it.listId == target.listId && it.parentId == target.parentId }
        val hasSubtasks = allItems.any { it.parentId == itemId }
        val peers = siblings.filter { (allItems.any { child -> child.parentId == it.id }) == hasSubtasks }
            .sortedBy { it.position }
            .toMutableList()
        val index = peers.indexOfFirst { it.id == itemId }
        if (index != -1 && index < peers.size - 1) {
            val item = peers.removeAt(index)
            peers.add(index + 1, item)
            val updatedMap = peers.mapIndexed { idx, itm -> itm.id to idx }.toMap()
            val updated = allItems.map { itm ->
                if (updatedMap.containsKey(itm.id)) itm.copy(position = updatedMap[itm.id]!!) else itm
            }
            _items.value = updated
            saveToDisk()

            val changed = updated.filter { updatedMap.containsKey(it.id) }
            scope.launch {
                SupabaseClient.upsertListItems(changed.map { it.toDto() })
            }
        }
    }

    fun moveItemToTop(itemId: String) {
        val allItems = _items.value
        val target = allItems.find { it.id == itemId } ?: return
        val siblings = allItems.filter { it.listId == target.listId && it.parentId == target.parentId }
        val hasSubtasks = allItems.any { it.parentId == itemId }
        val peers = siblings.filter { (allItems.any { child -> child.parentId == it.id }) == hasSubtasks }
            .sortedBy { it.position }
            .toMutableList()
        val index = peers.indexOfFirst { it.id == itemId }
        if (index > 0) {
            val item = peers.removeAt(index)
            peers.add(0, item)
            val updatedMap = peers.mapIndexed { idx, itm -> itm.id to idx }.toMap()
            val updated = allItems.map { itm ->
                if (updatedMap.containsKey(itm.id)) itm.copy(position = updatedMap[itm.id]!!) else itm
            }
            _items.value = updated
            saveToDisk()

            val changed = updated.filter { updatedMap.containsKey(it.id) }
            scope.launch {
                SupabaseClient.upsertListItems(changed.map { it.toDto() })
            }
        }
    }

    fun moveItemToBottom(itemId: String) {
        val allItems = _items.value
        val target = allItems.find { it.id == itemId } ?: return
        val siblings = allItems.filter { it.listId == target.listId && it.parentId == target.parentId }
        val hasSubtasks = allItems.any { it.parentId == itemId }
        val peers = siblings.filter { (allItems.any { child -> child.parentId == it.id }) == hasSubtasks }
            .sortedBy { it.position }
            .toMutableList()
        val index = peers.indexOfFirst { it.id == itemId }
        if (index != -1 && index < peers.size - 1) {
            val item = peers.removeAt(index)
            peers.add(item)
            val updatedMap = peers.mapIndexed { idx, itm -> itm.id to idx }.toMap()
            val updated = allItems.map { itm ->
                if (updatedMap.containsKey(itm.id)) itm.copy(position = updatedMap[itm.id]!!) else itm
            }
            _items.value = updated
            saveToDisk()

            val changed = updated.filter { updatedMap.containsKey(it.id) }
            scope.launch {
                SupabaseClient.upsertListItems(changed.map { it.toDto() })
            }
        }
    }

    fun convertItemToStandaloneList(itemId: String): TaskList? {
        val allItems = _items.value
        val targetItem = allItems.find { it.id == itemId } ?: return null
        val currentLists = _lists.value
        val sourceListIndex = currentLists.indexOfFirst { it.id == targetItem.listId }
        val insertPos = if (sourceListIndex != -1) sourceListIndex + 1 else currentLists.size
        val userCode = getUserCodeSafe()

        val newList = TaskList(
            id = UUID.randomUUID().toString(),
            userCode = userCode,
            name = targetItem.title,
            iconName = targetItem.iconName,
            position = insertPos,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        val descendantIds = getDescendantIds(itemId, allItems)
        val updatedLists = currentLists.toMutableList()
        updatedLists.add(insertPos, newList)
        val reorderedLists = updatedLists.mapIndexed { index, list -> list.copy(position = index) }
        _lists.value = reorderedLists

        val newItems = allItems.filter { it.id != itemId }.map { item ->
            if (descendantIds.contains(item.id)) {
                val newParentId = if (item.parentId == itemId) null else item.parentId
                item.copy(listId = newList.id, parentId = newParentId, updatedAt = System.currentTimeMillis())
            } else item
        }
        _items.value = newItems
        recalculateStats()
        saveToDisk()

        val migratedItems = newItems.filter { descendantIds.contains(it.id) }
        scope.launch {
            SupabaseClient.upsertTaskList(newList.toDto())
            SupabaseClient.deleteListItem(itemId)
            if (migratedItems.isNotEmpty()) {
                SupabaseClient.upsertListItems(migratedItems.map { it.toDto() })
            }
            reorderedLists.forEach { SupabaseClient.upsertTaskList(it.toDto()) }
        }

        return newList
    }
}
