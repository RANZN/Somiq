package com.ranjan.somiq

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.app_name
import com.ranjan.somiq.chat.DesktopChatUiProvider
import com.ranjan.somiq.di.initKoin
import org.jetbrains.compose.resources.stringResource
import java.awt.Dimension

private val DesktopDefaultWindowSize = DpSize(1280.dp, 800.dp)
private val DesktopMinimumWindowSize = Dimension(960, 680)

fun main() = application {
    initKoin()
    val windowState = rememberWindowState(
        size = DesktopDefaultWindowSize,
        position = WindowPosition.Aligned(Alignment.Center),
    )
    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = stringResource(Res.string.app_name),
    ) {
        window.minimumSize = DesktopMinimumWindowSize
        App(chatUiProvider = DesktopChatUiProvider)
    }
}
