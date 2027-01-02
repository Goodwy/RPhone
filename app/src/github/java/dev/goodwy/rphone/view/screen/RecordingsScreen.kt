package dev.goodwy.rphone.view.screen

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.goodwy.rphone.view.components.NavBarVisibilityState
import com.ramcosta.composedestinations.generated.destinations.ContactDetailsScreenDestination
import dev.goodwy.callrecorder.data.AppPreferences
import dev.goodwy.callrecorder.ui.screens.AppLockScreen
import dev.goodwy.callrecorder.ui.screens.DisclaimerScreen
import dev.goodwy.callrecorder.ui.screens.HomeScreen
import dev.goodwy.callrecorder.ui.screens.PermissionsScreen
import dev.goodwy.callrecorder.ui.screens.PlaybackScreen
import dev.goodwy.callrecorder.ui.viewmodels.AppLockViewModel
import dev.goodwy.callrecorder.ui.viewmodels.AppNavigationViewModel
import dev.goodwy.callrecorder.ui.viewmodels.HomeViewModel
import dev.goodwy.core.modal.data.RecordingItem
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.generated.destinations.CallRecordingSettingsScreenDestination
import com.ramcosta.composedestinations.generated.destinations.SettingsScreenDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import dev.goodwy.core.R
import dev.goodwy.core.controller.util.PreferenceManager
import dev.goodwy.rphone.view.components.NavigationIcon
import dev.goodwy.rphone.view.components.Title
import dev.goodwy.rphone.view.components.TopBar
import dev.goodwy.rphone.view.components.doHapticIfNeed
import dev.goodwy.rphone.view.theme.TabTransitionStyle
import org.koin.compose.koinInject

