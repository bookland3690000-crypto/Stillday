package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CloudSyncStatus
import com.example.data.DateUtils
import com.example.data.DayPeriod
import com.example.data.DaySlot
import com.example.data.TaskRepository
import com.example.data.TasksSnapshot
import com.example.data.TodoTask
import com.example.data.friendlyFirestoreMessage
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface TasksStreamState {
    data object Loading : TasksStreamState
    data class Success(val snapshot: TasksSnapshot) : TasksStreamState
    data class Error(val message: String) : TasksStreamState
}

data class DayProgressSummary(
    val totalCount: Int,
    val completedCount: Int
) {
    val ratio: Float
        get() = if (totalCount == 0) 0f else completedCount.toFloat() / totalCount.toFloat()
}

data class TodoScreenUiState(
    val isLoading: Boolean = true,
    val streamError: String? = null,
    val syncStatus: CloudSyncStatus = CloudSyncStatus.SYNCED,
    val selectedDateKey: String = DateUtils.todayKey(),
    val todayKey: String = DateUtils.todayKey(),
    val weekOffset: Int = 0,
    val weekSlots: List<DaySlot> = DateUtils.weekSlotsCentered(0),
    val daySummaries: Map<String, DayProgressSummary> = emptyMap(),
    val periodFilter: DayPeriod? = null,
    val showCompleted: Boolean = true,
    val activeTasks: List<TodoTask> = emptyList(),
    val completedTasks: List<TodoTask> = emptyList(),
    val dayProgress: DayProgressSummary = DayProgressSummary(0, 0),
    val yesterdayUnfinishedTasks: List<TodoTask> = emptyList(),
    val feedbackMessage: String? = null,
    val isMutating: Boolean = false
)

private data class FilterState(
    val selectedDateKey: String = DateUtils.todayKey(),
    val weekOffset: Int = 0,
    val periodFilter: DayPeriod? = null,
    val showCompleted: Boolean = true,
    val feedbackMessage: String? = null,
    val isMutating: Boolean = false
)

