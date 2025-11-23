package com.example.kameraku

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import coil.compose.rememberAsyncImagePainter
import kotlinx.coroutines.suspendCancellableCoroutine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                CameraKuScreen()
            }
        }
    }
}

/**
 * High-level Composable screen that:
 * - requests permission
 * - shows PreviewView (AndroidView)
 * - binds camera (preview + imageCapture)
 * - offers buttons to take photo, switch camera, toggle torch
 * - shows last saved thumbnail
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraKuScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // permission state
    val permissions = remember {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            listOf(Manifest.permission.CAMERA, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            listOf(Manifest.permission.CAMERA)
        }
    }
    var hasPermissions by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissionsMap ->
        hasPermissions = permissionsMap.values.all { it }
    }
    LaunchedEffect(Unit) {
        launcher.launch(permissions.toTypedArray())
    }

    // preview view ref and camera state
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var lensFacing by remember { mutableStateOf(CameraSelector.DEFAULT_BACK_CAMERA) }
    var isTorchOn by remember { mutableStateOf(false) }

    // last saved photo uri for thumbnail
    var lastSavedUri by remember { mutableStateOf<Uri?>(null) }

    // Bind camera when previewView becomes available, lensFacing changes, or permissions are granted
    LaunchedEffect(previewView, lensFacing, hasPermissions) {
        val pv = previewView
        if (pv != null && hasPermissions) {
            val provider = getCameraProvider(context)
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(pv.surfaceProvider) }
            val ic = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()
            imageCapture = ic

            try {
                provider.unbindAll()
                val boundCamera = provider.bindToLifecycle(lifecycleOwner, lensFacing, preview, ic)
                camera = boundCamera
                // sync torch state
                boundCamera.cameraControl.enableTorch(isTorchOn)
            } catch (e: Exception) {
                Log.e("CameraKu", "bind failed: ${e.message}", e)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("KameraKu") })
        },
        content = { inner ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (!hasPermissions) {
                        Text("Permissions are required to use the camera.", modifier = Modifier.padding(16.dp))
                    } else {
                        AndroidView(factory = { ctx ->
                            PreviewView(ctx).apply {
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                                post { previewView = this } // notify when ready
                            }
                        }, modifier = Modifier.fillMaxSize())
                    }
                }

                // Controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Toggle torch
                    Button(onClick = {
                        isTorchOn = !isTorchOn
                        camera?.cameraControl?.enableTorch(isTorchOn)
                    }) {
                        Text(if (isTorchOn) "Torch ON" else "Torch OFF")
                    }

                    // Switch camera
                    Button(onClick = {
                        lensFacing = if (lensFacing == CameraSelector.DEFAULT_BACK_CAMERA)
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        else CameraSelector.DEFAULT_BACK_CAMERA
                    }) {
                        Text("Switch")
                    }

                    // Take photo
                    Button(onClick = {
                        if (!hasPermissions) {
                            Toast.makeText(context, "Permissions not granted.", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        imageCapture?.let {
                            takePhoto(context, it) { uri ->
                                lastSavedUri = uri
                            }
                        } ?: run {
                            Log.e("CameraKu", "ImageCapture not ready")
                            Toast.makeText(context, "Camera not ready.", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Text("Ambil Foto")
                    }
                }

                // Thumbnail bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (lastSavedUri != null) {
                        Image(
                            painter = rememberAsyncImagePainter(lastSavedUri),
                            contentDescription = "Thumbnail",
                            modifier = Modifier
                                .size(80.dp)
                                .clickable { /* could open in full screen */ }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("No photo")
                        }
                    }

                    // instructions area
                    Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("Tekan Ambil Foto untuk menyimpan ke galeri.")
                        Text("Folder default: DCIM/Camera")
                    }
                }
            }
        }
    )
}

/** Helper to get camera provider as suspend */
suspend fun getCameraProvider(context: Context): ProcessCameraProvider = suspendCancellableCoroutine { cont ->
    val f = ProcessCameraProvider.getInstance(context)
    f.addListener({
        cont.resume(f.get())
    }, ContextCompat.getMainExecutor(context))
}

/** Save photo to MediaStore (DCIM/Camera) */
fun takePhoto(context: Context, imageCapture: ImageCapture, onSaved: (Uri) -> Unit) {
    val filename = "IMG_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.jpg"
    val contentValues = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
        put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Camera")
        }
    }

    val outputOptions = ImageCapture.OutputFileOptions.Builder(
        context.contentResolver,
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        contentValues
    ).build()

    imageCapture.takePicture(
        outputOptions,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                val savedUri = outputFileResults.savedUri ?: return
                Log.d("CameraKu", "Saved to $savedUri")
                onSaved(savedUri)
            }

            override fun onError(exception: ImageCaptureException) {
                Log.e("CameraKu", "Error saving image: ${exception.message}", exception)
                Toast.makeText(context, "Gagal menyimpan foto: ${exception.message}", Toast.LENGTH_SHORT).show()
            }
        }
    )
}
