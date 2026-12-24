package com.mks.hackerspaces.data.labs

import com.mks.hackerspaces.data.remote.HttpClients
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface LabResponse {
    /** The stored list is still the published one. */
    data object NotModified : LabResponse
    data class Labs(val labs: List<Lab>, val etag: String?) : LabResponse
}

fun interface LabRemote {
    suspend fun labs(etag: String?): LabResponse
}

class HttpLabRemote(private val io: CoroutineDispatcher = Dispatchers.IO) : LabRemote {
    // About 5.5 MB, sent without compression: far longer than the other requests are allowed
    private val client by lazy {
        HttpClients.get(false).newBuilder().readTimeout(30, TimeUnit.SECONDS).callTimeout(3, TimeUnit.MINUTES).build()
    }

    override suspend fun labs(etag: String?): LabResponse = withContext(io) {
        val request = Request.Builder().url(URL).apply { etag?.let { header("If-None-Match", it) } }.build()
        client.newCall(request).execute().use { response ->
            when {
                response.code == 304 -> LabResponse.NotModified
                !response.isSuccessful -> throw IOException("HTTP ${response.code} from $URL")
                else -> LabResponse.Labs(parseLabs(response.body.charStream()), response.header("ETag"))
            }
        }
    }

    private companion object {
        const val URL = "https://api.fablabs.io/0/labs.json"
    }
}
