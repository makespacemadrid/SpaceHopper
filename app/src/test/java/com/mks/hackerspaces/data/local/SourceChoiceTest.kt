package com.mks.hackerspaces.data.local

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mks.hackerspaces.data.catalog.SourceChoice
import com.mks.hackerspaces.data.catalog.Sources
import com.mks.hackerspaces.data.labs.LabRepository
import com.mks.hackerspaces.data.labs.LabStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class SourceChoiceTest {
    @get:Rule val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val store by lazy {
        PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "settings.preferences_pb") }
    }
    private val settings by lazy { Settings(store) }

    private val spaceApi = booleanPreferencesKey("source_spaceapi")
    private val fablabs = booleanPreferencesKey("source_fablabs")

    @After
    fun close() = scope.cancel()

    @Test
    fun `a clean install has both sources marked and nothing chosen`() = runBlocking {
        assertEquals(SourceChoice(Sources(), chosen = false), settings.sourceChoice.first())
    }

    @Test
    fun `updating without having touched the sources asks, and keeps everything else`() = runBlocking {
        val favorites = stringPreferencesKey("favorites")
        store.edit { it[favorites] = """["https://example.org/api"]""" }

        assertEquals(false, settings.sourceChoice.first().chosen)
        settings.chooseSources(Sources(fablabs = false))

        assertEquals(setOf("https://example.org/api"), settings.favorites.first())
    }

    @Test
    fun `sources changed in Settings by an earlier version count as chosen`() = runBlocking {
        store.edit {
            it[spaceApi] = true
            it[fablabs] = false
        }
        assertEquals(SourceChoice(Sources(fablabs = false), chosen = true), settings.sourceChoice.first())
    }

    @Test
    fun `confirming saves in the keys of Settings`() = runBlocking {
        settings.chooseSources(Sources(spaceApi = false))

        val saved = store.data.first()
        assertEquals(false, saved[spaceApi])
        assertEquals(true, saved[fablabs])
        assertEquals(true, saved[booleanPreferencesKey("sources_chosen")])
        assertEquals(SourceChoice(Sources(spaceApi = false), chosen = true), settings.sourceChoice.first())
    }

    @Test
    fun `fablabs io is not asked before the user chooses`() = runBlocking {
        var requests = 0
        val labs = LabRepository(
            store = LabStore(File(folder.root, "fablabs.json"), Dispatchers.Unconfined),
            remote = { requests++; throw IOException("offline") },
            followed = { emptySet() },
            enabled = settings::fetchesLabs,
        )

        labs.refreshIfDue()
        assertEquals(0, requests)

        // Skipping must not count as a failed attempt: it downloads right after confirming
        settings.chooseSources(Sources())
        labs.refreshIfDue()
        assertEquals(1, requests)
    }

    @Test
    fun `fablabs io is not asked if it was left out`() = runBlocking {
        settings.chooseSources(Sources(fablabs = false))
        assertEquals(false, settings.fetchesLabs())
    }
}
