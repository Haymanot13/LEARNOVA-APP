package com.example.planner

import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.TimeZone
import kotlin.math.ceil

data class PlannerTopic(
    val name: String,
    val weakness: Double,
    val minutesLeft: Int,
)

data class StudyTask(
    val topicName: String,
    val minutes: Int,
    val weakness: Double,
)

data class ExamPlan(
    val todayTasks: List<StudyTask>,
    val schedule: Map<Date, List<StudyTask>>,
    val warning: String?,
)

/**
 * Builds a deterministic, offline study schedule. Topics with higher weakness are scheduled first.
 * Study days include both today and the exam date; a past exam date has no available study days.
 */
object ExamPlanner {
    fun createPlan(
        topics: List<PlannerTopic>,
        today: Date,
        examDate: Date,
        minutesAvailablePerDay: Int,
    ): ExamPlan {
        require(minutesAvailablePerDay >= 0) { "Daily study time cannot be negative." }
        topics.forEach { topic ->
            require(topic.name.isNotBlank()) { "Topic names cannot be blank." }
            require(topic.weakness.isFinite() && topic.weakness in 0.0..1.0) {
                "Topic weakness must be between 0.0 and 1.0."
            }
            require(topic.minutesLeft >= 0) { "Topic minutes left cannot be negative." }
        }

        val firstDay = startOfDay(today)
        val lastDay = startOfDay(examDate)
        val remainingDays = if (lastDay.time.before(firstDay.time)) {
            0
        } else {
            (epochDay(lastDay.time) - epochDay(firstDay.time) + 1).toInt()
        }
        val orderedTopics = topics
            .filter { it.minutesLeft > 0 }
            .sortedWith(compareByDescending<PlannerTopic> { it.weakness }.thenBy { it.name })

        val remainingMinutes = orderedTopics.sumOf { it.minutesLeft.toLong() }
        val capacity = remainingDays.toLong() * minutesAvailablePerDay
        val warning = if (remainingMinutes > capacity) {
            "Not enough study time: $remainingMinutes minutes remain, but only $capacity minutes are available before the exam."
        } else {
            null
        }

        val outstanding = orderedTopics.associate { it.name to it.minutesLeft }.toMutableMap()
        val schedule = linkedMapOf<Date, List<StudyTask>>()
        val dateCursor = firstDay.clone() as Calendar

        repeat(remainingDays) { dayOffset ->
            val daysLeftIncludingToday = remainingDays - dayOffset
            var dailyMinutesLeft = minutesAvailablePerDay
            val tasks = mutableListOf<StudyTask>()

            for (topic in orderedTopics) {
                if (dailyMinutesLeft == 0) break
                val topicMinutesLeft = outstanding.getValue(topic.name)
                if (topicMinutesLeft == 0) continue

                val evenlySpreadTarget = ceil(
                    topicMinutesLeft.toDouble() / daysLeftIncludingToday,
                ).toInt()
                val allocatedMinutes = minOf(evenlySpreadTarget, topicMinutesLeft, dailyMinutesLeft)
                tasks += StudyTask(topic.name, allocatedMinutes, topic.weakness)
                outstanding[topic.name] = topicMinutesLeft - allocatedMinutes
                dailyMinutesLeft -= allocatedMinutes
            }

            schedule[dateCursor.time] = tasks
            dateCursor.add(Calendar.DAY_OF_MONTH, 1)
        }

        return ExamPlan(schedule[firstDay.time].orEmpty(), schedule, warning)
    }

    private fun startOfDay(date: Date): Calendar =
        Calendar.getInstance().apply {
            time = date
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

    private fun epochDay(date: Date): Long {
        val localDate = Calendar.getInstance().apply { time = date }
        val utcDate = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                localDate.get(Calendar.YEAR),
                localDate.get(Calendar.MONTH),
                localDate.get(Calendar.DAY_OF_MONTH),
            )
        }
        return Math.floorDiv(utcDate.timeInMillis, MILLIS_PER_DAY)
    }

    private const val MILLIS_PER_DAY = 86_400_000L
}
