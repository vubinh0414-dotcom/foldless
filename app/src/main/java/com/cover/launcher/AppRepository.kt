package com.cover.launcher

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import java.text.Collator

data class AppItem(
    val label: String,
    val component: ComponentName,
    val user: UserHandle,
    val icon: Drawable,
    val isWork: Boolean,
    /** "userId/package/class", dùng để lưu app đã ẩn và folder. */
    val key: String
)

/**
 * Liệt kê app của TẤT CẢ profile cùng nhóm (main + work profile...) bằng LauncherApps.
 * Icon được vẽ lại thành hình tròn, app work có huy hiệu cặp táp.
 * Chỉ gọi từ một luồng nền duy nhất (cache không đồng bộ hóa).
 */
class AppRepository(private val ctx: Context) {

    private val launcherApps = ctx.getSystemService(LauncherApps::class.java)
    private val userManager = ctx.getSystemService(UserManager::class.java)
    private val iconCache = HashMap<String, Drawable>()

    fun load(clearCache: Boolean): List<AppItem> {
        if (clearCache) iconCache.clear()
        val me = Process.myUserHandle()
        val out = ArrayList<AppItem>()

        for (user in userManager.userProfiles) {
            val work = user != me
            val activities = try {
                launcherApps.getActivityList(null, user)
            } catch (e: Exception) {
                emptyList()
            }
            for (info in activities) {
                if (info.componentName.packageName == ctx.packageName) continue
                val key = "${userIdOf(info.user)}/${info.componentName.flattenToString()}"
                val icon = iconCache.getOrPut(key) { RoundIcon.make(ctx, info.getIcon(0), work) }
                out += AppItem(
                    label = info.label.toString(),
                    component = info.componentName,
                    user = info.user,
                    icon = icon,
                    isWork = work,
                    key = key
                )
            }
        }

        val collator = Collator.getInstance()
        return out.sortedWith { a, b -> collator.compare(a.label, b.label) }
    }
}
