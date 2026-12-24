package com.mks.hackerspaces.ui

import com.mks.hackerspaces.ui.map.firstAnswer
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocationTest {
    @Test
    fun `a provider that has nothing or never answers does not hide the next one`() = runBlocking {
        val asked = mutableListOf<String>()
        val answer = firstAnswer(listOf("silent", "empty", "gps", "never-asked"), timeoutMs = 20) {
            asked += it
            when (it) {
                "silent" -> awaitCancellation()
                "empty" -> null
                else -> it
            }
        }
        assertEquals("gps", answer)
        assertEquals(listOf("silent", "empty", "gps"), asked)
    }

    @Test
    fun `no answer at all`() = runBlocking {
        assertNull(firstAnswer<String, String>(emptyList(), 20) { it })
    }
}
