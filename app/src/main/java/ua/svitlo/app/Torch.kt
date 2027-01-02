package ua.svitlo.app

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

class Torch(val on: Boolean, val toggle: () -> Unit)

/** The phone's flash as a torch; it needs no camera permission. Null on a phone without one. */
@Composable
fun rememberTorch(): Torch? {
    val ctx = LocalContext.current
    val manager = remember { ctx.getSystemService(CameraManager::class.java) }
    val camera = remember {
        runCatching {
            manager.cameraIdList.firstOrNull {
                manager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
    } ?: return null
    var on by remember { mutableStateOf(false) }
    // The torch can also be switched off from the phone's own panel.
    DisposableEffect(camera) {
        val callback = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == camera) on = enabled
            }
        }
        manager.registerTorchCallback(callback, Handler(Looper.getMainLooper()))
        onDispose { manager.unregisterTorchCallback(callback) }
    }
    return Torch(on) { runCatching { manager.setTorchMode(camera, !on) } }
}

@Composable
fun TorchButton(torch: Torch) {
    FilledTonalButton(onClick = torch.toggle, modifier = Modifier.fillMaxWidth()) {
        Text(if (torch.on) "🔦 Вимкнути ліхтарик" else "🔦 Ліхтарик")
    }
}
