package io.github.shivytyahoo.glidetube.ui.screens.car

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** Whether the phone is in car mode, i.e. connected to Android Auto. */
internal fun isCarMode(context: Context): Boolean {
    val uiModeManager = context.getSystemService(UiModeManager::class.java) ?: return false
    return uiModeManager.currentModeType == Configuration.UI_MODE_TYPE_CAR
}

/**
 * Car-mode state, re-checked every time the screen resumes, so connecting or
 * disconnecting the car while the screen is in the background updates the UI.
 */
@Composable
internal fun rememberIsCarConnected(): Boolean {
    val context = LocalContext.current
    var isCarConnected by remember { mutableStateOf(isCarMode(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    isCarConnected = isCarMode(context)
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return isCarConnected
}
