package com.ranjan.somiq.core.data.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.darwin.Darwin

class IosHttpClientEngineFactory : HttpClientEngineFactory {
    override fun createApiClient(shared: HttpClientConfig<*>.() -> Unit): HttpClient =
        HttpClient(Darwin) {
            shared()
        }

    override fun createRawClient(shared: HttpClientConfig<*>.() -> Unit): HttpClient =
        HttpClient(Darwin) {
            shared()
        }
}

actual fun defaultHttpClientEngineFactory(): HttpClientEngineFactory = IosHttpClientEngineFactory()
