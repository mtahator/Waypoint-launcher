package app.olauncher.features.appearance.ui

import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import android.view.Gravity
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.ViewModelProvider
import app.olauncher.MainViewModel
import app.olauncher.core.ui.Row
import app.olauncher.databinding.DialogTextSizeBinding
import app.olauncher.helper.createDialog
import app.olauncher.helper.hideStatusBar
import app.olauncher.helper.isOlauncherDefault
import app.olauncher.helper.isTablet
import app.olauncher.helper.openUrl
import app.olauncher.helper.setPlainWallpaper
import app.olauncher.helper.showStatusBar
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import app.olauncher.core.WaypointPrefs
import app.olauncher.core.ui.chooseOne
import app.olauncher.R
import app.olauncher.data.Prefs
import app.olauncher.core.ui.ExternalFlow
import app.olauncher.core.ui.PageBuilder
import app.olauncher.core.ui.WpPageFragment
import app.olauncher.helper.copyToClipboard
import app.olauncher.helper.isDarkThemeOn
import app.olauncher.helper.showToast

class AppearanceSettingsFragment : WpPageFragment() {
    override val pageTitle = R.string.wp_appearance

    private val viewModel by lazy { ViewModelProvider(requireActivity())[MainViewModel::class.java] }
    private var textSizeRow: Row? = null

    override fun onDestroyView() {
        textSizeRow = null
        super.onDestroyView()
    }

    // ---- theme mode (light / dark / system)

    private fun themeLabel(mode: Int) = getString(
        when (mode) {
            AppCompatDelegate.MODE_NIGHT_YES -> R.string.dark
            AppCompatDelegate.MODE_NIGHT_NO -> R.string.light
            else -> R.string.system_default
        }
    )

    private fun chooseThemeMode() {
        val modes = listOf(AppCompatDelegate.MODE_NIGHT_NO, AppCompatDelegate.MODE_NIGHT_YES, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        requireContext().chooseOne(R.string.theme_mode, modes.map { themeLabel(it) }) { i ->
            val mode = modes[i]
            if (AppCompatDelegate.getDefaultNightMode() == mode) return@chooseOne
            // daily wallpaper follows the theme by itself; otherwise ask before touching the user's wallpaper
            if (Prefs(requireContext()).dailyWallpaper) applyThemeMode(mode, plainWallpaper = true)
            else askThemeWallpaper(mode)
        }
    }

    private fun wouldBeDark(mode: Int) = when (mode) {
        AppCompatDelegate.MODE_NIGHT_YES -> true
        AppCompatDelegate.MODE_NIGHT_NO -> false
        else -> Resources.getSystem().configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }

    /** Keep the current wallpaper, or switch to a plain one matching the theme. Closing the dialog cancels. */
    private fun askThemeWallpaper(mode: Int) {
        val dark = wouldBeDark(mode)
        requireContext().createDialog(
            title = R.string.wallpaper,
            action = if (dark) R.string.black else R.string.white,
            message = R.string.theme_wallpaper_message,
            neutral = R.string.keep_current,
            onNeutral = { applyThemeMode(mode, plainWallpaper = false) },
            onAction = { applyThemeMode(mode, plainWallpaper = true) },
        ).showRespectingStatusBar()
    }

    private fun applyThemeMode(mode: Int, plainWallpaper: Boolean) {
        val upstream = Prefs(requireContext())
        upstream.appTheme = mode
        if (plainWallpaper) setPlainWallpaper(requireContext(), if (wouldBeDark(mode)) android.R.color.black else android.R.color.white)
        if (upstream.dailyWallpaper) viewModel.setWallpaperWorker()
        requireActivity().recreate()
    }

    // ---- text

    private fun formatScale(scale: Float): String = String.format(java.util.Locale.US, "%.1f", scale)

    /** A stepper; the new size is applied (the launcher redraws) when the dialog closes. */
    private fun showTextSizeDialog() {
        val ctx = requireContext()
        val upstream = Prefs(ctx)
        val maxScale = if (isTablet(ctx)) 2.0f else 1.5f
        var pending = upstream.textSizeScale
        var stepper: DialogTextSizeBinding? = null
        val dialog = ctx.createDialog(R.string.text_size, R.string.okay) { parent ->
            DialogTextSizeBinding.inflate(layoutInflater, parent, false).also { stepper = it }.root
        }
        stepper?.let { b ->
            b.textSizeCurrent.text = formatScale(pending)
            val step = { delta: Float ->
                pending = (Math.round((pending + delta) * 10f) / 10f).coerceIn(0.5f, maxScale)
                b.textSizeCurrent.text = formatScale(pending)
                textSizeRow?.value = formatScale(pending)
            }
            b.textSizeMinus.setOnClickListener { step(-0.1f) }
            b.textSizePlus.setOnClickListener { step(0.1f) }
        }
        dialog.setOnDismissListener {
            if (upstream.textSizeScale != pending) {
                upstream.textSizeScale = pending
                activity?.takeIf { !it.isChangingConfigurations }?.recreate()
            }
        }
        dialog.showRespectingStatusBar()
    }

    // ---- wallpaper

    private fun setDailyWallpaper(on: Boolean) {
        val ctx = requireContext()
        val upstream = Prefs(ctx)
        val isDefault = isOlauncherDefault(ctx)
        if (on && upstream.appTheme == AppCompatDelegate.MODE_NIGHT_YES && !isDefault) {
            ctx.showToast(R.string.set_as_default_launcher_first)
        } else {
            upstream.dailyWallpaper = on
            if (on) {
                viewModel.setWallpaperWorker()
                ctx.showToast(getString(if (isDefault) R.string.your_wallpaper_will_update_shortly else R.string.olauncher_is_not_default_launcher))
            } else viewModel.cancelWallpaperWorker()
        }
        rebuild()
    }

    /** Replaces the wallpaper with plain black or white (matching the theme) after asking. */
    private fun askPlainWallpaper() {
        val ctx = requireContext()
        val dark = ctx.isDarkThemeOn()
        ctx.createDialog(
            title = R.string.wp_plain_wallpaper,
            action = if (dark) R.string.black else R.string.white,
            message = R.string.wp_plain_wallpaper_message,
            onAction = {
                setPlainWallpaper(ctx, if (dark) android.R.color.black else android.R.color.white)
                if (Prefs(ctx).dailyWallpaper) viewModel.cancelWallpaperWorker()
                rebuild()
            },
        ).showRespectingStatusBar()
    }

    private fun alignmentLabel(g: Int) = getString(
        when (g) {
            Gravity.START -> R.string.wp_align_left
            Gravity.CENTER -> R.string.wp_align_center
            else -> R.string.wp_align_right
        }
    )

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        ExternalFlow.active = false
        if (uri == null) return@registerForActivityResult
        launchUi {
            if (container.backdrop.importPhoto(uri)) {
                container.prefs.glassBackground = WaypointPrefs.BG_PHOTO
                refreshBackdrop()
            } else requireContext().showToast(R.string.wp_photo_failed)
        }
    }

