package com.mks.hackerspaces.data

import android.content.Context
import com.mks.hackerspaces.data.local.Settings
import com.mks.hackerspaces.data.local.SnapshotStore
import com.mks.hackerspaces.data.remote.HttpSpaceRemote
import kotlinx.coroutines.flow.first
import java.io.File

/** Process-wide instances shared by the activity, the widgets and the worker. */
class AppData private constructor(context: Context) {
    val settings = Settings(context)
    val repository = SpaceRepository(
        // Not backed up: it can always be downloaded again
        store = SnapshotStore(File(context.noBackupFilesDir, "spaces.json")),
        remote = HttpSpaceRemote(),
        unsafeSsl = { settings.unsafeSsl.first() },
        followed = settings::followed,
    )

    companion object {
        @Volatile private var instance: AppData? = null

        fun get(context: Context): AppData = instance ?: synchronized(this) {
            instance ?: AppData(context.applicationContext).also { instance = it }
        }
    }
}
