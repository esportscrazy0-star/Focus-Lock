package com.personal.transformos

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast

class TransformDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        TransformStore(context).markDeviceAdminWasEverEnabled()
        enforceDeviceOwnerLockIfAvailable(context)
        Toast.makeText(context, "🔒 Fortress Anti-Uninstall Protection ACTIVE!", Toast.LENGTH_SHORT).show()
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        try {
            VibrationHelper.strongAlert(context)
            // Kick out to Home screen immediately
            val home = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(home)
            // OS-level instant screen lock (works even if Accessibility was killed by Realme!)
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            val comp = ComponentName(context, TransformDeviceAdminReceiver::class.java)
            if (dpm != null && dpm.isAdminActive(comp)) {
                dpm.lockNow()
            }
        } catch (_: Exception) {}
        return "🔒 FORTRESS LOCK: Transformation OS cannot be deactivated during your 6-Month Challenge!"
    }

    companion object {
        fun enforceDeviceOwnerLockIfAvailable(context: Context): Boolean {
            return try {
                val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
                if (dpm.isDeviceOwnerApp(context.packageName)) {
                    val comp = ComponentName(context, TransformDeviceAdminReceiver::class.java)
                    dpm.setUninstallBlocked(comp, context.packageName, true)
                    true
                } else {
                    false
                }
            } catch (_: Exception) {
                false
            }
        }
    }
}
