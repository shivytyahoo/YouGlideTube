package io.github.shivytyahoo.glidetube.utils

import android.content.Context
import android.content.Intent
import android.widget.Toast
import io.github.shivytyahoo.glidetube.R

/**
 * Starts an external intent (browser, share sheet, system settings) without
 * crashing or silently doing nothing when no app on this device can handle it —
 * a TV may have no browser, share target or settings page for the action.
 * The user is told instead.
 */
fun launchExternalSafely(
    context: Context,
    intent: Intent,
): Boolean =
    runCatching {
        context.startActivity(intent)
        true
    }.getOrElse {
        Toast.makeText(context, R.string.no_app_for_action, Toast.LENGTH_SHORT).show()
        false
    }

/** Runs a storage-access-framework launch with the same honest fallback. */
fun launchSafSafely(
    context: Context,
    launch: () -> Unit,
): Boolean =
    runCatching {
        launch()
        true
    }.getOrElse {
        Toast.makeText(context, R.string.no_file_picker, Toast.LENGTH_SHORT).show()
        false
    }
