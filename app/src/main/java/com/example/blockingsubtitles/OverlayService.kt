package com.example.blockingsubtitles

import android.app.Dialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.function.Consumer
import kotlin.math.roundToInt

internal data class OverlayState(
    val isOpen: Boolean = false,
    val usingFallback: Boolean = false,
    val error: String? = null,
)

class OverlayService : Service() {
    private enum class Orientation(val key: String) { PORTRAIT("portrait"), LANDSCAPE("landscape") }

    private data class Screen(val width: Int, val height: Int, val centerX: Float, val orientation: Orientation)
    private data class Drag(val bounds: Rect, val x: Float, val y: Float, val corner: CoverCorner?)

    private var coverDialog: Dialog? = null
    private var editorDialog: Dialog? = null
    private var editor: OverlayEditorView? = null
    private var windowManager: WindowManager? = null
    private var blurListener: Consumer<Boolean>? = null
    private var blurEnabled = false
    private var coverColor = DEFAULT_COLOR
    private val area = RectF()
    private var centered = true
    private val placements by lazy { getSharedPreferences("cover_placement", Context.MODE_PRIVATE) }
    private var placementOrientation: Orientation? = null
    private var placementChanged = false
    private val coverBounds = Rect()
    private var drag: Drag? = null
    private var centerSnap: HorizontalCenterSnap? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CLOSE) {
            closeOverlay()
            return START_NOT_STICKY
        }
        try {
            startNotification()
            if (!Settings.canDrawOverlays(this)) {
                fail("悬浮窗权限已关闭，请重新开启后重试。")
                return START_NOT_STICKY
            }
            if (intent?.action == ACTION_SHOW || intent?.action == ACTION_RECOLOR) {
                coverColor = intent.getIntExtra(EXTRA_COLOR, DEFAULT_COLOR)
            }
            when {
                coverDialog != null -> applyEffect(blurEnabled)
                intent?.action == ACTION_SHOW -> showCover()
                else -> stopSelf(startId)
            }
        } catch (_: WindowManager.BadTokenException) {
            fail("系统无法显示悬浮窗，请检查悬浮窗权限后重试。")
        } catch (_: SecurityException) {
            fail("系统拒绝显示悬浮窗，请检查系统权限后重试。")
        }
        return START_NOT_STICKY
    }

    private fun showCover() {
        @Suppress("DEPRECATION")
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val windowContext = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val display = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            if (display == null) {
                fail("找不到可用的屏幕，暂时无法显示悬浮窗。")
                return
            }
            createDisplayContext(display).createWindowContext(type, null)
        } else {
            this
        }
        val manager = windowContext.getSystemService(WindowManager::class.java)
        windowManager = manager
        val dialog = createOverlayDialog(windowContext, type)
        val target = View(windowContext).apply {
            contentDescription = "字幕遮挡窗，轻点调整位置和大小"
            setOnClickListener { showEditor() }
        }
        centerSnap = HorizontalCenterSnap(windowContext.resources.displayMetrics.density)
        coverDialog = dialog
        dialog.setContentView(target)
        placeWindows()
        applyEffect(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && manager.isCrossWindowBlurEnabled)
        dialog.show()
        placeWindows()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = Consumer<Boolean> { enabled ->
                if (coverDialog === dialog) applyEffect(enabled)
            }
            blurListener = listener
            manager.addCrossWindowBlurEnabledListener(mainExecutor, listener)
        }
    }

    private fun showEditor() {
        if (editorDialog != null) return
        val cover = coverDialog?.window ?: return
        try {
            val dialog = createOverlayDialog(cover.context, cover.attributes.type)
            val controls = OverlayEditorView(
                dialog.context,
                onBegin = ::beginDrag,
                onDrag = ::updateDrag,
                onEnd = ::endDrag,
                onDone = ::hideEditor,
                onClose = ::closeOverlay,
            )
            editorDialog = dialog
            editor = controls
            dialog.setContentView(controls)
            placeWindows()
            dialog.show()
            placeWindows()
        } catch (_: WindowManager.BadTokenException) {
            fail("系统无法显示编辑控件，请检查悬浮窗权限后重试。")
        } catch (_: SecurityException) {
            fail("系统拒绝显示编辑控件，请检查悬浮窗权限后重试。")
        }
    }

    private fun createOverlayDialog(context: Context, type: Int): Dialog {
        val dialog = Dialog(context, R.style.Theme_BlockingSubtitles_Overlay)
        dialog.setCancelable(false)
        val window = requireNotNull(dialog.window)
        window.setType(type)
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setFormat(PixelFormat.TRANSLUCENT)
        window.setGravity(Gravity.TOP or Gravity.LEFT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes = window.attributes.apply {
                fitInsetsTypes = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                isFitInsetsIgnoringVisibility = true
            }
        }
        return dialog
    }

    private fun applyEffect(enabled: Boolean) {
        val window = coverDialog?.window ?: return
        blurEnabled = enabled
        window.setBackgroundDrawable(GradientDrawable().apply {
            cornerRadius = dp(4).toFloat()
            setColor(if (enabled) 0x7421212b else coverColor)
        })
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.setBackgroundBlurRadius(if (enabled) dp(40) else 0)
        }
        status.value = OverlayState(isOpen = true, usingFallback = !enabled)
    }

    private fun beginDrag(corner: CoverCorner?, x: Float, y: Float) {
        drag = Drag(Rect(coverBounds), x, y, corner)
        centerSnap?.reset()
    }

    private fun updateDrag(x: Float, y: Float) {
        val gesture = drag ?: return
        val screen = screen() ?: return
        if (screen.orientation != placementOrientation) {
            placeWindows()
            return
        }
        if (gesture.bounds.right > screen.width || gesture.bounds.bottom > screen.height) {
            endDrag()
            return
        }
        val dx = (x - gesture.x).roundToInt()
        val dy = (y - gesture.y).roundToInt()
        val next = Rect(gesture.bounds)
        val corner = gesture.corner
        if (corner == null) {
            moveCover(next, screen, dx, dy)
        } else {
            resizeCover(next, screen, corner, dx, dy)
        }
        area.set(
            next.left.toFloat() / screen.width,
            next.top.toFloat() / screen.height,
            next.right.toFloat() / screen.width,
            next.bottom.toFloat() / screen.height,
        )
        placementChanged = true
        placeWindows()
    }

    // 移动负责居中吸附，缩放负责最小尺寸；保留各自的边界和取整规则。
    private fun moveCover(next: Rect, screen: Screen, dx: Int, dy: Int) {
        val maxLeft = (screen.width - next.width()).coerceAtLeast(0)
        val rawLeft = next.left + dx
        val centeredLeft = centerLeft(screen, next.width())
        val left = (centerSnap?.align(rawLeft.toFloat(), centeredLeft) ?: rawLeft.toFloat())
            .roundToInt().coerceIn(0, maxLeft)
        val top = (next.top + dy).coerceIn(0, (screen.height - next.height()).coerceAtLeast(0))
        next.offsetTo(left, top)
        centered = centerSnap?.isSnapped == true
    }

    private fun resizeCover(next: Rect, screen: Screen, corner: CoverCorner, dx: Int, dy: Int) {
        val minWidth = minOf(dp(24), next.width())
        val minHeight = minOf(dp(6), next.height())
        if (corner.left) {
            next.left = (next.left + dx).coerceIn(0, next.right - minWidth)
        } else {
            next.right = (next.right + dx).coerceIn(next.left + minWidth, screen.width)
        }
        if (corner.top) {
            next.top = (next.top + dy).coerceIn(0, next.bottom - minHeight)
        } else {
            next.bottom = (next.bottom + dy).coerceIn(next.top + minHeight, screen.height)
        }
        centered = false
    }

    // 结束编辑和切换方向使用同一套清理，防止残留拖动快照或吸附参考线。
    private fun resetDrag() {
        drag = null
        centerSnap?.reset()
    }

    private fun endDrag() {
        val hadGuide = centerSnap?.isSnapped == true
        resetDrag()
        savePlacement()
        if (hadGuide) placeWindows()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        savePlacement()
        resetDrag()
        coverDialog?.window?.decorView?.post { placeWindows() }
    }

    private fun placeWindows() {
        val cover = coverDialog?.window ?: return
        val screen = screen() ?: return
        loadPlacement(screen.orientation)
        updateCoverBounds(screen)
        setWindowFrame(cover, coverBounds)
        val editorWindow = editorDialog?.window ?: return
        val snapX = coverBounds.centerX().takeIf { centerSnap?.isSnapped == true }
        val frame = editor?.place(coverBounds, screen.width, screen.height, snapX) ?: return
        setWindowFrame(editorWindow, frame)
    }

    private fun updateCoverBounds(screen: Screen) {
        val width = (area.width() * screen.width).roundToInt()
            .coerceIn(dp(24).coerceAtMost(screen.width), screen.width)
        val height = (area.height() * screen.height).roundToInt()
            .coerceIn(dp(6).coerceAtMost(screen.height), screen.height)
        val left = if (centered) {
            centerLeft(screen, width).roundToInt()
        } else {
            (area.left * screen.width).roundToInt().coerceIn(0, screen.width - width)
        }
        val top = (area.top * screen.height).roundToInt().coerceIn(0, screen.height - height)
        coverBounds.set(left, top, left + width, top + height)
    }

    private fun centerLeft(screen: Screen, width: Int) =
        (screen.centerX - width / 2f).coerceIn(0f, (screen.width - width).coerceAtLeast(0).toFloat())

    private fun loadPlacement(orientation: Orientation) {
        if (placementOrientation == orientation) return
        savePlacement()
        placementOrientation = orientation
        resetDrag()
        val key = orientation.key
        val left = placements.getFloat("$key.left", 0.12f)
        val top = placements.getFloat("$key.top", 0.77f)
        val right = placements.getFloat("$key.right", 0.88f)
        val bottom = placements.getFloat("$key.bottom", 0.83f)
        if (left >= 0f && top >= 0f && right <= 1f && bottom <= 1f && left < right && top < bottom) {
            area.set(left, top, right, bottom)
            centered = placements.getBoolean("$key.centered", true)
        } else {
            area.set(0.12f, 0.77f, 0.88f, 0.83f)
            centered = true
        }
    }

    private fun savePlacement() {
        val key = placementOrientation?.key ?: return
        if (!placementChanged) return
        placements.edit()
            .putFloat("$key.left", area.left)
            .putFloat("$key.top", area.top)
            .putFloat("$key.right", area.right)
            .putFloat("$key.bottom", area.bottom)
            .putBoolean("$key.centered", centered)
            .apply()
        placementChanged = false
    }

    private fun setWindowFrame(window: Window, frame: Rect) {
        val attrs = window.attributes
        if (attrs.x == frame.left && attrs.y == frame.top &&
            attrs.width == frame.width() && attrs.height == frame.height()
        ) return
        attrs.x = frame.left
        attrs.y = frame.top
        attrs.width = frame.width()
        attrs.height = frame.height()
        window.attributes = attrs
    }

    @Suppress("DEPRECATION")
    private fun screen(): Screen? {
        val manager = windowManager ?: return null
        val size = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = manager.currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            Screen(
                metrics.bounds.width() - insets.left - insets.right,
                metrics.bounds.height() - insets.top - insets.bottom,
                metrics.bounds.width() / 2f - insets.left,
                orientationOf(metrics.bounds.width(), metrics.bounds.height()),
            )
        } else {
            val point = Point().also { manager.defaultDisplay.getSize(it) }
            val displaySize = Point().also { manager.defaultDisplay.getRealSize(it) }
            Screen(point.x, point.y, point.x / 2f, orientationOf(displaySize.x, displaySize.y))
        }
        return size.takeIf { it.width > 0 && it.height > 0 }
    }

    private fun orientationOf(width: Int, height: Int) =
        if (width > height) Orientation.LANDSCAPE else Orientation.PORTRAIT

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    private fun startNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "字幕遮挡", NotificationManager.IMPORTANCE_LOW)
            )
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, OverlayService::class.java).setAction(ACTION_CLOSE),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val built = notification.setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle(getString(R.string.overlay_notification_title, getString(R.string.app_name)))
            .setContentText("轻点遮挡条可调整位置和大小")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "关闭悬浮窗", stop).build())
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, built, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, built)
        }
    }

    private fun fail(message: String) {
        removeWindows()
        status.value = OverlayState(error = message)
        stopSelf()
    }

    private fun closeOverlay() {
        removeWindows()
        status.value = OverlayState()
        stopSelf()
    }

    private fun hideEditor() {
        savePlacement()
        val dialog = editorDialog
        editorDialog = null
        editor = null
        resetDrag()
        dialog?.dismiss()
    }

    private fun removeWindows() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            blurListener?.let { windowManager?.removeCrossWindowBlurEnabledListener(it) }
        }
        blurListener = null
        hideEditor()
        coverDialog?.dismiss()
        coverDialog = null
        windowManager = null
        centerSnap = null
    }

    override fun onDestroy() {
        removeWindows()
        if (status.value.isOpen) status.value = OverlayState()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        private const val ACTION_SHOW = "show"
        private const val ACTION_CLOSE = "close"
        private const val ACTION_RECOLOR = "recolor"
        private const val EXTRA_COLOR = "color"
        private const val CHANNEL_ID = "subtitle_overlay"
        private const val NOTIFICATION_ID = 1
        internal const val DEFAULT_COLOR = 0xff151515.toInt()
        private val status = MutableStateFlow(OverlayState())
        internal val state = status.asStateFlow()

        internal fun showIntent(context: Context, color: Int) =
            Intent(context, OverlayService::class.java).setAction(ACTION_SHOW).putExtra(EXTRA_COLOR, color)

        internal fun recolorIntent(context: Context, color: Int) =
            Intent(context, OverlayService::class.java).setAction(ACTION_RECOLOR).putExtra(EXTRA_COLOR, color)
    }
}
