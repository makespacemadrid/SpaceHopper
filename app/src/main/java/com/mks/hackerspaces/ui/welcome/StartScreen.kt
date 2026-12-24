package com.mks.hackerspaces.ui.welcome

import com.mks.hackerspaces.data.catalog.SourceChoice

/** What the window shows. */
enum class StartScreen {
    /** Still reading: nothing yet, so the selector never flashes past someone who already chose. */
    WAIT,
    /** The first run selector. */
    WELCOME,
    /** The space a widget or notification asked for, alone; the selector comes after it. */
    REQUESTED_SPACE,
    APP,
}

/**
 * @param choice null while the settings are being read.
 * @param opening a widget or notification asked for a space that is still being looked up.
 * @param requested a space is selected; [available] once there is something to show about it.
 */
fun startScreen(choice: SourceChoice?, opening: Boolean, requested: Boolean, available: Boolean): StartScreen = when {
    choice == null -> StartScreen.WAIT
    choice.chosen -> StartScreen.APP
    opening || (requested && !available) -> StartScreen.WAIT
    requested -> StartScreen.REQUESTED_SPACE
    else -> StartScreen.WELCOME
}
