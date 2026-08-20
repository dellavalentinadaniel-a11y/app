package com.example.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
enum class Priority {
    LOW, MEDIUM, HIGH
}

@Entity(tableName = "tasks")
@Serializable
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val description: String = "",
    val dueDateMillis: Long? = null,
    val tags: String = "", // Comma-separated tags
    val priority: Priority = Priority.MEDIUM,
    val isCompleted: Boolean = false,
    val calendarEventId: Long? = null,
    val reminderScheduled: Boolean = false
) {
    val tagList: List<String>
        get() = if (tags.isNotBlank()) tags.split(",").map { it.trim() } else emptyList()
}
