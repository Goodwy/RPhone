package dev.goodwy.rphone.view.screen.settings

import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.Surface
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.goodwy.callrecorder.ui.screens.SettingsScreen as RecorderSettingsScreen
import dev.goodwy.callrecorder.ui.viewmodels.SettingsViewModel
import dev.goodwy.rphone.view.components.NavBarVisibilityState
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.generated.destinations.DonateScreenDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import dev.goodwy.callrecorder.integrations.shizuku.ShizukuConnectionManager
import dev.goodwy.callrecorder.system.openShizukuManager
import dev.goodwy.callrecorder.system.permissions.PermissionChecks
import dev.goodwy.callrecorder.ui.common.ToggleListItem
import dev.goodwy.callrecorder.ui.screens.CallRecordingDisabledBanner
import dev.goodwy.core.R
import dev.goodwy.core.controller.util.PreferenceManager
import dev.goodwy.rphone.controller.PurchaseHelper
import dev.goodwy.rphone.view.components.NavigationIcon
import dev.goodwy.rphone.view.components.RillAnimatedSection
import dev.goodwy.rphone.view.components.RillExpressiveCard
import dev.goodwy.rphone.view.components.ScrollHapticsEffect
import dev.goodwy.rphone.view.components.SupportProjectItem
import dev.goodwy.rphone.view.components.Title
import dev.goodwy.rphone.view.components.shake
import dev.goodwy.rphone.view.theme.MyColors.cardColor
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import kotlin.time.Duration.Companion.milliseconds

@Destination<RootGraph>()
@Composable
fun CallRecordingSettingsScreen(
    navigator: DestinationsNavigator,
    openedFromSettings: Boolean = false,
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val prefs: PreferenceManager = koinInject()
    val settingsState by prefs.settingsChanged.collectAsStateWithLifecycle()

    DisposableEffect(openedFromSettings) {
        NavBarVisibilityState.hideForSettingsEntry = openedFromSettings
        onDispose { NavBarVisibilityState.hideForSettingsEntry = false }
    }

    val recorderSettingsViewModel: SettingsViewModel = viewModel()

    val purchaseHelper: PurchaseHelper = koinInject()
    val isPro by purchaseHelper.isPro.collectAsStateWithLifecycle()
    val proCheckDone by purchaseHelper.proCheckDone.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        val savedIsProIap = prefs.getBoolean(PreferenceManager.KEY_IS_PRO_IAP, false)
        val savedIsProSub = prefs.getBoolean(PreferenceManager.KEY_IS_PRO_SUB, false)
        val savedIsProFoss = prefs.getBoolean(PreferenceManager.KEY_IS_PRO_FOSS, false)
        if (savedIsProIap || savedIsProSub || savedIsProFoss) {
            purchaseHelper.setProStatusImmediate(true)
            purchaseHelper.checkProStatus()
        } else {
            purchaseHelper.checkProStatus()
        }
    }

    if (!isPro && proCheckDone) {
        var enabledShake by remember { mutableStateOf(false) }
        var showSnackbar   by remember(settingsState) { mutableStateOf(false) }
        var snackbarJob by remember { mutableStateOf<Job?>(null) }
        var enabledShakeCallRecording by remember { mutableStateOf(false) }
        val isShizukuInstalled = remember { PermissionChecks.isShizukuInstalled(context) }

        fun showProSnackbar() {
            enabledShake = true
            showSnackbar = true
            snackbarJob?.cancel()
            snackbarJob = scope.launch {
                delay(3000.milliseconds)
                showSnackbar = false
            }
        }

        var visible by remember { mutableStateOf(false) }
        var isClosing by remember { mutableStateOf(false) }

        fun navigateBack() {
            if (isClosing) return
            isClosing = true
            scope.launch {
                delay(280.milliseconds)
                navigator.navigateUp()
            }
        }

        val alpha by animateFloatAsState(
            targetValue = if (visible && !isClosing) 1f else 0f,
            animationSpec = if (isClosing) tween(280, easing = FastOutLinearInEasing) else tween(350),
            label = "settingsAlpha"
        )
        val offsetY by animateDpAsState(
            targetValue = if (visible && !isClosing) 0.dp else if (isClosing) 60.dp else 30.dp,
            animationSpec = if (isClosing) tween(300, easing = FastOutLinearInEasing)
            else spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioLowBouncy),
            label = "settingsOffsetY"
        )
        LaunchedEffect(Unit) { visible = true }

        @Suppress("DEPRECATION")
        val rotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            @Suppress("UNNECESSARY_SAFE_CALL", "USELESS_ELVIS")
            (context.display?.rotation ?: Surface.ROTATION_0)
        } else {
            (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
                ?.defaultDisplay?.rotation ?: Surface.ROTATION_0
        }
        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val isRotation90 = rotation == if (isLtr) Surface.ROTATION_90 else Surface.ROTATION_270
        Scaffold(
            topBar = {
                TopAppBar(
                    windowInsets = WindowInsets.systemBars.only(
                        if (isRotation90) WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                        else WindowInsetsSides.Top
                    ),
                    title = { Title(stringResource(R.string.settings_call_recording)) },
                    navigationIcon = {
                        NavigationIcon(onClick = { navigateBack() })
                    }
                )
            },
            containerColor = MaterialTheme.colorScheme.surface
        ) { padding ->
            BackHandler { navigateBack() }
            ScrollHapticsEffect(listState = listState)
            Box(modifier = Modifier
                .padding(top = padding.calculateTopPadding(),)
                .fillMaxSize()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(alpha)
                        .offset { IntOffset(0, offsetY.roundToPx()) },
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        RillAnimatedSection(delayMs = 40L) {
                            SupportProjectItem(
                                modifier = Modifier.shake(enabledShake) { enabledShake = false },
                                onClick = { navigator.navigate(DonateScreenDestination) }
                            )
                        }
                    }

                    if (!isShizukuInstalled) item {
                        RillAnimatedSection(delayMs = 60L) {
                            CallRecordingDisabledBanner(
                                title = stringResource(R.string.recording_banner_shizuku_not_installed_title),
                                subtitle = stringResource(R.string.recording_banner_shizuku_not_installed_description),
                                onClick = { context.openShizukuManager() },
                            )
                        }
                    }

                    item {
                        RillAnimatedSection(delayMs = 80L) {
                            Column {
                                SettingsSectionLabel(stringResource(dev.goodwy.rphone.R.string.dsp_recorder_section_title))
                                dev.goodwy.rphone.recorder.DspRecorderControlsCard(
                                    containerColor = cardColor,
                                )
                            }
                        }
                    }

                    item {
                        RillAnimatedSection(delayMs = 100L) {
                            Column {
                                SettingsSectionLabel(stringResource(R.string.settings_call_recording_title))
                                RillExpressiveCard {
                                    ToggleListItem(
                                        label = stringResource(R.string.settings_enable_call_recording_title),
                                        description = stringResource(R.string.settings_enable_call_recording_off),
                                        checked = false,
                                        onCheckedChange = {
                                            showProSnackbar()
                                            enabledShakeCallRecording = true
                                        },
                                        containerColor = cardColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            RecorderSettingsScreen(
                viewModel = recorderSettingsViewModel,
                onBack = { navigator.navigateUp() },
                enableBackHandler = false,
                modifier = Modifier.weight(1f)
            )
            dev.goodwy.rphone.recorder.DspRecorderCompactBar()
        }
    }
}
