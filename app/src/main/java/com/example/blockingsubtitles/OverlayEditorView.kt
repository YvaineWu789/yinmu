package com.example.blockingsubtitles

import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class CoverCorner(val left: Boolean, val top: Boolean, val label: String) {
    TOP_LEFT(true, true, "左上角"),
    TOP_RIGHT(false, true, "右上角"),
    BOTTOM_LEFT(true, false, "左下角"),
    BOTTOM_RIGHT(false, false, "右下角"),
}

internal class OverlayEditorView(
    context: Context,
    private val onBegin: (CoverCorner?, Float, Float) -> Unit,
    private val onDrag: (Float, Float) -> Unit,
    private val onEnd: () -> Unit,
    onDone: () -> Unit,
    onClose: () -> Unit,
) : FrameLayout(context) {
    private val accent = 0xffa99aff.toInt()
    private val outline = View(context).apply {
        background = GradientDrawable().apply {
            cornerRadius = px(4).toFloat()
            setStroke(px(1), accent)
            setColor(Color.TRANSPARENT)
        }
    }
    private val guide = View(context).apply { setBackgroundColor(accent) }
    private val moveTarget = View(context).apply {
        contentDescription = "拖动移动悬浮窗，轻点完成调整"
        setOnClickListener { onDone() }
        installDrag(this, null)
    }
    private val handles = CoverCorner.entries.associateWith { corner ->
        View(context).apply {
            contentDescription = "拖动${corner.label}调整大小"
            val dot = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
                setStroke(px(2), 0xff51429f.toInt())
            }
            background = InsetDrawable(dot, px(11))
            installDrag(this, corner)
        }
    }
    private val close = TextView(context).apply {
        text = "×"
        textSize = 26f
        gravity = Gravity.CENTER
        includeFontPadding = false
        setTextColor(Color.WHITE)
        background = GradientDrawable().apply {
            setColor(0xff25213e.toInt())
            cornerRadius = px(12).toFloat()
        }
        contentDescription = "关闭悬浮窗"
        setOnClickListener { onClose() }
    }

    init {
        addView(guide)
        addView(outline)
        addView(moveTarget)
        handles.values.forEach { addView(it) }
        addView(close)
    }

    fun place(cover: Rect, availableWidth: Int, availableHeight: Int, snapX: Int?): Rect {
        val hitSize = minOf(px(38), availableWidth, availableHeight)
        val xs = handleCenters(cover.left, cover.right, availableWidth, hitSize)
        val ys = handleCenters(cover.top, cover.bottom, availableHeight, hitSize)
        val handleRects = handles.keys.associateWith { corner ->
            centeredBox(
                if (corner.left) xs.first else xs.second,
                if (corner.top) ys.first else ys.second,
                hitSize, hitSize, availableWidth, availableHeight,
            )
        }
        val closeRect = closeButtonBounds(cover, handleRects, availableWidth, availableHeight)
        val moveRect = centeredBox(
            cover.centerX(), cover.centerY(),
            maxOf(cover.width(), hitSize), maxOf(cover.height(), hitSize),
            availableWidth, availableHeight,
        )
        val frame = Rect(cover).apply {
            union(moveRect)
            union(closeRect)
            handleRects.values.forEach { union(it) }
        }
        if (snapX != null) {
            val line = Rect(snapX, frame.top, (snapX + px(2)).coerceAtMost(availableWidth), frame.bottom)
            frame.union(line)
            guide.visibility = VISIBLE
            placeChild(guide, line, frame)
        } else {
            guide.visibility = GONE
        }
        placeChild(outline, cover, frame)
        placeChild(moveTarget, moveRect, frame)
        handleRects.forEach { (corner, rect) -> placeChild(handles.getValue(corner), rect, frame) }
        placeChild(close, closeRect, frame)
        return frame
    }

    // 关闭按钮独立布局，保留上方优先、空间不足时移到下方的规则。
    private fun closeButtonBounds(
        cover: Rect,
        handleRects: Map<CoverCorner, Rect>,
        availableWidth: Int,
        availableHeight: Int,
    ): Rect {
        val closeSize = minOf(px(48), availableWidth, availableHeight)
        val gap = px(4)
        val topHandles = handleRects.getValue(CoverCorner.TOP_RIGHT)
        val bottomHandles = handleRects.getValue(CoverCorner.BOTTOM_RIGHT)
        val closeTop = when {
            topHandles.top >= closeSize + gap -> topHandles.top - closeSize - gap
            bottomHandles.bottom + gap + closeSize <= availableHeight -> bottomHandles.bottom + gap
            else -> (topHandles.bottom + gap).coerceAtMost(availableHeight - closeSize)
        }
        val closeLeft = (cover.right - closeSize).coerceIn(0, availableWidth - closeSize)
        return Rect(closeLeft, closeTop, closeLeft + closeSize, closeTop + closeSize)
    }

    private fun installDrag(target: View, corner: CoverCorner?) {
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var startX = 0f
        var startY = 0f
        var dragging = false
        var tracking = false
        target.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    startY = event.rawY
                    dragging = false
                    tracking = true
                    onBegin(corner, startX, startY)
                }
                MotionEvent.ACTION_MOVE -> if (tracking) {
                    if (abs(event.rawX - startX) > touchSlop || abs(event.rawY - startY) > touchSlop) {
                        dragging = true
                    }
                    if (dragging) onDrag(event.rawX, event.rawY)
                }
                MotionEvent.ACTION_UP -> if (tracking) {
                    if (dragging) onDrag(event.rawX, event.rawY)
                    onEnd()
                    tracking = false
                    if (!dragging && corner == null) view.performClick()
                }
                MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                    onEnd()
                    tracking = false
                }
            }
            true
        }
    }

    private fun handleCenters(start: Int, end: Int, limit: Int, hitSize: Int): Pair<Int, Int> {
        val half = hitSize / 2
        val gap = maxOf(end - start, hitSize + px(4)).coerceAtMost(limit - hitSize)
        val first = ((start + end - gap) / 2).coerceIn(half, limit - (hitSize - half) - gap)
        return first to first + gap
    }

    private fun centeredBox(cx: Int, cy: Int, w: Int, h: Int, limitX: Int, limitY: Int): Rect {
        val left = (cx - w / 2).coerceIn(0, limitX - w)
        val top = (cy - h / 2).coerceIn(0, limitY - h)
        return Rect(left, top, left + w, top + h)
    }

    private fun placeChild(child: View, rect: Rect, frame: Rect) {
        child.layoutParams = LayoutParams(rect.width(), rect.height(), Gravity.TOP or Gravity.LEFT).apply {
            leftMargin = rect.left - frame.left
            topMargin = rect.top - frame.top
        }
    }

    private fun px(dp: Int) = (dp * resources.displayMetrics.density).roundToInt()
}