@Destination<RootGraph>(style = TabTransitionStyle::class)
@Composable
fun RecordingsScreen(
    openedFromSettings: Boolean = false,
    openedRecordingUri: String? = null,
    navController: NavController,
    navigator: DestinationsNavigator
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val appNavViewModel: AppNavigationViewModel = viewModel()
    val onboardingStatus by appNavViewModel.onboardingStatus.collectAsState()
    val appLockViewModel: AppLockViewModel = viewModel()
    val isAppLockUnlocked by appLockViewModel.isUnlocked.collectAsState()
    val preferences = remember { AppPreferences(context) }
    val prefs = koinInject<PreferenceManager>()
    val recordingsVM: HomeViewModel = viewModel()
    val recordingsForLookup by recordingsVM.allRecordings.collectAsState()

    var selectedRecording by remember { mutableStateOf<RecordingItem?>(null) }
    var highlightQuery by remember { mutableStateOf("") }
    var isRecordingSelectionMode by remember { mutableStateOf(false) }
    var directEntryUriToOpen by remember { mutableStateOf(openedRecordingUri) }
    var multiCallItemToSelect by remember { mutableStateOf<RecordingItem?>(null) }
    var showDspRecordingsDialog by remember { mutableStateOf(false) }

    val onOpenContactInfo: (RecordingItem) -> Unit = { item ->
        if (item.isMultiCall && !item.secondPhoneNumber.isNullOrBlank()) {
            multiCallItemToSelect = item
        } else {
            navigator.navigate(
                ContactDetailsScreenDestination(
                    contactId = item.contactId ?: "null",
                    phoneNumber = item.phoneNumber
                )
            )
        }
    }

    LaunchedEffect(directEntryUriToOpen, recordingsForLookup) {
        val uri = directEntryUriToOpen
        if (!uri.isNullOrEmpty() && selectedRecording == null) {
            recordingsForLookup.firstOrNull {
                it.uri.toString() == uri || Uri.decode(it.uri.toString()) == Uri.decode(uri)
            }?.let {
                selectedRecording = it
                directEntryUriToOpen = null
            }
        }
    }

    val isAppLocked = onboardingStatus.disclaimerAccepted && onboardingStatus.isComplete() &&
        preferences.isAppLockEnabled() && !isAppLockUnlocked

    BackHandler(enabled = selectedRecording != null && !isAppLocked) {
        selectedRecording = null
        highlightQuery = ""
    }

    LaunchedEffect(Unit) { appNavViewModel.refresh() }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> appNavViewModel.refresh()
                Lifecycle.Event.ON_STOP -> {
                    val isConfigChange = (context as? Activity)?.isChangingConfigurations == true
                    if (!isConfigChange) appLockViewModel.lock()
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isShowingOnboarding = !onboardingStatus.disclaimerAccepted || !onboardingStatus.isComplete() || isAppLocked
    DisposableEffect(isShowingOnboarding) {
        NavBarVisibilityState.hideForOnboarding = isShowingOnboarding
        onDispose { NavBarVisibilityState.hideForOnboarding = false }
    }

    DisposableEffect(isRecordingSelectionMode) {
        NavBarVisibilityState.hideForSelectionMode = isRecordingSelectionMode
        onDispose { NavBarVisibilityState.hideForSelectionMode = false }
    }

    DisposableEffect(openedFromSettings) {
        NavBarVisibilityState.hideForSettingsEntry = openedFromSettings
        onDispose { NavBarVisibilityState.hideForSettingsEntry = false }
    }

    val appVersion = remember {
        try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        } catch (_: Exception) { "" }
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when {
            !onboardingStatus.disclaimerAccepted -> {
                DisclaimerScreen(
                    onContinue = {
                        AppPreferences(context).setDisclaimerAccepted(true)
                        appNavViewModel.refresh()
                    },
                    onBack = { navigator.navigateUp() }
                )
            }
            !onboardingStatus.isComplete() -> {
                PermissionsScreen(
                    status = onboardingStatus,
                    onPermissionGranted = { appNavViewModel.refresh() },
                    onSkip = { appNavViewModel.skipOnboarding() }
                )
            }
            isAppLocked -> {
                AppLockScreen(
                    method = preferences.getAppLockMethod(),
                    onVerifySecret = { secret -> preferences.verifyAppLockSecret(secret) },
                    onUnlocked = { appLockViewModel.unlock() }
                )
            }
            else -> {
                val searchEnabled = prefs.getBoolean(PreferenceManager.KEY_TAB_SHOW_SEARCH, false)
                Scaffold(
                    modifier = Modifier
                        .fillMaxSize(),
                    topBar = {
                        AnimatedContent(
                            targetState = selectedRecording == null,
                            transitionSpec = {
                                (fadeIn() + expandVertically()) togetherWith (fadeOut() + shrinkVertically())
                            },
                            label = "TopBarTransition"
                        ) { nothingSelected ->
                            if (nothingSelected) {
                                if (searchEnabled || NavBarVisibilityState.hideForSearchResult) {
                                    TopAppBar(
                                        windowInsets = WindowInsets.systemBars.only(
                                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                                        ),
                                        modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                                        title = { Title(stringResource(R.string.call_recordings)) },
                                        navigationIcon = {
                                            if (NavBarVisibilityState.hideForSearchResult) NavigationIcon(onClick = {
                                                doHapticIfNeed(context, prefs)
                                                navigator.navigateUp() }
                                            )
                                        },
                                        actions = {
                                            IconButton(onClick = {
                                                doHapticIfNeed(context, prefs)
                                                showDspRecordingsDialog = true
                                            }) {
                                                Icon(
                                                    Icons.Rounded.GraphicEq,
                                                    contentDescription = stringResource(dev.goodwy.rphone.R.string.dsp_recorder_dialog_title),
                                                )
                                            }
                                            Box {
                                                IconButton(onClick = {
                                                    doHapticIfNeed(context, prefs)
                                                    navigator.navigate(com.ramcosta.composedestinations.generated.destinations.CallRecordingSettingsScreenDestination()) }
                                                ) {
                                                    Icon(Icons.Rounded.Tune, stringResource(R.string.settings))
                                                }
                                            }
                                        },
                                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                                    )
                                } else {
                                    TopBar(
                                        navController,
                                        navigator,
                                        content = {
                                            Spacer(modifier = Modifier.size(12.dp))
                                            val dspSource = remember { MutableInteractionSource() }
                                            Icon(
                                                Icons.Rounded.GraphicEq,
                                                contentDescription = stringResource(dev.goodwy.rphone.R.string.dsp_recorder_dialog_title),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier
                                                    .combinedClickable(
                                                        onClick = {
                                                            doHapticIfNeed(context, prefs)
                                                            showDspRecordingsDialog = true
                                                        },
                                                        interactionSource = dspSource,
                                                        indication = ripple(bounded = false, radius = 22.dp)
                                                    ),
                                            )
                                            Spacer(modifier = Modifier.size(12.dp))
                                            val settingsSource = remember { MutableInteractionSource() }
                                            Icon(
                                                Icons.Rounded.Tune,
                                                contentDescription = stringResource(R.string.settings_call_recording),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier
                                                    .combinedClickable(
                                                        onClick = {
                                                            doHapticIfNeed(context, prefs)
                                                            navigator.navigate(com.ramcosta.composedestinations.generated.destinations.CallRecordingSettingsScreenDestination())
                                                        },
                                                        interactionSource = settingsSource,
                                                        indication = ripple(bounded = false, radius = 22.dp)
                                                    ),
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentWindowInsets = WindowInsets(0)
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .padding(innerPadding)
                            .fillMaxSize()
                    ) {
                        HomeScreen(
                            appVersion = appVersion,
                            onBackClick = if (openedFromSettings) {
                                {
                                    doHapticIfNeed(context, prefs)
                                    navigator.navigateUp()
                                }
                            } else null,
                            onSettingsClick = {
                                doHapticIfNeed(context, prefs)
                                navigator.navigate(CallRecordingSettingsScreenDestination(openedFromSettings = openedFromSettings))
                            },
                            onRecordingClick = { recordingItem, query ->
                                selectedRecording = recordingItem
                                highlightQuery = query
                            },
                            onSelectionModeChanged = { isRecordingSelectionMode = it },
                            onRillDialerSettingsClick = if (openedFromSettings) { {} } else {
                                { navigator.navigate(SettingsScreenDestination()) }
                            },
                            rillDialerSettingsButton = if (openedFromSettings) null else {
                                {
                                    val settingsSource = remember { MutableInteractionSource() }
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_settings),
                                        contentDescription = stringResource(R.string.settings),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(end = 8.dp)
                                            .combinedClickable(
                                                onClick = {
                                                    doHapticIfNeed(context, prefs)
                                                    navigator.navigate(SettingsScreenDestination)
                                                },
                                                interactionSource = settingsSource,
                                                indication = ripple(bounded = false, radius = 22.dp)
                                            ),
                                    )
                                }
                            },
                            onOpenContactInfo = onOpenContactInfo,
                            openedFromSettings = openedFromSettings
                        )

                        var lastSelectedRecording by remember { mutableStateOf<RecordingItem?>(null) }
                        if (selectedRecording != null) {
                            lastSelectedRecording = selectedRecording
                        }

                        AnimatedVisibility(
                            visible = selectedRecording != null,
                            enter = fadeIn(tween(220)),
                            exit = fadeOut(tween(160))
                        ) {
                            lastSelectedRecording?.let { recording ->
                                PlaybackScreen(
                                    recording = recording,
                                    onBack = {
                                        selectedRecording = null
                                        highlightQuery = ""
                                    },
                                    highlightQuery = highlightQuery,
                                    onOpenContactInfo = onOpenContactInfo,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

//                    if (multiCallItemToSelect != null) {
//                        val multiItem = multiCallItemToSelect!!
//                        MultiCallContactSelectionDialog(
//                            name1 = multiItem.contactName,
//                            number1 = multiItem.phoneNumber,
//                            contactId1 = multiItem.contactId,
//                            photoUri1 = multiItem.photoUri,
//                            name2 = multiItem.secondContactName,
//                            number2 = multiItem.secondPhoneNumber ?: "",
//                            contactId2 = multiItem.secondContactId,
//                            photoUri2 = multiItem.secondPhotoUri,
//                            isMergedCall = multiItem.isMergedCall,
//                            onSelectContact = { selectedId, selectedNum ->
//                                multiCallItemToSelect = null
//                                navigator.navigate(
//                                    ContactDetailsScreenDestination(
//                                        contactId = selectedId ?: "null",
//                                        phoneNumber = selectedNum
//                                    )
//                                )
//                            },
//                            onDismiss = { multiCallItemToSelect = null }
//                        )
//                    }
                    }
                }
            }
        }
        if (showDspRecordingsDialog) {
            dev.goodwy.rphone.recorder.DspRecordingsDialog(
                onDismiss = { showDspRecordingsDialog = false },
            )
        }
    }
}
