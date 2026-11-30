package com.example.domain

import com.example.model.ClassType
import com.example.model.CurrentClassInfo
import com.example.model.DayScheduleJson
import com.example.model.DisplayClassItem
import com.example.model.RoutineConfig
import com.example.model.RoutineConfigJson
import com.example.model.RoutineSlot
import com.example.model.RoutineSlotJson
import com.example.model.RoutineSnapshot
import com.example.model.SlotGroup
import com.example.model.SlotStatus
import com.example.model.StudentGroup
import com.example.model.UpcomingClassInfo
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

object RoutineCalculator {

    val KATHMANDU_ZONE: ZoneId = ZoneId.of("Asia/Kathmandu")
    val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val HEADER_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.US)

    fun formatHeaderDate(now: ZonedDateTime): String {
        val local = now.withZoneSameInstant(KATHMANDU_ZONE)
        return local.format(HEADER_DATE_FORMATTER)
    }

    fun formatTime(time: LocalTime): String = time.format(TIME_FORMATTER)

    fun formatDurationMinutesLeft(duration: Duration): String {
        val totalMinutes = duration.toMinutes().coerceAtLeast(1)
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m left"
            hours > 0 -> "${hours}h left"
            else -> "$totalMinutes min left"
        }
    }

    fun formatStartsIn(duration: Duration): String {
        val totalMinutes = duration.toMinutes().coerceAtLeast(1)
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return when {
            hours > 0 && mins > 0 -> "starts in ${hours}h ${mins}m"
            hours > 0 -> "starts in ${hours}h"
            else -> "starts in ${totalMinutes}m"
        }
    }

    fun classesForDay(
        dayOfWeek: DayOfWeek,
        group: StudentGroup,
        config: RoutineConfig = DefaultRoutineConfig.config,
    ): List<RoutineSlot> {
        val raw = config.days[dayOfWeek].orEmpty()
        return raw
            .filter { slot ->
                slot.group == SlotGroup.ALL ||
                    (group == StudentGroup.A && slot.group == SlotGroup.A) ||
                    (group == StudentGroup.B && slot.group == SlotGroup.B)
            }
            .sortedBy { it.startTime }
    }

    /**
     * Pure calculation returning current class, next class, break status, holiday status,
     * and today's class list for the given [now] and [group].
     */
    fun getCurrentAndNext(
        now: ZonedDateTime,
        group: StudentGroup,
        config: RoutineConfig = DefaultRoutineConfig.config,
    ): RoutineSnapshot {
        val zone = runCatching { ZoneId.of(config.timezone) }.getOrDefault(KATHMANDU_ZONE)
        val localNow = now.withZoneSameInstant(zone)
        val today = localNow.toLocalDate()
        val dayOfWeek = localNow.dayOfWeek
        val currentTime = localNow.toLocalTime()

        val isWeekend = dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY
        if (isWeekend) {
            val nextSchoolDate = findNextSchoolDate(today.plusDays(1), config)
            val nextClass = findFirstClassOn(nextSchoolDate, group, zone, localNow, config)
            return RoutineSnapshot(
                now = localNow,
                group = group,
                room = config.room,
                semester = config.semester,
                college = config.college,
                effectiveFrom = config.effectiveFrom,
                isHoliday = true,
                isDuringBreak = false,
                breakUntil = null,
                current = null,
                next = nextClass,
                todayClasses = emptyList(),
            )
        }

        val todaySlots = classesForDay(dayOfWeek, group, config)
        val displayClasses = todaySlots.map { slot ->
            val status = when {
                !currentTime.isBefore(slot.endTime) -> SlotStatus.FINISHED
                !currentTime.isBefore(slot.startTime) && currentTime.isBefore(slot.endTime) -> SlotStatus.CURRENT
                else -> SlotStatus.UPCOMING
            }
            DisplayClassItem(slot = slot, status = status)
        }

        val currentSlot = displayClasses.firstOrNull { it.status == SlotStatus.CURRENT }?.slot
        val currentInfo = currentSlot?.let { slot ->
            val endDateTime = ZonedDateTime.of(today, slot.endTime, zone)
            val startDateTime = ZonedDateTime.of(today, slot.startTime, zone)
            val totalSeconds = Duration.between(startDateTime, endDateTime).seconds.coerceAtLeast(1)
            val elapsedSeconds = Duration.between(startDateTime, localNow).seconds.coerceIn(0, totalSeconds)
            val timeLeft = Duration.between(localNow, endDateTime).coerceAtLeast(Duration.ZERO)
            CurrentClassInfo(
                slot = slot,
                endDateTime = endDateTime,
                timeLeft = timeLeft,
                progressFraction = elapsedSeconds.toFloat() / totalSeconds.toFloat(),
            )
        }

        val nextSlotToday = todaySlots.firstOrNull { it.startTime.isAfter(currentTime) }

        val firstStartToday = todaySlots.firstOrNull()?.startTime
        val lastEndToday = todaySlots.lastOrNull()?.endTime
        val isDuringBreak = currentSlot == null &&
            firstStartToday != null &&
            lastEndToday != null &&
            !currentTime.isBefore(firstStartToday) &&
            currentTime.isBefore(lastEndToday) &&
            nextSlotToday != null

        val nextInfo: UpcomingClassInfo? = if (nextSlotToday != null) {
            val startDateTime = ZonedDateTime.of(today, nextSlotToday.startTime, zone)
            val startsIn = Duration.between(localNow, startDateTime).coerceAtLeast(Duration.ZERO)
            val breakUntilTime = when {
                isDuringBreak -> nextSlotToday.startTime
                currentSlot != null && nextSlotToday.startTime.isAfter(currentSlot.endTime) -> nextSlotToday.startTime
                else -> null
            }
            UpcomingClassInfo(
                slot = nextSlotToday,
                startDateTime = startDateTime,
                startsIn = startsIn,
                isNextDayOrLater = false,
                dayOfWeek = dayOfWeek,
                breakUntilTime = breakUntilTime,
            )
        } else {
            val nextSchoolDate = findNextSchoolDate(today.plusDays(1), config)
            findFirstClassOn(nextSchoolDate, group, zone, localNow, config)
        }

        return RoutineSnapshot(
            now = localNow,
            group = group,
            room = config.room,
            semester = config.semester,
            college = config.college,
            effectiveFrom = config.effectiveFrom,
            isHoliday = false,
            isDuringBreak = isDuringBreak,
            breakUntil = if (isDuringBreak) nextSlotToday?.startTime else null,
            current = currentInfo,
            next = nextInfo,
            todayClasses = displayClasses,
        )
    }

    /**
     * Computes the exact next instant when the widget's class/break/day state transitions:
     * next class start, next class end, or next midnight (00:00) in Asia/Kathmandu.
     */
    fun getNextBoundaryTime(
        now: ZonedDateTime,
        group: StudentGroup,
        config: RoutineConfig = DefaultRoutineConfig.config,
    ): ZonedDateTime {
        val zone = runCatching { ZoneId.of(config.timezone) }.getOrDefault(KATHMANDU_ZONE)
        val localNow = now.withZoneSameInstant(zone)
        val today = localNow.toLocalDate()
        val tomorrowMidnight = today.plusDays(1).atStartOfDay(zone)

        val dayOfWeek = localNow.dayOfWeek
        if (dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY) {
            return tomorrowMidnight
        }

        val todaySlots = classesForDay(dayOfWeek, group, config)
        val candidateBoundaries = buildList {
            todaySlots.forEach { slot ->
                add(ZonedDateTime.of(today, slot.startTime, zone))
                add(ZonedDateTime.of(today, slot.endTime, zone))
            }
            add(tomorrowMidnight)
        }

        return candidateBoundaries
            .filter { it.isAfter(localNow) }
            .minOrNull() ?: tomorrowMidnight
    }

    fun dayShortName(dayOfWeek: DayOfWeek): String =
        dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US)

    private fun findNextSchoolDate(startDate: LocalDate, config: RoutineConfig): LocalDate {
        var cursor = startDate
        repeat(7) {
            val isWeekend = cursor.dayOfWeek == DayOfWeek.SATURDAY || cursor.dayOfWeek == DayOfWeek.SUNDAY
            if (!isWeekend && config.days[cursor.dayOfWeek].orEmpty().isNotEmpty()) {
                return cursor
            }
            cursor = cursor.plusDays(1)
        }
        return startDate
    }

    private fun findFirstClassOn(
        date: LocalDate,
        group: StudentGroup,
        zone: ZoneId,
        localNow: ZonedDateTime,
        config: RoutineConfig,
    ): UpcomingClassInfo? {
        val firstSlot = classesForDay(date.dayOfWeek, group, config).firstOrNull() ?: return null
        val startDateTime = ZonedDateTime.of(date, firstSlot.startTime, zone)
        val startsIn = Duration.between(localNow, startDateTime).coerceAtLeast(Duration.ZERO)
        return UpcomingClassInfo(
            slot = firstSlot,
            startDateTime = startDateTime,
            startsIn = startsIn,
            isNextDayOrLater = true,
            dayOfWeek = date.dayOfWeek,
            breakUntilTime = null,
        )
    }

    fun fromJsonModel(json: RoutineConfigJson): RoutineConfig {
        val daysMap = json.days.associate { dayJson ->
            val dow = DayOfWeek.valueOf(dayJson.dayOfWeek.uppercase(Locale.US))
            val slots = dayJson.slots.map { slotJson ->
                RoutineSlot(
                    startTime = LocalTime.parse(slotJson.startTime, TIME_FORMATTER),
                    endTime = LocalTime.parse(slotJson.endTime, TIME_FORMATTER),
                    subjectCode = slotJson.subjectCode,
                    subjectName = json.subjects[slotJson.subjectCode] ?: slotJson.subjectCode,
                    teacher = slotJson.teacher,
                    type = ClassType.valueOf(slotJson.type.uppercase(Locale.US)),
                    group = SlotGroup.valueOf(slotJson.group.uppercase(Locale.US)),
                )
            }.sortedBy { it.startTime }
            dow to slots
        }
        return RoutineConfig(
            college = json.college,
            semester = json.semester,
            room = json.room,
            effectiveFrom = json.effectiveFrom,
            timezone = json.timezone,
            subjects = json.subjects,
            days = daysMap,
        )
    }

    fun toJsonModel(config: RoutineConfig): RoutineConfigJson {
        val orderedDays = DayOfWeek.entries
            .filter { config.days.containsKey(it) }
            .map { dow ->
                val slots = config.days[dow].orEmpty()
                    .sortedBy { it.startTime }
                    .map { slot ->
                        RoutineSlotJson(
                            startTime = formatTime(slot.startTime),
                            endTime = formatTime(slot.endTime),
                            subjectCode = slot.subjectCode,
                            teacher = slot.teacher,
                            type = slot.type.name,
                            group = slot.group.name,
                        )
                    }
                DayScheduleJson(
                    dayOfWeek = dow.name,
                    slots = slots,
                )
            }
        return RoutineConfigJson(
            college = config.college,
            semester = config.semester,
            room = config.room,
            effectiveFrom = config.effectiveFrom,
            timezone = config.timezone,
            subjects = config.subjects,
            days = orderedDays,
        )
    }
}

