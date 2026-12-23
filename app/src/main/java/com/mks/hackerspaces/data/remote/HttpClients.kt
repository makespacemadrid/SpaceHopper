package com.mks.hackerspaces.data.remote

import android.content.Context
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.svg.SvgDecoder
import okhttp3.OkHttpClient
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Process-wide network singletons. One safe and one "trust everything" variant are kept so
 * toggling the setting never requires rebuilding connection pools for the other one.
 */
object HttpClients {
    private val clients = HashMap<Boolean, OkHttpClient>()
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
    fun get(unsafe: Boolean): OkHttpClient = clients.getOrPut(unsafe) { createClient(unsafe) }

    @Synchronized
    fun imageLoader(context: Context, unsafe: Boolean): ImageLoader = imageLoaders.getOrPut(unsafe) {
        ImageLoader.Builder(context.applicationContext)
            .components {
                add(SvgDecoder.Factory())
                add(OkHttpNetworkFetcherFactory(callFactory = { get(unsafe) }))
            }
            .build()
    }
}
