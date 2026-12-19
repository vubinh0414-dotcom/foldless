package com.cover.launcher

import android.Manifest
import android.app.ActivityOptions
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import android.view.DragEvent
import android.view.Display
import android.view.View
import android.view.WindowManager
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import java.util.UUID
import java.util.concurrent.Executors

const val ROWS = 3

class MainActivity : AppCompatActivity(), DragHost {

    private lateinit var launcherApps: LauncherApps
    private lateinit var userManager: UserManager
    private lateinit var repo: AppRepository
    private lateinit var prefs: LauncherPrefs

    private lateinit var strip: StatusStrip
    private lateinit var pager: ViewPager2
    private lateinit var dots: DotsView
    private lateinit var wallpaperView: ImageView
    private lateinit var selectBar: View
    private lateinit var selectCount: TextView

    private lateinit var wifiMonitor: WifiMonitor
    private lateinit var signalMonitor: SignalMonitor

    private val io = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    private var loadGen = 0
    private var wallpaperStamp = -1L
    private var popup: PopupMenu? = null

    private var allApps: List<AppItem> = emptyList()
    private var entries: List<Entry> = emptyList()
    private var selecting = false
    private var reordering = false
    private lateinit var btnHide: View
    private lateinit var btnFolder: TextView
    private lateinit var btnCancel: TextView
    private val selected = LinkedHashSet<String>()

