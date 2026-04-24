package com.example.minorproject.ui.screens.qr

import android.Manifest
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.minorproject.ui.theme.*
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors

@Composable
fun CameraQrScanner(
    onQrCodeScanned: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (hasCameraPermission) {
        // Remember camera provider to properly clean up
        var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

        DisposableEffect(Unit) {
            onDispose {
                try {
                    cameraProvider?.unbindAll()
                } catch (e: Exception) {
                    Log.e("CameraQR", "Error unbinding camera on dispose", e)
                }
            }
        }

        Box(modifier = modifier) {
            val mainHandler = remember { Handler(Looper.getMainLooper()) }

            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx)
                    val executor = Executors.newSingleThreadExecutor()

                    try {
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                        cameraProviderFuture.addListener({
                            try {
                                val provider = cameraProviderFuture.get()
                                cameraProvider = provider

                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }

                                val imageAnalysis = ImageAnalysis.Builder()
                                    .setTargetResolution(Size(1280, 720))
                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                    .build()

                                imageAnalysis.setAnalyzer(executor) { imageProxy ->
                                    try {
                                        val buffer = imageProxy.planes[0].buffer
                                        val bytes = ByteArray(buffer.remaining())
                                        buffer.get(bytes)

                                        val source = PlanarYUVLuminanceSource(
                                            bytes,
                                            imageProxy.width,
                                            imageProxy.height,
                                            0, 0,
                                            imageProxy.width,
                                            imageProxy.height,
                                            false
                                        )

                                        val binaryBitmap = BinaryBitmap(HybridBinarizer(source))

                                        try {
                                            val reader = MultiFormatReader().apply {
                                                setHints(
                                                    mapOf(
                                                        DecodeHintType.POSSIBLE_FORMATS to listOf(
                                                            BarcodeFormat.QR_CODE,
                                                            BarcodeFormat.DATA_MATRIX,
                                                            BarcodeFormat.AZTEC
                                                        ),
                                                        DecodeHintType.TRY_HARDER to true
                                                    )
                                                )
                                            }
                                            val result = reader.decode(binaryBitmap)
                                            // Post callback to main thread to avoid crash
                                            mainHandler.post {
                                                onQrCodeScanned(result.text)
                                            }
                                        } catch (_: NotFoundException) {
                                            // No QR code found in this frame, continue scanning
                                        } catch (e: Exception) {
                                            Log.e("CameraQR", "Decode error", e)
                                        }
                                    } catch (e: Exception) {
                                        Log.e("CameraQR", "Image analysis error", e)
                                    } finally {
                                        imageProxy.close()
                                    }
                                }

                                try {
                                    provider.unbindAll()
                                    provider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        imageAnalysis
                                    )
                                } catch (e: Exception) {
                                    Log.e("CameraQR", "Camera bind error", e)
                                }
                            } catch (e: Exception) {
                                Log.e("CameraQR", "Camera provider init error", e)
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                    } catch (e: Exception) {
                        Log.e("CameraQR", "Camera setup error", e)
                    }

                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )

            // Scan overlay frame
            ScanOverlay()
        }
    } else {
        // No permission
        Box(
            modifier = modifier.background(DarkCard),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = TextMuted, modifier = Modifier.size(48.dp))
                Spacer(modifier = Modifier.height(12.dp))
                Text("Camera permission required", color = TextSecondary, fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    colors = ButtonDefaults.buttonColors(containerColor = ShieldGreen),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Grant Permission")
                }
            }
        }
    }
}

@Composable
fun ScanOverlay() {
    val infiniteTransition = rememberInfiniteTransition(label = "scan_line")
    val scanLineOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scanLine"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Corner markers
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(250.dp)
        ) {
            // Top-left corner
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(40.dp)
                    .border(
                        width = 3.dp,
                        color = ShieldGreen,
                        shape = RoundedCornerShape(topStart = 12.dp)
                    )
            )
            // Top-right corner
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(40.dp)
                    .border(
                        width = 3.dp,
                        color = ShieldGreen,
                        shape = RoundedCornerShape(topEnd = 12.dp)
                    )
            )
            // Bottom-left corner
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .size(40.dp)
                    .border(
                        width = 3.dp,
                        color = ShieldGreen,
                        shape = RoundedCornerShape(bottomStart = 12.dp)
                    )
            )
            // Bottom-right corner
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(40.dp)
                    .border(
                        width = 3.dp,
                        color = ShieldGreen,
                        shape = RoundedCornerShape(bottomEnd = 12.dp)
                    )
            )

            // Scan line
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (250 * scanLineOffset).dp)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(
                        brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                TealAccent,
                                ShieldGreen,
                                TealAccent,
                                Color.Transparent
                            )
                        )
                    )
            )
        }

        // Bottom instruction
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(DarkSurface.copy(alpha = 0.85f))
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Text(
                "Point camera at QR code",
                color = TealAccent,
                fontWeight = FontWeight.Medium,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
