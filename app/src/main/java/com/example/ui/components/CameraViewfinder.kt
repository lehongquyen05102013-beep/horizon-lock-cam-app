package com.example.ui.components

import android.content.Context
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.sensor.HorizonMath
import com.example.ui.theme.AmberSignal
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class CameraCaptureController(
    private val context: Context,
) {
    internal var imageCapture: ImageCapture? = null

    fun takePhoto(
        onCaptured: (ImageProxy) -> Unit,
        onError: (Exception) -> Unit,
    ) {
        val capture = imageCapture
        if (capture == null) {
            onError(IllegalStateException("Camera chưa sẵn sàng"))
            return
        }
        val executor = ContextCompat.getMainExecutor(context)
        capture.takePicture(
            executor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    onCaptured(image)
                }

                override fun onError(exception: ImageCaptureException) {
                    onError(exception)
                }
            },
        )
    }
}

@Composable
fun CameraViewfinder(
    controller: CameraCaptureController,
    isFrontCamera: Boolean,
    isFlashOn: Boolean,
    rotationDeg: Float,
    maxCropZoom: Float,
    onCameraAvailabilityChanged: (Boolean) -> Unit,
    onCropScaleUpdated: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    val focusScale = remember { Animatable(1.3f) }

    val previewView = remember(context) {
        PreviewView(context).apply {
            // COMPATIBLE mode uses TextureView so smooth Compose graphicsLayer rotation/crop works reliably
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
    }

    LaunchedEffect(isFrontCamera, lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener(
            {
                try {
                    val provider = cameraProviderFuture.get()
                    val selector = if (isFrontCamera) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }

                    if (!provider.hasCamera(selector)) {
                        val fallback = if (isFrontCamera) {
                            CameraSelector.DEFAULT_BACK_CAMERA
                        } else {
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        }
                        if (!provider.hasCamera(fallback)) {
                            onCameraAvailabilityChanged(false)
                            return@addListener
                        }
                    }

                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val imageCapture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()

                    provider.unbindAll()
                    val camera = provider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        imageCapture,
                    )
                    controller.imageCapture = imageCapture
                    boundCamera = camera
                    onCameraAvailabilityChanged(true)
                } catch (_: Exception) {
                    onCameraAvailabilityChanged(false)
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    LaunchedEffect(isFlashOn, boundCamera) {
        val cam = boundCamera ?: return@LaunchedEffect
        if (cam.cameraInfo.hasFlashUnit()) {
            cam.cameraControl.enableTorch(isFlashOn)
        }
    }

    LaunchedEffect(focusPoint) {
        if (focusPoint != null) {
            focusScale.snapTo(1.35f)
            focusScale.animateTo(1f, tween(180))
            delay(900)
            focusPoint = null
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                boundCamera?.cameraControl?.enableTorch(false)
                controller.imageCapture = null
            } catch (_: Exception) {
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val cropScale = HorizonMath.computeHorizonScale(
            frameWidth = widthPx,
            frameHeight = heightPx,
            angleDeg = rotationDeg,
            maxZoom = maxCropZoom,
        )

        LaunchedEffect(cropScale) {
            onCropScaleUpdated(cropScale)
        }

        AndroidView(
            factory = { previewView },
            update = { view ->
                view.setOnTouchListener { v, event ->
                    if (event.action == MotionEvent.ACTION_UP) {
                        val factory = view.meteringPointFactory
                        val point = factory.createPoint(event.x, event.y)
                        val action = FocusMeteringAction.Builder(point)
                            .setAutoCancelDuration(3, TimeUnit.SECONDS)
                            .build()
                        boundCamera?.cameraControl?.startFocusAndMetering(action)
                        focusPoint = Offset(event.x, event.y)
                        v.performClick()
                    }
                    true
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationZ = rotationDeg
                    scaleX = cropScale
                    scaleY = cropScale
                },
        )

        val pt = focusPoint
        AnimatedVisibility(
            visible = pt != null,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(240)),
        ) {
            if (pt != null) {
                val ringSize = 64.dp
                val halfPx = with(density) { (ringSize / 2).toPx() }
                Canvas(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (pt.x - halfPx).roundToInt(),
                                y = (pt.y - halfPx).roundToInt(),
                            )
                        }
                        .size(ringSize)
                        .graphicsLayer {
                            scaleX = focusScale.value
                            scaleY = focusScale.value
                        },
                ) {
                    drawCircle(
                        color = AmberSignal,
                        style = Stroke(width = 1.8.dp.toPx()),
                    )
                    drawCircle(
                        color = AmberSignal.copy(alpha = 0.8f),
                        radius = 2.5.dp.toPx(),
                    )
                }
            }
        }
    }
}
