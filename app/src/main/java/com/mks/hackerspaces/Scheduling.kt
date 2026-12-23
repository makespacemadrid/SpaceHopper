package com.mks.hackerspaces

/*
 * What runs in the background and when it is worth asking the network. Pure functions, see
 * docs/DECISIONS/0004-refresco-de-widgets.md.
 */

/**
 * @property widgetAlarm a one-shot, non-wakeup alarm that refreshes the widgets.
 * @property notificationWork a periodic job that looks for spaces opening or closing.
 */
data class BackgroundPlan(val widgetAlarm: Boolean, val notificationWork: Boolean)

fun planBackground(hasWidgets: Boolean, notificationsEnabled: Boolean, watched: Set<String>) = BackgroundPlan(
    widgetAlarm = hasWidgets,
    notificationWork = notificationsEnabled && watched.isNotEmpty(),
)

/**
 * Whether any of the spaces needs to be queried, given when each was last tried (successfully or
 * not; null if never). Failures count: an automatic refresh that is triggered again by its own
 * side effects (as `onUpdate` can be) must not turn into a loop while offline.
 */
fun needsRefresh(lastAttempts: Collection<Long?>, now: Long, maxAgeMs: Long): Boolean =
    lastAttempts.any { it == null || now - it !in 0..maxAgeMs }
