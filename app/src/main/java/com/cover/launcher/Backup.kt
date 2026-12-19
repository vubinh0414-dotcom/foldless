package com.cover.launcher

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/** Sao lưu và khôi phục giao diện: app ẩn, folder, thứ tự, tùy chọn và hình nền. */
object Backup {

    fun export(ctx: Context): String {
        val prefs = LauncherPrefs(ctx)
        val o = JSONObject()
        o.put("app", "Foldless")
        o.put("version", 1)
        o.put("hidden", JSONArray(prefs.hidden.toList()))
        o.put("order", JSONArray(prefs.order))
        o.put("autoExpand", prefs.autoExpand)
        val folders = JSONArray()
        for (f in prefs.loadFolders()) {
            folders.put(
                JSONObject().put("id", f.id).put("name", f.name).put("keys", JSONArray(f.keys))
            )
        }
        o.put("folders", folders)
        val wp = Wallpaper.file(ctx)
        if (wp.exists()) o.put("wallpaper", Base64.encodeToString(wp.readBytes(), Base64.NO_WRAP))
        return o.toString()
    }

    /** @return true nếu khôi phục được. */
    fun import(ctx: Context, text: String): Boolean {
        return try {
            val o = JSONObject(text)
            if (o.optString("app") != "Foldless") return false
            val prefs = LauncherPrefs(ctx)

            val hidden = HashSet<String>()
            o.optJSONArray("hidden")?.let { for (i in 0 until it.length()) hidden.add(it.getString(i)) }
            val order = ArrayList<String>()
            o.optJSONArray("order")?.let { for (i in 0 until it.length()) order.add(it.getString(i)) }
            val folders = ArrayList<FolderData>()
            o.optJSONArray("folders")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val f = arr.getJSONObject(i)
                    val ks = f.getJSONArray("keys")
                    val keys = ArrayList<String>()
                    for (j in 0 until ks.length()) keys.add(ks.getString(j))
                    folders.add(FolderData(f.getString("id"), f.getString("name"), keys))
                }
            }

            prefs.hidden = hidden
            prefs.order = order
            prefs.saveFolders(folders)
            prefs.autoExpand = o.optBoolean("autoExpand", true)

            val wp = o.optString("wallpaper", "")
            if (wp.isNotEmpty()) {
                Wallpaper.file(ctx).writeBytes(Base64.decode(wp, Base64.NO_WRAP))
            } else {
                Wallpaper.clear(ctx)
            }
            true
        } catch (e: Exception) {
            false
        }
    }
}
