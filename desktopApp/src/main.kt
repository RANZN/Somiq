package com.ranjan.somiq

import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.ranjan.somiq.chat.DesktopChatUiProvider
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.app_name
import com.ranjan.somiq.di.initKoin
import org.jetbrains.compose.resources.stringResource
import java.awt.Dimension
import java.awt.Taskbar
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

private val DesktopDefaultWindowSize = DpSize(1280.dp, 800.dp)
private val DesktopMinimumWindowSize = Dimension(960, 680)

private fun loadDesktopAppIcon(): BufferedImage? = runCatching {
    Thread.currentThread().contextClassLoader
        ?.getResourceAsStream("app_icon.png")
        ?.use(ImageIO::read)
}.getOrNull()

fun main() {
    val desktopIcon = loadDesktopAppIcon()
    if (desktopIcon != null && Taskbar.isTaskbarSupported()) {
        runCatching {
            val taskbar = Taskbar.getTaskbar()
            if (taskbar.isSupported(Taskbar.Feature.ICON_IMAGE)) {
                taskbar.iconImage = desktopIcon
            }
        }
    }

    application {
        initKoin()
        val windowState = rememberWindowState(
            size = DesktopDefaultWindowSize,
            position = WindowPosition.Aligned(Alignment.Center),
        )
        val windowIconPainter = remember(desktopIcon) {
            desktopIcon?.toComposeImageBitmap()?.let(::BitmapPainter)
        }
        Window(
            onCloseRequest = ::exitApplication,
            state = windowState,
            title = stringResource(Res.string.app_name),
            icon = windowIconPainter,
        ) {
            window.minimumSize = DesktopMinimumWindowSize
            App(chatUiProvider = DesktopChatUiProvider)
        }
    }
}
