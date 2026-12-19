package com.cover.launcher

import android.content.ComponentName
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

/**
 * Chạy lệnh shell qua Shizuku. Dùng để mở app trên màn hình ngoài bằng
 * `am start --display N`, cách này không bị Samsung chặn bằng popup
 * "Mở điện thoại để tiếp tục" như khi app mình tự gọi startActivity.
 */
object ShizukuShell {
    private const val REQUEST_CODE = 4242

    /** Shizuku đang chạy và đã gửi binder cho app. */
    fun available(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    /** Đã cấp quyền Shizuku cho app này. */
    fun granted(): Boolean = try {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    fun ready(): Boolean = available() && granted()

    fun requestPermission() {
        try {
            Shizuku.requestPermission(REQUEST_CODE)
        } catch (_: Throwable) {
        }
    }

    /**
     * Chạy `sh -c cmd` với quyền shell. Gọi trên luồng nền.
     * Shizuku.newProcess là private từ bản 13 nên gọi bằng reflection.
     * @return (mã thoát, output)
     */
    fun exec(cmd: String): Pair<Int, String> {
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java
        )
        method.isAccessible = true
        val p = method.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process
        val out = p.inputStream.bufferedReader().readText() +
            p.errorStream.bufferedReader().readText()
        return p.waitFor() to out
    }

    /**
     * App trên màn hình ngoài bị Samsung letterbox (letterboxReason=DISPLAY_CUTOUT) cho tới khi bấm nút ⤢.
     * Chờ app lên foreground, nếu đang letterbox thì bấm nút ⤢ (giữa đáy màn hình ngoài 948x1048).
     * Gọi trên luồng nền riêng, có thể mất vài giây.
     */
    fun expandIfLetterboxed(displayId: Int, pkg: String) {
        repeat(8) {
            Thread.sleep(450)
            val out = try {
                exec("dumpsys activity activities | grep -E 'topResumedActivity=|Hist  #0|areBoundsLetterboxed'").second
            } catch (_: Throwable) {
                return
            }
            when (letterboxState(out, pkg)) {
                true -> {
                    try {
                        exec("input -d $displayId tap 489 998")
                    } catch (_: Throwable) {
                    }
                    return
                }
                false -> return
                null -> Unit
            }
        }
    }

    /** true: đang letterbox, false: không, null: app chưa ở foreground hoặc không đọc được. */
    private fun letterboxState(dump: String, pkg: String): Boolean? {
        val lines = dump.lines()
        val top = lines.firstOrNull { it.contains("topResumedActivity=") } ?: return null
        val m = Regex("ActivityRecord\\{(\\w+) u\\d+ ([^/ ]+)/").find(top) ?: return null
        if (m.groupValues[2] != pkg) return null
        val id = m.groupValues[1]
        val i = lines.indexOfFirst { it.contains("Hist  #0") && it.contains("{$id ") }
        if (i < 0) return null
        for (j in i + 1 until minOf(i + 4, lines.size)) {
            if (lines[j].contains("areBoundsLetterboxed")) return lines[j].contains("=true")
        }
        return null
    }

    /** Mở activity trên màn hình displayId. userId khác 0 dùng cho app work profile. */
    fun startOnDisplay(
        displayId: Int,
        component: ComponentName,
        userId: Int,
        fullscreen: Boolean = false
    ): Pair<Int, String> {
        val user = if (userId != 0) "--user $userId " else ""
        // windowingMode 1 = fullscreen
        val mode = if (fullscreen) "--windowingMode 1 " else ""
        return exec("am start ${user}--display $displayId ${mode}-n '${component.flattenToString()}'")
    }
}
