package com.poweriptv.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Ziel von portiva://auth-done nach "Mit ChatGPT anmelden": holt das laufende Portiva wieder nach vorne
 * (ohne zweite Instanz) und schliesst sich sofort.
 */
class AuthReturnActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val launch = packageManager.getLaunchIntentForPackage(packageName)
            ?: packageManager.getLeanbackLaunchIntentForPackage(packageName)
        launch?.let { runCatching { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)) } }
        finish()
    }
}
