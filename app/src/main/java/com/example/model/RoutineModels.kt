package com.example.model

import com.squareup.moshi.JsonClass
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime

enum class StudentGroup(val label: String) {
    A("Group A"),
    B("Group B"),
}

enum class SlotGroup {
    ALL,
    A,
    B,
}

enum class ClassType(val displayLabel: String, val shortBadge: String) {
    LECTURE("Lecture", "L"),
    PRACTICAL("Practical", "P"),
    ACTIVITY("Activity", "Act"),
}

enum class SlotStatus {
    FINISHED,
    CURRENT,
    UPCOMING,
}

@JsonClass(generateAdapter = true)
data class RoutineConfigJson(
    val college: String,
    val semester: String,
    val room: String,
    val effectiveFrom: String,
    val timezone: String,
    val subjects: Map<String, String>,
    val days: List<DayScheduleJson>,
)

@JsonClass(generateAdapter = true)
data class DayScheduleJson(
    val dayOfWeek: String,
    val slots: List<RoutineSlotJson>,
)

@JsonClass(generateAdapter = true)
data class RoutineSlotJson(
    val startTime: String,
    val endTime: String,
    val subjectCode: String,
    val teacher: String,
    val type: String,
    val group: String,
)

data class RoutineSlot(
    val startTime: LocalTime,
    val endTime: LocalTime,
    val subjectCode: String,
    val subjectName: String,
    val teacher: String,
    val type: ClassType,
    val group: SlotGroup,
)

data class RoutineConfig(
    val college: String,
    val semester: String,
    val room: String,
    val effectiveFrom: String,
    val timezone: String,
    val subjects: Map<String, String>,
    val days: Map<DayOfWeek, List<RoutineSlot>>,
)

data class DisplayClassItem(
    val slot: RoutineSlot,
    val status: SlotStatus,
)

data class UpcomingClassInfo(
    val slot: RoutineSlot,
    val startDateTime: ZonedDateTime,
    val startsIn: Duration,
    val isNextDayOrLater: Boolean,
    val dayOfWeek: DayOfWeek,
    val breakUntilTime: LocalTime?,
)

data class CurrentClassInfo(
    val slot: RoutineSlot,
    val endDateTime: ZonedDateTime,
    val timeLeft: Duration,
    val progressFraction: Float,
)

data class RoutineSnapshot(
    val now: ZonedDateTime,
    val group: StudentGroup,
    val room: String,
    val semester: String,
    val college: String,
    val effectiveFrom: String,
    val isHoliday: Boolean,
    val isDuringBreak: Boolean,
    val breakUntil: LocalTime?,
    val current: CurrentClassInfo?,
    val next: UpcomingClassInfo?,
    val todayClasses: List<DisplayClassItem>,
)
