package com.mks.hackerspaces.ui

import com.mks.hackerspaces.data.SyncState

/** What a list of spaces has to show. Stale data and sync errors go on top of [CONTENT]. */
enum class ListState {
    LOADING,
    /** Nothing stored and the download failed. */
    ERROR,
    /** There are no spaces at all. */
    EMPTY,
    /** There are spaces, but none passes the filters. */
    NO_MATCHES,
    CONTENT,
}

/** [total] is null while the stored data is being read. */
fun listState(total: Int?, matching: Int, sync: SyncState): ListState = when {
    total == null -> ListState.LOADING
    total == 0 && sync.isLoading -> ListState.LOADING
    total == 0 && sync.error != null -> ListState.ERROR
    total == 0 -> ListState.EMPTY
    matching == 0 -> ListState.NO_MATCHES
    else -> ListState.CONTENT
}
