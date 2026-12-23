package site.fysh.redrocket.utils

import android.content.Context
import android.provider.Settings
import android.text.TextUtils

object PermissionUtils {
    fun isNotificationServiceEnabled(context: Context): Boolean {
        val pkgName = context.packageName
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        if (!TextUtils.isEmpty(flat)) {
            val names = flat.split(":")
            for (name in names) {
                if (name.startsWith("$pkgName/")) {
                    return true
                }
            }
        }
        return false
    }
}
