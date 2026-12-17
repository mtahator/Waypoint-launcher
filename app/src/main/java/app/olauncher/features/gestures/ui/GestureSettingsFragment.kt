package app.olauncher.features.gestures.ui

import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.core.os.bundleOf
import androidx.lifecycle.ViewModelProvider
import app.olauncher.MainViewModel
import app.olauncher.core.ui.ExternalFlow
import app.olauncher.core.ui.openPage
import app.olauncher.data.Constants
import app.olauncher.data.Prefs
import app.olauncher.helper.createDialog
import app.olauncher.helper.isAccessServiceEnabled
import app.olauncher.helper.openUrl
import app.olauncher.listener.DeviceAdmin
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import app.olauncher.R
import app.olauncher.core.ui.PageBuilder
import app.olauncher.core.ui.WpPageFragment
import app.olauncher.core.ui.chooseOne
import app.olauncher.core.ui.pickApp
import app.olauncher.features.appearance.ui.GlassStyler
import app.olauncher.features.gestures.domain.Corner
import app.olauncher.features.gestures.domain.CornerGestureRecognizer
import app.olauncher.features.gestures.domain.GestureAction
import app.olauncher.features.gestures.domain.SafeInsets

class GestureSettingsFragment : WpPageFragment() {
    override val pageTitle = R.string.wp_gestures
    override val pageSubtitle = R.string.wp_gestures_subtitle

