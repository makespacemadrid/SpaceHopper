package com.mks.hackerspaces.data

import android.content.Context
import android.util.Log
import com.mks.hackerspaces.data.labs.HttpLabRemote
import com.mks.hackerspaces.data.labs.LabRepository
import com.mks.hackerspaces.data.labs.LabStore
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
        enabled = { settings.sources.first().spaceApi },
    )
    /** fablabs.io, apart from the rest: only the app on screen asks for it to be refreshed. */
    val labs = LabRepository(
        store = LabStore(File(context.noBackupFilesDir, "fablabs.json"), log = ::logLabs),
        remote = HttpLabRemote(),
        followed = settings::followed,
        log = ::logLabs,
        enabled = { settings.sources.first().fablabs },
    )

    private fun logLabs(message: String) {
        Log.i("Fablabs", message)
    }

    companion object {
        @Volatile private var instance: AppData? = null

        fun get(context: Context): AppData = instance ?: synchronized(this) {
            instance ?: AppData(context.applicationContext).also { instance = it }
        }
    }
}
