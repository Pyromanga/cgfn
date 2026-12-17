package dev.flowtap

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import dev.flowtap.service.CaptureService
import dev.flowtap.ui.EditorScreen
import dev.flowtap.ui.FlowTheme
import dev.flowtap.ui.HomeScreen

class MainActivity : ComponentActivity() {
    private val projection = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val d = r.data
        if (r.resultCode == Activity.RESULT_OK && d != null) CaptureService.start(this, r.resultCode, d)
    }
    private val notif = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notif.launch(Manifest.permission.POST_NOTIFICATIONS)

        setContent {
            FlowTheme {
                Surface(Modifier.fillMaxSize()) {
                    var editId by remember { mutableStateOf<String?>(null) }
                    BackHandler(enabled = editId != null) { editId = null }
                    val id = editId
                    if (id == null) {
                        HomeScreen(
                            onEdit = { editId = it },
                            requestProjection = {
                                val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                                projection.launch(mpm.createScreenCaptureIntent())
                            }
                        )
                    } else {
                        EditorScreen(id) { editId = null }
                    }
                }
            }
        }
    }
}
