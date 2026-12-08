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

enum class ManageTaskSection(val label: String) {
    TODAY("Today"),
    TOMORROW("Tomorrow"),
    UPCOMING("Upcoming")
}

data class ManageStagedTask(
    val id: String = UUID.randomUUID().toString(),
    val parentId: String? = null,
    val title: String,
    val notes: String? = null,
    val priority: String = "LOW",
    val dueDate: String = "Today",
    val dueDateMillis: Long? = null,
    val dueTime: String? = null,
    val section: ManageTaskSection = ManageTaskSection.TODAY,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class ManageTaskMove(
    val taskId: String,
    val targetSection: ManageTaskSection,
    val dueDate: String,
    val dueDateMillis: Long? = null,
    val dueTime: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)
