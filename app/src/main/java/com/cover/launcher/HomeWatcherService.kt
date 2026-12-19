package com.cover.launcher

import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Theo dõi cửa sổ trên cùng của màn hình ngoài. Khi vuốt home mà Samsung launcher hiện lên
 * thì mở lại Cover Launcher lên đúng màn hình đó.
 *
 * Chỉ đọc tên package của cửa sổ app trên cùng, không đọc nội dung màn hình.
 * Cần quyền "hiển thị trên ứng dụng khác" để Android cho phép mở activity từ nền.
 */
class HomeWatcherService : AccessibilityService() {

    private var lastLaunch = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val all = windowsOnAllDisplays ?: return
        for (i in 0 until all.size()) {
            val displayId = all.keyAt(i)
            if (displayId == Display.DEFAULT_DISPLAY) continue

            val top = all.valueAt(i)
                .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                .maxByOrNull { it.layer } ?: continue
            val pkg = top.root?.packageName?.toString() ?: continue
            if (pkg == packageName) continue

            HomePrefs.seen(this, pkg)

            val isRecents = event.className?.contains("Recents") == true
            if (!isRecents && pkg in HomePrefs.homePackages(this)) {
                relaunch(displayId)
            }
        }
    }

    private fun relaunch(displayId: Int) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastLaunch < 700) return
        lastLaunch = now

        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        val opts = ActivityOptions.makeBasic()
        opts.setLaunchDisplayId(displayId)
        try {
            startActivity(intent, opts.toBundle())
        } catch (e: Exception) {
            Log.w("HomeWatcher", "Không mở lại được launcher: $e")
        }
    }

    override fun onInterrupt() {}
}
