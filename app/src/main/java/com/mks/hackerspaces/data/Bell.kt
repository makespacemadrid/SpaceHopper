package com.mks.hackerspaces.data

/**
 * A space's bell is only "on" if it can actually notify. A watched space with the global switch
 * off (the default) or without permission is shown off, and tapping it fixes that.
 */
fun isBellOn(spaceUrl: String, watched: Set<String>, notificationsEnabled: Boolean, canNotify: Boolean): Boolean =
    spaceUrl in watched && notificationsEnabled && canNotify
