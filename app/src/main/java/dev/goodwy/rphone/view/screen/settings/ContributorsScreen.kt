package dev.goodwy.rphone.view.screen.settings

import android.content.Context
import android.view.Surface
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Launch
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.goodwy.rphone.GITHUB_DEV
import dev.goodwy.rphone.controller.util.openLink
import dev.goodwy.rphone.view.components.NavigationIcon
import dev.goodwy.rphone.view.components.RillExpressiveCard
import dev.goodwy.rphone.view.components.RillListItem
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import dev.goodwy.core.R
import dev.goodwy.rphone.view.components.Title

data class Contributor(
    val name: String,
    val role: String,
    val githubUrl: String? = null
)

val appContributors = listOf(
    Contributor("Goodwy", "Maintainer", GITHUB_DEV),
    Contributor("UranophileLab", "Core contributors", "https://github.com/UranophileLab"),
    Contributor("Yug Dabgar", "Contributors", "https://github.com/yugdabgar21"),
)

val otherContributors = listOf(
    Contributor("Ever-Dialer by hari161008", "Rill Phone is based on Ever-Dialer. Licensed under GPL-3.0.", "https://github.com/hari161008/Ever-Dialer"),
    Contributor("RivoPhoneApp by user-grinch", "This app includes code from RivoPhoneApp (© 2025-2026 RivoPhone Project). Licensed under GPL-3.0.", "https://github.com/user-grinch/RivoPhone/tree/gplv3"),
    Contributor("ShizuCallRecorder by kitsumed", "This app includes code from ShizuCallRecorder (© 2025-2026 RivoPhone Project). Licensed under GPL-3.0.", "https://github.com/kitsumed/ShizuCallRecorder"),
    Contributor( "Phone by Google","The user interface of Rill Phone is inspired by the layout and visual patterns of Google's Phone app. No proprietary code or assets from Google's app are used.", "https://play.google.com/store/apps/details?id=com.google.android.dialer"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Destination<RootGraph>
@Composable
fun ContributorsScreen(
    navigator: DestinationsNavigator
) {
    val context = LocalContext.current
    val rotation =
        (context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay.rotation
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val isRotation90 = rotation == if (isLtr) Surface.ROTATION_90 else Surface.ROTATION_270
    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.systemBars.only(
                    if (isRotation90) WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                    else WindowInsetsSides.Top
                ),
                title = { Title(stringResource(R.string.contributors)) },
                navigationIcon = {
                    NavigationIcon(onClick = { navigator.navigateUp() })
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
//                .padding(padding)
                .padding(
                    top = padding.calculateTopPadding(),
                    start = 0.dp,
                    end = 0.dp,
                    bottom = 0.dp
                ),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column {
                    SettingsSectionLabel(stringResource(R.string.development_team))
                    RillExpressiveCard {
                        appContributors.forEachIndexed { index, contributor ->
                            RillListItem(
                                headline = contributor.name,
                                supporting = contributor.role,
                                trailingIcon = if (contributor.githubUrl != null) Icons.Outlined.Launch else null,
                                modifierTrailingIcon = Modifier.padding(end = 8.dp).size(20.dp),
                                onClick = {
                                    contributor.githubUrl?.let { openLink(context, it) }
                                }
                            )
                        }
                    }
                }
            }
            item {
                Column {
                    SettingsSectionLabel(stringResource(R.string.origin_and_credits))
                    RillExpressiveCard {
                        otherContributors.forEachIndexed { index, contributor ->
                            RillListItem(
                                headline = contributor.name,
                                supporting = contributor.role,
                                trailingIcon = if (contributor.githubUrl != null) Icons.Outlined.Launch else null,
                                modifierTrailingIcon = Modifier.padding(end = 8.dp).size(20.dp),
                                onClick = {
                                    contributor.githubUrl?.let { openLink(context, it) }
                                }
                            )
                        }
                    }
                }
            }

            item { SettingsBottomPadding() }
        }
    }
}