    private val viewModel by lazy { ViewModelProvider(requireActivity())[MainViewModel::class.java] }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // an app picked for a side swipe is saved by the view model
        viewModel.updateSwipeApps.observe(viewLifecycleOwner) { rebuild() }
    }

    // back from the system's accessibility screen: show whether double tap is on now
    override fun onResume() {
        super.onResume()
        rebuild()
    }

    // ---- side swipes

    private fun pickSwipeApp(flag: Int) {
        viewModel.getAppList(true)
        openPage(R.id.appListFragment, bundleOf(Constants.Key.FLAG to flag))
    }

    // ---- double tap to lock (accessibility service on Android 9+, device admin before)

    private fun lockOn(upstream: Prefs) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) upstream.lockModeOn && isAccessServiceEnabled(requireContext())
        else upstream.lockModeOn

    private fun toggleLock() {
        val ctx = requireContext()
        val upstream = Prefs(ctx)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (!upstream.lockModeOn && !isAccessServiceEnabled(ctx)) return askAccessibility()
            upstream.lockModeOn = !upstream.lockModeOn
        } else {
            val manager = ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val admin = ComponentName(ctx, DeviceAdmin::class.java)
            if (manager.isAdminActive(admin)) {
                runCatching { manager.removeActiveAdmin(admin) }
                upstream.lockModeOn = false
            } else {
                val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                    .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.admin_permission_message))
                requireActivity().startActivityForResult(intent, Constants.REQUEST_CODE_ENABLE_ADMIN)
            }
        }
        rebuild()
    }

    /** Prominent disclosure before sending the user to accessibility settings. */
    private fun askAccessibility() {
        requireContext().createDialog(
            title = R.string.double_tap_to_lock_screen,
            action = R.string.enable,
            message = R.string.accessibility_disclosure,
            neutral = R.string.not_working,
            onNeutral = { requireContext().openUrl(Constants.URL_DOUBLE_TAP) },
            onAction = { openAccessibilitySettings() },
        ).showRespectingStatusBar()
    }

    private fun openAccessibilitySettings() =
        ExternalFlow.start(this, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    override fun build(page: PageBuilder) {
        val prefs = container.prefs
        val upstream = Prefs(requireContext())
        page.card {
            header(getString(R.string.wp_side_swipes))
            toggle(getString(R.string.wp_swipe_left), upstream.swipeLeftEnabled) {
                upstream.swipeLeftEnabled = it
                rebuild()
            }
            if (upstream.swipeLeftEnabled) {
                row(getString(R.string.swipe_left_app), upstream.appNameSwipeLeft) { pickSwipeApp(Constants.FLAG_SET_SWIPE_LEFT_APP) }
            }
            toggle(getString(R.string.wp_swipe_right), upstream.swipeRightEnabled) {
                upstream.swipeRightEnabled = it
                rebuild()
            }
            if (upstream.swipeRightEnabled) {
                row(getString(R.string.swipe_right_app), upstream.appNameSwipeRight) { pickSwipeApp(Constants.FLAG_SET_SWIPE_RIGHT_APP) }
            }
            note(getString(R.string.wp_side_swipes_note))
        }
        page.card {
            header(getString(R.string.wp_taps))
            row(getString(R.string.double_tap_to_lock_screen), onOff(lockOn(upstream)), getString(R.string.wp_double_tap_hint)) { toggleLock() }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                row(getString(R.string.wp_open_accessibility_settings)) { openAccessibilitySettings() }
            }
        }
        page.card {
            header(getString(R.string.wp_corner_swipe))
            toggle(getString(R.string.wp_enabled), prefs.cornerSwipeEnabled) { prefs.cornerSwipeEnabled = it }
            row(getString(R.string.wp_corner), cornerLabel(prefs.cornerSwipeCorner)) { r ->
                val next = if (prefs.cornerSwipeCorner == Corner.TOP_END) Corner.TOP_START else Corner.TOP_END
                prefs.cornerSwipeCorner = next
                r.value = cornerLabel(next)
            }
            row(getString(R.string.wp_action), actionLabel(prefs.cornerSwipeAction)) { chooseAction() }
            row(getString(R.string.wp_sensitivity), sensitivityLabel(prefs.cornerSensitivity)) { r ->
                val next = (prefs.cornerSensitivity + 1) % 3
                prefs.cornerSensitivity = next
                r.value = sensitivityLabel(next)
            }
            note(getString(R.string.wp_corner_swipe_hint))
        }
        page.card {
            header(getString(R.string.wp_try_it))
            add(tryArea())
        }
    }

    private fun cornerLabel(c: Corner) = getString(if (c == Corner.TOP_END) R.string.wp_top_end else R.string.wp_top_start)

    private fun sensitivityLabel(v: Int) = getString(
        when (v) {
            0 -> R.string.wp_sensitive
            2 -> R.string.wp_firm
            else -> R.string.wp_normal
        }
    )

    private fun actionLabel(a: GestureAction): String = when (a) {
        is GestureAction.OpenApp -> getString(R.string.wp_open_app_named, appLabel(a.packageName))
        GestureAction.ToggleLauncherMonochrome -> getString(R.string.wp_action_toggle_monochrome)
        GestureAction.ToggleSystemGrayscale -> getString(R.string.wp_action_toggle_grayscale)
        GestureAction.OpenWorldClockPanel -> getString(R.string.wp_open_world_clock)
        GestureAction.ToggleWidgets -> getString(R.string.wp_action_toggle_widgets)
        GestureAction.None -> getString(R.string.wp_action_none)
    }

    private fun appLabel(pkg: String) = runCatching {
        val pm = requireContext().packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    private fun chooseAction() {
        val prefs = container.prefs
        val options = listOf(
            getString(R.string.wp_action_toggle_monochrome) to { prefs.cornerSwipeAction = GestureAction.ToggleLauncherMonochrome; rebuild() },
            getString(R.string.wp_action_toggle_grayscale) to { prefs.cornerSwipeAction = GestureAction.ToggleSystemGrayscale; rebuild() },
            getString(R.string.wp_open_world_clock) to { prefs.cornerSwipeAction = GestureAction.OpenWorldClockPanel; rebuild() },
            getString(R.string.wp_action_toggle_widgets) to { prefs.cornerSwipeAction = GestureAction.ToggleWidgets; rebuild() },
            getString(R.string.wp_action_open_app) to {
                requireContext().pickApp(this) { app ->
                    prefs.cornerSwipeAction = GestureAction.OpenApp(app.packageName, app.userSerial)
                    rebuild()
                }
            },
            getString(R.string.wp_action_none) to { prefs.cornerSwipeAction = GestureAction.None; rebuild() },
        )
        requireContext().chooseOne(R.string.wp_action, options.map { it.first }) { options[it].second() }
    }

    /** A sandbox using the exact recognizer and thresholds of the home screen. */
    @SuppressLint("ClickableViewAccessibility")
    private fun tryArea(): FrameLayout {
        val ctx = requireContext()
        val prefs = container.prefs
        val density = resources.displayMetrics.density
        val area = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (220 * density).toInt())
            background = GlassStyler.card(ctx)
            contentDescription = getString(R.string.wp_try_it_description)
        }
        val label = TextView(ctx, null, 0, R.style.TextSmall).apply {
            text = getString(R.string.wp_try_it_idle)
            gravity = Gravity.CENTER
            setShadowLayer(0f, 0f, 0f, 0)
        }
        area.addView(label, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        val recognizer = CornerSwipeLayout.recognizerFor(ctx, prefs.cornerSensitivity)
        var downX = 0f
        var downY = 0f
        var downAt = 0L
        var owned = false
        area.setOnTouchListener { v, e ->
            val isRtl = v.layoutDirection == View.LAYOUT_DIRECTION_RTL
            val zone = recognizer.zone(v.width, prefs.cornerSwipeCorner, isRtl, SafeInsets())
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.x; downY = e.y; downAt = SystemClock.uptimeMillis()
                    owned = recognizer.ownsDown(zone, e.x, e.y)
                    label.text = getString(if (owned) R.string.wp_try_it_in_zone else R.string.wp_try_it_outside)
                }
                MotionEvent.ACTION_UP -> if (owned) {
                    val ok = recognizer.isRecognized(
                        e.x - downX, e.y - downY, SystemClock.uptimeMillis() - downAt,
                        recognizer.inwardSign(prefs.cornerSwipeCorner, isRtl),
                    )
                    label.text = getString(if (ok) R.string.wp_try_it_recognized else R.string.wp_try_it_not_recognized)
                    if (ok) v.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                }
            }
            true
        }
        return area
    }
}
