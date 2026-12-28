package com.ranjan.somiq

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.ranjan.somiq.chat.AndroidChatUiProvider
import com.ranjan.somiq.core.platform.AndroidMediaPicker
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    private val mediaPicker: AndroidMediaPicker by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        mediaPicker.register(this)
        setContent {
            App(chatUiProvider = AndroidChatUiProvider)
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
