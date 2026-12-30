package dev.goodwy.rphone.view.screen.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.rounded.AdUnits
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.SettingsPhone
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.SpatialTracking
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VideogameAsset
import androidx.compose.material.icons.rounded.VideogameAssetOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.generated.destinations.BusyModeExceptionsScreenDestination
import com.ramcosta.composedestinations.generated.destinations.QuickResponsesScreenDestination
import com.ramcosta.composedestinations.generated.destinations.SpeedDialScreenDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import dev.goodwy.core.R
import dev.goodwy.core.controller.util.PreferenceManager
import dev.goodwy.rphone.view.components.NavigationIcon
import dev.goodwy.rphone.view.components.RillAnimatedSection
import dev.goodwy.rphone.view.components.RillDialog
import dev.goodwy.rphone.view.components.RillExpressiveCard
import dev.goodwy.rphone.view.components.RillListItem
import dev.goodwy.rphone.view.components.RillSwitchListItem
import dev.goodwy.core.view.theme.customColors
import org.koin.compose.koinInject
import androidx.core.net.toUri
import dev.goodwy.rphone.cardSpacedBy
import dev.goodwy.rphone.view.BusyDurationSheet
import dev.goodwy.rphone.view.components.RillSelectListItem
import dev.goodwy.rphone.view.components.RillSettingsAnimatedVisibility
import dev.goodwy.rphone.view.components.Title
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalMaterial3Api::class)
@Destination<RootGraph>
@Composable
fun CallSettingScreen(navigator: DestinationsNavigator) {
    val prefs = koinInject<PreferenceManager>()
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val settingsState by prefs.settingsChanged.collectAsState()
    var proximityBg by remember(settingsState) { mutableStateOf(prefs.getBoolean(PreferenceManager.KEY_PROXIMITY_SENSOR, true)) }
    var proximityDisableInBackground by remember(settingsState) { mutableStateOf(prefs.getBoolean(PreferenceManager.KEY_PROXIMITY_DISABLE_IN_BACKGROUND, false)) }
    var pocketModePrevention by remember(settingsState) { mutableStateOf(prefs.getBoolean(PreferenceManager.KEY_POCKET_MODE, false)) }
    var floatingCall by remember(settingsState) { mutableStateOf(prefs.getBoolean(PreferenceManager.KEY_FLOATING_CALL, false)) }
    var autoSpeaker by remember(settingsState) { mutableStateOf(prefs.getBoolean(PreferenceManager.KEY_AUTO_SPEAKER, false)) }
    var defaultSim by remember(settingsState) { mutableStateOf(prefs.getInt(PreferenceManager.KEY_DEFAULT_SIM, prefs.getDefaultSimIndexDefault())) }
    var fullscreenCalls by remember(settingsState) { mutableStateOf(prefs.isAlwaysFullscreenCalls()) }
    var openCallScreen by remember(settingsState) { mutableStateOf(prefs.isOpenCallScreen()) }
    var speedDial by remember(settingsState) { mutableStateOf(prefs.getBoolean(PreferenceManager.KEY_SPEED_DIAL, true)) }
    var callLogLimit by remember(settingsState) { mutableStateOf(prefs.getCallLogLimit()) }

    var afterCallEnabled by remember(settingsState) { mutableStateOf(prefs.isAfterCallScreenEnabled()) }
    var afterCallAutoCloseSeconds by remember(settingsState) { mutableStateOf(prefs.getAfterCallAutoCloseSeconds()) }
    var afterCallAutoRedialAutoStart by remember(settingsState) { mutableStateOf(prefs.isAfterCallAutoRedialAutoStart()) }
    var redialAttempts by remember(settingsState) { mutableStateOf(prefs.getRedialAttempts()) }
    var redialDelaySeconds by remember(settingsState) { mutableStateOf(prefs.getRedialDelaySeconds()) }

    val defaultBusyMsg = stringResource(R.string.busy_mode_default_message)
    val busyEnd by prefs.busyModeEnd.collectAsStateWithLifecycle(initialValue = null)
    val busyMode = busyEnd != null
    var showDuration by rememberSaveable { mutableStateOf(false) }
    var busyMessageEnable by remember(settingsState) { mutableStateOf(prefs.getBoolean(PreferenceManager.KEY_BUSY_MODE_MESSAGE_ENABLED, false)) }
    var busyMessage by remember(settingsState) { mutableStateOf(prefs.getString(PreferenceManager.KEY_BUSY_MODE_MESSAGE, defaultBusyMsg) ?: defaultBusyMsg) }
    val busyExceptionsCount = remember(settingsState) {
        prefs.getBusyModeExceptionContactIds().size + prefs.getBusyModeExceptionNumbers().size
    }
    var showBusyMessageDialog by remember { mutableStateOf(false) }
    var editingBusyMsgText by remember { mutableStateOf("") }

    val busyPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        showDuration = isGranted
    }
    val smsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) prefs.setBoolean(PreferenceManager.KEY_BUSY_MODE_MESSAGE_ENABLED, true)
    }
    if (showDuration) {
        BusyDurationSheet(
            onDismiss = { showDuration = false },
            onConfirm = {
                showDuration = false
                prefs.setBusyMode(it)
            }
        )
    }

    var visible by remember { mutableStateOf(false) }
    val screenAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(350),
        label = "callSettingsAlpha"
    )
    LaunchedEffect(Unit) { visible = true }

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
                title = { Title(stringResource(R.string.call_settings)) },
                navigationIcon = {
                    NavigationIcon(onClick = { navigator.navigateUp() })
                }
            )
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = padding.calculateTopPadding(),
                    start = 0.dp,
                    end = 0.dp,
                    bottom = 0.dp
                )
                .alpha(screenAlpha),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            item {
                RillAnimatedSection(delayMs = 30L) {
                    RillExpressiveCard {
                        RillListItem(
                            headline = stringResource(R.string.settings_speed_dial_title),
                            supporting = if (speedDial) stringResource(R.string.on) else stringResource(
                                R.string.off
                            ),
                            leadingIcon = Icons.Default.Dialpad,
                            iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkIndigo,
                            iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorIndigo,
                            trailingIcon = Icons.Default.ChevronRight,
                            onClick = { navigator.navigate(SpeedDialScreenDestination) }
                        )
                        RillSelectListItem(
                            headline = stringResource(R.string.settings_call_log_limit),
                            supporting = stringResource(R.string.settings_call_log_limit_supporting),
                            leadingIcon = Icons.Rounded.History,
                            iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkBlue,
                            iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorBlue,
                            options = listOf(
                                stringResource(R.string.settings_call_log_limit_100) to 100,
                                stringResource(R.string.settings_call_log_limit_250) to 250,
                                stringResource(R.string.settings_call_log_limit_500) to 500,
                                stringResource(R.string.settings_call_log_limit_1000) to 1000,
                                stringResource(R.string.settings_call_log_limit_unlimited) to 0
                            ),
                            selectedValue = callLogLimit,
                            onValueChange = {
                                callLogLimit = it
                                prefs.setCallLogLimit(it)
                            }
                        )
                    }
                }
            }

            // Caller Accounts
            item {
                RillAnimatedSection(delayMs = 60L) {
                    Column {
                        SettingsSectionLabel("SIM")
                        RillExpressiveCard {
                            val simList = getSimSelectionList(R.string.ask_first)
                            RillSelectListItem(
                                headline = stringResource(R.string.default_sim),
                                leadingIcon = Icons.Rounded.SimCard,
                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkGreen,
                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorGreen,
                                options = simList,
                                selectedValue = defaultSim,
                                onValueChange = { newValue: Int ->
                                    defaultSim = newValue
                                    prefs.setInt(PreferenceManager.KEY_DEFAULT_SIM, newValue)
                                }
                            )
                            RillListItem(
                                headline = stringResource(R.string.calling_accounts),
                                supporting = stringResource(R.string.system_settings),
                                leadingIcon = Icons.Rounded.SettingsPhone,
                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkGreen,
                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorGreen,
                                trailingIcon = Icons.Default.ChevronRight,
                                onClick = {
                                    try {
                                        val intent = Intent(TelecomManager.ACTION_CHANGE_PHONE_ACCOUNTS).apply {
                                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                        }
                                        context.startActivity(intent)
                                    } catch (_: Exception) {
                                        try {
                                            val intent = Intent("android.telecom.action.SHOW_CALL_SETTINGS").apply {
                                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                            }
                                            context.startActivity(intent)
                                        } catch (_: Exception) {
                                            try {
                                                val intent = Intent(android.provider.Settings.ACTION_SETTINGS).apply {
                                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                                }
                                                context.startActivity(intent)
                                            } catch (_: Exception) {}
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Incoming Call Behavior
            item {
                RillAnimatedSection(delayMs = 90L) {
                    Column {
                        SettingsSectionLabel(stringResource(R.string.filter_incoming))
                        RillExpressiveCard {
                            RillSwitchListItem(
                                headline   = stringResource(R.string.fullscreen_calls),
                                supporting = if (fullscreenCalls) stringResource(R.string.fullscreen_calls_subtitle) else stringResource(R.string.fullscreen_calls_off_subtitle),
                                leadingIcon = if (fullscreenCalls) Icons.Rounded.CropFree else Icons.Rounded.AdUnits,
                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkBlue,
                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorBlue,
                                checked = fullscreenCalls,
                                onCheckedChange = {
                                    fullscreenCalls = it
                                    prefs.setAlwaysFullscreenCalls(it)
                                }
                            )

                            RillSettingsAnimatedVisibility(visible = !fullscreenCalls) {
                                RillSwitchListItem(
                                    headline   = stringResource(R.string.open_call_screen_from_notification),
                                    supporting = stringResource(R.string.open_call_screen_from_notification_subtitle),
                                    leadingIcon = if (openCallScreen) Icons.Rounded.VideogameAssetOff else Icons.Rounded.VideogameAsset,
                                    iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkBlue,
                                    iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorBlue,
                                    checked = openCallScreen,
                                    onCheckedChange = {
                                        openCallScreen = it
                                        prefs.setOpenCallScreen(it)
                                    }
                                )
                            }
                            RillSwitchListItem(
                                headline   = stringResource(R.string.pocket_mode_prevention),
                                supporting = stringResource(R.string.pocket_mode_prevention_subtitle),
                                leadingIcon = Icons.Rounded.ScreenLockPortrait,
                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkOrange,
                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorOrange,
                                checked = pocketModePrevention,
                                onCheckedChange = {
                                    pocketModePrevention = it
                                    prefs.setBoolean(PreferenceManager.KEY_POCKET_MODE, it)
                                }
                            )
                        }
                    }
                }
            }

            // Call Behavior
            item {
                RillAnimatedSection(delayMs = 100L) {
                    RillExpressiveCard {
                        RillSwitchListItem(
                            headline   = stringResource(R.string.busy_mode),
                            supporting = stringResource(R.string.busy_mode_subtitle),
                            leadingIcon = ImageVector.vectorResource(id = R.drawable.ic_phone_cancel),
                            iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkRed,
                            iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorRed,
                            checked = busyMode,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
                                        busyPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                                    } else {
                                        showDuration = true
                                    }
                                } else {
                                    prefs.setBusyMode(null)
                                }
                            }
                        )

                        RillSettingsAnimatedVisibility(visible = busyMode) {
                            RillSwitchListItem(
                                headline = stringResource(R.string.busy_mode_message),
                                supporting = busyMessage.ifEmpty { defaultBusyMsg },
                                leadingIcon = ImageVector.vectorResource(id = R.drawable.ic_quick_phrases),
                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkAmber,
                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorAmber,
                                checked = busyMessageEnable,
                                onCheckedChange = { enable ->
                                    if (enable) {
                                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
                                            smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                                        } else {
                                            busyMessageEnable = true
                                            prefs.setBoolean(PreferenceManager.KEY_BUSY_MODE_MESSAGE_ENABLED, true)
                                        }
                                    } else {
                                        busyMessageEnable = false
                                        prefs.setBoolean(PreferenceManager.KEY_BUSY_MODE_MESSAGE_ENABLED, false)
                                    }
                                },
                                onClick = {
                                    editingBusyMsgText = busyMessage
                                    showBusyMessageDialog = true
                                }
                            )
                        }

                        RillListItem(
                            headline = stringResource(R.string.busy_mode_exceptions),
                            supporting = if (busyExceptionsCount == 0) {
                                stringResource(R.string.busy_mode_exceptions_none)
                            } else {
                                pluralStringResource(
                                    R.plurals.busy_mode_exceptions_count,
                                    busyExceptionsCount,
                                    busyExceptionsCount
                                )
                            },
                            leadingIcon = Icons.Rounded.PhoneInTalk,
                            iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkGreen,
                            iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorGreen,
                            trailingIcon = Icons.Default.ChevronRight,
                            onClick = { navigator.navigate(BusyModeExceptionsScreenDestination) }
                        )
                    }
                }
            }

            // Call Behavior
            item {
                RillAnimatedSection(delayMs = 120L) {
                    Column {
                        SettingsSectionLabel(stringResource(R.string.call_behavior))
                        RillExpressiveCard {
                            RillListItem(
                                headline = stringResource(R.string.quick_responses),
                                supporting = stringResource(R.string.quick_responses_subtitle),
                                leadingIcon = ImageVector.vectorResource(id = R.drawable.ic_message_filled),
                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkAmber,
                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorAmber,
                                trailingIcon = Icons.Default.ChevronRight,
                                onClick = { navigator.navigate(QuickResponsesScreenDestination) }
                            )
                            RillSwitchListItem(
                                headline   = stringResource(R.string.proximity_sensor),
                                supporting = stringResource(R.string.proximity_sensor_subtitle),
                                leadingIcon = Icons.Rounded.SpatialTracking,
                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkOrange,
                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorOrange,
                                checked = proximityBg,
                                onCheckedChange = {
                                    proximityBg = it
                                    prefs.setBoolean(PreferenceManager.KEY_PROXIMITY_SENSOR, it)
                                }
                            )
                            RillSettingsAnimatedVisibility(visible = proximityBg) {
                                RillSwitchListItem(
                                    headline   = stringResource(R.string.proximity_sensor_disable_in_background_title),
                                    supporting = stringResource(R.string.proximity_sensor_disable_in_background_subtitle),
                                    leadingIcon = Icons.Rounded.CloseFullscreen,
                                    iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkOrange,
                                    iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorOrange,
                                    checked = proximityDisableInBackground,
                                    onCheckedChange = {
                                        proximityDisableInBackground = it
                                        prefs.setBoolean(PreferenceManager.KEY_PROXIMITY_DISABLE_IN_BACKGROUND, it)
                                    }
                                )
                            }
                            RillSwitchListItem(
                                headline   = stringResource(R.string.floating_ongoing_call),
                                supporting = stringResource(R.string.floating_ongoing_call_subtitle),
                                leadingIcon = Icons.Rounded.PictureInPicture,
                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkBlue,
                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorBlue,
                                checked = floatingCall,
                                onCheckedChange = { newValue ->
                                    if (newValue && !Settings.canDrawOverlays(context)) {
                                        try {
                                            context.startActivity(
                                                Intent(
                                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                    "package:${context.packageName}".toUri()
                                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        } catch (_: Exception) {}
                                    } else {
                                        floatingCall = newValue
                                        prefs.setBoolean(PreferenceManager.KEY_FLOATING_CALL, newValue)
                                    }
                                }
                            )
//                            RillSwitchListItem(
//                                headline   = stringResource(R.string.auto_speaker),
//                                supporting = stringResource(R.string.auto_speaker_subtitle),
//                                leadingIcon = Icons.AutoMirrored.Rounded.VolumeUp,
//                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkAmber,
//                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorAmber,
//                                checked = autoSpeaker,
//                                onCheckedChange = {
//                                    autoSpeaker = it
//                                    prefs.setBoolean(PreferenceManager.KEY_AUTO_SPEAKER, it)
//                                }
//                            )
                        }
                    }
                }
            }

            // ── After-Call Screen & Auto-Redial ───────────────────────────────
            item {
                RillAnimatedSection(delayMs = 150L) {
                    Column {
                        SettingsSectionLabel(stringResource(R.string.after_call_section_title))
                        RillExpressiveCard {
                            RillSwitchListItem(
                                headline = stringResource(R.string.after_call_enable_title),
                                supporting = stringResource(R.string.after_call_enable_subtitle),
                                leadingIcon = Icons.Rounded.Summarize,
                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkIndigo,
                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorIndigo,
                                checked = afterCallEnabled,
                                onCheckedChange = { enabled ->
                                    afterCallEnabled = enabled
                                    prefs.setAfterCallScreenEnabled(enabled)

                                    if (enabled) {
                                        scope.launch {
                                            delay(140.milliseconds)
                                            listState.animateScrollToItem(listState.layoutInfo.totalItemsCount - 1)
                                        }
                                    }
                                }
                            )

                            RillSettingsAnimatedVisibility(visible = afterCallEnabled) {
                                Column(verticalArrangement = Arrangement.spacedBy(cardSpacedBy)) {
                                    RillSelectListItem(
                                        headline = stringResource(R.string.after_call_auto_close_title),
                                        supporting = stringResource(R.string.after_call_auto_close_subtitle),
                                        leadingIcon = Icons.Rounded.Timer,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkBlue,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorBlue,
                                        options = listOf(
                                            stringResource(R.string.after_call_seconds_option, 5) to 5,
                                            stringResource(R.string.after_call_seconds_option, 10) to 10,
                                            stringResource(R.string.after_call_seconds_option, 15) to 15,
                                            stringResource(R.string.after_call_seconds_option, 30) to 30,
                                            stringResource(R.string.after_call_auto_close_never) to 0
                                        ),
                                        selectedValue = afterCallAutoCloseSeconds,
                                        onValueChange = { value ->
                                            afterCallAutoCloseSeconds = value
                                            prefs.setAfterCallAutoCloseSeconds(value)
                                        }
                                    )

                                    RillSwitchListItem(
                                        headline = stringResource(R.string.after_call_auto_redial_auto_start_title),
                                        supporting = stringResource(R.string.after_call_auto_redial_auto_start_subtitle),
                                        leadingIcon = Icons.Rounded.Replay,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkGreen,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorGreen,
                                        checked = afterCallAutoRedialAutoStart,
                                        onCheckedChange = { enabled ->
                                            afterCallAutoRedialAutoStart = enabled
                                            prefs.setAfterCallAutoRedialAutoStart(enabled)
                                        }
                                    )

                                    RillSelectListItem(
                                        headline = stringResource(R.string.after_call_redial_attempts_title),
                                        leadingIcon = Icons.Rounded.Repeat,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkOrange,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorOrange,
                                        options = listOf(
                                            stringResource(R.string.after_call_redial_attempts_option, 2) to 2,
                                            stringResource(R.string.after_call_redial_attempts_option, 3) to 3,
                                            stringResource(R.string.after_call_redial_attempts_option, 5) to 5,
                                            stringResource(R.string.after_call_redial_attempts_option, 10) to 10
                                        ),
                                        selectedValue = redialAttempts,
                                        onValueChange = { attempts ->
                                            redialAttempts = attempts
                                            prefs.setRedialAttempts(attempts)
                                        }
                                    )

                                    RillSelectListItem(
                                        headline = stringResource(R.string.after_call_redial_delay_title),
                                        leadingIcon = Icons.Rounded.Timer,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkAmber,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorAmber,
                                        options = listOf(
                                            stringResource(R.string.after_call_seconds_option, 3) to 3,
                                            stringResource(R.string.after_call_seconds_option, 5) to 5,
                                            stringResource(R.string.after_call_seconds_option, 10) to 10,
                                            stringResource(R.string.after_call_seconds_option, 15) to 15,
                                            stringResource(R.string.after_call_seconds_option, 30) to 30
                                        ),
                                        selectedValue = redialDelaySeconds,
                                        onValueChange = { delaySec ->
                                            redialDelaySeconds = delaySec
                                            prefs.setRedialDelaySeconds(delaySec)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { SettingsBottomPadding() }
        }

        if (showBusyMessageDialog) {
            RillDialog(
                onDismissRequest = { showBusyMessageDialog = false },
                title = stringResource(R.string.edit_busy_message),
                icon = ImageVector.vectorResource(id = R.drawable.ic_quick_phrases),
                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkAmber,
                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorAmber,
                confirmButton = {
                    TextButton(onClick = {
                        val trimmed = editingBusyMsgText.trim()
                        val finalMsg = if (trimmed.isNotEmpty()) trimmed else defaultBusyMsg
                        busyMessage = finalMsg
                        prefs.setString(PreferenceManager.KEY_BUSY_MODE_MESSAGE, finalMsg)
                        showBusyMessageDialog = false
                    }) {
                        Text(
                            stringResource(R.string.save),
                            textAlign = TextAlign.End,
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showBusyMessageDialog = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            ) {
                OutlinedTextField(
                    value = editingBusyMsgText,
                    onValueChange = { editingBusyMsgText = it },
                    label = { Text(stringResource(R.string.busy_mode_message)) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    maxLines = 5
                )
            }
        }
    }
}

@Composable
fun getSimSelectionList(askFirstResId: Int): List<Pair<String, Int>> {
    val context = LocalContext.current
    val askFirstLabel = stringResource(askFirstResId)

    val finalList = mutableListOf<Pair<String, Int>>()
    finalList.add(askFirstLabel to 0)

    val hasReadPhoneState = ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_PHONE_STATE
    ) == PackageManager.PERMISSION_GRANTED

    return remember(askFirstLabel, hasReadPhoneState) {
        if (!hasReadPhoneState) {
            return@remember finalList
        }
        val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        if (telecomManager != null) {
            try {
                val rawAccounts = telecomManager.callCapablePhoneAccounts

                val validAccounts = rawAccounts.filter { handle ->
                    try {
                        telecomManager.getPhoneAccount(handle) != null
                    } catch (_: Exception) {
                        false
                    }
                }.distinct()

                validAccounts.forEachIndexed { index, handle ->
                    val info = try {
                        telecomManager.getPhoneAccount(handle)
                    } catch (_: Exception) {
                        null
                    }

                    val simNumber = index + 1
                    val operatorName = info?.label?.toString()

                    val label = if (!operatorName.isNullOrEmpty()) {
                        if (operatorName.startsWith("SIM", ignoreCase = true)) {
                            operatorName
                        } else {
                            "SIM $simNumber: $operatorName"
                        }
                    } else {
                        "SIM $simNumber"
                    }

                    finalList.add(label to simNumber)
                }
            } catch (e: SecurityException) {
            }
        }

        finalList
    }
}
