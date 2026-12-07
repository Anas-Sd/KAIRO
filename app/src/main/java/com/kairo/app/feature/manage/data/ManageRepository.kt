package com.kairo.app.feature.manage.data

import android.content.Context
import android.content.SharedPreferences
import com.kairo.app.KairoApplication
import com.kairo.app.data.auth.AuthManager
import com.kairo.app.feature.lists.data.ListRepository
import com.kairo.app.feature.lists.model.ListItem
import com.kairo.app.feature.manage.model.ManageBucket
import com.kairo.app.feature.manage.model.ManageInboxItem
import com.kairo.app.feature.manage.model.ManageStagedItem
import com.kairo.app.feature.sync.SupabaseClient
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

    @Volatile
    private var lastUpdatedAt: Long = 0L

    private val saveLock = Any()
    private val savingBucketIds = mutableSetOf<String>()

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

    private fun serializeState(
        inbox: List<ManageInboxItem>,
        buckets: List<ManageBucket>,
        updatedAt: Long
    ): String {
        val root = JSONObject()
        val inboxArr = JSONArray()
        inbox.forEach { item ->
            inboxArr.put(JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("notes", item.notes ?: JSONObject.NULL)
                put("createdAt", item.createdAt)
                put("updatedAt", item.updatedAt)
            })
        }

        val bucketsArr = JSONArray()
        buckets.forEach { b ->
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

        root.put("inboxItems", inboxArr)
        root.put("buckets", bucketsArr)
        root.put("updatedAt", updatedAt)
        return root.toString()
    }

    private fun deserializeState(raw: String): Triple<List<ManageInboxItem>, List<ManageBucket>, Long>? {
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
            Triple(inbox, parsedBuckets, updatedAt)
        } catch (_: Exception) {
            null
        }
    }

    fun loadFromDisk() {
        val raw = prefs?.getString(storageKey(), null) ?: return
        val parsed = deserializeState(raw) ?: return
        _inboxItems.value = parsed.first
        _buckets.value = parsed.second
        lastUpdatedAt = parsed.third
    }

    suspend fun fetchFromSupabase() {
        val userCode = getUserCodeSafe()
        val remote = SupabaseClient.getManageState(userCode).getOrNull() ?: return
        val parsed = deserializeState(remote.first) ?: return
        val remoteTs = maxOf(remote.second, parsed.third)
        if (remoteTs > lastUpdatedAt) {
            _inboxItems.value = parsed.first
            _buckets.value = parsed.second
            lastUpdatedAt = remoteTs
            prefs?.edit()?.putString(storageKey(userCode), serializeState(parsed.first, parsed.second, remoteTs))?.apply()
        }
    }

    private fun commit(inbox: List<ManageInboxItem>, buckets: List<ManageBucket>, updatedAt: Long = System.currentTimeMillis()) {
        _inboxItems.value = inbox
        _buckets.value = buckets
        lastUpdatedAt = updatedAt
        val userCode = getUserCodeSafe()
        val jsonStr = serializeState(inbox, buckets, updatedAt)
        prefs?.edit()?.putString(storageKey(userCode), jsonStr)?.apply()

        remoteSyncJob?.cancel()
        remoteSyncJob = scope.launch {
            delay(450L)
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
        commit(_inboxItems.value + returned, nextBuckets, now)
    }
}
