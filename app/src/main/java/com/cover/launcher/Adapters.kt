package com.cover.launcher

import android.content.ClipData
import android.content.Context
import android.graphics.drawable.Drawable
import android.view.DragEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

const val COLUMNS = 4

/** Một ô trong lưới: app hoặc folder. */
sealed class Entry {
    abstract val key: String
    abstract val label: String

    class App(val item: AppItem) : Entry() {
        override val key: String get() = item.key
        override val label: String get() = item.label
    }

    class Folder(val data: FolderData, val apps: List<AppItem>) : Entry() {
        override val key: String get() = "folder:" + data.id
        override val label: String get() = data.name
        var iconCache: Drawable? = null
    }
}

/** Activity implement cái này để nhận sự kiện kéo thả. */
interface DragHost {
    fun canDrag(): Boolean
    fun onDragBegin()
    fun onDropped(dragged: Entry, target: Entry)
}

private fun iconOf(ctx: Context, e: Entry): Drawable = when (e) {
    is Entry.App -> e.item.icon
    is Entry.Folder -> e.iconCache
        ?: FolderIcon.make(ctx, e.apps.map { it.icon }).also { e.iconCache = it }
}

/**
 * Một trang lưới. Nhấn giữ: hiện menu; nhấn giữ rồi kéo: kéo thả (chỉ khi host != null).
 * Thả app lên app khác -> tạo folder, thả lên folder -> thêm vào folder.
 */
class AppsAdapter(
    private val items: List<Entry>,
    private val cellH: Int,
    private val isSelected: (Entry) -> Boolean,
    private val onClick: (Entry) -> Unit,
    private val onLong: (View, Entry) -> Unit,
    private val host: DragHost? = null
) : RecyclerView.Adapter<AppsAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.icon)
        val box: View = v.findViewById(R.id.iconBox)
        val label: TextView = v.findViewById(R.id.label)
        val check: TextView = v.findViewById(R.id.check)
        var armed = false
        var downX = 0f
        var downY = 0f
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_app, parent, false)
        v.layoutParams = v.layoutParams.apply { height = cellH }
        val vh = VH(v)
        // icon to theo kích thước ô: ~60% bề rộng ô, không quá 60% chiều cao ô
        val w = if (parent.width > 0) parent.width - parent.paddingLeft - parent.paddingRight
        else parent.resources.displayMetrics.widthPixels
        val size = minOf(w / COLUMNS * 0.60f, cellH * 0.60f).toInt()
        vh.box.layoutParams = vh.box.layoutParams.apply {
            width = size
            height = size
        }
        return vh
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val e = items[position]
        val v = holder.itemView
        val sel = isSelected(e)

        holder.icon.setImageDrawable(iconOf(v.context, e))
        holder.label.text = e.label
        holder.check.visibility = if (sel) View.VISIBLE else View.GONE
        holder.icon.alpha = if (sel) 0.6f else 1f
        v.scaleX = 1f
        v.scaleY = 1f

        v.setOnClickListener { onClick(e) }
        v.setOnLongClickListener {
            holder.armed = true
            onLong(it, e)
            true
        }

        if (host != null) {
            v.setOnTouchListener { view, ev ->
                handleTouch(holder, view, ev, e)
                false
            }
            v.setOnDragListener { view, ev -> handleDrag(view, ev, e) }
        } else {
            v.setOnTouchListener(null)
            v.setOnDragListener(null)
        }
    }

    override fun getItemCount() = items.size

    private fun handleTouch(h: VH, view: View, ev: MotionEvent, e: Entry) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                h.downX = ev.rawX
                h.downY = ev.rawY
                h.armed = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (h.armed && host?.canDrag() == true) {
                    val slop = ViewConfiguration.get(view.context).scaledTouchSlop
                    if (abs(ev.rawX - h.downX) > slop || abs(ev.rawY - h.downY) > slop) {
                        h.armed = false
                        host.onDragBegin()
                        val clip = ClipData.newPlainText("entry", e.key)
                        view.startDragAndDrop(clip, View.DragShadowBuilder(view), e, 0)
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> h.armed = false
        }
    }

    private fun handleDrag(view: View, ev: DragEvent, target: Entry): Boolean {
        val dragged = ev.localState as? Entry
        val valid = dragged != null && dragged.key != target.key
        return when (ev.action) {
            DragEvent.ACTION_DRAG_STARTED -> dragged != null
            DragEvent.ACTION_DRAG_ENTERED -> {
                if (valid) setHighlight(view, true)
                true
            }
            DragEvent.ACTION_DRAG_EXITED -> {
                setHighlight(view, false)
                true
            }
            DragEvent.ACTION_DROP -> {
                setHighlight(view, false)
                if (dragged != null && valid) host?.onDropped(dragged, target)
                true
            }
            DragEvent.ACTION_DRAG_ENDED -> {
                setHighlight(view, false)
                true
            }
            else -> true
        }
    }

    private fun setHighlight(view: View, on: Boolean) {
        val s = if (on) 1.15f else 1f
        view.scaleX = s
        view.scaleY = s
    }
}

/** Adapter của ViewPager2: mỗi item là một trang lưới. */
class PageAdapter(
    private val isSelected: (Entry) -> Boolean,
    private val onClick: (Entry) -> Unit,
    private val onLong: (View, Entry) -> Unit,
    private val host: DragHost?
) : RecyclerView.Adapter<PageAdapter.VH>() {

    class VH(val rv: RecyclerView) : RecyclerView.ViewHolder(rv)

    private var pages: List<List<Entry>> = emptyList()
    private var cellH = 0

    fun submit(pages: List<List<Entry>>, cellH: Int) {
        this.pages = pages
        this.cellH = cellH
        notifyDataSetChanged()
    }

    fun refresh() = notifyDataSetChanged()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val ctx = parent.context
        val rv = RecyclerView(ctx)
        rv.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        rv.layoutManager = object : GridLayoutManager(ctx, COLUMNS) {
            override fun canScrollVertically() = false
        }
        rv.overScrollMode = View.OVER_SCROLL_NEVER
        rv.setPadding(ctx.dp(6), 0, ctx.dp(6), 0)
        rv.clipToPadding = false
        return VH(rv)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.rv.adapter = AppsAdapter(pages[position], cellH, isSelected, onClick, onLong, host)
    }

    override fun getItemCount() = pages.size
}
