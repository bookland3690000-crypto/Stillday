package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class TaskRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeTasks(userId: String): Flow<TasksSnapshot> = flow {
        val uid = requireUserId()
        check(uid == userId && userId.isNotBlank()) { "Signed-in user mismatch for tasks stream." }
        val path = "users/$uid/tasks"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("tasks")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    val tasks = snapshot.toObjects(
                        TodoTask::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    val syncStatus = when {
                        snapshot.metadata.hasPendingWrites() -> CloudSyncStatus.SYNCING
                        snapshot.metadata.isFromCache() -> CloudSyncStatus.OFFLINE
                        else -> CloudSyncStatus.SYNCED
                    }
                    TasksSnapshot(tasks = tasks, syncStatus = syncStatus)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addTask(
        userId: String,
        title: String,
        note: String,
        dateKey: String,
        period: DayPeriod,
        sortOrder: Long
    ): Result<Unit> {
        var docPath = "users/$userId/tasks"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }

            val cleanTitle = title.trim()
            val cleanNote = note.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= MAX_TITLE_LENGTH) {
                "Task title must be between 1 and $MAX_TITLE_LENGTH characters."
            }
            require(cleanNote.length <= MAX_NOTE_LENGTH) {
                "Note cannot exceed $MAX_NOTE_LENGTH characters."
            }
            require(DATE_KEY_REGEX.matches(dateKey)) {
                "Invalid date key format."
            }
            require(sortOrder >= 0L) {
                "Sort order must be non-negative."
            }

            val docRef = db.collection("users").document(uid).collection("tasks").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "note" to cleanNote,
                "dateKey" to dateKey,
                "period" to period.name,
                "completed" to false,
                "sortOrder" to sortOrder,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleTaskCompleted(
        userId: String,
        taskId: String,
        completed: Boolean
    ): Result<Unit> {
        var docPath = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(taskId.isNotBlank()) { "Task ID must not be blank." }

            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateTask(
        userId: String,
        taskId: String,
        title: String,
        note: String,
        dateKey: String,
        period: DayPeriod
    ): Result<Unit> {
        var docPath = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(taskId.isNotBlank()) { "Task ID must not be blank." }

            val cleanTitle = title.trim()
            val cleanNote = note.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= MAX_TITLE_LENGTH) {
                "Task title must be between 1 and $MAX_TITLE_LENGTH characters."
            }
            require(cleanNote.length <= MAX_NOTE_LENGTH) {
                "Note cannot exceed $MAX_NOTE_LENGTH characters."
            }
            require(DATE_KEY_REGEX.matches(dateKey)) {
                "Invalid date key format."
            }

            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "title" to cleanTitle,
                    "note" to cleanNote,
                    "dateKey" to dateKey,
                    "period" to period.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun carryTasksToDate(
        userId: String,
        taskIds: List<String>,
        targetDateKey: String
    ): Result<Unit> {
        if (taskIds.isEmpty()) return Result.success(Unit)
        val batchPath = "users/$userId/tasks"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(DATE_KEY_REGEX.matches(targetDateKey)) { "Invalid target date key." }

            val tasksCol = db.collection("users").document(uid).collection("tasks")
            val batch = db.batch()
            taskIds.filter { it.isNotBlank() }.forEach { taskId ->
                batch.update(
                    tasksCol.document(taskId),
                    mapOf(
                        "dateKey" to targetDateKey,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, batchPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(userId: String, taskId: String): Result<Unit> {
        var docPath = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
            require(taskId.isNotBlank()) { "Task ID must not be blank." }

            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearCompletedTasks(userId: String, taskIds: List<String>): Result<Unit> {
        if (taskIds.isEmpty()) return Result.success(Unit)
        val batchPath = "users/$userId/tasks"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }

            val tasksCol = db.collection("users").document(uid).collection("tasks")
            val batch = db.batch()
            taskIds.filter { it.isNotBlank() }.forEach { taskId ->
                batch.delete(tasksCol.document(taskId))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, batchPath)
            Result.failure(e)
        }
    }

    companion object {
        const val MAX_TITLE_LENGTH = 140
        const val MAX_NOTE_LENGTH = 300
        private val DATE_KEY_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    }
}
