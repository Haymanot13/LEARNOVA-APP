package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.focus.FocusTimerEngine
import com.example.focus.intelligence.PostFocusAction
import com.example.model.FocusDailySummary
import com.example.model.FocusPhase
import com.example.model.FocusSettings
import com.example.model.StudySession
import com.example.model.StudySessionStatus
import com.example.model.TimerStatus
import com.example.model.Workspace
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.LearnovaButton
import com.example.ui.components.LearnovaCard
import com.example.ui.components.LearnovaStatusChip
import com.example.ui.theme.LearnovaTheme
import com.example.ui.viewmodel.FocusUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface PendingDiscardAction {
    data class SwitchPhase(val target: FocusPhase) : PendingDiscardAction
    data object Reset : PendingDiscardAction
    data object Skip : PendingDiscardAction
}

@Composable
fun FocusModeScreen(
    uiState: FocusUiState,
    workspaces: List<Workspace>,
    onBack: () -> Unit,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onSkip: () -> Unit,
    onSelectPhase: (FocusPhase) -> Unit,
    onSelectWorkspace: (String) -> Unit,
    onUpdateTopicName: (String) -> Unit,
    onFinishAndSave: (String) -> Unit,
    onUpdateSettings: (FocusSettings) -> Unit,
    onDeleteSession: (String) -> Unit,
    onClearStatusMessage: () -> Unit = {},
    onRecommendationAction: (PostFocusAction) -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {}
) {
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showFinishDialog by remember { mutableStateOf(false) }
    var sessionNotes by remember { mutableStateOf("") }
    var sessionToDelete by remember { mutableStateOf<StudySession?>(null) }
    var pendingDiscardAction by remember { mutableStateOf<PendingDiscardAction?>(null) }
    var showCourseDropdown by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val needsDiscardConfirmation = uiState.phase == FocusPhase.FOCUS && uiState.isTimerActive

    LaunchedEffect(uiState.statusMessage) {
        if (!uiState.statusMessage.isNullOrBlank()) {
            statusBanner = uiState.statusMessage
            onClearStatusMessage()
        }
    }

    val ringColor = when (uiState.phase) {
        FocusPhase.FOCUS -> MaterialTheme.colorScheme.primary
        FocusPhase.SHORT_BREAK -> MaterialTheme.colorScheme.tertiary
        FocusPhase.LONG_BREAK -> MaterialTheme.colorScheme.secondary
    }
    val animatedProgress by animateFloatAsState(
        targetValue = uiState.progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220),
        label = "focus_ring_progress"
    )
    val workspaceMap = remember(workspaces) { workspaces.associateBy { it.id } }
    val selectedWorkspace = workspaceMap[uiState.selectedWorkspaceId]

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "FOCUS MODE",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "Pomodoro Timer",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                IconButton(onClick = { showSettingsDialog = true }) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Timer Settings",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                statusBanner?.let { banner ->
                    LearnovaCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                        borderColor = MaterialTheme.colorScheme.primary,
                        onClick = { statusBanner = null }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = banner,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Phase selector tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FocusPhase.entries.forEach { phase ->
                        val isSelected = phase == uiState.phase
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainer
                                )
                                .clickable {
                                    if (phase != uiState.phase) {
                                        if (needsDiscardConfirmation) {
                                            pendingDiscardAction = PendingDiscardAction.SwitchPhase(phase)
                                        } else {
                                            onSelectPhase(phase)
                                        }
                                    }
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = phase.shortLabel,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Main timer card
                LearnovaCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val cycleTarget = uiState.settings.sessionsBeforeLongBreak.coerceIn(1, 12)
                        val (filledDots, displayRound) = when {
                            uiState.phase == FocusPhase.FOCUS && uiState.status == TimerStatus.PHASE_COMPLETE && uiState.completedFocusCycles > 0 -> {
                                val doneInCycle = ((uiState.completedFocusCycles - 1) % cycleTarget) + 1
                                doneInCycle to doneInCycle
                            }
                            uiState.phase == FocusPhase.SHORT_BREAK || uiState.phase == FocusPhase.LONG_BREAK -> {
                                val doneInCycle = if (uiState.completedFocusCycles > 0 && uiState.completedFocusCycles % cycleTarget == 0) {
                                    cycleTarget
                                } else {
                                    uiState.completedFocusCycles % cycleTarget
                                }
                                doneInCycle to doneInCycle.coerceAtLeast(1)
                            }
                            else -> {
                                val doneInCycle = uiState.completedFocusCycles % cycleTarget
                                doneInCycle to (doneInCycle + 1)
                            }
                        }

                        // Cycle dots
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            repeat(cycleTarget) { index ->
                                val filled = index < filledDots
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (filled) ringColor
                                            else MaterialTheme.colorScheme.outlineVariant
                                        )
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Round $displayRound/$cycleTarget",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        // Countdown ring
                        val trackColor = MaterialTheme.colorScheme.surfaceContainer
                        Box(
                            modifier = Modifier.size(216.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val strokeWidth = 14.dp.toPx()
                                val diameter = size.minDimension - strokeWidth
                                val topLeft = Offset(
                                    (size.width - diameter) / 2f,
                                    (size.height - diameter) / 2f
                                )
                                drawArc(
                                    color = trackColor,
                                    startAngle = -90f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = Size(diameter, diameter),
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                )
                                if (animatedProgress > 0f) {
                                    drawArc(
                                        color = ringColor,
                                        startAngle = -90f,
                                        sweepAngle = 360f * animatedProgress,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = Size(diameter, diameter),
                                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = uiState.formattedRemaining,
                                    style = TextStyle(
                                        fontSize = 46.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = when (uiState.status) {
                                        TimerStatus.IDLE -> "Ready for ${uiState.phase.label.lowercase(Locale.US)}"
                                        TimerStatus.RUNNING -> if (uiState.phase == FocusPhase.FOCUS) "Stay focused" else "Take a breather"
                                        TimerStatus.PAUSED -> "Paused"
                                        TimerStatus.PHASE_COMPLETE -> "${uiState.phase.shortLabel} complete!"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        // Primary controls
                        val primaryLabel = when (uiState.status) {
                            TimerStatus.IDLE -> "Start ${uiState.phase.shortLabel}"
                            TimerStatus.RUNNING -> "Pause"
                            TimerStatus.PAUSED -> "Resume"
                            TimerStatus.PHASE_COMPLETE -> {
                                val next = FocusTimerEngine().nextPhaseAfter(
                                    completedPhase = uiState.phase,
                                    completedFocusCycles = uiState.completedFocusCycles,
                                    sessionsBeforeLongBreak = uiState.settings.sessionsBeforeLongBreak
                                )
                                "Start ${next.shortLabel}"
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (needsDiscardConfirmation) {
                                        pendingDiscardAction = PendingDiscardAction.Reset
                                    } else {
                                        onReset()
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Reset Timer",
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            LearnovaButton(
                                text = primaryLabel,
                                onClick = {
                                    if (uiState.status == TimerStatus.RUNNING) onPause() else onStartOrResume()
                                },
                                icon = if (uiState.status == TimerStatus.RUNNING) Icons.Default.Pause else Icons.Default.PlayArrow,
                                modifier = Modifier.weight(1f)
                            )

                            OutlinedButton(
                                onClick = {
                                    if (needsDiscardConfirmation) {
                                        pendingDiscardAction = PendingDiscardAction.Skip
                                    } else {
                                        onSkip()
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
                                    contentDescription = "Skip Phase",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Explicit Finish & Save action for active/paused focus sessions
                        if (uiState.phase == FocusPhase.FOCUS && uiState.isTimerActive) {
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = {
                                    sessionNotes = ""
                                    showFinishDialog = true
                                },
                                enabled = uiState.canSaveCancelledSession,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Save,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (uiState.canSaveCancelledSession) {
                                        "Finish & Save (${formatDurationCompact(uiState.elapsedActiveSeconds)})"
                                    } else {
                                        "Finish & Save available at 1:00"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                uiState.recommendation?.let { recommendation ->
                    Spacer(modifier = Modifier.height(16.dp))
                    LearnovaCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Text(
                                text = "FOCUSFLOW RECOMMENDATION",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${recommendation.recommendedDurationMinutes} min on ${recommendation.recommendedTopicName}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = recommendation.explanation,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            recommendation.suggestedPostFocusAction?.let { action ->
                                Spacer(modifier = Modifier.height(10.dp))
                                LearnovaButton(
                                    text = action.title,
                                    onClick = { onRecommendationAction(action) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Course & Topic Selection
                LearnovaCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "LINK TO COURSE & TOPIC",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 0.5.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { showCourseDropdown = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = selectedWorkspace?.let { "${it.courseCode} — ${it.title}" }
                                            ?: "General Study (No course linked)",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Choose course"
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showCourseDropdown,
                                onDismissRequest = { showCourseDropdown = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("General Study (No course linked)") },
                                    onClick = {
                                        onSelectWorkspace("")
                                        showCourseDropdown = false
                                    }
                                )
                                workspaces.forEach { ws ->
                                    DropdownMenuItem(
                                        text = { Text("${ws.courseCode} — ${ws.title}") },
                                        onClick = {
                                            onSelectWorkspace(ws.id)
                                            showCourseDropdown = false
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = uiState.topicName,
                            onValueChange = onUpdateTopicName,
                            label = { Text("Topic (optional)") },
                            placeholder = { Text("e.g. AVL Trees, Chapter 4 Review") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (uiState.notificationsEnabled) {
                                    "Notifications enabled"
                                } else {
                                    "Notifications disabled"
                                },
                                fontSize = 11.sp,
                                color = if (uiState.notificationsEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                            if (!uiState.notificationsEnabled) {
                                TextButton(onClick = onRequestNotificationPermission) {
                                    Text("Enable")
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Today's Progress & Streak
                LearnovaCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "TODAY'S PROGRESS",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                text = "${uiState.dailySummary.focusedMinutesToday} / ${uiState.dailySummary.dailyGoalMinutes} min",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        LinearProgressIndicator(
                            progress = { uiState.dailySummary.goalProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainer
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FocusMetricTile(
                                label = "Studied",
                                value = formatDurationCompact(uiState.dailySummary.focusedSecondsToday),
                                icon = Icons.Default.Timer,
                                modifier = Modifier.weight(1f)
                            )
                            FocusMetricTile(
                                label = "Streak",
                                value = "${uiState.dailySummary.currentStreakDays}d",
                                icon = Icons.Default.LocalFireDepartment,
                                modifier = Modifier.weight(1f)
                            )
                            FocusMetricTile(
                                label = "Completed",
                                value = "${uiState.dailySummary.completedSessionsToday}",
                                icon = Icons.Default.CheckCircle,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FocusMetricTile(
                                label = "7-day focus",
                                value = formatDurationCompact(uiState.weeklyFocusedSeconds),
                                icon = Icons.Default.Timer,
                                modifier = Modifier.weight(1f)
                            )
                            FocusMetricTile(
                                label = "Avg. session",
                                value = formatDurationCompact(uiState.averageFocusDurationSeconds),
                                icon = Icons.Default.CheckCircle,
                                modifier = Modifier.weight(1f)
                            )
                            FocusMetricTile(
                                label = "Completion",
                                value = "${(uiState.focusCompletionRate * 100).toInt()}%",
                                icon = Icons.Default.LocalFireDepartment,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Recent Sessions History
                Text(
                    text = "RECENT SESSIONS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.5.sp
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (uiState.recentSessions.isEmpty()) {
                    LearnovaCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "No focus sessions logged yet",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Complete a Pomodoro session to start tracking your study streak.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    uiState.recentSessions.take(15).forEach { session ->
                        val wsLabel = when {
                            session.workspaceId.isBlank() -> "General Study"
                            workspaceMap.containsKey(session.workspaceId) -> {
                                val ws = workspaceMap.getValue(session.workspaceId)
                                "${ws.courseCode} • ${ws.title}"
                            }
                            else -> "Archived Course"
                        }
                        val isCompleted = session.status == StudySessionStatus.COMPLETED
                        val timeText = remember(session.endedAtMillis) {
                            SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(session.endedAtMillis))
                        }

                        LearnovaCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = session.topicName.ifBlank { wsLabel },
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        LearnovaStatusChip(
                                            text = if (isCompleted) "Completed" else "Saved",
                                            backgroundColor = if (isCompleted) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.tertiaryContainer
                                            },
                                            textColor = if (isCompleted) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "$wsLabel • ${formatDurationCompact(session.actualDurationSeconds)} • $timeText",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (session.notes.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = session.notes,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(onClick = { sessionToDelete = session }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete session",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showFinishDialog) {
        AlertDialog(
            onDismissRequest = { showFinishDialog = false },
            title = { Text("Finish & Save Session?") },
            text = {
                Column {
                    Text(
                        text = "You studied for ${formatDurationCompact(uiState.elapsedActiveSeconds)}. Save this session to your local study history?",
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = sessionNotes,
                        onValueChange = { sessionNotes = it },
                        label = { Text("Reflection note (optional)") },
                        placeholder = { Text("What did you cover?") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showFinishDialog = false
                        onFinishAndSave(sessionNotes)
                    }
                ) {
                    Text("Save Session", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFinishDialog = false }) {
                    Text("Keep Focusing")
                }
            }
        )
    }

    if (showSettingsDialog) {
        FocusSettingsDialog(
            initialSettings = uiState.settings,
            onDismiss = { showSettingsDialog = false },
            onSave = { updated ->
                showSettingsDialog = false
                onUpdateSettings(updated)
            }
        )
    }

    sessionToDelete?.let { pending ->
        ConfirmationDialog(
            title = "Delete Study Session?",
            text = "Remove this ${formatDurationCompact(pending.actualDurationSeconds)} session from your local history?",
            confirmText = "Delete",
            onConfirm = {
                onDeleteSession(pending.id)
                sessionToDelete = null
            },
            onDismiss = { sessionToDelete = null }
        )
    }

    pendingDiscardAction?.let { action ->
        val actionTitle = when (action) {
            is PendingDiscardAction.SwitchPhase -> "Switch to ${action.target.shortLabel}?"
            PendingDiscardAction.Reset -> "Reset Active Focus Session?"
            PendingDiscardAction.Skip -> "Skip Active Focus Session?"
        }
        val confirmLabel = when (action) {
            is PendingDiscardAction.SwitchPhase -> "Switch Phase"
            PendingDiscardAction.Reset -> "Reset"
            PendingDiscardAction.Skip -> "Skip"
        }
        val elapsedText = formatDurationCompact(uiState.elapsedActiveSeconds)
        AlertDialog(
            onDismissRequest = { pendingDiscardAction = null },
            title = { Text(actionTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        text = "Your current focus session has $elapsedText elapsed. Continuing will discard this progress.",
                        fontSize = 13.sp
                    )
                    if (uiState.canSaveCancelledSession) {
                        Spacer(modifier = Modifier.height(10.dp))
                        TextButton(
                            onClick = {
                                pendingDiscardAction = null
                                sessionNotes = ""
                                showFinishDialog = true
                            }
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Finish & Save Instead ($elapsedText)")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDiscardAction = null
                        when (action) {
                            is PendingDiscardAction.SwitchPhase -> onSelectPhase(action.target)
                            PendingDiscardAction.Reset -> onReset()
                            PendingDiscardAction.Skip -> onSkip()
                        }
                    }
                ) {
                    Text(confirmLabel, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDiscardAction = null }) {
                    Text("Keep Focusing")
                }
            }
        )
    }
}

@Composable
private fun FocusMetricTile(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FocusSettingsDialog(
    initialSettings: FocusSettings,
    onDismiss: () -> Unit,
    onSave: (FocusSettings) -> Unit
) {
    var focusMinutes by remember(initialSettings) { mutableIntStateOf(initialSettings.focusDurationMinutes) }
    var shortBreakMinutes by remember(initialSettings) { mutableIntStateOf(initialSettings.shortBreakMinutes) }
    var longBreakMinutes by remember(initialSettings) { mutableIntStateOf(initialSettings.longBreakMinutes) }
    var sessionsPerRound by remember(initialSettings) { mutableIntStateOf(initialSettings.sessionsBeforeLongBreak) }
    var dailyGoalMinutes by remember(initialSettings) { mutableIntStateOf(initialSettings.dailyGoalMinutes) }
    var autoStartBreaks by remember(initialSettings) { mutableStateOf(initialSettings.autoStartBreaks) }
    var autoStartFocus by remember(initialSettings) { mutableStateOf(initialSettings.autoStartFocus) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Focus Timer Settings") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15, 25, 45, 50).forEach { preset ->
                        val selected = focusMinutes == preset
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainer
                                )
                                .clickable { focusMinutes = preset }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${preset}m",
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                StepperSettingRow(
                    "Focus duration",
                    "$focusMinutes min",
                    { focusMinutes = stepAligned(focusMinutes, step = 5, min = 1, max = 180, increase = false) },
                    { focusMinutes = stepAligned(focusMinutes, step = 5, min = 1, max = 180, increase = true) }
                )
                StepperSettingRow(
                    "Short break",
                    "$shortBreakMinutes min",
                    { shortBreakMinutes = stepAligned(shortBreakMinutes, step = 1, min = 1, max = 60, increase = false) },
                    { shortBreakMinutes = stepAligned(shortBreakMinutes, step = 1, min = 1, max = 60, increase = true) }
                )
                StepperSettingRow(
                    "Long break",
                    "$longBreakMinutes min",
                    { longBreakMinutes = stepAligned(longBreakMinutes, step = 5, min = 5, max = 90, increase = false) },
                    { longBreakMinutes = stepAligned(longBreakMinutes, step = 5, min = 5, max = 90, increase = true) }
                )
                StepperSettingRow(
                    "Focuses before long break",
                    "$sessionsPerRound",
                    { sessionsPerRound = stepAligned(sessionsPerRound, step = 1, min = 1, max = 12, increase = false) },
                    { sessionsPerRound = stepAligned(sessionsPerRound, step = 1, min = 1, max = 12, increase = true) }
                )
                StepperSettingRow(
                    "Daily goal",
                    "$dailyGoalMinutes min",
                    { dailyGoalMinutes = stepAligned(dailyGoalMinutes, step = 15, min = 15, max = 480, increase = false) },
                    { dailyGoalMinutes = stepAligned(dailyGoalMinutes, step = 15, min = 15, max = 480, increase = true) }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-start breaks", fontSize = 13.sp)
                    Switch(checked = autoStartBreaks, onCheckedChange = { autoStartBreaks = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-start focus", fontSize = 13.sp)
                    Switch(checked = autoStartFocus, onCheckedChange = { autoStartFocus = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        FocusSettings(
                            focusDurationMinutes = focusMinutes,
                            shortBreakMinutes = shortBreakMinutes,
                            longBreakMinutes = longBreakMinutes,
                            sessionsBeforeLongBreak = sessionsPerRound,
                            dailyGoalMinutes = dailyGoalMinutes,
                            autoStartBreaks = autoStartBreaks,
                            autoStartFocus = autoStartFocus
                        )
                    )
                }
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun StepperSettingRow(
    label: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDecrement, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease $label", modifier = Modifier.size(16.dp))
            }
            Text(
                text = valueText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            IconButton(onClick = onIncrement, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.Add, contentDescription = "Increase $label", modifier = Modifier.size(16.dp))
            }
        }
    }
}

internal fun stepAligned(current: Int, step: Int, min: Int, max: Int, increase: Boolean): Int {
    val safeStep = step.coerceAtLeast(1)
    val next = if (increase) {
        if (current % safeStep == 0) current + safeStep else ((current / safeStep) + 1) * safeStep
    } else {
        if (current % safeStep == 0) current - safeStep else (current / safeStep) * safeStep
    }
    return next.coerceIn(min, max)
}

internal fun formatDurationCompact(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        m > 0 -> "${m}m"
        else -> "${s}s"
    }
}

@Preview(name = "Focus Mode Light")
@Composable
private fun FocusModeLightPreview() {
    LearnovaTheme(darkTheme = false) {
        FocusModeScreen(
            uiState = FocusUiState(
                ownerUid = "preview",
                phase = FocusPhase.FOCUS,
                status = TimerStatus.RUNNING,
                remainingMillis = 18 * 60 * 1_000L + 42_000L,
                plannedDurationSeconds = 25 * 60,
                progress = 0.25f,
                elapsedActiveSeconds = 378,
                selectedWorkspaceId = "ws-1",
                topicName = "AVL Tree Rotations",
                completedFocusCycles = 1,
                dailySummary = FocusDailySummary(focusedSecondsToday = 3000, completedSessionsToday = 2, currentStreakDays = 4, dailyGoalMinutes = 120)
            ),
            workspaces = listOf(
                Workspace("ws-1", "Data Structures", "CS-201", "Core", "", 4, 0, 2, "Today")
            ),
            onBack = {},
            onStartOrResume = {},
            onPause = {},
            onReset = {},
            onSkip = {},
            onSelectPhase = {},
            onSelectWorkspace = {},
            onUpdateTopicName = {},
            onFinishAndSave = {},
            onUpdateSettings = {},
            onDeleteSession = {}
        )
    }
}

@Preview(name = "Focus Mode Dark")
@Composable
private fun FocusModeDarkPreview() {
    LearnovaTheme(darkTheme = true) {
        FocusModeScreen(
            uiState = FocusUiState(
                ownerUid = "preview",
                phase = FocusPhase.SHORT_BREAK,
                status = TimerStatus.IDLE,
                remainingMillis = 5 * 60 * 1_000L,
                plannedDurationSeconds = 5 * 60,
                progress = 0f,
                completedFocusCycles = 2,
                dailySummary = FocusDailySummary(focusedSecondsToday = 1500, completedSessionsToday = 1, currentStreakDays = 2, dailyGoalMinutes = 120)
            ),
            workspaces = emptyList(),
            onBack = {},
            onStartOrResume = {},
            onPause = {},
            onReset = {},
            onSkip = {},
            onSelectPhase = {},
            onSelectWorkspace = {},
            onUpdateTopicName = {},
            onFinishAndSave = {},
            onUpdateSettings = {},
            onDeleteSession = {}
        )
    }
}
