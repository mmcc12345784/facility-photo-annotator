package com.fieldmemo.app.ui

import android.widget.Toast
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.fieldmemo.app.data.Note
import com.fieldmemo.app.data.NoteRepository
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@Composable
fun PhotoCaptureScreen(
    repository: NoteRepository,
    onBack: () -> Unit,
    onCaptured: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val imageCapture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build() }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PreviewView(ctx).also { previewView ->
                    val providerFuture = ProcessCameraProvider.getInstance(ctx)
                    providerFuture.addListener({
                        val provider = providerFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }
                        provider.unbindAll()
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageCapture
                        )
                    }, ContextCompat.getMainExecutor(ctx))
                }
            }
        )

        androidx.compose.material3.IconButton(
            onClick = onBack,
            modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
        ) {
            Icon(Icons.Default.ArrowBack, contentDescription = "뒤로")
        }

        FloatingActionButton(
            onClick = {
                val photoDir = File(context.filesDir, "photos").apply { mkdirs() }
                val photoFile = File(photoDir, "${System.currentTimeMillis()}.jpg")
                val output = ImageCapture.OutputFileOptions.Builder(photoFile).build()
                imageCapture.takePicture(
                    output,
                    ContextCompat.getMainExecutor(context),
                    object : ImageCapture.OnImageSavedCallback {
                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                            scope.launch {
                                val id = UUID.randomUUID().toString()
                                repository.save(
                                    Note(
                                        id = id,
                                        photoPath = photoFile.absolutePath,
                                        originalPhotoPath = photoFile.absolutePath
                                    )
                                )
                                onCaptured(id)
                            }
                        }
                        override fun onError(exception: ImageCaptureException) {
                            Toast.makeText(context, "사진 촬영에 실패했습니다: ${exception.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                )
            },
            shape = CircleShape,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp).size(76.dp)
        ) {
            Icon(Icons.Default.PhotoCamera, contentDescription = "촬영")
        }
    }
}
