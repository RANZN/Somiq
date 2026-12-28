package com.ranjan.somiq.benchmark

/**
 * Shared configuration for Somiq Android Macrobenchmarks.
 * Reference: "Benchmark Your Android App: 12 Tests Every Developer Should Run"
 */
object BenchmarkConfig {
    const val PACKAGE_NAME = "com.ranjan.somiq"
    const val DEFAULT_ITERATIONS = 5
    const val TIMEOUT_MS = 10_000L

    object Tags {
        const val CHAT_LIST = "chat_list"
        const val CHAT_NEW_FAB = "chat_new_fab"
        const val NEW_CHAT_SEARCH_INPUT = "new_chat_search_input"
        const val NEW_CHAT_USER_LIST = "new_chat_user_list"
        const val CONVERSATION_MESSAGE_LIST = "conversation_message_list"
        const val CONVERSATION_INPUT = "conversation_input"
        const val CONVERSATION_SEND_BUTTON = "conversation_send_button"
    }
}
