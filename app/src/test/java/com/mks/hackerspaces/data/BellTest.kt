package com.mks.hackerspaces.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BellTest {
    @Test
    fun `a watched space is only on if it can notify`() {
        assertTrue(isBellOn(A, setOf(A), notificationsEnabled = true, canNotify = true))
        assertFalse(isBellOn(A, setOf(A), notificationsEnabled = false, canNotify = true))
        assertFalse(isBellOn(A, setOf(A), notificationsEnabled = true, canNotify = false))
        assertFalse(isBellOn(B, setOf(A), notificationsEnabled = true, canNotify = true))
    }
}
