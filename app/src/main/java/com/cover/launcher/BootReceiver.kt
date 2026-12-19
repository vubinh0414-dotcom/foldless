package com.cover.launcher

import android.app.ActivityOptions
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.view.Display

/**
 * Best effort: sau khi khởi động lại, tự mở launcher lên màn hình ngoài.
 * Cần quyền "hiển thị trên ứng dụng khác" (SYSTEM_ALERT_WINDOW) cấp qua adb thì Android mới
 * cho start activity từ nền. Nếu bị chặn thì lỗi được nuốt, mở tay bằng adb như lần đầu.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val dm = context.getSystemService(DisplayManager::class.java)
        val target = dm.displays.firstOrNull { it.displayId != Display.DEFAULT_DISPLAY } ?: return

        val launch = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opts = ActivityOptions.makeBasic()
        opts.setLaunchDisplayId(target.displayId)
        try {
            context.startActivity(launch, opts.toBundle())
        } catch (_: Exception) {
        }
    }
}
