package com.example.focus.intelligence

import com.example.core.TopicWeaknessEngine
import com.example.data.db.TopicAttemptEntity
import com.example.model.FocusPhase
import com.example.model.StudySession
import com.example.model.StudySessionStatus
import java.util.Locale

class FocusIntelligenceEngine {

    fun calculateRecommendation(
        workspaceId: String,
        workspaceTitle: String = "",
        recentSessions: List<StudySession> = emptyList(),
        topicAttempts: List<TopicAttemptEntity> = emptyList(),
        ownerUid: String = ""
    ): FocusRecommendation {
        val cleanWorkspaceId = workspaceId.trim()
        val cleanOwnerUid = ownerUid.trim()
        val displayWorkspace = workspaceTitle.ifBlank { "selected course" }

        if (cleanWorkspaceId.isBlank()) {
            return FocusRecommendation(
                recommendedWorkspaceId = "",
                recommendedTopicName = "General Study",
                recommendedDurationMinutes = 25,
                weaknessScore = null,
                explanation = "No workspace selected. A 25-minute standard Pomodoro focus session is recommended.",
                suggestedPostFocusAction = PostFocusAction(
                    type = PostFocusActionType.TAKE_BREAK,
                    title = "Rest & Reset",
                    description = "Take a short break after your focus session.",
                    targetTopicName = "General Study",
                    targetWorkspaceId = ""
                )
            )
        }

        val workspaceAttempts = topicAttempts.filter { attempt ->
            attempt.workspaceId == cleanWorkspaceId &&
                (cleanOwnerUid.isBlank() || attempt.ownerUid == cleanOwnerUid)
        }

        val topicWeaknessMap = calculateTopicWeaknesses(workspaceAttempts)

        val selectedTopic: String
        val selectedWeakness: Double?

        if (topicWeaknessMap.isNotEmpty()) {
            val topTopicEntry = topicWeaknessMap.entries
                .sortedWith(
                    compareByDescending<Map.Entry<String, Double>> { it.value }
                        .thenBy { it.key.lowercase(Locale.US) }
                        .thenBy { it.key }
                )
                .first()
            selectedTopic = topTopicEntry.key
            selectedWeakness = topTopicEntry.value
        } else {
            selectedTopic = "General Review"
            selectedWeakness = null
        }

        val focusSessions = recentSessions.filter { session ->
            session.phase == FocusPhase.FOCUS &&
                session.workspaceId == cleanWorkspaceId &&
                (cleanOwnerUid.isBlank() || session.ownerUid == cleanOwnerUid)
        }
        val completionRate = computeCompletionRate(focusSessions)

        val recommendedDuration = determineRecommendedDuration(selectedWeakness, completionRate, focusSessions.size)

        val explanation = buildExplanation(
            topicName = selectedTopic,
            weakness = selectedWeakness,
            durationMinutes = recommendedDuration,
            completionRate = completionRate,
            attemptCount = workspaceAttempts.size,
            workspaceTitle = displayWorkspace
        )

        val postFocusAction = determinePostFocusAction(
            topicName = selectedTopic,
            weakness = selectedWeakness,
            workspaceId = cleanWorkspaceId
        )

        return FocusRecommendation(
            recommendedWorkspaceId = cleanWorkspaceId,
            recommendedTopicName = selectedTopic,
            recommendedDurationMinutes = recommendedDuration,
            weaknessScore = selectedWeakness,
            explanation = explanation,
            suggestedPostFocusAction = postFocusAction
        )
    }

    private fun calculateTopicWeaknesses(attempts: List<TopicAttemptEntity>): Map<String, Double> {
        if (attempts.isEmpty()) return emptyMap()

        val grouped = attempts.groupBy { TopicWeaknessEngine.normalizeTopic(it.topicName) }
        val result = mutableMapOf<String, Double>()

        for ((topic, topicAttemptsList) in grouped) {
            val isCorrectList = topicAttemptsList.sortedBy { it.timestamp }.map { it.isCorrect }
            val weakness = TopicWeaknessEngine.calculateWeakness(isCorrectList)
            result[topic] = weakness
        }

        return result
    }

    private fun computeCompletionRate(focusSessions: List<StudySession>): Double {
        if (focusSessions.isEmpty()) return 0.0
        // Completion is completed focus sessions divided by completed + cancelled focus sessions.
        // Break phases are excluded before this method is called, and cancelled sessions count
        // as unfinished focus sessions rather than increasing the completion rate.
        val completedCount = focusSessions.count { it.status == StudySessionStatus.COMPLETED }
        val terminalCount = focusSessions.count {
            it.status == StudySessionStatus.COMPLETED || it.status == StudySessionStatus.CANCELLED
        }
        return if (terminalCount == 0) 0.0 else completedCount.toDouble() / terminalCount.toDouble()
    }

