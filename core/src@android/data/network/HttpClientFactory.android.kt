package com.ranjan.somiq.core.data.network

import com.chuckerteam.chucker.api.ChuckerInterceptor
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.OkHttpClient

class AndroidHttpClientEngineFactory(
    private val chuckerInterceptor: ChuckerInterceptor? = null,
) : HttpClientEngineFactory {

    override fun createApiClient(shared: HttpClientConfig<*>.() -> Unit): HttpClient =
        HttpClient(OkHttp) {
            if (chuckerInterceptor != null) {
                engine {
                    preconfigured = OkHttpClient.Builder()
                        .addInterceptor(chuckerInterceptor)
                        .build()
                }
            }
            shared()
        }

    override fun createRawClient(shared: HttpClientConfig<*>.() -> Unit): HttpClient =
        HttpClient(OkHttp) {
            shared()
        }
}

actual fun defaultHttpClientEngineFactory(): HttpClientEngineFactory = AndroidHttpClientEngineFactory()
