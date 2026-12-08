package com.kairo.app.feature.manage.data

import android.content.Context
import android.content.SharedPreferences
import com.kairo.app.KairoApplication
import com.kairo.app.data.auth.AuthManager
import com.kairo.app.data.model.Priority
import com.kairo.app.data.model.Task
import com.kairo.app.data.model.TaskSection
import com.kairo.app.data.repository.TaskRepository
import com.kairo.app.feature.lists.data.ListRepository
import com.kairo.app.feature.lists.model.ListItem
import com.kairo.app.feature.manage.model.ManageBucket
import com.kairo.app.feature.manage.model.ManageInboxItem
import com.kairo.app.feature.manage.model.ManageStagedItem
import com.kairo.app.feature.manage.model.ManageStagedTask
import com.kairo.app.feature.manage.model.ManageTaskMove
import com.kairo.app.feature.manage.model.ManageTaskSection
import com.kairo.app.feature.sync.SupabaseClient
import com.kairo.app.ui.utils.DateUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object ManageRepository {
    private const val PREFS_NAME = "kairo_manage_prefs"
    private const val KEY_PREFIX = "manage_state_"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var remoteSyncJob: Job? = null

    private val prefs: SharedPreferences? by lazy {
        if (KairoApplication.isInitialized) {
            KairoApplication.instance.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        } else null
    }

    private val _inboxItems = MutableStateFlow<List<ManageInboxItem>>(emptyList())
    val inboxItems: StateFlow<List<ManageInboxItem>> = _inboxItems.asStateFlow()

    private val _buckets = MutableStateFlow<List<ManageBucket>>(emptyList())
    val buckets: StateFlow<List<ManageBucket>> = _buckets.asStateFlow()

    private val _stagedTasks = MutableStateFlow<List<ManageStagedTask>>(emptyList())
    val stagedTasks: StateFlow<List<ManageStagedTask>> = _stagedTasks.asStateFlow()

    private val _stagedTaskMoves = MutableStateFlow<List<ManageTaskMove>>(emptyList())
    val stagedTaskMoves: StateFlow<List<ManageTaskMove>> = _stagedTaskMoves.asStateFlow()

    private val _openedTaskSections = MutableStateFlow<List<ManageTaskSection>>(emptyList())
    val openedTaskSections: StateFlow<List<ManageTaskSection>> = _openedTaskSections.asStateFlow()

    private val _expandedTaskSection = MutableStateFlow<ManageTaskSection?>(null)
    val expandedTaskSection: StateFlow<ManageTaskSection?> = _expandedTaskSection.asStateFlow()

    private val _savingTaskSections = MutableStateFlow<Set<ManageTaskSection>>(emptySet())
    val savingTaskSections: StateFlow<Set<ManageTaskSection>> = _savingTaskSections.asStateFlow()

    @Volatile
    private var lastUpdatedAt: Long = 0L

    private val saveLock = Any()
    private val savingBucketIds = mutableSetOf<String>()
    private val taskSaveLock = Any()
    private val savingTaskSectionSet = mutableSetOf<ManageTaskSection>()

    private data class ManageSnapshot(
        val inbox: List<ManageInboxItem>,
        val buckets: List<ManageBucket>,
        val stagedTasks: List<ManageStagedTask>,
        val stagedTaskMoves: List<ManageTaskMove>,
        val openedTaskSections: List<ManageTaskSection>,
        val expandedTaskSection: ManageTaskSection?,
        val updatedAt: Long
    )

    fun getSplitRatio(): Float {
        val v = prefs?.getFloat("split_ratio_${getUserCodeSafe()}", 0.42f) ?: 0.42f
        return v.coerceIn(0.25f, 0.72f)
    }

    fun saveSplitRatio(ratio: Float) {
        val clamped = ratio.coerceIn(0.25f, 0.72f)
        prefs?.edit()?.putFloat("split_ratio_${getUserCodeSafe()}", clamped)?.apply()
    }

    init {
        if (KairoApplication.isInitialized) {
            scope.launch {
                loadFromDisk()
                fetchFromSupabase()
            }
        }
    }

    private fun getUserCodeSafe(): String {
        return AuthManager.getUserCode()?.takeIf { it.isNotBlank() } ?: "DEFAULT"
    }

    private fun storageKey(userCode: String = getUserCodeSafe()): String = "${KEY_PREFIX}${userCode}"

    private fun serializeState(snapshot: ManageSnapshot): String {
        val root = JSONObject()
        val inboxArr = JSONArray()
        snapshot.inbox.forEach { item ->
            inboxArr.put(JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("notes", item.notes ?: JSONObject.NULL)
                put("createdAt", item.createdAt)
                put("updatedAt", item.updatedAt)
            })
        }

        val bucketsArr = JSONArray()
        snapshot.buckets.forEach { b ->
            val stagedArr = JSONArray()
            b.stagedItems.forEach { s ->
                stagedArr.put(JSONObject().apply {
                    put("id", s.id)
                    put("parentId", s.parentId ?: JSONObject.NULL)
                    put("title", s.title)
                    put("iconName", s.iconName)
                    put("notes", s.notes ?: JSONObject.NULL)
                    put("targetDate", s.targetDate ?: JSONObject.NULL)
                    put("targetDateMillis", s.targetDateMillis ?: JSONObject.NULL)
                    put("isCompleted", s.isCompleted)
                    put("createdAt", s.createdAt)
                    put("updatedAt", s.updatedAt)
                })
            }
            val orderArr = JSONArray()
            b.orderedItemIds.forEach { orderArr.put(it) }

            bucketsArr.put(JSONObject().apply {
                put("bucketId", b.bucketId)
                put("targetType", b.targetType)
                put("targetId", b.targetId)
                put("listId", b.listId)
                put("isNewlyCreated", b.isNewlyCreated)
                put("stagedItems", stagedArr)
                put("orderedItemIds", orderArr)
                put("createdAt", b.createdAt)
            })
        }

        val stagedTasksArr = JSONArray()
        snapshot.stagedTasks.forEach { t ->
            stagedTasksArr.put(JSONObject().apply {
                put("id", t.id)
                put("parentId", t.parentId ?: JSONObject.NULL)
                put("title", t.title)
                put("notes", t.notes ?: JSONObject.NULL)
                put("priority", t.priority)
                put("dueDate", t.dueDate)
                put("dueDateMillis", t.dueDateMillis ?: JSONObject.NULL)
                put("dueTime", t.dueTime ?: JSONObject.NULL)
                put("section", t.section.name)
                put("isCompleted", t.isCompleted)
                put("createdAt", t.createdAt)
                put("updatedAt", t.updatedAt)
            })
        }

        val movesArr = JSONArray()
        snapshot.stagedTaskMoves.forEach { m ->
            movesArr.put(JSONObject().apply {
                put("taskId", m.taskId)
                put("targetSection", m.targetSection.name)
                put("dueDate", m.dueDate)
                put("dueDateMillis", m.dueDateMillis ?: JSONObject.NULL)
                put("dueTime", m.dueTime ?: JSONObject.NULL)
                put("updatedAt", m.updatedAt)
            })
        }

        val openedArr = JSONArray()
        snapshot.openedTaskSections.forEach { openedArr.put(it.name) }

        root.put("inboxItems", inboxArr)
        root.put("buckets", bucketsArr)
        root.put("stagedTasks", stagedTasksArr)
        root.put("stagedTaskMoves", movesArr)
        root.put("openedTaskSections", openedArr)
        root.put("expandedTaskSection", snapshot.expandedTaskSection?.name ?: JSONObject.NULL)
        root.put("updatedAt", snapshot.updatedAt)
        return root.toString()
    }

    private fun parseSection(name: String?): ManageTaskSection {
        return when (name?.uppercase()) {
            "TOMORROW" -> ManageTaskSection.TOMORROW
            "UPCOMING" -> ManageTaskSection.UPCOMING
            else -> ManageTaskSection.TODAY
        }
    }

    private fun deserializeState(raw: String): ManageSnapshot? {
        return try {
            val root = JSONObject(raw)
            val updatedAt = root.optLong("updatedAt", 0L)
            val inboxArr = root.optJSONArray("inboxItems") ?: JSONArray()
            val inbox = (0 until inboxArr.length()).map { idx ->
                val obj = inboxArr.getJSONObject(idx)
                ManageInboxItem(
                    id = obj.getString("id"),
                    title = obj.getString("title"),
                    notes = if (obj.has("notes") && !obj.isNull("notes")) obj.getString("notes") else null,
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                )
            }

            val bucketsArr = root.optJSONArray("buckets") ?: JSONArray()
            val parsedBuckets = (0 until bucketsArr.length()).map { idx ->
                val bObj = bucketsArr.getJSONObject(idx)
                val stagedArr = bObj.optJSONArray("stagedItems") ?: JSONArray()
                val staged = (0 until stagedArr.length()).map { sIdx ->
                    val sObj = stagedArr.getJSONObject(sIdx)
                    ManageStagedItem(
                        id = sObj.getString("id"),
                        parentId = if (sObj.has("parentId") && !sObj.isNull("parentId")) sObj.getString("parentId") else null,
                        title = sObj.getString("title"),
                        iconName = sObj.optString("iconName", "list"),
                        notes = if (sObj.has("notes") && !sObj.isNull("notes")) sObj.getString("notes") else null,
                        targetDate = if (sObj.has("targetDate") && !sObj.isNull("targetDate")) sObj.getString("targetDate") else null,
                        targetDateMillis = if (sObj.has("targetDateMillis") && !sObj.isNull("targetDateMillis")) sObj.getLong("targetDateMillis") else null,
                        isCompleted = sObj.optBoolean("isCompleted", false),
                        createdAt = sObj.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = sObj.optLong("updatedAt", System.currentTimeMillis())
                    )
                }
                val orderArr = bObj.optJSONArray("orderedItemIds") ?: JSONArray()
                val orderIds = (0 until orderArr.length()).map { oIdx -> orderArr.getString(oIdx) }
                ManageBucket(
                    bucketId = bObj.getString("bucketId"),
                    targetType = bObj.optString("targetType", "list"),
                    targetId = bObj.getString("targetId"),
                    listId = bObj.getString("listId"),
                    isNewlyCreated = bObj.optBoolean("isNewlyCreated", false),
                    stagedItems = staged,
                    orderedItemIds = orderIds,
                    createdAt = bObj.optLong("createdAt", System.currentTimeMillis())
                )
            }

            val stagedTasksArr = root.optJSONArray("stagedTasks") ?: JSONArray()
            val parsedStagedTasks = (0 until stagedTasksArr.length()).map { idx ->
                val obj = stagedTasksArr.getJSONObject(idx)
                ManageStagedTask(
                    id = obj.getString("id"),
                    parentId = if (obj.has("parentId") && !obj.isNull("parentId")) obj.getString("parentId") else null,
                    title = obj.getString("title"),
                    notes = if (obj.has("notes") && !obj.isNull("notes")) obj.getString("notes") else null,
                    priority = obj.optString("priority", "LOW"),
                    dueDate = obj.optString("dueDate", "Today"),
                    dueDateMillis = if (obj.has("dueDateMillis") && !obj.isNull("dueDateMillis")) obj.getLong("dueDateMillis") else null,
                    dueTime = if (obj.has("dueTime") && !obj.isNull("dueTime")) obj.getString("dueTime") else null,
                    section = parseSection(obj.optString("section", "TODAY")),
                    isCompleted = obj.optBoolean("isCompleted", false),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                )
            }

            val movesArr = root.optJSONArray("stagedTaskMoves") ?: JSONArray()
            val parsedMoves = (0 until movesArr.length()).map { idx ->
                val obj = movesArr.getJSONObject(idx)
                ManageTaskMove(
                    taskId = obj.getString("taskId"),
                    targetSection = parseSection(obj.optString("targetSection", "TODAY")),
                    dueDate = obj.optString("dueDate", "Today"),
                    dueDateMillis = if (obj.has("dueDateMillis") && !obj.isNull("dueDateMillis")) obj.getLong("dueDateMillis") else null,
                    dueTime = if (obj.has("dueTime") && !obj.isNull("dueTime")) obj.getString("dueTime") else null,
                    updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                )
            }

            val openedArr = root.optJSONArray("openedTaskSections") ?: JSONArray()
            val parsedOpened = (0 until openedArr.length()).map { idx ->
                parseSection(openedArr.getString(idx))
            }.distinct()

            val expanded = if (root.has("expandedTaskSection") && !root.isNull("expandedTaskSection")) {
                parseSection(root.getString("expandedTaskSection"))
            } else null

            ManageSnapshot(
                inbox = inbox,
                buckets = parsedBuckets,
                stagedTasks = parsedStagedTasks,
                stagedTaskMoves = parsedMoves,
                openedTaskSections = parsedOpened,
                expandedTaskSection = expanded,
                updatedAt = updatedAt
            )
        } catch (_: Exception) {
            null
        }
    }

    fun loadFromDisk() {
        val raw = prefs?.getString(storageKey(), null) ?: return
        val parsed = deserializeState(raw) ?: return
        _inboxItems.value = parsed.inbox
        _buckets.value = parsed.buckets
        _stagedTasks.value = parsed.stagedTasks
        _stagedTaskMoves.value = parsed.stagedTaskMoves
        _openedTaskSections.value = parsed.openedTaskSections
        _expandedTaskSection.value = parsed.expandedTaskSection
        lastUpdatedAt = parsed.updatedAt
    }

    suspend fun fetchFromSupabase() {
        val userCode = getUserCodeSafe()
        val remote = SupabaseClient.getManageState(userCode).getOrNull() ?: return
        val parsed = deserializeState(remote.first) ?: return
        val remoteTs = maxOf(remote.second, parsed.updatedAt)
        if (remoteTs > lastUpdatedAt) {
            _inboxItems.value = parsed.inbox
            _buckets.value = parsed.buckets
            _stagedTasks.value = parsed.stagedTasks
            _stagedTaskMoves.value = parsed.stagedTaskMoves
            _openedTaskSections.value = parsed.openedTaskSections
            _expandedTaskSection.value = parsed.expandedTaskSection
            lastUpdatedAt = remoteTs
            prefs?.edit()?.putString(storageKey(userCode), serializeState(parsed.copy(updatedAt = remoteTs)))?.apply()
        }
    }

    private fun commit(
        inbox: List<ManageInboxItem> = _inboxItems.value,
        buckets: List<ManageBucket> = _buckets.value,
        updatedAt: Long = System.currentTimeMillis(),
        stagedTasks: List<ManageStagedTask> = _stagedTasks.value,
        stagedTaskMoves: List<ManageTaskMove> = _stagedTaskMoves.value,
        openedTaskSections: List<ManageTaskSection> = _openedTaskSections.value,
        expandedTaskSection: ManageTaskSection? = _expandedTaskSection.value,
        immediateRemote: Boolean = false
    ) {
        _inboxItems.value = inbox
        _buckets.value = buckets
        _stagedTasks.value = stagedTasks
        _stagedTaskMoves.value = stagedTaskMoves
        _openedTaskSections.value = openedTaskSections
        _expandedTaskSection.value = expandedTaskSection
        lastUpdatedAt = updatedAt
        val userCode = getUserCodeSafe()
        val jsonStr = serializeState(
            ManageSnapshot(
                inbox = inbox,
                buckets = buckets,
                stagedTasks = stagedTasks,
                stagedTaskMoves = stagedTaskMoves,
                openedTaskSections = openedTaskSections,
                expandedTaskSection = expandedTaskSection,
                updatedAt = updatedAt
            )
        )
        prefs?.edit()?.putString(storageKey(userCode), jsonStr)?.apply()

        remoteSyncJob?.cancel()
        remoteSyncJob = scope.launch {
            if (!immediateRemote) delay(450L)
            SupabaseClient.upsertManageState(userCode, jsonStr, updatedAt)
        }
    }

    fun addInboxItems(titles: List<String>) {
        val clean = titles.map { it.trim() }.filter { it.isNotBlank() }
        if (clean.isEmpty()) return
        val now = System.currentTimeMillis()
        val added = clean.mapIndexed { idx, title ->
            ManageInboxItem(
                id = UUID.randomUUID().toString(),
                title = title,
                createdAt = now + idx,
                updatedAt = now + idx
            )
        }
        commit(_inboxItems.value + added, _buckets.value, now)
    }

    fun updateInboxItem(id: String, title: String, notes: String? = null) {
        val trimmed = title.trim()
        if (trimmed.isBlank()) return
        val now = System.currentTimeMillis()
        val next = _inboxItems.value.map {
            if (it.id == id) it.copy(title = trimmed, notes = notes?.trim()?.takeIf { n -> n.isNotBlank() }, updatedAt = now)
            else it
        }
        commit(next, _buckets.value, now)
    }

    fun deleteInboxItem(id: String) {
        commit(_inboxItems.value.filterNot { it.id == id }, _buckets.value)
    }

    fun openBucket(
        targetType: String,
        targetId: String,
        listId: String,
        isNewlyCreated: Boolean = false
    ): ManageBucket {
        val existing = _buckets.value.find { it.targetType == targetType && it.targetId == targetId }
        if (existing != null) return existing
        val now = System.currentTimeMillis()
        val bucket = ManageBucket(
            bucketId = UUID.randomUUID().toString(),
            targetType = targetType,
            targetId = targetId,
            listId = listId,
            isNewlyCreated = isNewlyCreated,
            createdAt = now
        )
        commit(_inboxItems.value, _buckets.value + bucket, now)
        return bucket
    }

    fun transferInboxToBucket(
        inboxId: String,
        bucketId: String,
        parentId: String? = null,
        insertIndex: Int? = null
    ) {
        val inboxItem = _inboxItems.value.find { it.id == inboxId } ?: return
        val targetBucket = _buckets.value.find { it.bucketId == bucketId } ?: return
        val now = System.currentTimeMillis()
        val staged = ManageStagedItem(
            id = inboxItem.id,
            parentId = parentId,
            title = inboxItem.title,
            notes = inboxItem.notes,
            createdAt = inboxItem.createdAt,
            updatedAt = now
        )
        val nextInbox = _inboxItems.value.filterNot { it.id == inboxId }
        val nextBuckets = _buckets.value.map { b ->
            if (b.bucketId != targetBucket.bucketId) b
            else {
                if (b.stagedItems.any { it.id == staged.id }) b
                else {
                    val nextOrder = b.orderedItemIds.toMutableList()
                    if (parentId == null && !nextOrder.contains(staged.id)) {
                        if (insertIndex != null && insertIndex in 0..nextOrder.size) {
                            nextOrder.add(insertIndex, staged.id)
                        } else {
                            nextOrder.add(staged.id)
                        }
                    }
                    b.copy(stagedItems = b.stagedItems + staged, orderedItemIds = nextOrder)
                }
            }
        }
        commit(nextInbox, nextBuckets, now)
    }

    private fun getStagedDescendantIds(rootId: String, staged: List<ManageStagedItem>): Set<String> {
        val result = mutableSetOf<String>()
        val queue = ArrayDeque<String>()
        queue.add(rootId)
        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            staged.filter { it.parentId == curr }.forEach { child ->
                if (result.add(child.id)) queue.add(child.id)
            }
        }
        return result
    }

    fun moveStagedBetweenBuckets(
        stagedId: String,
        fromBucketId: String,
        toBucketId: String,
        targetParentId: String? = null,
        insertIndex: Int? = null
    ) {
        if (fromBucketId == toBucketId) return
        val fromBucket = _buckets.value.find { it.bucketId == fromBucketId } ?: return
        val toBucket = _buckets.value.find { it.bucketId == toBucketId } ?: return
        if (fromBucket.stagedItems.none { it.id == stagedId }) return

        val descIds = getStagedDescendantIds(stagedId, fromBucket.stagedItems)
        val movingIds = descIds + stagedId
        val now = System.currentTimeMillis()
        val movingItems = fromBucket.stagedItems
            .filter { movingIds.contains(it.id) }
            .map { s ->
                if (s.id == stagedId) s.copy(parentId = targetParentId, updatedAt = now)
                else s.copy(updatedAt = now)
            }

        val nextBuckets = _buckets.value.map { b ->
            when (b.bucketId) {
                fromBucketId -> b.copy(
                    stagedItems = b.stagedItems.filterNot { movingIds.contains(it.id) },
                    orderedItemIds = b.orderedItemIds.filterNot { movingIds.contains(it) }
                )
                toBucket.bucketId -> {
                    val nextOrder = b.orderedItemIds.filterNot { it == stagedId }.toMutableList()
                    if (targetParentId == null) {
                        if (insertIndex != null && insertIndex in 0..nextOrder.size) {
                            nextOrder.add(insertIndex, stagedId)
                        } else {
                            nextOrder.add(stagedId)
                        }
                    }
                    b.copy(
                        stagedItems = b.stagedItems.filterNot { movingIds.contains(it.id) } + movingItems,
                        orderedItemIds = nextOrder
                    )
                }
                else -> b
            }
        }
        commit(_inboxItems.value, nextBuckets, now)
    }

    fun returnStagedToInbox(bucketId: String, stagedId: String) {
        val bucket = _buckets.value.find { it.bucketId == bucketId } ?: return
        if (bucket.stagedItems.none { it.id == stagedId }) return
        val descIds = getStagedDescendantIds(stagedId, bucket.stagedItems)
        val removingIds = descIds + stagedId
        val now = System.currentTimeMillis()

        val returned = bucket.stagedItems
            .filter { removingIds.contains(it.id) }
            .mapIndexed { idx, s ->
                ManageInboxItem(
                    id = s.id,
                    title = s.title,
                    notes = s.notes,
                    createdAt = s.createdAt,
                    updatedAt = now + idx
                )
            }
        val nextBuckets = _buckets.value.map { b ->
            if (b.bucketId != bucketId) b
            else b.copy(
                stagedItems = b.stagedItems.filterNot { removingIds.contains(it.id) },
                orderedItemIds = b.orderedItemIds.filterNot { removingIds.contains(it) }
            )
        }
        commit(_inboxItems.value + returned, nextBuckets, now)
    }

    fun reorderBucketItems(bucketId: String, orderedIds: List<String>) {
        val nextBuckets = _buckets.value.map { b ->
            if (b.bucketId == bucketId) b.copy(orderedItemIds = orderedIds) else b
        }
        commit(_inboxItems.value, nextBuckets)
    }

    fun updateStagedItem(
        bucketId: String,
        stagedId: String,
        title: String? = null,
        iconName: String? = null,
        notes: String? = null,
        isCompleted: Boolean? = null
    ) {
        val now = System.currentTimeMillis()
        val nextBuckets = _buckets.value.map { b ->
            if (b.bucketId != bucketId) b
            else b.copy(
                stagedItems = b.stagedItems.map { s ->
                    if (s.id != stagedId) s
                    else s.copy(
                        title = title?.trim()?.takeIf { it.isNotBlank() } ?: s.title,
                        iconName = iconName ?: s.iconName,
                        notes = notes ?: s.notes,
                        isCompleted = isCompleted ?: s.isCompleted,
                        updatedAt = now
                    )
                }
            )
        }
        commit(_inboxItems.value, nextBuckets, now)
    }

    fun promoteStagedItemWithSubtasks(
        bucketId: String,
        stagedId: String,
        updatedTitle: String,
        updatedIconName: String,
        subtaskTitles: List<String>
    ) {
        val cleanSubs = subtaskTitles.map { it.trim() }.filter { it.isNotBlank() }
        if (cleanSubs.isEmpty()) return
        val now = System.currentTimeMillis()
        val newChildren = cleanSubs.mapIndexed { idx, title ->
            ManageStagedItem(
                id = UUID.randomUUID().toString(),
                parentId = stagedId,
                title = title,
                createdAt = now + idx,
                updatedAt = now + idx
            )
        }
        val nextBuckets = _buckets.value.map { b ->
            if (b.bucketId != bucketId) b
            else b.copy(
                stagedItems = b.stagedItems.map { s ->
                    if (s.id == stagedId) s.copy(
                        title = updatedTitle.trim().ifBlank { s.title },
                        iconName = updatedIconName,
                        updatedAt = now
                    ) else s
                } + newChildren
            )
        }
        commit(_inboxItems.value, nextBuckets, now)
    }

    fun addSubtasksToStagedParent(bucketId: String, parentStagedId: String, titles: List<String>) {
        val clean = titles.map { it.trim() }.filter { it.isNotBlank() }
        if (clean.isEmpty()) return
        val now = System.currentTimeMillis()
        val added = clean.mapIndexed { idx, title ->
            ManageStagedItem(
                id = UUID.randomUUID().toString(),
                parentId = parentStagedId,
                title = title,
                createdAt = now + idx,
                updatedAt = now + idx
            )
        }
        val nextBuckets = _buckets.value.map { b ->
            if (b.bucketId == bucketId) b.copy(stagedItems = b.stagedItems + added) else b
        }
        commit(_inboxItems.value, nextBuckets, now)
    }

    fun addStagedSubtaskToExistingParent(bucketId: String, existingParentId: String, titles: List<String>) {
        addSubtasksToStagedParent(bucketId, existingParentId, titles)
    }

    fun deleteStagedItem(bucketId: String, stagedId: String) {
        val bucket = _buckets.value.find { it.bucketId == bucketId } ?: return
        val removeIds = getStagedDescendantIds(stagedId, bucket.stagedItems) + stagedId
        val nextBuckets = _buckets.value.map { b ->
            if (b.bucketId != bucketId) b
            else b.copy(
                stagedItems = b.stagedItems.filterNot { removeIds.contains(it.id) },
                orderedItemIds = b.orderedItemIds.filterNot { removeIds.contains(it) }
            )
        }
        commit(_inboxItems.value, nextBuckets)
    }

    fun saveBucket(bucketId: String, existingDirectChildren: List<ListItem>): Boolean {
        val bucket = synchronized(saveLock) {
            if (savingBucketIds.contains(bucketId)) return false
            val found = _buckets.value.find { it.bucketId == bucketId } ?: return false
            savingBucketIds.add(bucketId)
            found
        }

        try {
            val rootParentId = if (bucket.targetType == "item") bucket.targetId else null
            val staged = bucket.stagedItems.distinctBy { it.id }

            val directIds = (existingDirectChildren.map { it.id } + staged.filter { it.parentId == null }.map { it.id }).toSet()
            val orderedIds = bucket.orderedItemIds.filter { directIds.contains(it) } +
                directIds.filterNot { bucket.orderedItemIds.contains(it) }

            val existingIdsSet = ListRepository.items.value.map { it.id }.toSet()
            val stagedIdsSet = staged.map { it.id }.toSet()
            val createdIdMap = mutableMapOf<String, String>()

            var remaining = staged
            var guard = 0
            while (remaining.isNotEmpty() && guard < 15) {
                guard++
                val ready = mutableListOf<ManageStagedItem>()
                val notReady = mutableListOf<ManageStagedItem>()
                for (s in remaining) {
                    val pReady = s.parentId == null ||
                        (!stagedIdsSet.contains(s.parentId) && existingIdsSet.contains(s.parentId)) ||
                        createdIdMap.containsKey(s.parentId)
                    if (pReady) ready.add(s) else notReady.add(s)
                }
                if (ready.isEmpty()) break

                ready.forEach { s ->
                    val resolvedParentId = if (s.parentId == null) rootParentId else (createdIdMap[s.parentId] ?: s.parentId)
                    val created = ListRepository.addListItem(
                        listId = bucket.listId,
                        title = s.title,
                        iconName = s.iconName,
                        notes = s.notes,
                        targetDate = s.targetDate,
                        targetDateMillis = s.targetDateMillis,
                        parentId = resolvedParentId
                    )
                    if (s.isCompleted) {
                        ListRepository.updateListItem(
                            created.copy(isCompleted = true, completedAt = System.currentTimeMillis())
                        )
                    }
                    createdIdMap[s.id] = created.id
                }
                remaining = notReady
            }

            // Apply final mixed display order to direct children of this bucket
            val freshDirect = ListRepository.items.value.filter {
                it.listId == bucket.listId && it.parentId == rootParentId
            }
            val finalOrder = mutableListOf<ListItem>()
            orderedIds.forEach { origId ->
                val mapped = createdIdMap[origId] ?: origId
                freshDirect.find { it.id == mapped }?.let { finalOrder.add(it) }
            }
            freshDirect.forEach { extra ->
                if (finalOrder.none { it.id == extra.id }) finalOrder.add(extra)
            }
            if (finalOrder.isNotEmpty()) {
                ListRepository.reorderItems(bucket.listId, finalOrder)
            }

            val nextBuckets = _buckets.value.filterNot { it.bucketId == bucketId }
            commit(_inboxItems.value, nextBuckets)
            return true
        } finally {
            synchronized(saveLock) {
                savingBucketIds.remove(bucketId)
            }
        }
    }

    fun discardBucket(bucketId: String) {
        val bucket = _buckets.value.find { it.bucketId == bucketId } ?: return
        val now = System.currentTimeMillis()
        val stagedIds = bucket.stagedItems.map { it.id }.toSet()
        val returned = bucket.stagedItems
            .filter { it.parentId == null || !stagedIds.contains(it.parentId) }
            .mapIndexed { idx, s ->
                ManageInboxItem(
                    id = s.id,
                    title = s.title,
                    notes = s.notes,
                    createdAt = s.createdAt,
                    updatedAt = now + idx
                )
            }

        if (bucket.isNewlyCreated) {
            if (bucket.targetType == "list") {
                ListRepository.deleteList(bucket.targetId)
            } else {
                ListRepository.deleteListItem(bucket.targetId, deleteSubtasks = true)
            }
        }

        val nextBuckets = _buckets.value.filterNot { it.bucketId == bucketId }
        commit(_inboxItems.value + returned, nextBuckets, now, immediateRemote = true)
    }

    // =======================================================
    // TASKS ZONE ACTIONS (Bottom-Left Pane)
    // =======================================================

    fun transferInboxToTaskSection(
        inboxId: String,
        section: ManageTaskSection,
        dueDate: String,
        dueDateMillis: Long?,
        dueTime: String?
    ) {
        val inboxItem = _inboxItems.value.find { it.id == inboxId } ?: return
        val now = System.currentTimeMillis()
        val staged = ManageStagedTask(
            id = inboxItem.id,
            parentId = null,
            title = inboxItem.title,
            notes = inboxItem.notes,
            dueDate = dueDate,
            dueDateMillis = dueDateMillis,
            dueTime = dueTime,
            section = section,
            createdAt = inboxItem.createdAt,
            updatedAt = now
        )
        val nextInbox = _inboxItems.value.filterNot { it.id == inboxId }
        val nextStagedTasks = if (_stagedTasks.value.any { it.id == staged.id }) {
            _stagedTasks.value
        } else {
            _stagedTasks.value + staged
        }
        val nextOpened = if (_openedTaskSections.value.contains(section)) {
            _openedTaskSections.value
        } else {
            _openedTaskSections.value + section
        }
        commit(
            inbox = nextInbox,
            stagedTasks = nextStagedTasks,
            openedTaskSections = nextOpened,
            expandedTaskSection = section,
            updatedAt = now
        )
    }

    fun transferListStagedToTaskSection(
        fromBucketId: String,
        stagedId: String,
        section: ManageTaskSection,
        dueDate: String,
        dueDateMillis: Long?,
        dueTime: String?
    ) {
        val fromBucket = _buckets.value.find { it.bucketId == fromBucketId } ?: return
        if (fromBucket.stagedItems.none { it.id == stagedId }) return
        val descIds = getStagedDescendantIds(stagedId, fromBucket.stagedItems)
        val movingIds = descIds + stagedId
        val now = System.currentTimeMillis()

        val converted = fromBucket.stagedItems
            .filter { movingIds.contains(it.id) }
            .map { s ->
                ManageStagedTask(
                    id = s.id,
                    parentId = if (s.id == stagedId) null else s.parentId,
                    title = s.title,
                    notes = s.notes,
                    dueDate = dueDate,
                    dueDateMillis = dueDateMillis,
                    dueTime = dueTime,
                    section = section,
                    isCompleted = s.isCompleted,
                    createdAt = s.createdAt,
                    updatedAt = now
                )
            }
        val nextBuckets = _buckets.value.map { b ->
            if (b.bucketId != fromBucketId) b
            else b.copy(
                stagedItems = b.stagedItems.filterNot { movingIds.contains(it.id) },
                orderedItemIds = b.orderedItemIds.filterNot { movingIds.contains(it) }
            )
        }
        val existingIds = _stagedTasks.value.map { it.id }.toSet()
        val nextStagedTasks = _stagedTasks.value + converted.filterNot { existingIds.contains(it.id) }
        val nextOpened = if (_openedTaskSections.value.contains(section)) {
            _openedTaskSections.value
        } else {
            _openedTaskSections.value + section
        }
        commit(
            buckets = nextBuckets,
            stagedTasks = nextStagedTasks,
            openedTaskSections = nextOpened,
            expandedTaskSection = section,
            updatedAt = now
        )
    }

    fun moveStagedTaskToListBucket(
        stagedTaskId: String,
        toBucketId: String
    ) {
        if (_buckets.value.none { it.bucketId == toBucketId }) return
        if (_stagedTasks.value.none { it.id == stagedTaskId }) return
        val now = System.currentTimeMillis()

        val movingIds = mutableSetOf(stagedTaskId)
        val queue = ArrayDeque<String>()
        queue.add(stagedTaskId)
        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            _stagedTasks.value.filter { it.parentId == curr }.forEach { child ->
                if (movingIds.add(child.id)) queue.add(child.id)
            }
        }

        val converted = _stagedTasks.value
            .filter { movingIds.contains(it.id) }
            .map { t ->
                ManageStagedItem(
                    id = t.id,
                    parentId = if (t.id == stagedTaskId) null else t.parentId,
                    title = t.title,
                    iconName = "list",
                    notes = t.notes,
                    isCompleted = t.isCompleted,
                    createdAt = t.createdAt,
                    updatedAt = now
                )
            }
        val nextStagedTasks = _stagedTasks.value.filterNot { movingIds.contains(it.id) }
        val nextBuckets = _buckets.value.map { b ->
            if (b.bucketId != toBucketId) b
            else {
                val filtered = b.stagedItems.filterNot { movingIds.contains(it.id) }
                val nextOrder = b.orderedItemIds.filterNot { movingIds.contains(it) }.toMutableList()
                nextOrder.add(stagedTaskId)
                b.copy(stagedItems = filtered + converted, orderedItemIds = nextOrder)
            }
        }
        commit(buckets = nextBuckets, stagedTasks = nextStagedTasks, updatedAt = now)
    }

    fun moveTaskBetweenManageSections(
        taskId: String,
        isStaged: Boolean,
        targetSection: ManageTaskSection,
        dueDate: String,
        dueDateMillis: Long?,
        dueTime: String?
    ) {
        val now = System.currentTimeMillis()
        val nextOpened = if (_openedTaskSections.value.contains(targetSection)) {
            _openedTaskSections.value
        } else {
            _openedTaskSections.value + targetSection
        }

        if (isStaged) {
            if (_stagedTasks.value.none { it.id == taskId }) return
            val moveIds = mutableSetOf(taskId)
            val queue = ArrayDeque<String>()
            queue.add(taskId)
            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                _stagedTasks.value.filter { it.parentId == curr }.forEach { child ->
                    if (moveIds.add(child.id)) queue.add(child.id)
                }
            }
            val nextStagedTasks = _stagedTasks.value.map { t ->
                if (moveIds.contains(t.id)) {
                    t.copy(
                        section = targetSection,
                        dueDate = dueDate,
                        dueDateMillis = dueDateMillis,
                        dueTime = dueTime,
                        updatedAt = now
                    )
                } else t
            }
            commit(
                stagedTasks = nextStagedTasks,
                openedTaskSections = nextOpened,
                expandedTaskSection = targetSection,
                updatedAt = now
            )
        } else {
            val move = ManageTaskMove(
                taskId = taskId,
                targetSection = targetSection,
                dueDate = dueDate,
                dueDateMillis = dueDateMillis,
                dueTime = dueTime,
                updatedAt = now
            )
            val nextMoves = _stagedTaskMoves.value.filterNot { it.taskId == taskId } + move
            commit(
                stagedTaskMoves = nextMoves,
                openedTaskSections = nextOpened,
                expandedTaskSection = targetSection,
                updatedAt = now
            )
        }
    }

    fun toggleExpandedTaskSection(section: ManageTaskSection) {
        val nextExpanded = if (_expandedTaskSection.value == section) null else section
        val nextOpened = if (_openedTaskSections.value.contains(section)) {
            _openedTaskSections.value
        } else {
            _openedTaskSections.value + section
        }
        commit(openedTaskSections = nextOpened, expandedTaskSection = nextExpanded)
    }

    fun updateStagedTask(
        stagedTaskId: String,
        title: String? = null,
        notes: String? = null,
        priority: String? = null,
        dueDate: String? = null,
        dueDateMillis: Long? = null,
        dueTime: String? = null,
        section: ManageTaskSection? = null,
        isCompleted: Boolean? = null,
        clearDueTime: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        val next = _stagedTasks.value.map { t ->
            if (t.id != stagedTaskId) t
            else t.copy(
                title = title?.trim()?.takeIf { it.isNotBlank() } ?: t.title,
                notes = notes ?: t.notes,
                priority = priority ?: t.priority,
                dueDate = dueDate ?: t.dueDate,
                dueDateMillis = dueDateMillis ?: t.dueDateMillis,
                dueTime = if (clearDueTime) null else (dueTime ?: t.dueTime),
                section = section ?: t.section,
                isCompleted = isCompleted ?: t.isCompleted,
                updatedAt = now
            )
        }
        commit(stagedTasks = next, updatedAt = now)
    }

    fun addSubtaskToStagedTask(
        parentStagedTaskId: String,
        title: String,
        notes: String? = null,
        priority: String = "LOW",
        dueDate: String,
        dueDateMillis: Long?,
        dueTime: String?,
        section: ManageTaskSection
    ) {
        val trimmed = title.trim()
        if (trimmed.isBlank()) return
        val now = System.currentTimeMillis()
        val sub = ManageStagedTask(
            id = UUID.randomUUID().toString(),
            parentId = parentStagedTaskId,
            title = trimmed,
            notes = notes?.trim()?.takeIf { it.isNotBlank() },
            priority = priority,
            dueDate = dueDate,
            dueDateMillis = dueDateMillis,
            dueTime = dueTime,
            section = section,
            createdAt = now,
            updatedAt = now
        )
        commit(stagedTasks = _stagedTasks.value + sub, updatedAt = now)
    }

    fun returnStagedTaskToInbox(stagedTaskId: String) {
        if (_stagedTasks.value.none { it.id == stagedTaskId }) return
        val now = System.currentTimeMillis()
        val removeIds = mutableSetOf(stagedTaskId)
        val queue = ArrayDeque<String>()
        queue.add(stagedTaskId)
        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            _stagedTasks.value.filter { it.parentId == curr }.forEach { child ->
                if (removeIds.add(child.id)) queue.add(child.id)
            }
        }
        val returned = _stagedTasks.value
            .filter { removeIds.contains(it.id) }
            .mapIndexed { idx, t ->
                ManageInboxItem(
                    id = t.id,
                    title = t.title,
                    notes = t.notes,
                    createdAt = t.createdAt,
                    updatedAt = now + idx
                )
            }
        val existingInboxIds = _inboxItems.value.map { it.id }.toSet()
        val nextInbox = _inboxItems.value + returned.filterNot { existingInboxIds.contains(it.id) }
        val nextStagedTasks = _stagedTasks.value.filterNot { removeIds.contains(it.id) }
        commit(inbox = nextInbox, stagedTasks = nextStagedTasks, updatedAt = now)
    }

    fun deleteStagedTask(stagedTaskId: String) {
        val removeIds = mutableSetOf(stagedTaskId)
        val queue = ArrayDeque<String>()
        queue.add(stagedTaskId)
        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            _stagedTasks.value.filter { it.parentId == curr }.forEach { child ->
                if (removeIds.add(child.id)) queue.add(child.id)
            }
        }
        commit(stagedTasks = _stagedTasks.value.filterNot { removeIds.contains(it.id) })
    }

    fun saveTaskSection(section: ManageTaskSection): Boolean {
        synchronized(taskSaveLock) {
            if (savingTaskSectionSet.contains(section)) return false
            savingTaskSectionSet.add(section)
            _savingTaskSections.value = _savingTaskSections.value + section
        }

        try {
            val now = System.currentTimeMillis()
            val sectionStaged = _stagedTasks.value.filter { it.section == section }.distinctBy { it.id }
            val sectionMoves = _stagedTaskMoves.value.filter { it.targetSection == section }

            val existingIds = TaskRepository.getAllTasks().map { it.id }.toMutableSet()
            val stagedIds = sectionStaged.map { it.id }.toSet()
            val createdIdMap = mutableMapOf<String, String>()
            var nextPos = existingIds.size

            var remaining = sectionStaged
            var guard = 0
            while (remaining.isNotEmpty() && guard < 15) {
                guard++
                val ready = mutableListOf<ManageStagedTask>()
                val notReady = mutableListOf<ManageStagedTask>()
                for (s in remaining) {
                    val parentReady = s.parentId == null ||
                        (!stagedIds.contains(s.parentId) && existingIds.contains(s.parentId)) ||
                        createdIdMap.containsKey(s.parentId)
                    if (parentReady) ready.add(s) else notReady.add(s)
                }
                if (ready.isEmpty()) break

                ready.forEach { s ->
                    val resolvedParentId = if (s.parentId == null) null else (createdIdMap[s.parentId] ?: s.parentId)
                    val newId = if (!existingIds.contains(s.id)) s.id else UUID.randomUUID().toString()
                    existingIds.add(newId)
                    createdIdMap[s.id] = newId
                    val mappedPriority = Priority.entries.find { it.name.equals(s.priority, ignoreCase = true) } ?: Priority.LOW
                    val mappedSection = when (section) {
                        ManageTaskSection.TODAY -> TaskSection.TODAY
                        else -> TaskSection.UPCOMING
                    }
                    val task = Task(
                        id = newId,
                        title = s.title.trim().ifBlank { s.title },
                        notes = s.notes,
                        priority = mappedPriority,
                        dueDate = s.dueDate,
                        dueDateMillis = s.dueDateMillis ?: DateUtils.parseDueDateMillis(s.dueDate, now),
                        dueTime = s.dueTime,
                        isCompleted = s.isCompleted,
                        section = mappedSection,
                        createdAt = s.createdAt,
                        updatedAt = now,
                        completedAt = if (s.isCompleted) now else null,
                        parentId = resolvedParentId,
                        position = nextPos++
                    )
                    TaskRepository.addTask(task)
                    if (!s.isCompleted && !s.dueTime.isNullOrBlank()) {
                        TaskRepository.updateTask(task)
                    }
                }
                remaining = notReady
            }

            sectionMoves.forEach { move ->
                val existing = TaskRepository.getTaskById(move.taskId) ?: return@forEach
                val mappedSection = when (move.targetSection) {
                    ManageTaskSection.TODAY -> TaskSection.TODAY
                    else -> TaskSection.UPCOMING
                }
                val updated = existing.copy(
                    dueDate = move.dueDate,
                    dueDateMillis = move.dueDateMillis ?: DateUtils.parseDueDateMillis(move.dueDate, now),
                    dueTime = move.dueTime,
                    section = mappedSection,
                    isCompleted = false,
                    completedAt = null,
                    updatedAt = now
                )
                TaskRepository.updateTask(updated)
            }

            val nextStagedTasks = _stagedTasks.value.filterNot { it.section == section }
            val nextMoves = _stagedTaskMoves.value.filterNot { it.targetSection == section }
            val nextOpened = _openedTaskSections.value.filterNot { it == section }
            val nextExpanded = if (_expandedTaskSection.value == section) nextOpened.firstOrNull() else _expandedTaskSection.value
            commit(
                stagedTasks = nextStagedTasks,
                stagedTaskMoves = nextMoves,
                openedTaskSections = nextOpened,
                expandedTaskSection = nextExpanded,
                updatedAt = System.currentTimeMillis(),
                immediateRemote = true
            )
            return true
        } finally {
            synchronized(taskSaveLock) {
                savingTaskSectionSet.remove(section)
                _savingTaskSections.value = _savingTaskSections.value - section
            }
        }
    }

    fun discardTaskSection(section: ManageTaskSection) {
        synchronized(taskSaveLock) {
            if (savingTaskSectionSet.contains(section)) return
        }
        val now = System.currentTimeMillis()
        val sectionStaged = _stagedTasks.value.filter { it.section == section }
        val stagedIds = sectionStaged.map { it.id }.toSet()
        val returned = sectionStaged
            .filter { it.parentId == null || !stagedIds.contains(it.parentId) }
            .mapIndexed { idx, t ->
                ManageInboxItem(
                    id = t.id,
                    title = t.title,
                    notes = t.notes,
                    createdAt = t.createdAt,
                    updatedAt = now + idx
                )
            }
        val existingInboxIds = _inboxItems.value.map { it.id }.toSet()
        val nextInbox = _inboxItems.value + returned.filterNot { existingInboxIds.contains(it.id) }
        val nextStagedTasks = _stagedTasks.value.filterNot { it.section == section }
        val nextMoves = _stagedTaskMoves.value.filterNot { it.targetSection == section }
        val nextOpened = _openedTaskSections.value.filterNot { it == section }
        val nextExpanded = if (_expandedTaskSection.value == section) nextOpened.firstOrNull() else _expandedTaskSection.value
        commit(
            inbox = nextInbox,
            stagedTasks = nextStagedTasks,
            stagedTaskMoves = nextMoves,
            openedTaskSections = nextOpened,
            expandedTaskSection = nextExpanded,
            updatedAt = now,
            immediateRemote = true
        )
    }
}
