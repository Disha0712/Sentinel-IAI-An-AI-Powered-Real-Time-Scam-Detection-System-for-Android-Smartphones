package com.example.minorproject.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.minorproject.auth.SessionManager

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {

            Log.i("BootReceiver", "Boot completed — SentinelX ready")

            // The AccessibilityService restarts automatically via system
            // if user has already granted accessibility permission.
            // No manual start needed.

            // However, if user is not logged in, we don't want to run detection
            if (!SessionManager.isLoggedIn() || !SessionManager.isEmailVerified()) {
                Log.w("BootReceiver", "User not authenticated — detection will not run")
            }
        }
    }
}
