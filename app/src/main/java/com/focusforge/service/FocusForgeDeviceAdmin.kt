package com.focusforge.service

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast

/**
 * Device admin receiver for uninstall protection.
 * When enabled, the user must deactivate device admin before uninstalling.
 * This is the "strict mode" anti-bypass mechanism.
 */
class FocusForgeDeviceAdmin : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        Log.d("FocusForgeAdmin", "Device admin enabled - uninstall protection active")
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return "Disabling device admin will remove uninstall protection. Are you sure you want to make it easier to bypass your blocks?"
    }

    override fun onDisabled(context: Context, intent: Intent) {
        Log.d("FocusForgeAdmin", "Device admin disabled - uninstall protection removed")
    }
}
