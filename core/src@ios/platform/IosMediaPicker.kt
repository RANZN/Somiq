package com.ranjan.somiq.core.platform

import kotlin.coroutines.resume
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSItemProvider
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.writeToFile
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerMediaURL
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

class IosMediaPicker(
    private val rootViewController: UIViewController
) : MediaPicker {

    private var delegate: PickerDelegate? = null
    private var phDelegate: MultiPickerDelegate? = null

    override suspend fun pickMedia(type: MediaType): String? = suspendCancellableCoroutine { cont ->
        val picker = UIImagePickerController()
        picker.sourceType = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypePhotoLibrary

        picker.mediaTypes = when (type) {
            MediaType.IMAGE -> listOf("public.image")
            MediaType.VIDEO -> listOf("public.movie")
        }

        delegate = PickerDelegate(cont) {
            delegate = null
        }
        picker.delegate = delegate

        rootViewController.presentViewController(picker, animated = true, completion = null)
    }

    override suspend fun pickMultipleImages(maxCount: Int): List<String> =
        presentPhPicker(
            filter = PHPickerFilter.imagesFilter(),
            maxCount = maxCount,
        )

    override suspend fun pickMultipleMedia(maxCount: Int): List<String> =
        presentPhPicker(
            filter = PHPickerFilter.anyFilterMatchingSubfilters(
                listOf(PHPickerFilter.imagesFilter(), PHPickerFilter.videosFilter())
            ),
            maxCount = maxCount,
        )

    private suspend fun presentPhPicker(
        filter: PHPickerFilter,
        maxCount: Int,
    ): List<String> = suspendCancellableCoroutine { cont ->
        val config = PHPickerConfiguration().apply {
            selectionLimit = maxCount.coerceAtLeast(1).toLong()
            this.filter = filter
        }
        val picker = PHPickerViewController(configuration = config)
        phDelegate = MultiPickerDelegate(cont) {
            phDelegate = null
        }
        picker.delegate = phDelegate
        rootViewController.presentViewController(picker, animated = true, completion = null)
    }

    private class PickerDelegate(
        private val cont: CancellableContinuation<String?>,
        private val onClear: () -> Unit
    ) : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {

        override fun imagePickerController(
            picker: UIImagePickerController,
            didFinishPickingMediaWithInfo: Map<Any?, *>
        ) {
            val url = didFinishPickingMediaWithInfo[UIImagePickerControllerMediaURL] as? NSURL
            val image = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage

            val resultPath = url?.absoluteString ?: saveImageToTemp(image)

            picker.dismissViewControllerAnimated(true) {
                cont.resume(resultPath)
                onClear()
            }
        }

        override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
            picker.dismissViewControllerAnimated(true) {
                cont.resume(null)
                onClear()
            }
        }

        private fun saveImageToTemp(image: UIImage?): String? {
            if (image == null) return null
            val data = UIImageJPEGRepresentation(image, 1.0) ?: return null
            val tempPath = NSTemporaryDirectory() + NSUUID().UUIDString + ".jpg"
            data.writeToFile(tempPath, atomically = true)
            return "file://$tempPath"
        }
    }

    private class MultiPickerDelegate(
        private val cont: CancellableContinuation<List<String>>,
        private val onClear: () -> Unit,
    ) : NSObject(), PHPickerViewControllerDelegateProtocol {

        override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
            val results = didFinishPicking.filterIsInstance<PHPickerResult>()
            picker.dismissViewControllerAnimated(true) {
                if (results.isEmpty()) {
                    cont.resume(emptyList())
                    onClear()
                    return@dismissViewControllerAnimated
                }

                val collected = MutableList<String?>(results.size) { null }
                var remaining = results.size

                results.forEachIndexed { index, item ->
                    val provider = item.itemProvider
                    loadItemRepresentation(provider) { copiedUri ->
                        dispatch_async(dispatch_get_main_queue()) {
                            collected[index] = copiedUri
                            remaining -= 1
                            if (remaining == 0) {
                                cont.resume(collected.filterNotNull())
                                onClear()
                            }
                        }
                    }
                }
            }
        }

        @OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
        private fun loadItemRepresentation(
            provider: NSItemProvider,
            onLoaded: (String?) -> Unit,
        ) {
            val typeId = when {
                provider.hasItemConformingToTypeIdentifier("public.movie") -> "public.movie"
                provider.hasItemConformingToTypeIdentifier("public.image") -> "public.image"
                else -> {
                    onLoaded(null)
                    return
                }
            }
            provider.loadFileRepresentationForTypeIdentifier(typeId) { url, _ ->
                if (url == null) {
                    onLoaded(null)
                    return@loadFileRepresentationForTypeIdentifier
                }
                val ext = url.pathExtension?.takeIf { it.isNotBlank() }
                    ?: if (typeId == "public.movie") "mp4" else "jpg"
                val destPath = NSTemporaryDirectory() + NSUUID().UUIDString + "." + ext
                val destUrl = NSURL.fileURLWithPath(destPath)
                val copied = NSFileManager.defaultManager.copyItemAtURL(url, destUrl, null)
                onLoaded(if (copied) destUrl.absoluteString else null)
            }
        }
    }
}
