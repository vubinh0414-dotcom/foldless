package com.cover.launcher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class FolderData(val id: String, var name: String, val keys: MutableList<String>)

/** Lưu app đã ẩn và folder (SharedPreferences). Khóa app có dạng "userId/package/class". */
class LauncherPrefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("layout", Context.MODE_PRIVATE)

    var hidden: Set<String>
        get() = sp.getStringSet(KEY_HIDDEN, null)?.toSet() ?: emptySet()
        set(value) {
            sp.edit().putStringSet(KEY_HIDDEN, value.toSet()).apply()
        }

    /** Thứ tự tự sắp xếp (khóa của app và "folder:id"). Rỗng nghĩa là xếp theo tên. */
    var order: List<String>
        get() = sp.getString(KEY_ORDER, null)?.split("\n")?.filter { it.isNotEmpty() } ?: emptyList()
        set(value) {
            sp.edit().putString(KEY_ORDER, value.joinToString("\n")).apply()
        }

    /** Tự bấm nút ⤢ của Samsung (qua Shizuku) khi app bị letterbox trên màn hình ngoài. */
    var autoExpand: Boolean
        get() = sp.getBoolean(KEY_EXPAND, true)
        set(value) {
            sp.edit().putBoolean(KEY_EXPAND, value).apply()
        }

    fun loadFolders(): MutableList<FolderData> {
        val s = sp.getString(KEY_FOLDERS, null) ?: return mutableListOf()
        return try {
            val arr = JSONArray(s)
            val out = ArrayList<FolderData>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val ks = o.getJSONArray("keys")
                val keys = ArrayList<String>()
                for (j in 0 until ks.length()) keys.add(ks.getString(j))
                out.add(FolderData(o.getString("id"), o.getString("name"), keys))
            }
            out
        } catch (e: Exception) {
            mutableListOf()
        }
    }

    fun saveFolders(list: List<FolderData>) {
        val arr = JSONArray()
        for (f in list) {
            val keys = JSONArray()
            for (k in f.keys) keys.put(k)
            arr.put(JSONObject().put("id", f.id).put("name", f.name).put("keys", keys))
        }
        sp.edit().putString(KEY_FOLDERS, arr.toString()).apply()
    }

    private companion object {
        const val KEY_HIDDEN = "hidden"
        const val KEY_FOLDERS = "folders"
        const val KEY_ORDER = "order"
        const val KEY_EXPAND = "autoExpand"
    }
}
