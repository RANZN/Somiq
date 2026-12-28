package com.ranjan.somiq.core.platform

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class AndroidMediaPicker : MediaPicker {

    private var launcher: ActivityResultLauncher<String>? = null
    private var multiMediaLauncher: ActivityResultLauncher<PickVisualMediaRequest>? = null
    private var continuation: CancellableContinuation<String?>? = null
    private var multiContinuation: CancellableContinuation<List<String>>? = null

    fun register(activity: ComponentActivity) {
        val l = activity.registerForActivityResult(
            ActivityResultContracts.GetContent()
        ) { uri: Uri? ->
            continuation?.resume(uri?.toString())
            continuation = null
        }
        val multi = activity.registerForActivityResult(
            ActivityResultContracts.PickMultipleVisualMedia(10)
        ) { uris: List<Uri> ->
            multiContinuation?.resume(uris.map { it.toString() })
            multiContinuation = null
        }
        launcher = l
        multiMediaLauncher = multi
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                if (launcher == l) {
                    launcher = null
                }
                if (multiMediaLauncher == multi) {
                    multiMediaLauncher = null
                }
                continuation?.resume(null)
                continuation = null
                multiContinuation?.resume(emptyList())
                multiContinuation = null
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
        } catch (_: Exception) {
            continuation = null
            cont.resume(null)
            return@suspendCancellableCoroutine
        }

        cont.invokeOnCancellation {
            continuation = null
        }
    }

    override suspend fun pickMultipleImages(maxCount: Int): List<String> =
        launchMultiVisualPicker(
            visualMediaType = ActivityResultContracts.PickVisualMedia.ImageOnly,
            fallbackType = MediaType.IMAGE,
            maxCount = maxCount,
        )

    override suspend fun pickMultipleMedia(maxCount: Int): List<String> =
        launchMultiVisualPicker(
            visualMediaType = ActivityResultContracts.PickVisualMedia.ImageAndVideo,
            fallbackType = MediaType.IMAGE,
            maxCount = maxCount,
        )

    private suspend fun launchMultiVisualPicker(
        visualMediaType: ActivityResultContracts.PickVisualMedia.VisualMediaType,
        fallbackType: MediaType,
        maxCount: Int,
    ): List<String> {
        if (maxCount <= 1) {
            return listOfNotNull(pickMedia(fallbackType))
        }
        val activeLauncher = multiMediaLauncher ?: return listOfNotNull(pickMedia(fallbackType))
        return suspendCancellableCoroutine { cont ->
            multiContinuation?.resume(emptyList())
            multiContinuation = cont
            try {
                activeLauncher.launch(PickVisualMediaRequest(visualMediaType))
            } catch (_: Exception) {
                multiContinuation = null
                cont.resume(emptyList())
                return@suspendCancellableCoroutine
            }

            cont.invokeOnCancellation {
                multiContinuation = null
            }
        }.take(maxCount)
    }
}
