package com.ranjan.somiq.core.data.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.cio.CIO

actual fun createHttpClient(shared: HttpClientConfig<*>.() -> Unit): HttpClient {
    return HttpClient(CIO) {
        shared()
    }
}

actual fun createRawHttpClient(shared: HttpClientConfig<*>.() -> Unit): HttpClient {
    return HttpClient(CIO) {
        shared()
    }
}

