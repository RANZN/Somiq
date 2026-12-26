package com.ranjan.somiq.core.data.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.cio.CIO

class JvmHttpClientEngineFactory : HttpClientEngineFactory {
    override fun createApiClient(shared: HttpClientConfig<*>.() -> Unit): HttpClient =
        HttpClient(CIO) {
            shared()
        }

    override fun createRawClient(shared: HttpClientConfig<*>.() -> Unit): HttpClient =
        HttpClient(CIO) {
            shared()
        }
}

actual fun defaultHttpClientEngineFactory(): HttpClientEngineFactory = JvmHttpClientEngineFactory()
