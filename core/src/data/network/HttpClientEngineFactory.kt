package com.ranjan.somiq.core.data.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig

interface HttpClientEngineFactory {
    fun createApiClient(shared: HttpClientConfig<*>.() -> Unit): HttpClient
    fun createRawClient(shared: HttpClientConfig<*>.() -> Unit): HttpClient
}

expect fun defaultHttpClientEngineFactory(): HttpClientEngineFactory
