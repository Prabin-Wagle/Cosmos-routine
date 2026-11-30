package com.example

import com.example.data.RoutineRepository
import com.example.domain.RoutineCalculator
import com.example.model.ClassType
import com.example.model.SlotStatus
import com.example.model.StudentGroup
import java.io.File
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineCalculatorTest {

    private fun ktm(year: Int, month: Int, day: Int, hour: Int, minute: Int): ZonedDateTime =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, RoutineCalculator.KATHMANDU_ZONE)

    @Test
    fun `during class returns current class with time left and next class`() {
        // 2026-11-23 is Monday
        val now = ktm(2026, 11, 23, 7, 30)
        val snapshot = RoutineCalculator.getCurrentAndNext(now, StudentGroup.A)

        assertFalse(snapshot.isHoliday)
        assertFalse(snapshot.isDuringBreak)
        val current = snapshot.current
        assertNotNull(current)
        requireNotNull(current)
        assertEquals("DL", current.slot.subjectCode)
        assertEquals("GD", current.slot.teacher)
        assertEquals(ClassType.LECTURE, current.slot.type)
        assertEquals(60L, current.timeLeft.toMinutes())

        val next = snapshot.next
        assertNotNull(next)
        requireNotNull(next)
        assertEquals("CAL II", next.slot.subjectCode)
        assertEquals(LocalTime.of(8, 30), next.slot.startTime)
        assertEquals(60L, next.startsIn.toMinutes())
        assertNull(next.breakUntilTime)

        assertEquals(SlotStatus.CURRENT, snapshot.todayClasses[0].status)
        assertEquals(SlotStatus.UPCOMING, snapshot.todayClasses[1].status)
    }

    @Test
    fun `during morning break sets break state and next class`() {
        // 2026-11-23 Monday 10:20 (morning break 10:00-10:45)
        val now = ktm(2026, 11, 23, 10, 20)
        val snapshot = RoutineCalculator.getCurrentAndNext(now, StudentGroup.A)

        assertNull(snapshot.current)
        assertTrue(snapshot.isDuringBreak)
        assertEquals(LocalTime.of(10, 45), snapshot.breakUntil)

        val next = snapshot.next
        assertNotNull(next)
        requireNotNull(next)
        assertEquals("AJ", next.slot.subjectCode)
        assertEquals(LocalTime.of(10, 45), next.breakUntilTime)
        assertEquals(25L, next.startsIn.toMinutes())

        assertEquals(SlotStatus.FINISHED, snapshot.todayClasses[0].status)
        assertEquals(SlotStatus.FINISHED, snapshot.todayClasses[1].status)
        assertEquals(SlotStatus.UPCOMING, snapshot.todayClasses[2].status)
    }

    @Test
    fun `during afternoon break sets break until 14_00 and respects group`() {
        // 2026-11-25 Wednesday 13:50 (afternoon break 13:45-14:00)
        val now = ktm(2026, 11, 25, 13, 50)
        val snapA = RoutineCalculator.getCurrentAndNext(now, StudentGroup.A)
        val snapB = RoutineCalculator.getCurrentAndNext(now, StudentGroup.B)

        assertTrue(snapA.isDuringBreak)
        assertEquals(LocalTime.of(14, 0), snapA.breakUntil)
        val nextA = requireNotNull(snapA.next)
        assertEquals("CG", nextA.slot.subjectCode)
        assertEquals(ClassType.PRACTICAL, nextA.slot.type)

        assertTrue(snapB.isDuringBreak)
        val nextB = requireNotNull(snapB.next)
        assertEquals("DL", nextB.slot.subjectCode)
        assertEquals(ClassType.PRACTICAL, nextB.slot.type)
    }

    @Test
    fun `before first class returns no current and today first class as next`() {
        // 2026-11-24 Tuesday 06:15
        val now = ktm(2026, 11, 24, 6, 15)
        val snapshot = RoutineCalculator.getCurrentAndNext(now, StudentGroup.A)

        assertFalse(snapshot.isHoliday)
        assertFalse(snapshot.isDuringBreak)
        assertNull(snapshot.current)
        val next = requireNotNull(snapshot.next)
        assertFalse(next.isNextDayOrLater)
        assertEquals(DayOfWeek.TUESDAY, next.dayOfWeek)
        assertEquals("CG", next.slot.subjectCode)
        assertEquals(45L, next.startsIn.toMinutes())
        assertTrue(snapshot.todayClasses.all { it.status == SlotStatus.UPCOMING })
    }

    @Test
    fun `midnight returns first class of same day at 07_00`() {
        // 2026-11-25 Wednesday 00:00
        val now = ktm(2026, 11, 25, 0, 0)
        val snapshot = RoutineCalculator.getCurrentAndNext(now, StudentGroup.B)

        assertFalse(snapshot.isHoliday)
        assertFalse(snapshot.isDuringBreak)
        assertNull(snapshot.current)
        val next = requireNotNull(snapshot.next)
        assertEquals("CAL II", next.slot.subjectCode)
        assertEquals(DayOfWeek.WEDNESDAY, next.dayOfWeek)
        assertEquals(420L, next.startsIn.toMinutes())
        assertEquals(ktm(2026, 11, 25, 7, 0), RoutineCalculator.getNextBoundaryTime(now, StudentGroup.B))
    }

    @Test
    fun `after last class on weekday shows tomorrow first class`() {
        // 2026-11-24 Tuesday 16:00
        val now = ktm(2026, 11, 24, 16, 0)
        val snapshot = RoutineCalculator.getCurrentAndNext(now, StudentGroup.A)

        assertNull(snapshot.current)
        assertFalse(snapshot.isDuringBreak)
        assertTrue(snapshot.todayClasses.all { it.status == SlotStatus.FINISHED })

        val next = requireNotNull(snapshot.next)
        assertTrue(next.isNextDayOrLater)
        assertEquals(DayOfWeek.WEDNESDAY, next.dayOfWeek)
        assertEquals("CAL II", next.slot.subjectCode)
        assertEquals(15 * 60L, next.startsIn.toMinutes())
    }

    @Test
    fun `friday evening shows monday first class`() {
        // 2026-11-27 Friday 17:00
        val now = ktm(2026, 11, 27, 17, 0)
        val snapshot = RoutineCalculator.getCurrentAndNext(now, StudentGroup.A)

        assertFalse(snapshot.isHoliday)
        assertNull(snapshot.current)
        val next = requireNotNull(snapshot.next)
        assertTrue(next.isNextDayOrLater)
        assertEquals(DayOfWeek.MONDAY, next.dayOfWeek)
        assertEquals("DL", next.slot.subjectCode)
        assertEquals(LocalTime.of(7, 0), next.slot.startTime)
    }

    @Test
    fun `weekend saturday and sunday show holiday and monday first class`() {
        // 2026-11-28 Saturday 11:00
        val sat = ktm(2026, 11, 28, 11, 0)
        val satSnap = RoutineCalculator.getCurrentAndNext(sat, StudentGroup.A)

        assertTrue(satSnap.isHoliday)
        assertNull(satSnap.current)
        assertTrue(satSnap.todayClasses.isEmpty())
        val satNext = requireNotNull(satSnap.next)
        assertEquals(DayOfWeek.MONDAY, satNext.dayOfWeek)
        assertEquals("DL", satNext.slot.subjectCode)

        // 2026-11-29 Sunday 20:00
        val sun = ktm(2026, 11, 29, 20, 0)
        val sunSnap = RoutineCalculator.getCurrentAndNext(sun, StudentGroup.B)

        assertTrue(sunSnap.isHoliday)
        assertNull(sunSnap.current)
        val sunNext = requireNotNull(sunSnap.next)
        assertEquals(DayOfWeek.MONDAY, sunNext.dayOfWeek)
        assertEquals(11 * 60L, sunNext.startsIn.toMinutes())
    }

    @Test
    fun `group filtering separates A and B practicals on monday tuesday friday`() {
        // Monday 14:15 -> A: DL [P], B: Sports [Act]
        val monAfternoon = ktm(2026, 11, 23, 14, 15)
        assertEquals("DL", requireNotNull(RoutineCalculator.getCurrentAndNext(monAfternoon, StudentGroup.A).current).slot.subjectCode)
        assertEquals("Sports", requireNotNull(RoutineCalculator.getCurrentAndNext(monAfternoon, StudentGroup.B).current).slot.subjectCode)

        // Tuesday 12:30 -> A: Sports, B: DBMS [P]
        val tueMid = ktm(2026, 11, 24, 12, 30)
        assertEquals("Sports", requireNotNull(RoutineCalculator.getCurrentAndNext(tueMid, StudentGroup.A).current).slot.subjectCode)
        assertEquals("DBMS", requireNotNull(RoutineCalculator.getCurrentAndNext(tueMid, StudentGroup.B).current).slot.subjectCode)

        // Friday 11:00 -> A: OS [P], B: AJ [P]
        val friMorning = ktm(2026, 11, 27, 11, 0)
        assertEquals("OS", requireNotNull(RoutineCalculator.getCurrentAndNext(friMorning, StudentGroup.A).current).slot.subjectCode)
        assertEquals("AJ", requireNotNull(RoutineCalculator.getCurrentAndNext(friMorning, StudentGroup.B).current).slot.subjectCode)
    }

    @Test
    fun `next boundary time picks class end, break end, or midnight`() {
        assertEquals(
            ktm(2026, 11, 23, 8, 30),
            RoutineCalculator.getNextBoundaryTime(ktm(2026, 11, 23, 7, 15), StudentGroup.A),
        )
        assertEquals(
            ktm(2026, 11, 23, 10, 45),
            RoutineCalculator.getNextBoundaryTime(ktm(2026, 11, 23, 10, 5), StudentGroup.A),
        )
        assertEquals(
            ktm(2026, 11, 24, 0, 0),
            RoutineCalculator.getNextBoundaryTime(ktm(2026, 11, 23, 16, 0), StudentGroup.A),
        )
        assertEquals(
            ktm(2026, 11, 29, 0, 0),
            RoutineCalculator.getNextBoundaryTime(ktm(2026, 11, 28, 12, 0), StudentGroup.A),
        )
    }

    @Test
    fun `routine json asset parses cleanly and matches schedule`() {
        val candidates = listOf(
            File("src/main/assets/routine.json"),
            File("app/src/main/assets/routine.json"),
        )
        val jsonFile = candidates.firstOrNull { it.exists() }
        assertNotNull("Expected routine.json asset file to exist", jsonFile)
        val config = RoutineRepository.parseJson(requireNotNull(jsonFile).readText())

        assertEquals("Cosmos College", config.college)
        assertEquals("Semester 3", config.semester)
        assertEquals("Computer AB", config.room)
        assertEquals("2nd Mangsir 2083", config.effectiveFrom)
        assertEquals(5, config.days.size)
        assertEquals(5, RoutineCalculator.classesForDay(DayOfWeek.MONDAY, StudentGroup.A, config).size)
        assertEquals(5, RoutineCalculator.classesForDay(DayOfWeek.FRIDAY, StudentGroup.B, config).size)
    }

    @Test
    fun `toJsonModel round-trips edited routine cleanly`() {
        val base = com.example.domain.DefaultRoutineConfig.config
        val edited = base.copy(room = "Lab 204", semester = "Semester 4")
        val jsonModel = RoutineCalculator.toJsonModel(edited)
        val moshi = com.squareup.moshi.Moshi.Builder()
            .addLast(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
            .build()
        val rawJson = moshi.adapter(com.example.model.RoutineConfigJson::class.java).toJson(jsonModel)
        val reparsed = RoutineRepository.parseJson(rawJson)

        assertEquals("Lab 204", reparsed.room)
        assertEquals("Semester 4", reparsed.semester)
        assertEquals(base.days.size, reparsed.days.size)
        assertEquals(
            RoutineCalculator.classesForDay(DayOfWeek.TUESDAY, StudentGroup.B, base),
            RoutineCalculator.classesForDay(DayOfWeek.TUESDAY, StudentGroup.B, reparsed),
        )
    }
}
