package dev.goodwy.rphone.controller.update

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.NavController
import com.ramcosta.composedestinations.generated.destinations.UpdatesScreenDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import dev.goodwy.rphone.APP_VERSION
import dev.goodwy.rphone.GITHUB_API_RELEASES
import dev.goodwy.rphone.controller.util.PreferenceManager
import dev.goodwy.rphone.controller.util.fetchLatestRelease
import dev.goodwy.rphone.controller.util.isNewerVersion
import dev.goodwy.rphone.view.components.UpdateAvailableDialog

/**
 * [UpdateManager] implementation for the `github` flavor.
 * Checks GitHub Releases API and navigates to [UpdatesScreenDestination].
 */
class GithubUpdateManager(
    private val prefs: PreferenceManager
) : UpdateManager {

    override val isUpdateSupported: Boolean = true

    override val updatesRoute: String
        get() = UpdatesScreenDestination.route

    @Composable
    override fun AutoUpdateChecker(navController: NavController) {
        var autoUpdateVersion by remember { mutableStateOf<String?>(null) }
        var showAutoUpdateDialog by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            val autoCheck = prefs.getBoolean(PreferenceManager.KEY_AUTO_UPDATE_CHECK, true)
            if (autoCheck) {
                val release = fetchLatestRelease(GITHUB_API_RELEASES)
                if (release != null && isNewerVersion(release.tagName, APP_VERSION)) {
                    autoUpdateVersion = release.tagName
                    showAutoUpdateDialog = true
                }
            }
        }

        if (showAutoUpdateDialog) {
            UpdateAvailableDialog(
                currentVersion = APP_VERSION,
                latestVersion = autoUpdateVersion ?: "",
                readyToInstall = false,
                onAction = {
                    showAutoUpdateDialog = false
                    navController.navigate(UpdatesScreenDestination.route)
                },
                onDismiss = { showAutoUpdateDialog = false }
            )
        }
    }

    override fun openUpdatesScreen(navigator: DestinationsNavigator) {
        navigator.navigate(UpdatesScreenDestination)
    }
}