    private fun determineRecommendedDuration(
        weakness: Double?,
        completionRate: Double,
        sessionCount: Int
    ): Int {
        if (weakness == null || sessionCount < MIN_SESSIONS_FOR_LONG_DURATION) {
            return BASELINE_DURATION_MINUTES
        }

        return when {
            weakness >= HIGH_WEAKNESS_THRESHOLD && completionRate >= HIGH_COMPLETION_RATE_THRESHOLD && sessionCount >= DEEP_FOCUS_MIN_SESSIONS -> 60
            weakness >= MODERATE_WEAKNESS_THRESHOLD && completionRate >= MODERATE_COMPLETION_RATE_THRESHOLD -> 45
            else -> BASELINE_DURATION_MINUTES
        }
    }

    private fun buildExplanation(
        topicName: String,
        weakness: Double?,
        durationMinutes: Int,
        completionRate: Double,
        attemptCount: Int,
        workspaceTitle: String
    ): String {
        if (weakness == null) {
            return if (attemptCount == 0) {
                "Starting new material in $workspaceTitle. A $durationMinutes-minute standard Pomodoro session is recommended to build consistency."
            } else {
                "Recommending a $durationMinutes-minute focus session on '$topicName' for $workspaceTitle."
            }
        }

        val weaknessPercent = (weakness * 100).toInt()
        val completionPercent = (completionRate * 100).toInt()

        return when (durationMinutes) {
            60 -> String.format(
                Locale.US,
                "Topic '%s' has a %d%% weakness score across recent attempts. Supported by your %d%% focus completion rate, a 60-minute Deep Focus session is recommended.",
                topicName, weaknessPercent, completionPercent
            )
            45 -> String.format(
                Locale.US,
                "Topic '%s' has a %d%% weakness score. Based on your %d%% session completion rate, a 45-minute focused session is recommended.",
                topicName, weaknessPercent, completionPercent
            )
            else -> if (completionRate < MODERATE_COMPLETION_RATE_THRESHOLD && attemptCount > 0) {
                String.format(
                    Locale.US,
                    "Topic '%s' shows %d%% weakness. A %d-minute session is recommended to maintain completion momentum.",
                    topicName, weaknessPercent, durationMinutes
                )
            } else {
                String.format(
                    Locale.US,
                    "Recommended %d-minute focus session on topic '%s' (Weakness: %d%%).",
                    durationMinutes, topicName, weaknessPercent
                )
            }
        }
    }

    private fun determinePostFocusAction(
        topicName: String,
        weakness: Double?,
        workspaceId: String
    ): PostFocusAction {
        return when {
            weakness != null && weakness >= 0.50 -> PostFocusAction(
                type = PostFocusActionType.GENERATE_QUIZ,
                title = "Practice Quiz",
                description = "Create or review a 5-question quiz for '$topicName' using the app's available study materials.",
                targetTopicName = topicName,
                targetWorkspaceId = workspaceId
            )
            weakness != null && weakness >= 0.30 -> PostFocusAction(
                type = PostFocusActionType.REVIEW_FLASHCARDS,
                title = "Practice Weak Topic",
                description = "Open quiz creation for '$topicName' and test the concepts that need practice.",
                targetTopicName = topicName,
                targetWorkspaceId = workspaceId
            )
            else -> PostFocusAction(
                type = PostFocusActionType.READ_DOCUMENT,
                title = "Read Document Notes",
                description = "Review the available lecture slides and course notes for '$topicName'.",
                targetTopicName = topicName,
                targetWorkspaceId = workspaceId
            )
        }
    }

    companion object {
        private const val BASELINE_DURATION_MINUTES = 25
        private const val HIGH_WEAKNESS_THRESHOLD = 0.65
        private const val MODERATE_WEAKNESS_THRESHOLD = 0.40
        private const val HIGH_COMPLETION_RATE_THRESHOLD = 0.70
        private const val MODERATE_COMPLETION_RATE_THRESHOLD = 0.50
        private const val MIN_SESSIONS_FOR_LONG_DURATION = 2
        private const val DEEP_FOCUS_MIN_SESSIONS = 3
    }
}
