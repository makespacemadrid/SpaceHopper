package com.mks.hackerspaces

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val SPACE = "https://a.example.org/api"
private const val NOW = 1_798_000_000_000L
private const val MINUTE = 60_000L

class SchedulingTest {

    @Test
    fun `nothing placed and nothing watched schedules nothing`() {
        assertEquals(
            BackgroundPlan(widgetAlarm = false, notificationWork = false),
            planBackground(hasWidgets = false, notificationsEnabled = false, watched = emptySet())
        )
    }

    @Test
    fun `widgets alone need only the alarm`() {
        assertEquals(
            BackgroundPlan(widgetAlarm = true, notificationWork = false),
            planBackground(hasWidgets = true, notificationsEnabled = false, watched = emptySet())
        )
    }

    @Test
    fun `notifications alone need only the periodic job`() {
        assertEquals(
            BackgroundPlan(widgetAlarm = false, notificationWork = true),
            planBackground(hasWidgets = false, notificationsEnabled = true, watched = setOf(SPACE))
        )
    }

    @Test
    fun `widgets and notifications need both`() {
        assertEquals(
            BackgroundPlan(widgetAlarm = true, notificationWork = true),
            planBackground(hasWidgets = true, notificationsEnabled = true, watched = setOf(SPACE))
        )
    }

    @Test
    fun `no periodic job with the switch off or no space watched`() {
        assertFalse(planBackground(false, notificationsEnabled = false, watched = setOf(SPACE)).notificationWork)
        assertFalse(planBackground(false, notificationsEnabled = true, watched = emptySet()).notificationWork)
    }

    @Test
    fun `a space never tried or tried long ago is refreshed`() {
        assertTrue(needsRefresh(listOf(null), NOW, 10 * MINUTE))
        assertTrue(needsRefresh(listOf(NOW - MINUTE, NOW - 11 * MINUTE), NOW, 10 * MINUTE))
    }

    @Test
    fun `a recent attempt, even a failed one, stops the onUpdate loop`() {
        assertFalse(needsRefresh(listOf(NOW - MINUTE, NOW), NOW, 10 * MINUTE))
    }

    @Test
    fun `with no spaces to show nothing is requested`() {
        assertFalse(needsRefresh(emptyList(), NOW, 10 * MINUTE))
    }

    @Test
    fun `a time in the future means the clock changed`() {
        assertTrue(needsRefresh(listOf(NOW + MINUTE), NOW, 10 * MINUTE))
    }
}
