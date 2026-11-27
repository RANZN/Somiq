package com.ranjan.somiq.core.platform

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class AndroidMediaPicker : MediaPicker {

    private var launcher: ActivityResultLauncher<String>? = null
    private var continuation: CancellableContinuation<String?>? = null

    fun register(activity: ComponentActivity) {
        val l = activity.registerForActivityResult(
            ActivityResultContracts.GetContent()
        ) { uri: Uri? ->
            continuation?.resume(uri?.toString())
            continuation = null
        }
        launcher = l
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                if (launcher == l) {
                    launcher = null
                }
                continuation?.resume(null)
                continuation = null
            }
        })
    }

    override suspend fun pickMedia(type: MediaType): String? = suspendCancellableCoroutine { cont ->
        val activeLauncher = launcher
        if (activeLauncher == null) {
            cont.resume(null)
            return@suspendCancellableCoroutine
        }
        continuation?.resume(null)
        continuation = cont

        val mimeType = when (type) {
            MediaType.IMAGE -> "image/*"
            MediaType.VIDEO -> "video/*"
        }

        try {
            activeLauncher.launch(mimeType)
        } catch (e: Exception) {
            continuation = null
            cont.resume(null)
            return@suspendCancellableCoroutine
        }

        cont.invokeOnCancellation {
            continuation = null
        }
    }
}