    private val pageAdapter = PageAdapter(
        isSelected = { e -> e is Entry.App && e.key in selected },
        onClick = { e -> onEntryClick(e) },
        onLong = { v, e -> onEntryLong(v, e) },
        host = this
    )

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = applyBattery(i)
    }

    private val profileReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = refreshApps(false)
    }

    private val appCallback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = refreshApps(true)
        override fun onPackageAdded(packageName: String, user: UserHandle) = refreshApps(true)
        override fun onPackageChanged(packageName: String, user: UserHandle) = refreshApps(true)
        override fun onPackagesAvailable(
            packageNames: Array<out String>,
            user: UserHandle,
            replacing: Boolean
        ) = refreshApps(true)

        override fun onPackagesUnavailable(
            packageNames: Array<out String>,
            user: UserHandle,
            replacing: Boolean
        ) = refreshApps(true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Màn hình ngoài có "cutout" ảo ở đáy; không khai báo mode này thì Samsung letterbox app (letterboxReason=DISPLAY_CUTOUT)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        setContentView(R.layout.activity_main)

        launcherApps = getSystemService(LauncherApps::class.java)
        userManager = getSystemService(UserManager::class.java)
        repo = AppRepository(this)
        prefs = LauncherPrefs(this)

        strip = findViewById(R.id.strip)
        pager = findViewById(R.id.pager)
        dots = findViewById(R.id.dots)
        wallpaperView = findViewById(R.id.wallpaper)
        selectBar = findViewById(R.id.selectBar)
        selectCount = findViewById(R.id.selectCount)
        val root = findViewById<View>(R.id.root)
        val bottomBar = findViewById<View>(R.id.bottomBar)

        findViewById<View>(R.id.menuBtn).setOnClickListener { showMainMenu(it) }
        btnHide = findViewById(R.id.btnHide)
        btnFolder = findViewById(R.id.btnFolder)
        btnCancel = findViewById(R.id.btnCancel)
        btnHide.setOnClickListener { hideSelected() }
        btnFolder.setOnClickListener { promptFolder() }
        btnCancel.setOnClickListener { if (reordering) stopReordering() else stopSelecting() }
        findViewById<View>(R.id.edgeLeft).setOnDragListener(edgeListener(-1))
        findViewById<View>(R.id.edgeRight).setOnDragListener(edgeListener(1))

        // Ẩn status bar hệ thống, dùng thanh tự vẽ ngang hàng camera
        WindowInsetsControllerCompat(window, root).apply {
            hide(WindowInsetsCompat.Type.statusBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val rects = insets.displayCutout?.boundingRects ?: emptyList()
            strip.applyCutout(rects, resources.displayMetrics.widthPixels)
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            // Nếu app được vẽ tràn xuống vùng cutout ở đáy (nút ⤢ của Samsung), chừa chỗ cho nó
            val w = root.width
            val h = root.height
            val boxLeft = rects.filter { it.top in (h / 2) until h && it.bottom >= h - 2 }
                .minOfOrNull { it.left }
            val endPad = if (boxLeft != null && w > 0) w - boxLeft + dp(4) else 0
            bottomBar.setPadding(0, 0, endPad, maxOf(nav.bottom, if (boxLeft != null) dp(12) else 0))
            insets
        }

        pager.adapter = pageAdapter
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                dots.setState(pageAdapter.itemCount, position)
            }
        })
        pager.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) rebuildPages()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    reordering -> stopReordering()
                    selecting -> stopSelecting()
                    pager.currentItem != 0 -> pager.currentItem = 0
                    else -> finish()
                }
            }
        })

        wifiMonitor = WifiMonitor(this) { connected, level -> strip.setWifi(connected, level) }
        signalMonitor = SignalMonitor(this) { strip.setSims(it) }

        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.READ_PHONE_STATE), 1)
        }
    }

    override fun onStart() {
        super.onStart()
        launcherApps.registerCallback(appCallback, Handler(Looper.getMainLooper()))

        val sticky = ContextCompat.registerReceiver(
            this, batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_EXPORTED
        )
        sticky?.let { applyBattery(it) }

        val profileFilter = IntentFilter().apply {
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNLOCKED)
        }
        ContextCompat.registerReceiver(this, profileReceiver, profileFilter, ContextCompat.RECEIVER_EXPORTED)

        wifiMonitor.start()
        signalMonitor.start()
        applyWallpaper()
        refreshApps(false)

        val did = display?.displayId ?: Display.DEFAULT_DISPLAY
        if (did != Display.DEFAULT_DISPLAY && prefs.autoExpand && ShizukuShell.ready()) {
            Thread { ShizukuShell.expandIfLetterboxed(did, packageName) }.start()
        }
    }

    override fun onStop() {
        super.onStop()
        launcherApps.unregisterCallback(appCallback)
        try {
            unregisterReceiver(batteryReceiver)
            unregisterReceiver(profileReceiver)
        } catch (_: IllegalArgumentException) {
        }
        wifiMonitor.stop()
        signalMonitor.stop()
        ui.removeCallbacksAndMessages(null)
        popup?.dismiss()
        popup = null
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdown()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pager.setCurrentItem(0, true)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        signalMonitor.restart()
    }

    // ------------------------------------------------------------ dữ liệu

    private fun refreshApps(clearCache: Boolean) {
        val gen = ++loadGen
        io.execute {
            val list = try {
                repo.load(clearCache)
            } catch (e: Exception) {
                emptyList()
            }
            runOnUiThread {
                if (gen == loadGen && !isDestroyed) {
                    allApps = list
                    rebuildEntries()
                }
            }
        }
    }

    /** Ghép app + folder + danh sách ẩn thành các ô của lưới. Folder đứng trước, app xếp theo tên. */
    private fun rebuildEntries() {
        val hidden = prefs.hidden
        val visible = allApps.filter { it.key !in hidden }
        val byKey = visible.associateBy { it.key }

        val inFolder = HashSet<String>()
        val folderEntries = ArrayList<Entry>()
        for (f in prefs.loadFolders()) {
            val apps = f.keys.mapNotNull { byKey[it] }
            if (apps.isEmpty()) continue
            for (a in apps) inFolder.add(a.key)
            folderEntries.add(Entry.Folder(f, apps))
        }
        val appEntries: List<Entry> = visible.filter { it.key !in inFolder }.map { Entry.App(it) }

        val default = folderEntries.sortedBy { it.label.lowercase() } + appEntries
        val order = prefs.order
        entries = if (order.isEmpty()) default else {
            val idx = HashMap<String, Int>()
            order.forEachIndexed { i, k -> idx[k] = i }
            // phần tử đã có trong thứ tự tùy chỉnh theo thứ tự đó, phần tử mới ra cuối
            val (known, fresh) = default.partition { it.key in idx }
            known.sortedBy { idx[it.key]!! } + fresh
        }
        rebuildPages()
    }

    private fun rebuildPages() {
        val h = pager.height
        if (h <= 0) return
        val onCover = (display?.displayId ?: Display.DEFAULT_DISPLAY) != Display.DEFAULT_DISPLAY
        // Màn ngoài: 3 hàng. Màn trong (cao, hẹp): nhiều hàng hơn, ô gần vuông cho dễ kéo thả
        val rows = if (onCover) ROWS else {
            val cellW = pager.width.toFloat() / COLUMNS
            maxOf(ROWS, Math.round(h / (cellW * 1.25f)))
        }
        val cellH = h / rows
        val pages = entries.chunked(rows * COLUMNS)
        val keep = pager.currentItem.coerceAtMost(maxOf(0, pages.size - 1))
        pageAdapter.submit(pages, cellH)
        pager.setCurrentItem(keep, false)
        dots.setState(pages.size, keep)
    }

    private fun applyWallpaper() {
        val f = Wallpaper.file(this)
        val stamp = if (f.exists()) f.lastModified() else 0L
        if (stamp == wallpaperStamp) return
        wallpaperStamp = stamp
        if (stamp == 0L) {
            wallpaperView.setImageDrawable(null)
            wallpaperView.clearColorFilter()
            return
        }
        val bmp = BitmapFactory.decodeFile(f.absolutePath)
        if (bmp == null) {
            wallpaperView.setImageDrawable(null)
            return
        }
        wallpaperView.setImageBitmap(bmp)
        // làm tối nhẹ để chữ tên app dễ đọc trên hình sáng
        wallpaperView.setColorFilter(Color.argb(90, 0, 0, 0))
    }

    // ------------------------------------------------------------ chạm vào ô

    private fun onEntryClick(e: Entry) {
        when (e) {
            is Entry.App -> if (reordering) Unit else if (selecting) toggle(e.item.key) else launch(e.item)
            is Entry.Folder -> if (!selecting && !reordering) showFolder(e)
        }
    }

    private fun onEntryLong(anchor: View, e: Entry) {
        if (selecting || reordering) return
        popup?.dismiss()
        val pm = PopupMenu(this, anchor)
        when (e) {
            is Entry.App -> {
                pm.menu.add(0, 1, 0, "Chọn nhiều")
                pm.menu.add(0, 2, 1, "Ẩn app này")
                pm.menu.add(0, 3, 2, "Thông tin ứng dụng")
                pm.setOnMenuItemClickListener { mi ->
                    when (mi.itemId) {
                        1 -> startSelecting(e.item.key)
                        2 -> hideApps(setOf(e.item.key))
                        3 -> openInfo(e.item)
                    }
                    true
                }
            }
            is Entry.Folder -> {
                pm.menu.add(0, 1, 0, "Đổi tên")
                pm.menu.add(0, 2, 1, "Xóa folder (app trở về lưới)")
                pm.setOnMenuItemClickListener { mi ->
                    when (mi.itemId) {
                        1 -> renameFolder(e)
                        2 -> deleteFolder(e)
                    }
                    true
                }
            }
        }
        popup = pm
        pm.show()
    }

    private fun showMainMenu(anchor: View) {
        val hidden = prefs.hidden
        val hiddenCount = allApps.count { it.key in hidden }
        popup?.dismiss()
        val pm = PopupMenu(this, anchor)
        pm.menu.add(0, 1, 0, "Chọn nhiều app")
        pm.menu.add(0, 2, 1, "App đã ẩn ($hiddenCount)")
        pm.menu.add(0, 4, 2, "Sắp xếp app (kéo thả)")
        pm.menu.add(0, 5, 3, "Xếp lại theo tên A-Z")
        pm.menu.add(0, 3, 4, "Cài đặt, hình nền")
        pm.setOnMenuItemClickListener { mi ->
            when (mi.itemId) {
                1 -> startSelecting(null)
                2 -> showHidden()
                3 -> startActivity(Intent(this, SetupActivity::class.java))
                4 -> startReordering()
                5 -> {
                    prefs.order = emptyList()
                    rebuildEntries()
                    toast("Đã xếp theo tên")
                }
            }
            true
        }
        popup = pm
        pm.show()
    }

    // ------------------------------------------------------------ chọn nhiều

    private fun startSelecting(key: String?) {
        reordering = false
        setBarMode(false)
        selecting = true
        selected.clear()
        if (key != null) selected.add(key)
        selectBar.visibility = View.VISIBLE
        updateSelectBar()
        pageAdapter.refresh()
    }

    private fun setBarMode(reorder: Boolean) {
        btnHide.visibility = if (reorder) View.GONE else View.VISIBLE
        btnFolder.visibility = if (reorder) View.GONE else View.VISIBLE
        btnCancel.text = if (reorder) "Xong" else "Hủy"
    }

    private fun startReordering() {
        // chốt thứ tự đang thấy làm thứ tự tùy chỉnh
        prefs.order = entries.map { it.key }
        reordering = true
        setBarMode(true)
        selectCount.text = "Kéo để đổi chỗ"
        selectBar.visibility = View.VISIBLE
        toast("Giữ một app rồi kéo thả vào vị trí muốn đặt")
    }

    private fun stopReordering() {
        reordering = false
        selectBar.visibility = View.GONE
        setBarMode(false)
    }

    private fun stopSelecting() {
        selecting = false
        selected.clear()
        selectBar.visibility = View.GONE
        pageAdapter.refresh()
    }

    private fun toggle(key: String) {
        if (!selected.remove(key)) selected.add(key)
        updateSelectBar()
        pageAdapter.refresh()
    }

    private fun updateSelectBar() {
        selectCount.text = "Chọn ${selected.size}"
    }

    private fun hideSelected() {
        if (selected.isEmpty()) {
            toast("Chưa chọn app nào")
            return
        }
        val keys = selected.toSet()
        stopSelecting()
        hideApps(keys)
    }

    // ------------------------------------------------------------ ẩn app

    private fun hideApps(toHide: Set<String>) {
        if (toHide.isEmpty()) return
        prefs.hidden = prefs.hidden + toHide
        val folders = prefs.loadFolders()
        for (f in folders) f.keys.removeAll(toHide)
        folders.removeAll { it.keys.isEmpty() }
        prefs.saveFolders(folders)
        rebuildEntries()
        toast("Đã ẩn ${toHide.size} app")
    }

    private fun showHidden() {
        val hidden = prefs.hidden
        val items = allApps.filter { it.key in hidden }
        if (items.isEmpty()) {
            toast("Không có app nào bị ẩn")
            return
        }
        val labels = Array<CharSequence>(items.size) { i ->
            items[i].label + (if (items[i].isDual) " (dual)" else if (items[i].isWork) " (work)" else "")
        }
        val checked = BooleanArray(items.size)
        AlertDialog.Builder(this)
            .setTitle("App đã ẩn: chọn app muốn hiện lại")
            .setMultiChoiceItems(labels, checked) { _, i, on -> checked[i] = on }
            .setPositiveButton("Hiện lại") { _, _ ->
                val keys = HashSet<String>()
                for (i in items.indices) if (checked[i]) keys.add(items[i].key)
                if (keys.isNotEmpty()) {
                    prefs.hidden = prefs.hidden - keys
                    rebuildEntries()
                    toast("Đã hiện lại ${keys.size} app")
                }
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    // ------------------------------------------------------------ folder

    /** Tạo folder từ các app đang chọn. Nhập tên folder đã có thì thêm app vào folder đó. */
    private fun promptFolder() {
        if (selected.isEmpty()) {
            toast("Chưa chọn app nào")
            return
        }
        val input = EditText(this)
        input.hint = "Tên folder"
        input.setSingleLine()
        input.setTextColor(Color.WHITE)
        input.setHintTextColor(Color.GRAY)
        val box = FrameLayout(this)
        box.setPadding(dp(20), dp(8), dp(20), 0)
        box.addView(input)

        AlertDialog.Builder(this)
            .setTitle("Tạo folder")
            .setMessage("Nhập tên folder mới, hoặc tên folder có sẵn để thêm app vào đó.")
            .setView(box)
            .setPositiveButton("OK") { _, _ -> addSelectedToFolder(input.text.toString().trim()) }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun addSelectedToFolder(rawName: String) {
        val name = rawName.ifBlank { "Folder" }
        val keys = selected.toList()
        val folders = prefs.loadFolders()
        for (f in folders) f.keys.removeAll(keys)
        var target = folders.firstOrNull { it.name.equals(name, ignoreCase = true) }
        if (target == null) {
            target = FolderData(UUID.randomUUID().toString(), name, ArrayList())
            folders.add(target)
        }
        target.keys.addAll(keys)
        folders.removeAll { it.keys.isEmpty() }
        prefs.saveFolders(folders)
        stopSelecting()
        rebuildEntries()
    }

    private fun renameFolder(folder: Entry.Folder) {
        val input = EditText(this)
        input.setText(folder.data.name)
        input.setSelectAllOnFocus(true)
        input.setSingleLine()
        input.setTextColor(Color.WHITE)
        val box = FrameLayout(this)
        box.setPadding(dp(20), dp(8), dp(20), 0)
        box.addView(input)

        AlertDialog.Builder(this)
            .setTitle("Đổi tên folder")
            .setView(box)
            .setPositiveButton("OK") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    val folders = prefs.loadFolders()
                    val f = folders.firstOrNull { it.id == folder.data.id }
                    if (f != null) {
                        f.name = name
                        prefs.saveFolders(folders)
                        rebuildEntries()
                    }
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun deleteFolder(folder: Entry.Folder) {
        val folders = prefs.loadFolders()
        folders.removeAll { it.id == folder.data.id }
        prefs.saveFolders(folders)
        rebuildEntries()
    }

    private fun removeFromFolder(folderId: String, key: String) {
        val folders = prefs.loadFolders()
        for (f in folders) if (f.id == folderId) f.keys.remove(key)
        folders.removeAll { it.keys.isEmpty() }
        prefs.saveFolders(folders)
        rebuildEntries()
    }

    private fun showFolder(folder: Entry.Folder) {
        val items: List<Entry> = folder.apps.map { Entry.App(it) }
        val cellH = dp(88)
        val rows = (items.size + COLUMNS - 1) / COLUMNS
        val height = minOf(rows * cellH, dp(330))

        var dialog: AlertDialog? = null
        val rv = RecyclerView(this)
        rv.layoutManager = GridLayoutManager(this, COLUMNS)
        rv.setPadding(dp(6), 0, dp(6), 0)
        rv.clipToPadding = false
        rv.adapter = AppsAdapter(
            items, cellH,
            isSelected = { false },
            onClick = { en ->
                dialog?.dismiss()
                if (en is Entry.App) launch(en.item)
            },
            onLong = { v, en ->
                if (en is Entry.App) folderItemMenu(v, folder, en.item) { dialog?.dismiss() }
            }
        )
        val box = FrameLayout(this)
        box.addView(rv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height))

        dialog = AlertDialog.Builder(this)
            .setTitle(folder.label)
            .setView(box)
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun folderItemMenu(anchor: View, folder: Entry.Folder, item: AppItem, closeDialog: () -> Unit) {
        val pm = PopupMenu(this, anchor)
        pm.menu.add(0, 1, 0, "Bỏ khỏi folder")
        pm.menu.add(0, 2, 1, "Thông tin ứng dụng")
        pm.setOnMenuItemClickListener { mi ->
            when (mi.itemId) {
                1 -> {
                    removeFromFolder(folder.data.id, item.key)
                    closeDialog()
                }
                2 -> openInfo(item)
            }
            true
        }
        pm.show()
    }

    // ------------------------------------------------------------ kéo thả (DragHost)

    override fun canDrag(): Boolean = !selecting

    override fun onDragBegin() {
        popup?.dismiss()
        popup = null
    }

    override fun onDropped(dragged: Entry, target: Entry) {
        if (reordering) {
            val keys = entries.map { it.key }.toMutableList()
            val to = keys.indexOf(target.key)
            if (to < 0 || !keys.remove(dragged.key)) return
            keys.add(to.coerceAtMost(keys.size), dragged.key)
            prefs.order = keys
            rebuildEntries()
            return
        }
        if (dragged !is Entry.App) return
        val folders = prefs.loadFolders()
        for (f in folders) f.keys.remove(dragged.key)
        when (target) {
            is Entry.App -> {
                val keys = ArrayList<String>()
                keys.add(target.key)
                keys.add(dragged.key)
                folders.add(FolderData(UUID.randomUUID().toString(), "Folder", keys))
                toast("Đã tạo folder, nhấn giữ folder để đổi tên")
            }
            is Entry.Folder -> {
                val f = folders.firstOrNull { it.id == target.data.id }
                if (f != null) f.keys.add(dragged.key)
            }
        }
        folders.removeAll { it.keys.isEmpty() }
        prefs.saveFolders(folders)
        rebuildEntries()
    }

    /** Kéo app tới mép trái/phải thì tự lật trang. */
    private fun edgeListener(delta: Int) = View.OnDragListener { _, ev ->
        when (ev.action) {
            DragEvent.ACTION_DRAG_STARTED -> true
            DragEvent.ACTION_DRAG_ENTERED -> {
                scheduleFlip(delta)
                true
            }
            DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DROP, DragEvent.ACTION_DRAG_ENDED -> {
                ui.removeCallbacksAndMessages(null)
                true
            }
            else -> true
        }
    }

    private fun scheduleFlip(delta: Int) {
        ui.removeCallbacksAndMessages(null)
        ui.postDelayed({
            val next = pager.currentItem + delta
            if (next >= 0 && next < pageAdapter.itemCount) pager.setCurrentItem(next, true)
            scheduleFlip(delta)
        }, 600)
    }

    // ------------------------------------------------------------ mở app

    private fun launch(item: AppItem) {
        if (item.isWork && userManager.isQuietModeEnabled(item.user)) {
            try {
                userManager.requestQuietModeEnabled(false, item.user)
            } catch (_: SecurityException) {
                // chỉ launcher mặc định mới được bật lại work mode
            }
            toast("Work profile đang tắt, bật work mode rồi mở lại")
            return
        }
        val displayId = display?.displayId ?: Display.DEFAULT_DISPLAY
        if (displayId != Display.DEFAULT_DISPLAY) {
            if (ShizukuShell.ready()) {
                launchViaShell(item, displayId)
                return
            }
            toast("Shizuku chưa chạy, Samsung có thể chặn app này")
        }
        launchViaLauncherApps(item)
    }

    /** `am start --display N` qua Shizuku. Samsung không chặn cách này. */
    private fun launchViaShell(item: AppItem, displayId: Int) {
        val userId = if (item.isWork) userIdOf(item.user) else 0
        io.execute {
            val msg = try {
                var (code, out) = ShizukuShell.startOnDisplay(displayId, item.component, userId, true)
                if (code != 0 || out.contains("Error:") || out.contains("Exception")) {
                    // máy không nhận --windowingMode thì mở kiểu thường
                    val r = ShizukuShell.startOnDisplay(displayId, item.component, userId, false)
                    code = r.first
                    out = r.second
                }
                if (code != 0 || out.contains("Error:") || out.contains("Exception")) {
                    out.trim().take(200)
                } else {
                    null
                }
            } catch (e: Throwable) {
                "Shizuku lỗi: ${e.javaClass.simpleName}"
            }
            if (msg != null) {
                runOnUiThread { toast(msg) }
            } else if (prefs.autoExpand) {
                Thread { ShizukuShell.expandIfLetterboxed(displayId, item.component.packageName) }.start()
            }
        }
    }

    private fun launchViaLauncherApps(item: AppItem) {
        try {
            val opts = ActivityOptions.makeBasic()
            display?.displayId?.let { opts.setLaunchDisplayId(it) }
            launcherApps.startMainActivity(item.component, item.user, null, opts.toBundle())
        } catch (e: Exception) {
            toast("Không mở được: ${e.javaClass.simpleName}")
        }
    }

    private fun openInfo(item: AppItem) {
        try {
            launcherApps.startAppDetailsActivity(item.component, item.user, null, null)
        } catch (e: Exception) {
            toast("Không mở được thông tin app")
        }
    }

    // ------------------------------------------------------------ pin

    private fun applyBattery(i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        if (level >= 0 && scale > 0) strip.setBattery(level * 100 / scale, charging)
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
