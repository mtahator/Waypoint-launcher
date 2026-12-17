package app.olauncher.ui

import android.os.Build
import android.os.Bundle
import android.os.Process
import android.view.View
import androidx.core.os.bundleOf
import androidx.lifecycle.ViewModelProvider
import app.olauncher.BuildConfig
import app.olauncher.MainViewModel
import app.olauncher.R
import app.olauncher.core.ui.PageBuilder
import app.olauncher.core.ui.WpPageFragment
import app.olauncher.core.ui.chooseOne
import app.olauncher.core.ui.openPage
import app.olauncher.data.Constants
import app.olauncher.data.Prefs
import app.olauncher.helper.appUsagePermissionGranted
import app.olauncher.helper.openAppInfo
import app.olauncher.helper.openUrl
import app.olauncher.helper.shareApp
import app.olauncher.helper.showToast

/**
 * The Settings hub. Only what belongs to no other page is changed here; everything else is one tap away,
 * grouped by what it changes: Home screen, look and feel, the app list, Wayfinder, privacy.
 * Every option has a visible row: nothing is reached by long-pressing or by tapping a title.
 */
class SettingsFragment : WpPageFragment() {
    override val pageTitle = R.string.wp_settings

    private val prefs by lazy { Prefs(requireContext()) }
    private val viewModel by lazy { ViewModelProvider(requireActivity())[MainViewModel::class.java] }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (prefs.firstSettingsOpen) {
            viewModel.showDialog.postValue(Constants.Dialog.ABOUT)
            prefs.firstSettingsOpen = false
        }
        viewModel.isOlauncherDefault.observe(viewLifecycleOwner) { rebuild() }
    }

    // values here change outside the page (usage access, default launcher, hidden apps): re-read them
    override fun onResume() {
        super.onResume()
        viewModel.isOlauncherDefault()
    }

    override fun build(page: PageBuilder) {
        val isDefault = viewModel.isOlauncherDefault.value == true
        page.card {
            row(
                getString(if (isDefault) R.string.change_default_launcher else R.string.set_as_default_launcher),
                subtitle = if (isDefault) null else getString(R.string.wp_not_default_hint),
            ) { viewModel.resetLauncherLiveData.call() }
        }
        page.card {
            header(getString(R.string.home_screen))
            row(getString(R.string.apps_on_home_screen), prefs.homeAppsNum.toString()) { chooseHomeAppsNum() }
            row(getString(R.string.show_date_time), dateTimeLabel(prefs.dateTimeVisibility)) { chooseDateTime() }
            link(getString(R.string.wp_world_clock), getString(R.string.wp_world_clock_entry_hint)) { openPage(R.id.worldClockSettingsFragment) }
            link(getString(R.string.wp_widgets), getString(R.string.wp_widgets_entry_hint)) { openPage(R.id.widgetsSettingsFragment) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                row(
                    getString(R.string.screen_time),
                    onOff(requireContext().appUsagePermissionGranted()),
                    getString(R.string.wp_screen_time_entry_hint),
                ) { viewModel.showDialog.postValue(Constants.Dialog.DIGITAL_WELLBEING) }
            }
        }
        page.card {
            header(getString(R.string.wp_look_and_feel))
            link(getString(R.string.wp_appearance), getString(R.string.wp_appearance_entry_hint)) { openPage(R.id.appearanceSettingsFragment) }
            link(getString(R.string.wp_gestures), getString(R.string.wp_gestures_entry_hint)) { openPage(R.id.gestureSettingsFragment) }
        }
        page.card {
            header(getString(R.string.wp_app_list))
            row(getString(R.string.hidden_apps), prefs.hiddenApps.size.toString(), getString(R.string.wp_hidden_apps_entry_hint)) { showHiddenApps() }
            toggle(getString(R.string.auto_show_keyboard), prefs.autoShowKeyboard, getString(R.string.wp_auto_keyboard_hint)) {
                prefs.autoShowKeyboard = it
            }
        }
        page.card {
            header(getString(R.string.wp_wayfinder_and_tools))
            link(getString(R.string.wp_assistant_entry), getString(R.string.wp_assistant_entry_hint)) { openPage(R.id.assistantSettingsFragment) }
            link(getString(R.string.wp_graph_entry)) { openPage(R.id.graphFragment) }
        }
        page.card {
            header(getString(R.string.wp_privacy_and_about))
            link(getString(R.string.wp_privacy_and_data), getString(R.string.wp_privacy_entry_hint)) { openPage(R.id.privacyDataFragment) }
            row(getString(R.string.wp_privacy_policy)) { requireContext().openUrl(Constants.URL_OLAUNCHER_PRIVACY) }
            row(getString(R.string.wp_app_info), BuildConfig.VERSION_NAME) {
                openAppInfo(requireContext(), Process.myUserHandle(), BuildConfig.APPLICATION_ID)
            }
            row(getString(R.string.about_olauncher)) {
                prefs.aboutClicked = true
                viewModel.showDialog.postValue(Constants.Dialog.ABOUT)
            }
            row(getString(R.string.wp_source_code)) { requireContext().openUrl(Constants.URL_OLAUNCHER_GITHUB) }
            row(getString(R.string.share)) { requireActivity().shareApp() }
            row(getString(R.string.based_on_olauncher)) { requireContext().openUrl(Constants.URL_UPSTREAM_OLAUNCHER) }
        }
    }

    private fun dateTimeLabel(v: Int) = getString(
        when (v) {
            Constants.DateTime.DATE_ONLY -> R.string.date_only
            Constants.DateTime.ON -> R.string.on
            else -> R.string.off
        }
    )

    private fun chooseHomeAppsNum() {
        requireContext().chooseOne(R.string.apps_on_home_screen, (0..8).map { it.toString() }) { num ->
            prefs.homeAppsNum = num
            viewModel.refreshHome(true)
            rebuild()
        }
    }

    private fun chooseDateTime() {
        val options = listOf(Constants.DateTime.ON, Constants.DateTime.DATE_ONLY, Constants.DateTime.OFF)
        requireContext().chooseOne(R.string.show_date_time, options.map { dateTimeLabel(it) }) { i ->
            prefs.dateTimeVisibility = options[i]
            viewModel.toggleDateTime()
            rebuild()
        }
    }

    private fun showHiddenApps() {
        if (prefs.hiddenApps.isEmpty()) {
            requireContext().showToast(getString(R.string.no_hidden_apps))
            return
        }
        viewModel.getHiddenApps()
        openPage(R.id.appListFragment, bundleOf(Constants.Key.FLAG to Constants.FLAG_HIDDEN_APPS))
    }

    override fun onDestroy() {
        viewModel.checkForMessages.call()
        super.onDestroy()
    }
}
