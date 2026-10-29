package com.mks.hackerspaces

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore

// Last known open/closed status per space, used to detect changes for notifications.
// The file name is kept from earlier versions so existing state is preserved.
val Context.statusDataStore by preferencesDataStore(name = "widget_prefs")
