package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.RoutineRepository
import java.time.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Cosmos Routine", appName)
    }

    @Test
    fun `load routine json asset accurately`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val routine = RoutineRepository.getRoutine(context)
        assertEquals("Cosmos College", routine.college)
        assertEquals("Semester 3", routine.semester)
        assertEquals("Computer AB", routine.room)
        assertEquals("2nd Mangsir 2083", routine.effectiveFrom)
        assertEquals(5, routine.days.size)
        assertEquals(6, routine.days[DayOfWeek.MONDAY]?.size)
        assertEquals(7, routine.days[DayOfWeek.TUESDAY]?.size)
        assertEquals(5, routine.days[DayOfWeek.THURSDAY]?.size)
    }
}
