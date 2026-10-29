package com.mks.hackerspaces

import android.content.Context
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.svg.SvgDecoder
import com.google.gson.JsonElement
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Url
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

interface SpaceApiService {
    @GET("https://directory.spaceapi.io/")
    suspend fun getDirectory(): Map<String, String>

    @GET
    suspend fun getSpace(@Url url: String): JsonElement
}

/**
 * Process-wide network singletons. One safe and one "trust everything" variant are kept so
 * toggling the setting never requires rebuilding connection pools for the other one.
 */
object RetrofitInstance {
    private val clients = HashMap<Boolean, OkHttpClient>()
    private val apis = HashMap<Boolean, SpaceApiService>()
    private val imageLoaders = HashMap<Boolean, ImageLoader>()

    private fun createClient(unsafe: Boolean): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)

        if (unsafe) {
            val trustAll = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
            }
            val sslContext = SSLContext.getInstance("TLS")
            sslContext.init(null, arrayOf<TrustManager>(trustAll), java.security.SecureRandom())
            builder.sslSocketFactory(sslContext.socketFactory, trustAll)
            builder.hostnameVerifier { _, _ -> true }
        }

        return builder.build()
    }

    @Synchronized
    fun getClient(unsafe: Boolean): OkHttpClient = clients.getOrPut(unsafe) { createClient(unsafe) }

    @Synchronized
    fun getApi(unsafe: Boolean): SpaceApiService = apis.getOrPut(unsafe) {
        Retrofit.Builder()
            .baseUrl("https://directory.spaceapi.io/")
            .client(getClient(unsafe))
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(SpaceApiService::class.java)
    }

    @Synchronized
    fun getImageLoader(context: Context, unsafe: Boolean): ImageLoader = imageLoaders.getOrPut(unsafe) {
        ImageLoader.Builder(context.applicationContext)
            .components {
                add(SvgDecoder.Factory())
                add(OkHttpNetworkFetcherFactory(callFactory = { getClient(unsafe) }))
            }
            .build()
    }
}
