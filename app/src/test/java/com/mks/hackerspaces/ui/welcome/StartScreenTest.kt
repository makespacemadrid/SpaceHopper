package com.mks.hackerspaces.ui.welcome

import com.mks.hackerspaces.data.catalog.SourceChoice
import com.mks.hackerspaces.data.catalog.Sources
import org.junit.Assert.assertEquals
import org.junit.Test

class StartScreenTest {
    private val pending = SourceChoice(Sources(), chosen = false)
    private val chosen = SourceChoice(Sources(), chosen = true)

    private fun screen(choice: SourceChoice?, opening: Boolean = false, requested: Boolean = false, available: Boolean = false) =
        startScreen(choice, opening, requested, available)

    @Test
    fun `nothing is shown while the settings are read`() {
        assertEquals(StartScreen.WAIT, screen(null))
        assertEquals(StartScreen.WAIT, screen(null, requested = true, available = true))
    }

    @Test
    fun `the selector is shown only until the user chooses`() {
        assertEquals(StartScreen.WELCOME, screen(pending))
        assertEquals(StartScreen.APP, screen(chosen))
        assertEquals(StartScreen.APP, screen(chosen, opening = true))
        assertEquals(StartScreen.APP, screen(chosen, requested = true))
    }

    @Test
    fun `a space asked for by a widget or notification goes first`() {
        assertEquals(StartScreen.WAIT, screen(pending, opening = true))
        assertEquals(StartScreen.WAIT, screen(pending, requested = true))
        assertEquals(StartScreen.REQUESTED_SPACE, screen(pending, requested = true, available = true))
    }
}
