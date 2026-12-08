package dev.goodwy.rphone.controller.update

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

/**
 * Flavor-specific contract for in-app update checks and navigation.
 *
 * - `github`: checks GitHub Releases API and downloads APKs via DownloadManager.
 * - `fdroid`: strict no-op implementation with zero update/network/download code.
 */
interface UpdateManager {
    val isUpdateSupported: Boolean
    val updatesRoute: String?

    @Composable
    fun AutoUpdateChecker(navController: NavController)

    fun openUpdatesScreen(navigator: DestinationsNavigator)
}
