package com.cover.launcher

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.Process
import android.os.Build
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
    val key: String,
    /** App trong Dual Messenger (khác work profile). isWork vẫn true để mở bằng đúng user. */
    val isDual: Boolean = false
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

    /** Dual Messenger của Samsung dùng user 95-99; máy khác là profile loại CLONE. */
    private fun isDual(user: UserHandle): Boolean {
        if (userIdOf(user) in 95..99) return true
        if (Build.VERSION.SDK_INT >= 35) {
            try {
                val t = launcherApps.getLauncherUserInfo(user)?.userType
                if (t != null && t.contains("CLONE")) return true
            } catch (_: Exception) {
            }
        }
        return false
    }

    fun load(clearCache: Boolean): List<AppItem> {
        if (clearCache) iconCache.clear()
        val me = Process.myUserHandle()
        val out = ArrayList<AppItem>()

        for (user in userManager.userProfiles) {
            val work = user != me
            val dual = work && isDual(user)
            val activities = try {
                launcherApps.getActivityList(null, user)
            } catch (e: Exception) {
                emptyList()
            }
            for (info in activities) {
                if (info.componentName.packageName == ctx.packageName) continue
                val key = "${userIdOf(info.user)}/${info.componentName.flattenToString()}"
                val icon = iconCache.getOrPut(key) { RoundIcon.make(ctx, info.getIcon(0), work, dual) }
                out += AppItem(
                    label = info.label.toString(),
                    component = info.componentName,
                    user = info.user,
                    icon = icon,
                    isWork = work,
                    key = key,
                    isDual = dual
                )
            }
        }

        val collator = Collator.getInstance()
        return out.sortedWith { a, b -> collator.compare(a.label, b.label) }
    }
}
