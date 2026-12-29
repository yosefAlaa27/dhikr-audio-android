package com.dhikr.audio.overlay

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.dhikr.audio.R
import com.dhikr.audio.data.DhikrPrefs
import com.dhikr.audio.ui.MainActivity
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Displays a compact, semi-transparent floating Tasbih counter bubble above other apps.
 * - Tap to increment (English digits 0..9999).
 * - Adjustable diameter (30dp..68dp, default 44dp) and transparency (25%..90%, default 55%).
 * - Drag against the left or right wall to snap & dock into a tiny mini-watch/square wall tab.
 * - Tap the docked wall tab to pop it back out into the circular counter.
 */
class FloatingTasbihService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: DhikrPrefs

    private var rootContainer: FrameLayout? = null
    private var countTextView: TextView? = null
    private var dockIndicatorView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var dockSide: FloatingTasbihMath.DockSide = FloatingTasbihMath.DockSide.NONE

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = DhikrPrefs(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HIDE -> {
                prefs.floatingEnabled = false
                removeOverlayView()
                broadcastStateChanged()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_UPDATE -> {
                if (rootContainer != null) {
                    applyAppearanceAndLayout()
                } else if (prefs.floatingEnabled && canDrawOverlays(this)) {
                    startAsForeground()
                    showOverlayView()
                }
                return START_STICKY
            }

            ACTION_VOICE_PULSE -> {
                if (rootContainer != null) {
                    applyAppearanceAndLayout()
                    rootContainer?.let { animateVoiceRecognizedPulse(it) }
                    broadcastStateChanged()
                } else if (prefs.floatingEnabled && canDrawOverlays(this)) {
                    startAsForeground()
                    showOverlayView()
                    rootContainer?.let { animateVoiceRecognizedPulse(it) }
                    broadcastStateChanged()
                }
                return START_STICKY
            }

            else -> {
                if (!canDrawOverlays(this)) {
                    prefs.floatingEnabled = false
                    broadcastStateChanged()
                    stopSelf()
                    return START_NOT_STICKY
                }
                prefs.floatingEnabled = true
                startAsForeground()
                if (rootContainer == null) {
                    showOverlayView()
                } else {
                    applyAppearanceAndLayout()
                }
                broadcastStateChanged()
                return START_STICKY
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (rootContainer != null) {
            clampPositionToScreen()
        }
    }

    override fun onDestroy() {
        removeOverlayView()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startAsForeground() {
        ensureNotificationChannel()

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0

        val openPending = PendingIntent.getActivity(this, 10, openIntent, piFlags)

        val hideIntent = Intent(this, FloatingTasbihService::class.java).apply {
            action = ACTION_HIDE
        }
        val hidePending = PendingIntent.getService(this, 11, hideIntent, piFlags)

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_dhikr_notification)
            .setContentTitle(getString(R.string.floating_notif_title))
            .setContentText(getString(R.string.floating_notif_desc))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.floating_notif_hide), hidePending)
            .build()

        try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to promote floating service to foreground", e)
        }
    }

    private fun stopForegroundCompat() {
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (mgr.getNotificationChannel(CHANNEL_ID) != null) return
            val ch = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.floating_channel_name),
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = getString(R.string.floating_notif_desc)
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
            mgr.createNotificationChannel(ch)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showOverlayView() {
        removeOverlayView()

        dockSide = prefs.floatingDockedSide

        val container = FrameLayout(this).apply {
            isClickable = true
            isHapticFeedbackEnabled = true
        }

        val tv = TextView(this).apply {
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            maxLines = 1
            setShadowLayer(3f, 0f, 1f, Color.argb(210, 0, 0, 0))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            )
        }

        // Tiny watch-dial / handle bar displayed when snapped against the left or right wall
        val dockBar = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpToPx(3f).toFloat()
                setColor(Color.argb(230, 232, 200, 114))
            }
            layoutParams = FrameLayout.LayoutParams(
                dpToPx(4f),
                dpToPx(16f),
                Gravity.CENTER
            )
        }

        container.addView(tv)
        container.addView(dockBar)

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels
        val diameterPx = dpToPx(prefs.floatingDiameterDp.toFloat())
        val initialX = if (prefs.floatingPosX >= 0) {
            prefs.floatingPosX
        } else {
            (screenW - diameterPx - dpToPx(18f)).coerceAtLeast(dpToPx(16f))
        }
        val initialY = prefs.floatingPosY.coerceIn(dpToPx(48f), (screenH - diameterPx - dpToPx(64f)).coerceAtLeast(dpToPx(48f)))

        val params = WindowManager.LayoutParams(
            diameterPx,
            diameterPx,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
        }

        rootContainer = container
        countTextView = tv
        dockIndicatorView = dockBar
        layoutParams = params

        attachTouchListener(container)

        try {
            windowManager.addView(container, params)
            applyAppearanceAndLayout()
        } catch (e: Exception) {
            Log.e(TAG, "Failed adding floating overlay view", e)
            rootContainer = null
            prefs.floatingEnabled = false
            broadcastStateChanged()
            stopSelf()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachTouchListener(container: FrameLayout) {
        val touchSlopPx = dpToPx(9f).toFloat()
        val edgeDockThresholdPx = dpToPx(14f)
        val undockPullDistancePx = dpToPx(36f)

        var downRawX = 0f
        var downRawY = 0f
        var startParamX = 0
        var startParamY = 0
        var isDragging = false

        container.setOnTouchListener { _, event ->
            val params = layoutParams ?: return@setOnTouchListener false
            val screenW = resources.displayMetrics.widthPixels
            val screenH = resources.displayMetrics.heightPixels

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startParamX = params.x
                    startParamY = params.y
                    isDragging = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!isDragging && hypot(dx.toDouble(), dy.toDouble()) > touchSlopPx) {
                        isDragging = true
                    }
                    if (isDragging) {
                        if (dockSide != FloatingTasbihMath.DockSide.NONE) {
                            // Allow sliding up/down along the wall, OR pulling inward to pop back out
                            val pulledInward = when (dockSide) {
                                FloatingTasbihMath.DockSide.LEFT -> dx > undockPullDistancePx
                                FloatingTasbihMath.DockSide.RIGHT -> dx < -undockPullDistancePx
                                else -> false
                            }
                            if (pulledInward) {
                                dockSide = FloatingTasbihMath.DockSide.NONE
                                prefs.floatingDockedSide = dockSide
                                applyAppearanceAndLayout()
                                val bubblePx = dpToPx(prefs.floatingDiameterDp.toFloat())
                                params.x = (event.rawX - bubblePx / 2f).roundToInt()
                                    .coerceIn(0, (screenW - bubblePx).coerceAtLeast(0))
                                params.y = (event.rawY - bubblePx / 2f).roundToInt()
                                    .coerceIn(dpToPx(24f), (screenH - bubblePx - dpToPx(24f)).coerceAtLeast(dpToPx(24f)))
                                updateWindowLayoutSafely()
                                downRawX = event.rawX
                                downRawY = event.rawY
                                startParamX = params.x
                                startParamY = params.y
                            } else {
                                val tabH = dpToPx(DOCK_HEIGHT_DP)
                                params.y = (startParamY + dy.roundToInt())
                                    .coerceIn(dpToPx(36f), (screenH - tabH - dpToPx(36f)).coerceAtLeast(dpToPx(36f)))
                                updateWindowLayoutSafely()
                            }
                        } else {
                            val bubblePx = dpToPx(prefs.floatingDiameterDp.toFloat())
                            params.x = (startParamX + dx.roundToInt())
                                .coerceIn(0, (screenW - bubblePx).coerceAtLeast(0))
                            params.y = (startParamY + dy.roundToInt())
                                .coerceIn(dpToPx(24f), (screenH - bubblePx - dpToPx(24f)).coerceAtLeast(dpToPx(24f)))
                            updateWindowLayoutSafely()
                        }
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!isDragging) {
                        handleTap(container)
                    } else {
                        handleDragRelease(params, screenW, edgeDockThresholdPx)
                    }
                    true
                }

                else -> false
            }
        }
    }

    private fun handleTap(container: FrameLayout) {
        container.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

        if (dockSide != FloatingTasbihMath.DockSide.NONE) {
            // Pop back out from the wall into the circular counter bubble
            val previousSide = dockSide
            dockSide = FloatingTasbihMath.DockSide.NONE
            prefs.floatingDockedSide = dockSide

            val params = layoutParams
            val screenW = resources.displayMetrics.widthPixels
            val bubblePx = dpToPx(prefs.floatingDiameterDp.toFloat())
            val inset = dpToPx(18f)
            if (params != null) {
                params.x = when (previousSide) {
                    FloatingTasbihMath.DockSide.LEFT -> inset
                    FloatingTasbihMath.DockSide.RIGHT -> (screenW - bubblePx - inset).coerceAtLeast(0)
                    else -> params.x
                }
                prefs.floatingPosX = params.x
                prefs.floatingPosY = params.y
            }
            applyAppearanceAndLayout()
            animatePop(container)
            return
        }

        // Expanded circular bubble tap: increment counter up to 9999
        val updated = FloatingTasbihMath.increment(prefs.floatingCount)
        prefs.floatingCount = updated
        refreshCountText()
        animateTapPulse(container)
        broadcastStateChanged()
    }

    private fun handleDragRelease(
        params: WindowManager.LayoutParams,
        screenW: Int,
        edgeDockThresholdPx: Int
    ) {
        if (dockSide == FloatingTasbihMath.DockSide.NONE) {
            val bubblePx = dpToPx(prefs.floatingDiameterDp.toFloat())
            val detected = FloatingTasbihMath.detectWallDock(
                xPx = params.x,
                bubbleWidthPx = bubblePx,
                screenWidthPx = screenW,
                thresholdPx = edgeDockThresholdPx
            )
            if (detected != FloatingTasbihMath.DockSide.NONE) {
                dockSide = detected
                prefs.floatingDockedSide = dockSide
                prefs.floatingPosY = params.y
                applyAppearanceAndLayout()
                rootContainer?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                return
            }
        }
        prefs.floatingPosX = params.x
        prefs.floatingPosY = params.y
    }

    private fun applyAppearanceAndLayout() {
        val container = rootContainer ?: return
        val tv = countTextView ?: return
        val dockBar = dockIndicatorView ?: return
        val params = layoutParams ?: return

        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels
        val opacityFloat = (prefs.floatingOpacityPercent / 100f).coerceIn(0.25f, 0.95f)
        container.alpha = opacityFloat

        if (dockSide != FloatingTasbihMath.DockSide.NONE) {
            // Compact mini rounded-square / watch-handle docked flush to left or right wall
            val tabW = dpToPx(DOCK_WIDTH_DP)
            val tabH = dpToPx(DOCK_HEIGHT_DP)
            val corner = dpToPx(10f).toFloat()

            val radii = if (dockSide == FloatingTasbihMath.DockSide.LEFT) {
                floatArrayOf(0f, 0f, corner, corner, corner, corner, 0f, 0f)
            } else {
                floatArrayOf(corner, corner, 0f, 0f, 0f, 0f, corner, corner)
            }

            container.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = radii
                setColor(Color.argb(235, 11, 59, 46))
                setStroke(dpToPx(1.2f), Color.argb(210, 226, 186, 97))
            }

            tv.visibility = View.GONE
            dockBar.visibility = View.VISIBLE

            params.width = tabW
            params.height = tabH
            params.x = if (dockSide == FloatingTasbihMath.DockSide.LEFT) 0 else (screenW - tabW).coerceAtLeast(0)
            params.y = params.y.coerceIn(dpToPx(36f), (screenH - tabH - dpToPx(36f)).coerceAtLeast(dpToPx(36f)))
        } else {
            // Small circular transparent counter bubble
            val diameterDp = prefs.floatingDiameterDp
            val diameterPx = dpToPx(diameterDp.toFloat())

            container.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(228, 11, 59, 46))
                setStroke(dpToPx(1.4f), Color.argb(200, 226, 186, 97))
            }

            tv.visibility = View.VISIBLE
            dockBar.visibility = View.GONE
            refreshCountText()

            params.width = diameterPx
            params.height = diameterPx
            params.x = params.x.coerceIn(0, (screenW - diameterPx).coerceAtLeast(0))
            params.y = params.y.coerceIn(dpToPx(24f), (screenH - diameterPx - dpToPx(24f)).coerceAtLeast(dpToPx(24f)))
        }

        updateWindowLayoutSafely()
    }

    private fun refreshCountText() {
        val tv = countTextView ?: return
        val count = prefs.floatingCount
        tv.text = FloatingTasbihMath.formatEnglishCount(count)
        tv.setTextSize(
            TypedValue.COMPLEX_UNIT_SP,
            FloatingTasbihMath.textSizeSpFor(prefs.floatingDiameterDp, count)
        )
    }

    private fun clampPositionToScreen() {
        applyAppearanceAndLayout()
    }

    private fun updateWindowLayoutSafely() {
        val container = rootContainer ?: return
        val params = layoutParams ?: return
        try {
            windowManager.updateViewLayout(container, params)
        } catch (e: Exception) {
            Log.w(TAG, "updateViewLayout failed", e)
        }
    }

    private fun removeOverlayView() {
        rootContainer?.let { view ->
            try {
                windowManager.removeView(view)
            } catch (_: Exception) {
            }
        }
        rootContainer = null
        countTextView = null
        dockIndicatorView = null
        layoutParams = null
    }

    private fun animateTapPulse(view: View) {
        view.animate().cancel()
        view.animate()
            .scaleX(0.86f)
            .scaleY(0.86f)
            .setDuration(55L)
            .withEndAction {
                view.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(75L)
                    .start()
            }
            .start()
    }

    private fun animatePop(view: View) {
        view.animate().cancel()
        view.scaleX = 0.72f
        view.scaleY = 0.72f
        view.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(140L)
            .start()
    }

    private fun animateVoiceRecognizedPulse(view: View) {
        val baseAlpha = (prefs.floatingOpacityPercent / 100f).coerceIn(0.25f, 0.95f)
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        view.animate().cancel()
        view.animate()
            .scaleX(1.18f)
            .scaleY(1.18f)
            .alpha(0.98f)
            .setDuration(120L)
            .withEndAction {
                view.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(baseAlpha)
                    .setDuration(220L)
                    .start()
            }
            .start()
    }

    private fun broadcastStateChanged() {
        val intent = Intent(ACTION_FLOATING_STATE_CHANGED).apply {
            setPackage(packageName)
        }
        sendBroadcast(intent)
    }

    private fun dpToPx(dp: Float): Int =
        (dp * resources.displayMetrics.density).roundToInt().coerceAtLeast(1)

    companion object {
        private const val TAG = "FloatingTasbihService"
        private const val CHANNEL_ID = "floating_tasbih_channel"
        private const val NOTIFICATION_ID = 7002

        private const val DOCK_WIDTH_DP = 20f
        private const val DOCK_HEIGHT_DP = 36f

        const val ACTION_SHOW = "com.dhikr.audio.action.FLOATING_SHOW"
        const val ACTION_UPDATE = "com.dhikr.audio.action.FLOATING_UPDATE"
        const val ACTION_VOICE_PULSE = "com.dhikr.audio.action.FLOATING_VOICE_PULSE"
        const val ACTION_HIDE = "com.dhikr.audio.action.FLOATING_HIDE"
        const val ACTION_FLOATING_STATE_CHANGED = "com.dhikr.audio.action.FLOATING_STATE_CHANGED"

        fun canDrawOverlays(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(context)
            } else {
                true
            }
        }

        fun show(context: Context) {
            if (!canDrawOverlays(context)) return
            val intent = Intent(context, FloatingTasbihService::class.java).apply {
                action = ACTION_SHOW
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun updateIfRunning(context: Context) {
            val prefs = DhikrPrefs(context)
            if (!prefs.floatingEnabled || !canDrawOverlays(context)) return
            val intent = Intent(context, FloatingTasbihService::class.java).apply {
                action = ACTION_UPDATE
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun pulseRecognized(context: Context) {
            val prefs = DhikrPrefs(context)
            if (!prefs.floatingEnabled || !canDrawOverlays(context)) return
            val intent = Intent(context, FloatingTasbihService::class.java).apply {
                action = ACTION_VOICE_PULSE
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun hide(context: Context) {
            val intent = Intent(context, FloatingTasbihService::class.java).apply {
                action = ACTION_HIDE
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }
    }
}