class TodoViewModel(
    private val repository: TaskRepository,
    private val currentUserId: String
) : ViewModel() {

    private val filterState = MutableStateFlow(FilterState())

    private val streamState: StateFlow<TasksStreamState> = repository
        .observeTasks(currentUserId)
        .map<TasksSnapshot, TasksStreamState> { TasksStreamState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing daily tasks", rootError)
            emit(TasksStreamState.Error(friendlyFirestoreMessage(rootError)))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = TasksStreamState.Loading
        )

    val uiState: StateFlow<TodoScreenUiState> = combine(streamState, filterState) { stream, filter ->
        val today = DateUtils.todayKey()
        val yesterday = DateUtils.shiftDateKey(today, -1)
        val weekSlots = DateUtils.weekSlotsCentered(filter.weekOffset)

        when (stream) {
            is TasksStreamState.Loading -> TodoScreenUiState(
                isLoading = true,
                selectedDateKey = filter.selectedDateKey,
                todayKey = today,
                weekOffset = filter.weekOffset,
                weekSlots = weekSlots,
                periodFilter = filter.periodFilter,
                showCompleted = filter.showCompleted,
                feedbackMessage = filter.feedbackMessage,
                isMutating = filter.isMutating
            )

            is TasksStreamState.Error -> TodoScreenUiState(
                isLoading = false,
                streamError = stream.message,
                syncStatus = CloudSyncStatus.OFFLINE,
                selectedDateKey = filter.selectedDateKey,
                todayKey = today,
                weekOffset = filter.weekOffset,
                weekSlots = weekSlots,
                periodFilter = filter.periodFilter,
                showCompleted = filter.showCompleted,
                feedbackMessage = filter.feedbackMessage,
                isMutating = filter.isMutating
            )

            is TasksStreamState.Success -> {
                val allTasks = stream.snapshot.tasks
                val daySummaries = allTasks
                    .groupBy { it.dateKey }
                    .mapValues { (_, list) ->
                        DayProgressSummary(
                            totalCount = list.size,
                            completedCount = list.count { it.completed }
                        )
                    }

                val selectedDayAll = allTasks.filter { it.dateKey == filter.selectedDateKey }
                val dayProgress = DayProgressSummary(
                    totalCount = selectedDayAll.size,
                    completedCount = selectedDayAll.count { it.completed }
                )

                val periodFiltered = if (filter.periodFilter == null) {
                    selectedDayAll
                } else {
                    selectedDayAll.filter { it.dayPeriod == filter.periodFilter }
                }

                val sortedTasks = periodFiltered.sortedWith(
                    compareBy<TodoTask> { it.dayPeriod.sortRank }
                        .thenBy { it.sortOrder }
                        .thenBy { it.createdAt ?: Timestamp(0, 0) }
                )

                val yesterdayUnfinished = if (filter.selectedDateKey == today) {
                    allTasks.filter { it.dateKey == yesterday && !it.completed }
                } else {
                    emptyList()
                }

                TodoScreenUiState(
                    isLoading = false,
                    streamError = null,
                    syncStatus = stream.snapshot.syncStatus,
                    selectedDateKey = filter.selectedDateKey,
                    todayKey = today,
                    weekOffset = filter.weekOffset,
                    weekSlots = weekSlots,
                    daySummaries = daySummaries,
                    periodFilter = filter.periodFilter,
                    showCompleted = filter.showCompleted,
                    activeTasks = sortedTasks.filter { !it.completed },
                    completedTasks = sortedTasks.filter { it.completed },
                    dayProgress = dayProgress,
                    yesterdayUnfinishedTasks = yesterdayUnfinished,
                    feedbackMessage = filter.feedbackMessage,
                    isMutating = filter.isMutating
                )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = TodoScreenUiState()
    )

    fun selectDate(dateKey: String) {
        filterState.update { it.copy(selectedDateKey = dateKey) }
    }

    fun shiftWeek(deltaWeeks: Int) {
        filterState.update { state ->
            val newOffset = state.weekOffset + deltaWeeks
            val slots = DateUtils.weekSlotsCentered(newOffset)
            val newSelected = if (slots.any { it.dateKey == state.selectedDateKey }) {
                state.selectedDateKey
            } else {
                slots[3].dateKey
            }
            state.copy(weekOffset = newOffset, selectedDateKey = newSelected)
        }
    }

    fun jumpToToday() {
        filterState.update {
            it.copy(
                weekOffset = 0,
                selectedDateKey = DateUtils.todayKey()
            )
        }
    }

    fun selectPeriodFilter(period: DayPeriod?) {
        filterState.update { it.copy(periodFilter = period) }
    }

    fun toggleShowCompleted() {
        filterState.update { it.copy(showCompleted = !it.showCompleted) }
    }

    fun clearFeedbackMessage() {
        filterState.update { it.copy(feedbackMessage = null) }
    }

    fun addTask(title: String, note: String, dateKey: String, period: DayPeriod) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            filterState.update { it.copy(feedbackMessage = "Please enter a task title.") }
            return
        }
        val nextOrder = (uiState.value.activeTasks.size + uiState.value.completedTasks.size).toLong()
        viewModelScope.launch {
            filterState.update { it.copy(isMutating = true) }
            val result = repository.addTask(
                userId = currentUserId,
                title = cleanTitle,
                note = note.trim(),
                dateKey = dateKey,
                period = period,
                sortOrder = nextOrder
            )
            filterState.update { state ->
                state.copy(
                    isMutating = false,
                    selectedDateKey = if (result.isSuccess) dateKey else state.selectedDateKey,
                    feedbackMessage = result.exceptionOrNull()?.let(::friendlyFirestoreMessage)
                )
            }
        }
    }

    fun toggleTaskCompleted(task: TodoTask) {
        viewModelScope.launch {
            val result = repository.toggleTaskCompleted(
                userId = currentUserId,
                taskId = task.id,
                completed = !task.completed
            )
            result.exceptionOrNull()?.let { error ->
                filterState.update { it.copy(feedbackMessage = friendlyFirestoreMessage(error)) }
            }
        }
    }

    fun updateTask(task: TodoTask, title: String, note: String, dateKey: String, period: DayPeriod) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            filterState.update { it.copy(feedbackMessage = "Please enter a task title.") }
            return
        }
        viewModelScope.launch {
            filterState.update { it.copy(isMutating = true) }
            val result = repository.updateTask(
                userId = currentUserId,
                taskId = task.id,
                title = cleanTitle,
                note = note.trim(),
                dateKey = dateKey,
                period = period
            )
            filterState.update {
                it.copy(
                    isMutating = false,
                    feedbackMessage = result.exceptionOrNull()?.let(::friendlyFirestoreMessage)
                )
            }
        }
    }

    fun deleteTask(task: TodoTask) {
        viewModelScope.launch {
            filterState.update { it.copy(isMutating = true) }
            val result = repository.deleteTask(userId = currentUserId, taskId = task.id)
            filterState.update {
                it.copy(
                    isMutating = false,
                    feedbackMessage = if (result.isSuccess) {
                        "Removed \"${task.title}\""
                    } else {
                        result.exceptionOrNull()?.let(::friendlyFirestoreMessage)
                    }
                )
            }
        }
    }

    fun bringYesterdayUnfinishedToToday() {
        val unfinishedIds = uiState.value.yesterdayUnfinishedTasks.map { it.id }
        if (unfinishedIds.isEmpty()) return
        val today = DateUtils.todayKey()
        viewModelScope.launch {
            filterState.update { it.copy(isMutating = true) }
            val result = repository.carryTasksToDate(
                userId = currentUserId,
                taskIds = unfinishedIds,
                targetDateKey = today
            )
            filterState.update {
                it.copy(
                    isMutating = false,
                    feedbackMessage = if (result.isSuccess) {
                        val count = unfinishedIds.size
                        "Brought $count ${if (count == 1) "task" else "tasks"} into today"
                    } else {
                        result.exceptionOrNull()?.let(::friendlyFirestoreMessage)
                    }
                )
            }
        }
    }

    fun clearCompletedForSelectedDay() {
        val completedIds = uiState.value.completedTasks.map { it.id }
        if (completedIds.isEmpty()) return
        viewModelScope.launch {
            filterState.update { it.copy(isMutating = true) }
            val result = repository.clearCompletedTasks(
                userId = currentUserId,
                taskIds = completedIds
            )
            filterState.update {
                it.copy(
                    isMutating = false,
                    feedbackMessage = if (result.isSuccess) {
                        "Cleared completed tasks"
                    } else {
                        result.exceptionOrNull()?.let(::friendlyFirestoreMessage)
                    }
                )
            }
        }
    }

    private companion object {
        const val TAG = "TodoViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
