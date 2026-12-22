package com.daon.sdk.face.application.camera

import android.annotation.SuppressLint
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import com.daon.sdk.face.YUV
import com.daon.sdk.face.application.R
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class CameraXFragment : CameraFragment() {

    private lateinit var container: ConstraintLayout
    private lateinit var viewFinder: PreviewView

    private var displayId: Int = -1
    private var preview: Preview? = null
    private var imageAnalyzer: ImageAnalysis? = null
    private var camera: Camera? = null
    private var bindGeneration = 0

    /** Blocking camera operations are performed using this executor */
    private lateinit var cameraExecutor: ExecutorService

    override fun onDestroyView() {
        super.onDestroyView()

        bindGeneration++
        // Shut down our background executor
        cameraExecutor.shutdown()
    }

    override fun onCreateView(
            inflater: LayoutInflater,
            container: ViewGroup?,
            savedInstanceState: Bundle?): View? =
            inflater.inflate(R.layout.fragment_camera_x, container, false)

    @SuppressLint("MissingPermission")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        container = view as ConstraintLayout
        viewFinder = container.findViewById(R.id.view_finder)

        viewFinder.implementationMode = PreviewView.ImplementationMode.COMPATIBLE

        // Initialize our background executor
        cameraExecutor = Executors.newSingleThreadExecutor()

        // Wait for the views to be properly laid out
        viewFinder.post {

            // Keep track of the display in which this view is attached
            displayId = viewFinder.display.displayId

            if (hasCameraPermissions())
                bindCameraUseCases()
        }
    }

    override fun onCameraPermissionsGranted() {
        bindCameraUseCases()
    }

    /**
     * Rebind preview and analysis so CameraX target rotation and the shared
     * viewport stay aligned with the display. Without this, landscape frames
     * are scored against a different crop than the user sees.
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::viewFinder.isInitialized && viewFinder.isLaidOut && hasCameraPermissions())
            bindCameraUseCases()
    }


    /** Declare and bind preview, capture and analysis use cases */
    @SuppressLint("UnsafeOptInUsageError")
    private fun bindCameraUseCases() {
        if (!isAdded || !::viewFinder.isInitialized || viewFinder.display == null)
            return

        val rotation = viewFinder.display.rotation
        val generation = ++bindGeneration

        // Bind the CameraProvider to the LifeCycleOwner
        val cameraSelector = CameraSelector.Builder()
                .requireLensFacing(CameraSelector.LENS_FACING_FRONT)
                .build()

        val cameraProviderFuture = ProcessCameraProvider.getInstance(requireContext())
        cameraProviderFuture.addListener({
            if (generation != bindGeneration || !isAdded)
                return@addListener

            // CameraProvider
            val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()

            val resolutionSelectorBuilder = ResolutionSelector.Builder().apply {
                    setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            }

            // Preview
            preview = Preview.Builder()
                    .setResolutionSelector(resolutionSelectorBuilder.build())
                    .setTargetRotation(rotation)
                    .build()
                    .also {
                        it.surfaceProvider = viewFinder.surfaceProvider
                    }

            // ImageAnalysis
            imageAnalyzer = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelectorBuilder.build())
                    .setTargetRotation(rotation)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

            // Set the analyzer with the callback
            // Add delay to make sure the camera is ready. This should avoid dark frames
            // returned by some devices.
            Handler(Looper.getMainLooper()).postDelayed({
                if (generation != bindGeneration)
                    return@postDelayed
                imageAnalyzer?.setAnalyzer(cameraExecutor) { image ->

                    callback.onImageAvailable(YUV(image.image))
                    image.close()
                }
            }, 500)

            // Must unbind the use-cases before rebinding them
            cameraProvider.unbindAll()

            try {
                val viewPort = viewFinder.viewPort
                camera = if (viewPort != null) {
                    cameraProvider.bindToLifecycle(
                            this,
                            cameraSelector,
                            UseCaseGroup.Builder()
                                    .setViewPort(viewPort)
                                    .addUseCase(preview!!)
                                    .addUseCase(imageAnalyzer!!)
                                    .build())
                } else {
                    cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageAnalyzer)
                }

            } catch(exc: Exception) {
                Log.e("DAON", "Use case binding failed", exc)
            }

        }, ContextCompat.getMainExecutor(requireContext()))
    }

}
