package com.example.focus

import com.example.data.db.TopicAttemptEntity
import com.example.focus.intelligence.FocusIntelligenceEngine
import com.example.focus.intelligence.PostFocusActionType
import com.example.model.FocusPhase
import com.example.model.StudySession
import com.example.model.StudySessionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusIntelligenceEngineTest {

    private val engine = FocusIntelligenceEngine()

    @Test
    fun calculateRecommendationHandlesEmptyWorkspace() {
        val rec = engine.calculateRecommendation(workspaceId = "", workspaceTitle = "")
        assertEquals("", rec.recommendedWorkspaceId)
        assertEquals("General Study", rec.recommendedTopicName)
        assertEquals(25, rec.recommendedDurationMinutes)
        assertNull(rec.weaknessScore)
        assertTrue(rec.explanation.contains("No workspace selected"))
        assertEquals(PostFocusActionType.TAKE_BREAK, rec.suggestedPostFocusAction?.type)
    }

    @Test
    fun calculateRecommendationHandlesNoTopicAttempts() {
        val rec = engine.calculateRecommendation(
            workspaceId = "ws-algos",
            workspaceTitle = "Algorithms",
            recentSessions = emptyList(),
            topicAttempts = emptyList()
        )
        assertEquals("ws-algos", rec.recommendedWorkspaceId)
        assertEquals("General Review", rec.recommendedTopicName)
        assertEquals(25, rec.recommendedDurationMinutes)
        assertNull(rec.weaknessScore)
        assertTrue(rec.explanation.contains("Starting new material in Algorithms"))
        assertEquals(PostFocusActionType.READ_DOCUMENT, rec.suggestedPostFocusAction?.type)
    }

    @Test
    fun calculateRecommendationSelectsWeakestTopic() {
        val attempts = listOf(
            // Topic A: "Graphs" - 3 wrong
            TopicAttemptEntity("1", "u1", "ws-cs", "d1", "Graphs", isCorrect = false, timestamp = 1000L),
            TopicAttemptEntity("2", "u1", "ws-cs", "d1", "Graphs", isCorrect = false, timestamp = 2000L),
            TopicAttemptEntity("3", "u1", "ws-cs", "d1", "Graphs", isCorrect = false, timestamp = 3000L),

            // Topic B: "Trees" - 3 correct
            TopicAttemptEntity("4", "u1", "ws-cs", "d1", "Trees", isCorrect = true, timestamp = 1000L),
            TopicAttemptEntity("5", "u1", "ws-cs", "d1", "Trees", isCorrect = true, timestamp = 2000L),
            TopicAttemptEntity("6", "u1", "ws-cs", "d1", "Trees", isCorrect = true, timestamp = 3000L)
        )

        val rec = engine.calculateRecommendation(
            workspaceId = "ws-cs",
            workspaceTitle = "Computer Science",
            recentSessions = emptyList(),
            topicAttempts = attempts
        )

        assertEquals("Graphs", rec.recommendedTopicName)
        assertNotNull(rec.weaknessScore)
        assertTrue(rec.weaknessScore!! > 0.6)
        assertEquals(25, rec.recommendedDurationMinutes) // Insufficient session history -> baseline 25m
        assertEquals(PostFocusActionType.GENERATE_QUIZ, rec.suggestedPostFocusAction?.type)
    }

    @Test
    fun calculateRecommendationAdaptsDurationToFortyFiveMinutesForModerateWeaknessAndGoodCompletion() {
        val attempts = listOf(
            TopicAttemptEntity("1", "u1", "ws-1", "d1", "AVL Trees", isCorrect = false, timestamp = 1000L),
            TopicAttemptEntity("2", "u1", "ws-1", "d1", "AVL Trees", isCorrect = true, timestamp = 2000L)
        )

        val sessions = listOf(
            sampleSession("s1", StudySessionStatus.COMPLETED),
            sampleSession("s2", StudySessionStatus.COMPLETED)
        )

        val rec = engine.calculateRecommendation(
            workspaceId = "ws-1",
            workspaceTitle = "Data Structures",
            recentSessions = sessions,
            topicAttempts = attempts
        )

        assertEquals("AVL Trees", rec.recommendedTopicName)
        assertEquals(45, rec.recommendedDurationMinutes)
        assertTrue(rec.explanation.contains("45-minute focused session"))
    }

    @Test
    fun calculateRecommendationAdaptsDurationToSixtyMinutesForHighWeaknessAndHighCompletionRate() {
        val attempts = listOf(
            TopicAttemptEntity("1", "u1", "ws-1", "d1", "Dijkstra", isCorrect = false, timestamp = 1000L),
            TopicAttemptEntity("2", "u1", "ws-1", "d1", "Dijkstra", isCorrect = false, timestamp = 2000L),
            TopicAttemptEntity("3", "u1", "ws-1", "d1", "Dijkstra", isCorrect = false, timestamp = 3000L)
        )

        val sessions = listOf(
            sampleSession("s1", StudySessionStatus.COMPLETED),
            sampleSession("s2", StudySessionStatus.COMPLETED),
            sampleSession("s3", StudySessionStatus.COMPLETED),
            sampleSession("s4", StudySessionStatus.CANCELLED)
        ) // 3/4 = 75% completion rate

        val rec = engine.calculateRecommendation(
            workspaceId = "ws-1",
            workspaceTitle = "Graph Theory",
            recentSessions = sessions,
            topicAttempts = attempts
        )

        assertEquals("Dijkstra", rec.recommendedTopicName)
        assertEquals(60, rec.recommendedDurationMinutes)
        assertTrue(rec.explanation.contains("60-minute Deep Focus session"))
    }

    @Test
    fun calculateRecommendationKeepsTwentyFiveMinutesWhenCompletionRateIsLow() {
        val attempts = listOf(
            TopicAttemptEntity("1", "u1", "ws-1", "d1", "DP", isCorrect = false, timestamp = 1000L),
            TopicAttemptEntity("2", "u1", "ws-1", "d1", "DP", isCorrect = false, timestamp = 2000L),
            TopicAttemptEntity("3", "u1", "ws-1", "d1", "DP", isCorrect = false, timestamp = 3000L)
        )

        val sessions = listOf(
            sampleSession("s1", StudySessionStatus.COMPLETED),
            sampleSession("s2", StudySessionStatus.CANCELLED),
            sampleSession("s3", StudySessionStatus.CANCELLED),
            sampleSession("s4", StudySessionStatus.CANCELLED)
        ) // 1/4 = 25% completion rate

        val rec = engine.calculateRecommendation(
            workspaceId = "ws-1",
            workspaceTitle = "Algorithms",
            recentSessions = sessions,
            topicAttempts = attempts
        )

        assertEquals("DP", rec.recommendedTopicName)
        assertEquals(25, rec.recommendedDurationMinutes)
        assertTrue(rec.explanation.contains("maintain completion momentum"))
    }

    @Test
    fun calculateRecommendationFiltersSessionsAndAttemptsByWorkspaceAndUser() {
        val attempts = listOf(
            TopicAttemptEntity("1", "u1", "ws-a", "d1", "Alpha", false, 1000L),
            TopicAttemptEntity("2", "u1", "ws-a", "d1", "Alpha", false, 2000L),
            TopicAttemptEntity("3", "u1", "ws-b", "d1", "Foreign Workspace", false, 3000L),
            TopicAttemptEntity("4", "u2", "ws-a", "d1", "Foreign User", false, 4000L)
        )
        val sessions = listOf(
            sampleSession("s1", StudySessionStatus.COMPLETED, "u1", "ws-a"),
            sampleSession("s2", StudySessionStatus.CANCELLED, "u1", "ws-b"),
            sampleSession("s3", StudySessionStatus.COMPLETED, "u2", "ws-a"),
            StudySession(
                id = "break",
                ownerUid = "u1",
                workspaceId = "ws-a",
                topicName = "Sample",
                phase = FocusPhase.SHORT_BREAK,
                plannedDurationSeconds = 300,
                actualDurationSeconds = 300,
                startedAtMillis = 1000L,
                endedAtMillis = 1300L,
                status = StudySessionStatus.COMPLETED,
                cycleIndex = 1
            )
        )

        val rec = engine.calculateRecommendation(
            workspaceId = "ws-a",
            workspaceTitle = "Filtered",
            recentSessions = sessions,
            topicAttempts = attempts,
            ownerUid = "u1"
        )

        assertEquals("Alpha", rec.recommendedTopicName)
        assertEquals(25, rec.recommendedDurationMinutes)
        assertTrue(rec.explanation.contains("Weakness"))
    }

    @Test
    fun calculateRecommendationUsesAlphabeticalTopicTieBreakAndIgnoresCancelledDistortion() {
        val attempts = listOf(
            TopicAttemptEntity("1", "u1", "ws-1", "d1", "Zulu", false, 1000L),
            TopicAttemptEntity("2", "u1", "ws-1", "d1", "Alpha", false, 1000L)
        )

        val sessions = listOf(
            sampleSession("s1", StudySessionStatus.COMPLETED),
            sampleSession("s2", StudySessionStatus.CANCELLED),
            sampleSession("s3", StudySessionStatus.CANCELLED)
        )

        val first = engine.calculateRecommendation(
            workspaceId = "ws-1",
            workspaceTitle = "Tie",
            recentSessions = sessions,
            topicAttempts = attempts,
            ownerUid = "u1"
        )
        val second = engine.calculateRecommendation(
            workspaceId = "ws-1",
            workspaceTitle = "Tie",
            recentSessions = sessions.reversed(),
            topicAttempts = attempts.reversed(),
            ownerUid = "u1"
        )

        assertEquals("Alpha", first.recommendedTopicName)
        assertEquals(first, second)
        assertEquals(25, first.recommendedDurationMinutes)
    }

    @Test
    fun calculateRecommendationHandlesCancelledAndBreakOnlyHistory() {
        val sessions = listOf(
            sampleSession("cancelled", StudySessionStatus.CANCELLED),
            StudySession(
                id = "break",
                ownerUid = "u1",
                workspaceId = "ws-1",
                topicName = "Break",
                phase = FocusPhase.LONG_BREAK,
                plannedDurationSeconds = 900,
                actualDurationSeconds = 900,
                startedAtMillis = 1000L,
                endedAtMillis = 1900L,
                status = StudySessionStatus.COMPLETED,
                cycleIndex = 1
            )
        )

        val rec = engine.calculateRecommendation(
            workspaceId = "ws-1",
            workspaceTitle = "Test",
            recentSessions = sessions,
            topicAttempts = emptyList(),
            ownerUid = "u1"
        )

        assertNull(rec.weaknessScore)
        assertEquals(25, rec.recommendedDurationMinutes)
        assertEquals(PostFocusActionType.READ_DOCUMENT, rec.suggestedPostFocusAction?.type)
    }

    private fun sampleSession(
        id: String,
        status: StudySessionStatus,
        ownerUid: String = "u1",
        workspaceId: String = "ws-1"
    ): StudySession {
        return StudySession(
            id = id,
            ownerUid = ownerUid,
            workspaceId = workspaceId,
            topicName = "Sample",
            phase = FocusPhase.FOCUS,
            plannedDurationSeconds = 1500,
            actualDurationSeconds = 1500,
            startedAtMillis = 1000L,
            endedAtMillis = 2500L,
            status = status,
            cycleIndex = 1,
            notes = ""
        )
    }
}
