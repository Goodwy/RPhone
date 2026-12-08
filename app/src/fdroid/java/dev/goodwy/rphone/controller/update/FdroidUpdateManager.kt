package dev.goodwy.rphone.controller.update

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

/**
 * No-op [UpdateManager] implementation for the `fdroid` flavor.
 * Contains no GitHub API references, networking, or APK download logic.
 */
class FdroidUpdateManager : UpdateManager {
    override val isUpdateSupported: Boolean = false
    override val updatesRoute: String? = null

    @Composable
    override fun AutoUpdateChecker(navController: NavController) = Unit

    override fun openUpdatesScreen(navigator: DestinationsNavigator) = Unit
}
