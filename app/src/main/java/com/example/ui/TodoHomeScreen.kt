package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.DateUtils
import com.example.data.DayPeriod
import com.example.data.TodoTask
import com.example.ui.components.AccountSyncSheet
import com.example.ui.components.CalmProgressRing
import com.example.ui.components.PeriodFilterRow
import com.example.ui.components.SyncStatusBadge
import com.example.ui.components.TaskCard
import com.example.ui.components.TaskEditorSheet
import com.example.ui.components.WeekDayStrip
import com.google.firebase.auth.FirebaseUser

@Composable
fun TodoHomeScreen(
    viewModel: TodoViewModel,
    currentUser: FirebaseUser,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showEditorForNew by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<TodoTask?>(null) }
    var showAccountSheet by remember { mutableStateOf(false) }

    LaunchedEffect(state.feedbackMessage) {
        val message = state.feedbackMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearFeedbackMessage()
        }
    }

    val userInitial = remember(currentUser) {
        currentUser.displayName?.firstOrNull()?.toString()
            ?: currentUser.email?.firstOrNull()?.toString()
            ?: "S"
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showEditorForNew = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = MaterialTheme.shapes.large,
                elevation = FloatingActionButtonDefaults.elevation(
                    defaultElevation = 2.dp,
                    pressedElevation = 4.dp
                ),
                modifier = Modifier.testTag("add_task_fab")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.add_task_cd)
                )
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isWide = maxWidth >= 720.dp

            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(28.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .width(340.dp)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    ) {
                        HeaderBar(
                            state = state,
                            userInitial = userInitial,
                            onAccountClick = { showAccountSheet = true }
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        DayOverviewCard(state = state)
                        Spacer(modifier = Modifier.height(14.dp))
                        WeekDayStrip(
                            slots = state.weekSlots,
                            selectedDateKey = state.selectedDateKey,
                            daySummaries = state.daySummaries,
                            showTodayAction = state.selectedDateKey != state.todayKey || state.weekOffset != 0,
                            onSelectDate = viewModel::selectDate,
                            onPrevWeek = { viewModel.shiftWeek(-1) },
                            onNextWeek = { viewModel.shiftWeek(1) },
                            onJumpToday = viewModel::jumpToToday
                        )
                        YesterdayCarryOverBanner(
                            unfinishedCount = state.yesterdayUnfinishedTasks.size,
                            onCarryOver = viewModel::bringYesterdayUnfinishedToToday,
                            modifier = Modifier.padding(top = 16.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 640.dp)
                                .fillMaxSize()
                        ) {
                            PeriodFilterRow(
                                selectedPeriod = state.periodFilter,
                                onSelectPeriod = viewModel::selectPeriodFilter
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            TaskListBody(
                                state = state,
                                onToggleComplete = viewModel::toggleTaskCompleted,
                                onEditTask = { editingTask = it },
                                onToggleShowCompleted = viewModel::toggleShowCompleted,
                                onClearCompleted = viewModel::clearCompletedForSelectedDay,
                                onClearFilter = { viewModel.selectPeriodFilter(null) },
                                onAddFirstTask = { showEditorForNew = true },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 12.dp,
                        bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "header") {
                        HeaderBar(
                            state = state,
                            userInitial = userInitial,
                            onAccountClick = { showAccountSheet = true }
                        )
                    }

                    item(key = "week_strip") {
                        WeekDayStrip(
                            slots = state.weekSlots,
                            selectedDateKey = state.selectedDateKey,
                            daySummaries = state.daySummaries,
                            showTodayAction = state.selectedDateKey != state.todayKey || state.weekOffset != 0,
                            onSelectDate = viewModel::selectDate,
                            onPrevWeek = { viewModel.shiftWeek(-1) },
                            onNextWeek = { viewModel.shiftWeek(1) },
                            onJumpToday = viewModel::jumpToToday
                        )
                    }

                    item(key = "overview_card") {
                        DayOverviewCard(state = state)
                    }

                    if (state.yesterdayUnfinishedTasks.isNotEmpty()) {
                        item(key = "yesterday_banner") {
                            YesterdayCarryOverBanner(
                                unfinishedCount = state.yesterdayUnfinishedTasks.size,
                                onCarryOver = viewModel::bringYesterdayUnfinishedToToday
                            )
                        }
                    }

                    item(key = "period_filters") {
                        PeriodFilterRow(
                            selectedPeriod = state.periodFilter,
                            onSelectPeriod = viewModel::selectPeriodFilter
                        )
                    }

                    if (state.isLoading) {
                        item(key = "loading") {
                            LoadingStateCard()
                        }
                    } else if (state.streamError != null) {
                        item(key = "error") {
                            ErrorStateCard(message = state.streamError.orEmpty())
                        }
                    } else if (state.activeTasks.isEmpty() && state.completedTasks.isEmpty()) {
                        item(key = "empty") {
                            EmptyDayCard(
                                hasFilter = state.periodFilter != null,
                                onClearFilter = { viewModel.selectPeriodFilter(null) },
                                onAddFirstTask = { showEditorForNew = true }
                            )
                        }
                    } else {
                        if (state.activeTasks.isEmpty() && state.completedTasks.isNotEmpty()) {
                            item(key = "all_done") {
                                AllDoneBanner()
                            }
                        }

                        items(
                            items = state.activeTasks,
                            key = { "active_${it.id}" }
                        ) { task ->
                            TaskCard(
                                task = task,
                                onToggleComplete = { viewModel.toggleTaskCompleted(task) },
                                onEditClick = { editingTask = task }
                            )
                        }

                        if (state.completedTasks.isNotEmpty()) {
                            item(key = "completed_header") {
                                CompletedSectionHeader(
                                    count = state.completedTasks.size,
                                    expanded = state.showCompleted,
                                    onToggleExpanded = viewModel::toggleShowCompleted,
                                    onClearCompleted = viewModel::clearCompletedForSelectedDay
                                )
                            }

                            if (state.showCompleted) {
                                items(
                                    items = state.completedTasks,
                                    key = { "done_${it.id}" }
                                ) { task ->
                                    TaskCard(
                                        task = task,
                                        onToggleComplete = { viewModel.toggleTaskCompleted(task) },
                                        onEditClick = { editingTask = task }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditorForNew) {
        TaskEditorSheet(
            existingTask = null,
            initialDateKey = state.selectedDateKey,
            initialPeriod = state.periodFilter ?: DayPeriod.ANYTIME,
            onDismiss = { showEditorForNew = false },
            onSave = { title, note, dateKey, period ->
                showEditorForNew = false
                viewModel.addTask(title = title, note = note, dateKey = dateKey, period = period)
            }
        )
    }

    editingTask?.let { task ->
        TaskEditorSheet(
            existingTask = task,
            initialDateKey = task.dateKey,
            initialPeriod = task.dayPeriod,
            onDismiss = { editingTask = null },
            onSave = { title, note, dateKey, period ->
                editingTask = null
                viewModel.updateTask(
                    task = task,
                    title = title,
                    note = note,
                    dateKey = dateKey,
                    period = period
                )
            },
            onDelete = {
                editingTask = null
                viewModel.deleteTask(task)
            }
        )
    }

    if (showAccountSheet) {
        AccountSyncSheet(
            user = currentUser,
            syncStatus = state.syncStatus,
            onDismiss = { showAccountSheet = false }
        )
    }
}

@Composable
private fun HeaderBar(
    state: TodoScreenUiState,
    userInitial: String,
    onAccountClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = DateUtils.greetingForCurrentHour(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = DateUtils.formatDayHeader(state.selectedDateKey),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        SyncStatusBadge(
            syncStatus = state.syncStatus,
            userInitial = userInitial,
            onClick = onAccountClick
        )
    }
}

@Composable
private fun DayOverviewCard(state: TodoScreenUiState) {
    val progress = state.dayProgress
    val subtitle = when {
        progress.totalCount == 0 -> "Nothing scheduled yet"
        progress.completedCount == progress.totalCount -> "All daily intentions settled"
        else -> {
            val remaining = progress.totalCount - progress.completedCount
            "$remaining gentle ${if (remaining == 1) "task" else "tasks"} remaining"
        }
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalmProgressRing(progress = progress)
            Spacer(modifier = Modifier.width(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (progress.totalCount == 0) "Open space" else "Daily rhythm",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun YesterdayCarryOverBanner(
    unfinishedCount: Int,
    onCarryOver: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = unfinishedCount > 0,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WbTwilight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "$unfinishedCount unfinished from yesterday",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
                TextButton(
                    onClick = onCarryOver,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("carry_yesterday_button")
                ) {
                    Text(
                        text = "Bring to today",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        }
    }
}

@Composable
private fun TaskListBody(
    state: TodoScreenUiState,
    onToggleComplete: (TodoTask) -> Unit,
    onEditTask: (TodoTask) -> Unit,
    onToggleShowCompleted: () -> Unit,
    onClearCompleted: () -> Unit,
    onClearFilter: () -> Unit,
    onAddFirstTask: () -> Unit,
    modifier: Modifier = Modifier
) {
    when {
        state.isLoading -> LoadingStateCard(modifier = modifier)
        state.streamError != null -> ErrorStateCard(message = state.streamError, modifier = modifier)
        state.activeTasks.isEmpty() && state.completedTasks.isEmpty() -> {
            EmptyDayCard(
                hasFilter = state.periodFilter != null,
                onClearFilter = onClearFilter,
                onAddFirstTask = onAddFirstTask,
                modifier = modifier
            )
        }
        else -> {
            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (state.activeTasks.isEmpty() && state.completedTasks.isNotEmpty()) {
                    item(key = "all_done") { AllDoneBanner() }
                }
                items(
                    items = state.activeTasks,
                    key = { "active_${it.id}" }
                ) { task ->
                    TaskCard(
                        task = task,
                        onToggleComplete = { onToggleComplete(task) },
                        onEditClick = { onEditTask(task) }
                    )
                }
                if (state.completedTasks.isNotEmpty()) {
                    item(key = "completed_header") {
                        CompletedSectionHeader(
                            count = state.completedTasks.size,
                            expanded = state.showCompleted,
                            onToggleExpanded = onToggleShowCompleted,
                            onClearCompleted = onClearCompleted
                        )
                    }
                    if (state.showCompleted) {
                        items(
                            items = state.completedTasks,
                            key = { "done_${it.id}" }
                        ) { task ->
                            TaskCard(
                                task = task,
                                onToggleComplete = { onToggleComplete(task) },
                                onEditClick = { onEditTask(task) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompletedSectionHeader(
    count: Int,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onClearCompleted: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        TextButton(
            onClick = onToggleExpanded,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("toggle_completed_button")
        ) {
            Text(
                text = "Completed ($count)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse completed" else "Expand completed",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        TextButton(
            onClick = onClearCompleted,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("clear_completed_button")
        ) {
            Text(
                text = "Clear",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
private fun AllDoneBanner() {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Spa,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = stringResource(R.string.all_done_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = stringResource(R.string.all_done_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun EmptyDayCard(
    hasFilter: Boolean,
    onClearFilter: () -> Unit,
    onAddFirstTask: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_calm_morning_1797012711244),
                contentDescription = stringResource(R.string.calm_illustration_cd),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .widthIn(max = 260.dp)
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(MaterialTheme.shapes.medium)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = if (hasFilter) "Nothing in this window" else stringResource(R.string.empty_day_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (hasFilter) {
                    "Switch back to All or add a gentle intention for this time of day."
                } else {
                    stringResource(R.string.empty_day_subtitle)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            if (hasFilter) {
                TextButton(
                    onClick = onClearFilter,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Show all tasks")
                }
            } else {
                Button(
                    onClick = onAddFirstTask,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .height(48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("empty_add_task_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add intention")
                }
            }
        }
    }
}

@Composable
private fun LoadingStateCard(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 2.5.dp
        )
    }
}

@Composable
private fun ErrorStateCard(message: String, modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(18.dp)
        )
    }
}
