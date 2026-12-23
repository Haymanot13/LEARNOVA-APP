package com.example.planner

import java.util.Calendar
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamPlannerTest {
    private val today = date(2026, Calendar.DECEMBER, 1)

    @Test
    fun noTopicsProducesEmptyScheduleWithoutWarning() {
        val plan = ExamPlanner.createPlan(emptyList(), today, date(2026, Calendar.DECEMBER, 4), 60)

        assertEquals(4, plan.schedule.size)
        assertTrue(plan.todayTasks.isEmpty())
        assertNull(plan.warning)
    }

    @Test
    fun examTodaySchedulesOnlyTodayAndPastExamHasNoStudyDays() {
        val topic = PlannerTopic("Biology", 0.8, 30)
        val todayPlan = ExamPlanner.createPlan(listOf(topic), today, today, 20)
        val pastPlan = ExamPlanner.createPlan(listOf(topic), today, date(2026, Calendar.NOVEMBER, 30), 20)

        assertEquals(1, todayPlan.schedule.size)
        assertEquals(20, todayPlan.todayTasks.single().minutes)
        assertTrue(todayPlan.warning != null)
        assertTrue(pastPlan.schedule.isEmpty())
        assertTrue(pastPlan.todayTasks.isEmpty())
        assertTrue(pastPlan.warning != null)
    }

    @Test
    fun warnsWhenThereIsNotEnoughTime() {
        val topics = listOf(
            PlannerTopic("Biology", 0.7, 80),
            PlannerTopic("Chemistry", 0.9, 60),
        )

        val plan = ExamPlanner.createPlan(topics, today, date(2026, Calendar.DECEMBER, 2), 50)

        assertTrue(plan.warning?.contains("Not enough study time") == true)
        assertTrue(plan.schedule.values.all { day -> day.sumOf { it.minutes } <= 50 })
    }

    @Test
    fun spreadsWorkAcrossDaysWithinDailyLimitAndPrioritizesWeakestTopic() {
        val topics = listOf(
            PlannerTopic("History", 0.2, 60),
            PlannerTopic("Physics", 0.9, 60),
        )

        val plan = ExamPlanner.createPlan(topics, today, date(2026, Calendar.DECEMBER, 3), 40)

        assertNull(plan.warning)
        assertEquals(3, plan.schedule.size)
        assertTrue(plan.schedule.values.all { day -> day.sumOf { it.minutes } <= 40 })
        assertEquals(120, plan.schedule.values.sumOf { day -> day.sumOf { it.minutes } })
        assertEquals("Physics", plan.todayTasks.first().topicName)
        assertTrue(plan.schedule.values.count { it.isNotEmpty() } > 1)
        assertTrue(plan.schedule.values.flatten().all { it.minutes > 0 })
    }

    private fun date(year: Int, month: Int, day: Int): Date =
        Calendar.getInstance().apply {
            clear()
            set(year, month, day)
        }.time
}
