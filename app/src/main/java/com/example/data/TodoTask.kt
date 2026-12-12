package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class DayPeriod(val label: String, val sortRank: Int) {
    MORNING("Morning", 0),
    AFTERNOON("Afternoon", 1),
    EVENING("Evening", 2),
    ANYTIME("Anytime", 3);

    companion object {
        fun fromKey(raw: String?): DayPeriod =
            entries.firstOrNull { it.name == raw } ?: ANYTIME
    }
}

enum class CloudSyncStatus {
    SYNCED,
    SYNCING,
    OFFLINE
}

@Keep
@IgnoreExtraProperties
data class TodoTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val note: String = "",
    val dateKey: String = "",
    val period: String = DayPeriod.ANYTIME.name,
    val completed: Boolean = false,
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val dayPeriod: DayPeriod
        get() = DayPeriod.fromKey(period)
}

data class TasksSnapshot(
    val tasks: List<TodoTask>,
    val syncStatus: CloudSyncStatus
)
