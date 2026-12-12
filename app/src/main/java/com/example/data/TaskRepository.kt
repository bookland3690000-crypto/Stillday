package com.example.data

import android.content.Context
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Device-only task storage. No account, network, or Firebase initialization is required. */
class TaskRepository(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("stillday_local_tasks", Context.MODE_PRIVATE)
    private val lock = Any()
    private val tasksState = MutableStateFlow(loadTasks())

    fun observeTasks(userId: String): Flow<TasksSnapshot> =
        tasksState.asStateFlow().map { tasks ->
            TasksSnapshot(tasks = tasks, syncStatus = CloudSyncStatus.OFFLINE)
        }

    suspend fun addTask(userId: String, title: String, note: String, dateKey: String, period: DayPeriod, sortOrder: Long): Result<Unit> =
        safely {
            val cleanTitle = title.trim()
            val cleanNote = note.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= MAX_TITLE_LENGTH) { "Task title must be between 1 and $MAX_TITLE_LENGTH characters." }
            require(cleanNote.length <= MAX_NOTE_LENGTH) { "Note cannot exceed $MAX_NOTE_LENGTH characters." }
            require(DATE_KEY_REGEX.matches(dateKey)) { "Invalid date key format." }
            require(sortOrder >= 0L) { "Sort order must be non-negative." }
            val now = Timestamp.now()
            val task = TodoTask(
                id = UUID.randomUUID().toString(), userId = LOCAL_USER_ID,
                title = cleanTitle, note = cleanNote, dateKey = dateKey,
                period = period.name, completed = false, sortOrder = sortOrder,
                createdAt = now, updatedAt = now
            )
            changeTasks { it + task }
        }

    suspend fun toggleTaskCompleted(userId: String, taskId: String, completed: Boolean): Result<Unit> =
        safely {
            require(taskId.isNotBlank()) { "Task ID must not be blank." }
            changeTasks { tasks ->
                val now = Timestamp.now()
                tasks.map { if (it.id == taskId) it.copy(completed = completed, updatedAt = now) else it }
            }
        }

    suspend fun updateTask(userId: String, taskId: String, title: String, note: String, dateKey: String, period: DayPeriod): Result<Unit> =
        safely {
            val cleanTitle = title.trim()
            val cleanNote = note.trim()
            require(taskId.isNotBlank()) { "Task ID must not be blank." }
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= MAX_TITLE_LENGTH) { "Task title must be between 1 and $MAX_TITLE_LENGTH characters." }
            require(cleanNote.length <= MAX_NOTE_LENGTH) { "Note cannot exceed $MAX_NOTE_LENGTH characters." }
            require(DATE_KEY_REGEX.matches(dateKey)) { "Invalid date key format." }
            changeTasks { tasks ->
                val now = Timestamp.now()
                tasks.map { if (it.id == taskId) it.copy(title = cleanTitle, note = cleanNote, dateKey = dateKey, period = period.name, updatedAt = now) else it }
            }
        }

    suspend fun carryTasksToDate(userId: String, taskIds: List<String>, targetDateKey: String): Result<Unit> =
        safely {
            require(DATE_KEY_REGEX.matches(targetDateKey)) { "Invalid target date key." }
            val ids = taskIds.toSet()
            changeTasks { tasks ->
                val now = Timestamp.now()
                tasks.map { if (it.id in ids) it.copy(dateKey = targetDateKey, updatedAt = now) else it }
            }
        }

    suspend fun deleteTask(userId: String, taskId: String): Result<Unit> = safely {
        require(taskId.isNotBlank()) { "Task ID must not be blank." }
        changeTasks { tasks -> tasks.filterNot { it.id == taskId } }
    }

    suspend fun clearCompletedTasks(userId: String, taskIds: List<String>): Result<Unit> = safely {
        val ids = taskIds.toSet()
        changeTasks { tasks -> tasks.filterNot { it.id in ids } }
    }

    private inline fun safely(block: () -> Unit): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (error: Exception) {
        Result.failure(error)
    }

    private fun changeTasks(transform: (List<TodoTask>) -> List<TodoTask>) {
        synchronized(lock) {
            val updated = transform(tasksState.value)
            persistTasks(updated)
            tasksState.value = updated
        }
    }

    private fun loadTasks(): List<TodoTask> = try {
        val array = JSONArray(preferences.getString(KEY_TASKS, "[]") ?: "[]")
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val createdMillis = item.optLong("createdAt", 0L)
                val updatedMillis = item.optLong("updatedAt", createdMillis)
                add(TodoTask(
                    id = item.optString("id"), userId = LOCAL_USER_ID,
                    title = item.optString("title"), note = item.optString("note"),
                    dateKey = item.optString("dateKey"),
                    period = item.optString("period", DayPeriod.ANYTIME.name),
                    completed = item.optBoolean("completed"), sortOrder = item.optLong("sortOrder"),
                    createdAt = Timestamp(createdMillis / 1000L, ((createdMillis % 1000L) * 1_000_000L).toInt()),
                    updatedAt = Timestamp(updatedMillis / 1000L, ((updatedMillis % 1000L) * 1_000_000L).toInt())
                ))
            }
        }
    } catch (_: Exception) {
        emptyList()
    }

    private fun persistTasks(tasks: List<TodoTask>) {
        val array = JSONArray()
        tasks.forEach { task ->
            array.put(JSONObject()
                .put("id", task.id).put("title", task.title).put("note", task.note)
                .put("dateKey", task.dateKey).put("period", task.period)
                .put("completed", task.completed).put("sortOrder", task.sortOrder)
                .put("createdAt", task.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                .put("updatedAt", task.updatedAt?.toDate()?.time ?: System.currentTimeMillis()))
        }
        check(preferences.edit().putString(KEY_TASKS, array.toString()).commit()) { "Could not save tasks on this device." }
    }

    companion object {
        const val LOCAL_USER_ID = "local"
        const val MAX_TITLE_LENGTH = 140
        const val MAX_NOTE_LENGTH = 300
        private const val KEY_TASKS = "tasks_json"
        private val DATE_KEY_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    }
}