object DefaultRoutineConfig {
    private val subjects = mapOf(
        "DL" to "Digital Logic",
        "CAL II" to "Calculus II",
        "CG" to "Computer Graphics",
        "DBMS" to "DBMS",
        "OS" to "Operating Systems",
        "AJ" to "Advanced Java",
        "Sports" to "Sports",
    )

    private fun slot(
        start: String,
        end: String,
        code: String,
        teacher: String,
        type: ClassType,
        group: SlotGroup = SlotGroup.ALL,
    ): RoutineSlot = RoutineSlot(
        startTime = LocalTime.parse(start, RoutineCalculator.TIME_FORMATTER),
        endTime = LocalTime.parse(end, RoutineCalculator.TIME_FORMATTER),
        subjectCode = code,
        subjectName = subjects[code] ?: code,
        teacher = teacher,
        type = type,
        group = group,
    )

    val config: RoutineConfig = RoutineConfig(
        college = "Cosmos College",
        semester = "Semester 3",
        room = "Computer AB",
        effectiveFrom = "2nd Mangsir 2083",
        timezone = "Asia/Kathmandu",
        subjects = subjects,
        days = mapOf(
            DayOfWeek.MONDAY to listOf(
                slot("07:00", "08:30", "DL", "GD", ClassType.LECTURE),
                slot("08:30", "10:00", "CAL II", "BBT", ClassType.LECTURE),
                slot("10:45", "12:15", "AJ", "RM", ClassType.LECTURE),
                slot("12:15", "13:45", "OS", "NT", ClassType.LECTURE),
                slot("14:00", "15:30", "DL", "GD", ClassType.PRACTICAL, SlotGroup.A),
                slot("14:00", "15:30", "Sports", "", ClassType.ACTIVITY, SlotGroup.B),
            ),
            DayOfWeek.TUESDAY to listOf(
                slot("07:00", "08:30", "CG", "PKJ", ClassType.LECTURE),
                slot("08:30", "10:00", "CAL II", "KG", ClassType.LECTURE),
                slot("10:45", "12:15", "DL", "GD", ClassType.LECTURE),
                slot("12:15", "13:45", "Sports", "", ClassType.ACTIVITY, SlotGroup.A),
                slot("12:15", "13:45", "DBMS", "Dr. RGA", ClassType.PRACTICAL, SlotGroup.B),
                slot("14:00", "15:30", "DBMS", "Dr. RGA", ClassType.PRACTICAL, SlotGroup.A),
                slot("14:00", "15:30", "CG", "PKJ", ClassType.PRACTICAL, SlotGroup.B),
            ),
            DayOfWeek.WEDNESDAY to listOf(
                slot("07:00", "08:30", "CAL II", "MB", ClassType.LECTURE),
                slot("08:30", "10:00", "DBMS", "Dr. RGA", ClassType.LECTURE),
                slot("10:45", "12:15", "OS", "NT", ClassType.LECTURE),
                slot("12:15", "13:45", "AJ", "RM", ClassType.LECTURE),
                slot("14:00", "15:30", "CG", "PKJ", ClassType.PRACTICAL, SlotGroup.A),
                slot("14:00", "15:30", "DL", "GD", ClassType.PRACTICAL, SlotGroup.B),
            ),
            DayOfWeek.THURSDAY to listOf(
                slot("07:00", "08:30", "CG", "PKJ", ClassType.LECTURE),
                slot("08:30", "10:00", "CAL II", "MB", ClassType.LECTURE),
                slot("10:45", "12:15", "AJ", "RM", ClassType.LECTURE),
                slot("12:15", "13:45", "OS", "NT", ClassType.LECTURE),
                slot("14:00", "15:30", "DBMS", "Dr. RGA", ClassType.LECTURE),
            ),
            DayOfWeek.FRIDAY to listOf(
                slot("07:00", "08:30", "CG", "PKJ", ClassType.LECTURE),
                slot("08:30", "10:00", "DBMS", "Dr. RGA", ClassType.LECTURE),
                slot("10:45", "12:15", "OS", "NT", ClassType.PRACTICAL, SlotGroup.A),
                slot("10:45", "12:15", "AJ", "RM", ClassType.PRACTICAL, SlotGroup.B),
                slot("12:15", "13:45", "AJ", "RM", ClassType.PRACTICAL, SlotGroup.A),
                slot("12:15", "13:45", "OS", "NT", ClassType.PRACTICAL, SlotGroup.B),
                slot("14:00", "15:30", "DL", "GD", ClassType.LECTURE),
            ),
        ),
    )
}