    private fun backgroundLabel(v: String) = getString(
        when (v) {
            WaypointPrefs.BG_PHOTO -> R.string.wp_bg_photo
            WaypointPrefs.BG_WALLPAPER -> R.string.wp_bg_wallpaper
            else -> R.string.wp_bg_aurora
        }
    )

    private fun ribLabel(v: Int) = getString(
        when (v) {
            0 -> R.string.wp_ribs_narrow
            2 -> R.string.wp_ribs_wide
            else -> R.string.wp_ribs_normal
        }
    )

    private fun chooseBackground() {
        val prefs = container.prefs
        val options = listOf<Pair<String, () -> Unit>>(
            getString(R.string.wp_bg_aurora) to { prefs.glassBackground = WaypointPrefs.BG_AURORA; refreshBackdrop() },
            getString(R.string.wp_bg_photo_pick) to {
                ExternalFlow.active = true
                pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            getString(R.string.wp_bg_wallpaper) to { prefs.glassBackground = WaypointPrefs.BG_WALLPAPER; refreshBackdrop() },
        )
        requireContext().chooseOne(R.string.wp_glass_background, options.map { it.first }) { options[it].second() }
    }

    /** Re-renders the reeded glass off the main thread, then swaps the window background. */
    private fun refreshBackdrop() = launchUi {
        if (container.prefs.glassBackground != WaypointPrefs.BG_WALLPAPER) container.backdrop.load()
        container.appearance.apply(requireActivity())
        rebuild()
    }

    private fun nextAlignment(g: Int) = when (g) {
        Gravity.END -> Gravity.START
        Gravity.START -> Gravity.CENTER
        else -> Gravity.END
    }

    private fun positionLabel(v: Int): String = when (v) {
        0 -> getString(R.string.wp_position_top)
        50 -> getString(R.string.wp_position_center)
        100 -> getString(R.string.wp_position_bottom)
        else -> "$v%"
    }

    override fun build(page: PageBuilder) {
        val prefs = container.prefs
        val upstream = Prefs(requireContext())
        page.card {
            header(getString(R.string.wp_theme))
            row(getString(R.string.theme_mode), themeLabel(upstream.appTheme)) { chooseThemeMode() }
            toggle(getString(R.string.wp_glass_theme), prefs.glassTheme, getString(R.string.wp_glass_theme_hint)) {
                prefs.glassTheme = it
                // Surfaces are styled at view creation: restart in a fresh window, back on this page.
                container.appearance.restartFresh(requireActivity()) { putExtra(app.olauncher.MainActivity.EXTRA_OPEN_APPEARANCE, true) }
            }
            if (prefs.glassTheme) {
                row(getString(R.string.wp_glass_background), backgroundLabel(prefs.glassBackground)) { chooseBackground() }
                if (prefs.glassBackground != WaypointPrefs.BG_WALLPAPER) {
                    toggle(getString(R.string.wp_glass_mono), prefs.glassMonochrome, getString(R.string.wp_glass_mono_hint)) {
                        prefs.glassMonochrome = it
                        refreshBackdrop()
                    }
                    row(getString(R.string.wp_glass_ribs), ribLabel(prefs.glassRibWidth)) { r ->
                        prefs.glassRibWidth = (prefs.glassRibWidth + 1) % 3
                        r.value = ribLabel(prefs.glassRibWidth)
                        refreshBackdrop()
                    }
                }
                note(getString(if (prefs.glassBackground == WaypointPrefs.BG_WALLPAPER) R.string.wp_glass_wallpaper_note else R.string.wp_glass_backdrop_note))
            }
        }
        page.card {
            header(getString(R.string.wp_text))
            textSizeRow = row(getString(R.string.text_size), formatScale(upstream.textSizeScale)) { showTextSizeDialog() }
            toggle(getString(R.string.bold_font), upstream.boldFont) {
                upstream.boldFont = it
                requireActivity().recreate()
            }
        }
        page.card {
            header(getString(R.string.wp_home_layout))
            row(getString(R.string.wp_alignment), alignmentLabel(upstream.homeAlignment)) { r ->
                val next = nextAlignment(upstream.homeAlignment)
                viewModel.updateHomeAlignment(next)
                r.value = alignmentLabel(next)
            }
            row(getString(R.string.wp_app_list_alignment), alignmentLabel(upstream.appLabelAlignment)) { r ->
                val next = nextAlignment(upstream.appLabelAlignment)
                upstream.appLabelAlignment = next
                r.value = alignmentLabel(next)
            }
            slider(getString(R.string.wp_apps_position), prefs.homeAppsPosition, max = 100, step = 5, label = { positionLabel(it) }) {
                upstream.homeBottomAlignment = false // the slider replaces upstream's top/bottom choice
                prefs.homeAppsPosition = it
            }
            note(getString(R.string.wp_apps_position_hint))
            toggle(getString(R.string.notification_bar), upstream.showStatusBar, getString(R.string.wp_status_bar_hint)) {
                upstream.showStatusBar = it
                requireActivity().window.apply { if (it) showStatusBar() else hideStatusBar() }
            }
        }
        page.card {
            header(getString(R.string.wallpaper))
            toggle(getString(R.string.daily_wallpaper_update), upstream.dailyWallpaper, getString(R.string.wp_daily_wallpaper_hint)) { setDailyWallpaper(it) }
            if (upstream.dailyWallpaper && upstream.dailyWallpaperUrl.isNotBlank()) {
                row(getString(R.string.wp_daily_wallpaper_open)) { requireContext().openUrl(upstream.dailyWallpaperUrl) }
            }
            row(getString(R.string.wp_plain_wallpaper), subtitle = getString(R.string.wp_plain_wallpaper_hint)) { askPlainWallpaper() }
        }
        page.card {
            header(getString(R.string.wp_launcher_look))
            toggle(getString(R.string.wp_launcher_monochrome), prefs.launcherMonochrome, getString(R.string.wp_launcher_monochrome_hint)) {
                container.appearance.setMonochrome(it)
                container.appearance.apply(requireActivity())
            }
            val oled = toggle(getString(R.string.wp_oled_black), prefs.oledBlack, getString(R.string.wp_oled_black_hint)) {
                prefs.oledBlack = it
                container.appearance.apply(requireActivity())
            }
            if (!requireContext().isDarkThemeOn()) oled.subtitle = getString(R.string.wp_oled_needs_dark)
        }
        page.card {
            header(getString(R.string.wp_system_grayscale))
            note(getString(R.string.wp_system_grayscale_explainer))
            val grayscale = container.grayscale
            grayscale.wellbeingIntent()?.let { intent ->
                row(getString(R.string.wp_open_bedtime)) { ExternalFlow.start(this@AppearanceSettingsFragment, intent) }
            }
            row(getString(R.string.wp_open_accessibility), subtitle = getString(R.string.wp_open_accessibility_hint)) {
                ExternalFlow.start(this@AppearanceSettingsFragment, grayscale.accessibilityIntent())
            }
        }
        page.card {
            header(getString(R.string.wp_advanced_grayscale))
            val grayscale = container.grayscale
            if (grayscale.isAvailable()) {
                toggle(getString(R.string.wp_system_grayscale), grayscale.isOn(), getString(R.string.wp_advanced_grayscale_on_hint)) {
                    if (!grayscale.set(it)) requireContext().showToast(R.string.wp_grayscale_failed)
                }
            } else {
                note(getString(R.string.wp_advanced_grayscale_explainer))
                row(grayscale.adbCommand, subtitle = getString(R.string.wp_tap_to_copy)) {
                    requireContext().copyToClipboard(grayscale.adbCommand)
                }
            }
        }
    }
}
