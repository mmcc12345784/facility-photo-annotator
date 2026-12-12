package com.fieldmemo.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.fieldmemo.app.data.NoteRepository
import com.fieldmemo.app.ui.NoteEditorScreen
import com.fieldmemo.app.ui.NoteListScreen
import com.fieldmemo.app.ui.PhotoCaptureScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = NoteRepository(applicationContext)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    val reminderNoteId = intent.getStringExtra("note_id")
                    var cameraPermissionGranted by remember {
                        mutableStateOf(
                            androidx.core.content.ContextCompat.checkSelfPermission(
                                this,
                                Manifest.permission.CAMERA
                            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                        )
                    }
                    val permissionLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestPermission()
                    ) { granted ->
                        cameraPermissionGranted = granted
                        if (granted) {
                            navController.navigate("camera")
                        } else {
                            android.widget.Toast.makeText(
                                this@MainActivity,
                                "사진 촬영을 위해 카메라 권한이 필요합니다.",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                    val notificationPermissionLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestPermission()
                    ) {}

                    LaunchedEffect(Unit) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            androidx.core.content.ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = reminderNoteId?.let { "editor/$it" } ?: "list"
                    ) {
                        composable("list") {
                            NoteListScreen(
                                repository = repository,
                                onCreate = {
                                    if (cameraPermissionGranted) {
                                        navController.navigate("camera")
                                    } else {
                                        permissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                onOpen = { noteId -> navController.navigate("editor/$noteId") }
                            )
                        }
                        composable("camera") {
                            if (cameraPermissionGranted) {
                                PhotoCaptureScreen(
                                    repository = repository,
                                    onBack = { navController.popBackStack() },
                                    onCaptured = { noteId ->
                                        navController.navigate("editor/$noteId") {
                                            popUpTo("list")
                                        }
                                    }
                                )
                            }
                        }
                        composable("editor/{noteId}") { backStackEntry ->
                            val noteId = backStackEntry.arguments?.getString("noteId") ?: ""
                            NoteEditorScreen(
                                repository = repository,
                                noteId = noteId,
                                onBack = { navController.popBackStack("list", false) }
                            )
                        }
                    }
                }
            }
        }
    }
}
