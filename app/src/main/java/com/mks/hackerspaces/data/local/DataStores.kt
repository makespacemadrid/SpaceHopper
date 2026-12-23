package com.mks.hackerspaces.data.local

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore

// The file names are kept from earlier versions so existing state is preserved. A file must have a
// single DataStore instance per process, hence both delegates live here.
internal val Context.settingsDataStore by preferencesDataStore(name = "settings")

// Last known open/closed status per space, used to detect changes for notifications.
val Context.statusDataStore by preferencesDataStore(name = "widget_prefs")
