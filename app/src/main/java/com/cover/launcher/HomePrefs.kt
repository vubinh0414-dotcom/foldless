package com.cover.launcher

import android.content.Context

/**
 * Lưu danh sách package được coi là "launcher Samsung trên màn hình ngoài".
 * Khi một package trong danh sách này nằm trên cùng ở màn hình ngoài thì
 * HomeWatcherService sẽ mở lại Cover Launcher.
 */
object HomePrefs {
    private const val FILE = "home"
    private const val KEY_HOME = "home_pkgs"
    private const val KEY_RECENT = "recent_pkgs"
    private const val MAX_RECENT = 10

    // Mặc định: One UI Home. Chỉ có tác dụng trên màn hình ngoài nên không ảnh hưởng màn hình trong.
    val DEFAULT_HOME = setOf("com.sec.android.app.launcher")

    private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun homePackages(c: Context): Set<String> =
        sp(c).getStringSet(KEY_HOME, null)?.toSet() ?: DEFAULT_HOME

    fun setHome(c: Context, pkg: String, on: Boolean) {
        val cur = homePackages(c).toMutableSet()
        if (on) cur += pkg else cur -= pkg
        sp(c).edit().putStringSet(KEY_HOME, cur).apply()
    }

    /** Ghi nhớ package vừa nằm trên cùng ở màn hình ngoài (mới nhất đứng đầu). */
    fun seen(c: Context, pkg: String) {
        val list = recent(c).toMutableList()
        if (list.firstOrNull() == pkg) return
        list.remove(pkg)
        list.add(0, pkg)
        while (list.size > MAX_RECENT) list.removeAt(list.size - 1)
        sp(c).edit().putString(KEY_RECENT, list.joinToString(",")).apply()
    }

    fun recent(c: Context): List<String> =
        sp(c).getString(KEY_RECENT, "")?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
}
