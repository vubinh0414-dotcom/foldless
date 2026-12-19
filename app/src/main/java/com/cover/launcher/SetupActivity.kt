package com.cover.launcher

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

/** Màn hình cài đặt: trạng thái Shizuku và hình nền. */
class SetupActivity : AppCompatActivity() {

    private lateinit var content: LinearLayout

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val app = applicationContext
            Thread {
                val ok = Wallpaper.save(app, uri)
                runOnUiThread {
                    Toast.makeText(
                        this@SetupActivity,
                        if (ok) "Đã đặt hình nền" else "Không đọc được ảnh",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }.start()
        }
    }

    private val createBackup = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val app = applicationContext
            Thread {
                val ok = try {
                    app.contentResolver.openOutputStream(uri, "wt")?.use {
                        it.write(Backup.export(app).toByteArray())
                    } != null
                } catch (e: Exception) {
                    false
                }
                runOnUiThread { toast(if (ok) "Đã sao lưu giao diện" else "Không ghi được file") }
            }.start()
        }
    }

    private val restoreBackup = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val app = applicationContext
            Thread {
                val ok = try {
                    val text = app.contentResolver.openInputStream(uri)?.use {
                        it.readBytes().toString(Charsets.UTF_8)
                    }
                    text != null && Backup.import(app, text)
                } catch (e: Exception) {
                    false
                }
                runOnUiThread {
                    toast(if (ok) "Đã khôi phục, mở lại màn hình chính để thấy" else "File sao lưu không hợp lệ")
                    render()
                }
            }.start()
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(32))
        }
        setContentView(ScrollView(this).apply { addView(content) })
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        content.removeAllViews()

        addText("Foldless: cài đặt", 20f, bold = true)

        addText("Shizuku (mở app bị Samsung chặn trên màn hình ngoài)", 16f, bold = true)
        addText(status("Shizuku đang chạy", ShizukuShell.available()), 15f)
        addText(status("Đã cấp quyền Shizuku cho Foldless", ShizukuShell.granted()), 15f)
        addButton("Cấp quyền Shizuku") { ShizukuShell.requestPermission() }
        addText(
            "Cài Shizuku, bật Gỡ lỗi không dây rồi khởi động Shizuku trong app đó (không cần máy tính). " +
                "Shizuku dừng khi tắt Developer options và sau mỗi lần khởi động lại máy.",
            12f, dim = true
        )

        addText("Màn hình ngoài", 16f, bold = true)
        val prefs = LauncherPrefs(this)
        addButton("Tự bấm nút ⤢ (full màn): " + if (prefs.autoExpand) "BẬT" else "TẮT") {
            prefs.autoExpand = !prefs.autoExpand
            render()
        }
        addText(
            "Khi app bị Samsung thu nhỏ (dải đen ở đáy), Foldless tự bấm nút ⤢ giúp. Cần Shizuku.",
            12f, dim = true
        )

        addText("Sao lưu giao diện", 16f, bold = true)
        addButton("Sao lưu ra file") { createBackup.launch("foldless-backup.json") }
        addButton("Khôi phục từ file") { restoreBackup.launch(arrayOf("application/json", "*/*")) }
        addText(
            "Lưu app đã ẩn, folder, thứ tự sắp xếp, hình nền và tùy chọn. Khôi phục sẽ ghi đè giao diện hiện tại.",
            12f, dim = true
        )

        addText("Hình nền", 16f, bold = true)
        addButton("Chọn hình nền") { pickImage.launch("image/*") }
        addButton("Xóa hình nền") {
            Wallpaper.clear(this@SetupActivity)
            Toast.makeText(this@SetupActivity, "Đã xóa hình nền", Toast.LENGTH_SHORT).show()
        }
        addText(
            "Nên chọn ảnh khi mở màn hình này ở màn hình trong, màn hình ngoài có thể không mở được thư viện ảnh. " +
                "Hình nền đổi sẽ hiện khi mở lại Foldless.",
            12f, dim = true
        )
    }

    private fun status(name: String, ok: Boolean) = (if (ok) "✓ " else "✗ ") + name

    private fun addText(s: String, size: Float, bold: Boolean = false, dim: Boolean = false) {
        content.addView(TextView(this).apply {
            text = s
            textSize = size
            setTextColor(if (dim) Color.argb(160, 255, 255, 255) else Color.WHITE)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(10), 0, dp(4))
        })
    }

    private fun addButton(label: String, onClick: () -> Unit) {
        content.addView(Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { onClick() }
        })
    }
}
