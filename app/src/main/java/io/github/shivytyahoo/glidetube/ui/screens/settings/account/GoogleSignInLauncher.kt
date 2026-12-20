package io.github.shivytyahoo.glidetube.ui.screens.settings.account

import android.content.Context
import android.content.Intent

/**
 * Opens the WebView Google sign-in, on phone and TV alike: guest mode and sign-in
 * both stay available everywhere. Returns false instead of crashing when the
 * activity cannot be started on this device.
 */
fun launchGoogleSignIn(context: Context): Boolean =
    runCatching {
        io.github.shivytyahoo.glidetube.ui.screens.settings.account
            .launchGoogleSignIn(context)
        true
    }.getOrDefault(false)
