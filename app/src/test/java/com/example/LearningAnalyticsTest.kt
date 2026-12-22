package com.example

import com.example.core.AnalyticsEngine
import com.example.core.TopicClassification
import com.example.core.TopicStat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LearningAnalyticsTest {

    @Test
    fun testAnalyticsEngineClassification() {
        val stats = listOf(
            TopicStat("Strong Topic", 9, 10), // 90% -> STRONG
            TopicStat("Improving Topic", 7, 10), // 70% -> IMPROVING
            TopicStat("Weak Topic", 4, 10) // 40% -> NEEDS_PRACTICE
        )

        val performances = AnalyticsEngine.analyzeTopics(stats)
        assertEquals(3, performances.size)

        val weak = performances.first { it.topic == "Weak Topic" }
        assertEquals(TopicClassification.NEEDS_PRACTICE, weak.classification)
        assertTrue(weak.recommendation.contains("practice"))

        val strong = performances.first { it.topic == "Strong Topic" }
        assertEquals(TopicClassification.STRONG, strong.classification)
    }
}
