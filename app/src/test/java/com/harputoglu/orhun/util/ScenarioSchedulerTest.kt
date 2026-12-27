package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

class ScenarioSchedulerTest {

    @Test
    fun weeklyTriggerSkipsWeekend() {
        // Vendredi 25 décembre 2026, 10:00.
        val now = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.DECEMBER, 25, 10, 0)
        }
        val next = ScenarioScheduler.nextWeeklyTrigger("1,2,3,4,5|07:00", now)
        assertNotNull(next)
        val cal = Calendar.getInstance().apply { timeInMillis = next!! }
        assertEquals(Calendar.MONDAY, cal.get(Calendar.DAY_OF_WEEK))
        assertEquals(7, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, cal.get(Calendar.MINUTE))
    }

    @Test
    fun weeklyTriggerChoosesNextSelectedTimeSameDay() {
        // Vendredi 25 décembre 2026, 06:00 : 07:00 est encore à venir.
        val now = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.DECEMBER, 25, 6, 0)
        }
        val next = ScenarioScheduler.nextWeeklyTrigger("1,2,3,4,5|07:00,08:00,09:00", now)
        assertNotNull(next)
        val cal = Calendar.getInstance().apply { timeInMillis = next!! }
        assertEquals(Calendar.FRIDAY, cal.get(Calendar.DAY_OF_WEEK))
        assertEquals(7, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(25, cal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun weeklyTriggerNearCurrentTimeFiresSameDay() {
        // Samedi 26 décembre 2026, 15:40:30 : l'heure proche 15:42 doit partir aujourd'hui.
        val now = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.DECEMBER, 26, 15, 40, 30)
        }
        val next = ScenarioScheduler.nextWeeklyTrigger("1,2,3,4,5,6,7|15:42", now)
        assertNotNull(next)
        val cal = Calendar.getInstance().apply { timeInMillis = next!! }
        assertEquals(26, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(15, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(42, cal.get(Calendar.MINUTE))
        assertEquals(0, cal.get(Calendar.SECOND))
    }

    @Test
    fun weeklyTriggerAlreadyPassedGoesToNextDay() {
        val now = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.DECEMBER, 26, 15, 42, 10)
        }
        val next = ScenarioScheduler.nextWeeklyTrigger("1,2,3,4,5,6,7|15:42", now)
        assertNotNull(next)
        val cal = Calendar.getInstance().apply { timeInMillis = next!! }
        assertEquals(27, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(15, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(42, cal.get(Calendar.MINUTE))
    }

    @Test
    fun invalidWeeklyScheduleHasNoTrigger() {
        assertNull(ScenarioScheduler.nextWeeklyTrigger("|07:00"))
        assertNull(ScenarioScheduler.nextWeeklyTrigger("1,2,3|"))
    }
}
