package com.kairo.app.feature.manage.model

import java.util.UUID

data class ManageInboxItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class ManageStagedItem(
    val id: String = UUID.randomUUID().toString(),
    val parentId: String? = null,
    val title: String,
    val iconName: String = "list",
    val notes: String? = null,
    val targetDate: String? = null,
    val targetDateMillis: Long? = null,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class ManageBucket(
    val bucketId: String = UUID.randomUUID().toString(),
    val targetType: String, // "list" | "item"
    val targetId: String,
    val listId: String,
    val isNewlyCreated: Boolean = false,
    val stagedItems: List<ManageStagedItem> = emptyList(),
    val orderedItemIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)
