// Based on RivoPhoneApp by user-grinch (© 2025-2026 RivoPhone Project / user-grinch), GPL-3.0.
// Modified by Goodwy on 2026-11-12.
package dev.goodwy.rphone.view.screen.settings

import android.content.Context
import android.view.Surface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.goodwy.core.R
import dev.goodwy.core.controller.util.PreferenceManager
import dev.goodwy.core.modal.data.SwipeActionType
import dev.goodwy.rphone.view.components.*
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.generated.destinations.DonateScreenDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import dev.goodwy.rphone.cardCornerExtraSmall
import dev.goodwy.rphone.icons.swipe_left
import dev.goodwy.rphone.icons.swipe_left_2
import dev.goodwy.rphone.icons.swipe_right
import dev.goodwy.rphone.icons.swipe_right_2
import dev.goodwy.rphone.view.theme.MyColors.cardColor
import dev.goodwy.core.view.theme.customColors
import dev.goodwy.rphone.bottomBarHeight
import dev.goodwy.rphone.controller.PurchaseHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalMaterial3Api::class)
@Destination<RootGraph>
@Composable
fun SwipeActionsScreen(
    navigator: DestinationsNavigator
) {
    val context = LocalContext.current
    val prefs = koinInject<PreferenceManager>()
    val settingsState by prefs.settingsChanged.collectAsState()
    val scope = rememberCoroutineScope()

    var directCallOnTap by remember(settingsState) { mutableStateOf(prefs.getBoolean(PreferenceManager.KEY_DIRECT_CALL_ON_TAP, false)) }
    var enabled by remember(settingsState) { mutableStateOf(prefs.isSwipeActionsEnabled()) }
    var rightActionRecentsId by remember(settingsState) { mutableIntStateOf(prefs.getSwipeRightActionRecents()) }
    var leftActionRecentsId by remember(settingsState) { mutableIntStateOf(prefs.getSwipeLeftActionRecents()) }
    var leftSecondActionRecentsId by remember(settingsState) { mutableIntStateOf(prefs.getSwipeLeftSecondActionRecents()) }
    var rightActionContactsId by remember(settingsState) { mutableIntStateOf(prefs.getSwipeRightActionContacts()) }
    var leftActionContactsId by remember(settingsState) { mutableIntStateOf(prefs.getSwipeLeftActionContacts()) }
    var leftSecondActionContactsId by remember(settingsState) { mutableIntStateOf(prefs.getSwipeLeftSecondActionContacts()) }
    var rightActionRecordingsId by remember(settingsState) { mutableIntStateOf(prefs.getSwipeRightActionRecordings()) }
    var leftActionRecordingsId by remember(settingsState) { mutableIntStateOf(prefs.getSwipeLeftActionRecordings()) }

    val actionOptionsRecents = remember {
        listOf(
            SwipeActionType.SELECT,
            SwipeActionType.CALL,
            SwipeActionType.MESSAGE,
            SwipeActionType.WHATSAPP,
            SwipeActionType.TELEGRAM,
            SwipeActionType.VIDEO_CALL,
            SwipeActionType.COPY_NUMBER,
            SwipeActionType.DELETE,
            SwipeActionType.NONE
        )
    }

    val actionOptionsContacts = remember {
        listOf(
            SwipeActionType.SELECT,
            SwipeActionType.CALL,
            SwipeActionType.MESSAGE,
            SwipeActionType.WHATSAPP,
            SwipeActionType.TELEGRAM,
            SwipeActionType.VIDEO_CALL,
            SwipeActionType.COPY_NUMBER,
            SwipeActionType.DELETE,
            SwipeActionType.NONE
        )
    }

    val actionOptionsRecordings = remember {
        listOf(
            SwipeActionType.SELECT,
            SwipeActionType.VIEW,
            SwipeActionType.FAVORITE,
            SwipeActionType.SHARE,
            SwipeActionType.DELETE,
            SwipeActionType.NONE
        )
    }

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

    var enabledShake by remember { mutableStateOf(false) }
    var showSnackbar   by remember(settingsState) { mutableStateOf(false) }
    var enabledShakeContactsRight by remember { mutableStateOf(false) }
    var enabledShakeContactsLeft by remember { mutableStateOf(false) }
    var enabledShakeContactsLeftSecond by remember { mutableStateOf(false) }

    var visible by remember { mutableStateOf(false) }
    val screenAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(350),
        label = "navigationAlpha"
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
                title = { Title(stringResource(R.string.settings_swipe_and_taps_title)) },
                navigationIcon = {
                    NavigationIcon(onClick = { navigator.navigateUp() })
                }
            )
        }
    ) { padding ->
        Box(modifier = Modifier
            .padding(top = padding.calculateTopPadding())
            .fillMaxSize()
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(screenAlpha),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (!isPro && proCheckDone) {
                    item {
                        RillAnimatedSection(delayMs = 20L) {
                            SupportProjectItem(
                                modifier = Modifier.shake(enabledShake) { enabledShake = false },
                                onClick = { navigator.navigate(DonateScreenDestination) }
                            )
                        }
                    }
                }

                item {
                    RillAnimatedSection(delayMs = 40L) {
                        RillExpressiveCard {
                            RillSwitchListItem(
                                headline   = stringResource(R.string.direct_call_on_tap),
                                supporting = stringResource(R.string.direct_call_on_tap_subtitle),
                                leadingIcon = Icons.Rounded.TouchApp,
                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkIndigo,
                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorIndigo,
                                checked = directCallOnTap,
                                onCheckedChange = {
                                    directCallOnTap = it
                                    prefs.setBoolean(PreferenceManager.KEY_DIRECT_CALL_ON_TAP, it)
                                }
                            )
                            RillSwitchListItem(
                                headline = stringResource(R.string.settings_swipe_actions_enable),
                                supporting = stringResource(R.string.settings_swipe_actions_enable_supporting),
                                leadingIcon = Icons.Rounded.Swipe,
                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkBlue,
                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorBlue,
                                checked = enabled,
                                onCheckedChange = {
                                    enabled = it
                                    prefs.setSwipeActionsEnabled(it)
                                }
                            )
                        }
                    }
                }

                // Recents
                item {
                    RillSettingsAnimatedVisibility(visible = enabled) {
                        RillAnimatedSection(delayMs = 80L) {
                            Column {
                                SettingsSectionLabel(stringResource(R.string.recents))
                                RillExpressiveCard {
                                    val actionRight = SwipeActionType.fromId(rightActionRecentsId)
                                    RillSelectListItem(
                                        headline = if (isLtr) stringResource(R.string.settings_swipe_right_action) else stringResource(R.string.settings_swipe_left_action),
                                        leadingIcon = actionRight.icon(),
                                        iconContainerColor = actionRight.contentColor(),
                                        iconBgContainerColor = actionRight.containerColor(),
                                        trailingIcon = if (isLtr) swipe_right else swipe_left,
                                        options = actionOptionsRecents.map { stringResource(it.titleRes) to it.id },
                                        selectedValue = rightActionRecentsId,
                                        onValueChange = { selected ->
                                            rightActionRecentsId = selected
                                            prefs.setSwipeRightActionRecents(selected)
                                        }
                                    )

                                    val actionLeft = SwipeActionType.fromId(leftActionRecentsId)
                                    RillSelectListItem(
                                        headline = if (isLtr) stringResource(R.string.settings_swipe_left_action) else stringResource(R.string.settings_swipe_right_action),
                                        leadingIcon = actionLeft.icon(),
                                        iconContainerColor = actionLeft.contentColor(),
                                        iconBgContainerColor = actionLeft.containerColor(),
                                        trailingIcon = if (isLtr) swipe_left else swipe_right,
                                        options = actionOptionsRecents.map { stringResource(it.titleRes) to it.id },
                                        selectedValue = leftActionRecentsId,
                                        onValueChange = { selected ->
                                            leftActionRecentsId = selected
                                            prefs.setSwipeLeftActionRecents(selected)
                                        }
                                    )

                                    RillSettingsAnimatedVisibility(visible = actionLeft != SwipeActionType.NONE) {
                                        val actionLeftSecond = SwipeActionType.fromId(leftSecondActionRecentsId)
                                        RillSelectListItem(
                                            headline = if (isLtr) stringResource(R.string.settings_swipe_left_action_second) else stringResource(R.string.settings_swipe_right_action_second),
                                            leadingIcon = actionLeftSecond.icon(),
                                            iconContainerColor = actionLeftSecond.contentColor(),
                                            iconBgContainerColor = actionLeftSecond.containerColor(),
                                            trailingIcon = if (isLtr) swipe_left_2 else swipe_right_2,
                                            options = actionOptionsRecents.map { stringResource(it.titleRes) to it.id },
                                            selectedValue = leftSecondActionRecentsId,
                                            onValueChange = { selected ->
                                                leftSecondActionRecentsId = selected
                                                prefs.setSwipeLeftSecondActionRecents(selected)
                                            }
                                        )
                                    }

                                    ResetButton(
                                        onClick = {
                                            doHaptic(context, prefs)
                                            prefs.resetSwipeActionsRecents()
                                            rightActionRecentsId = prefs.getSwipeRightActionRecents()
                                            leftActionRecentsId = prefs.getSwipeLeftActionRecents()
                                            leftSecondActionRecentsId = prefs.getSwipeLeftSecondActionRecents()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Contacts
                item {
                    RillSettingsAnimatedVisibility(visible = enabled) {
                        RillAnimatedSection(delayMs = 120L) {
                            Column {
                                SettingsSectionLabel(stringResource(R.string.contacts))
                                RillExpressiveCard {
                                    val actionRight = SwipeActionType.fromId(rightActionContactsId)
                                    RillSelectListItem(
                                        modifier = Modifier.shake(enabledShakeContactsRight) { enabledShakeContactsRight = false },
                                        headline = if (isLtr) stringResource(R.string.settings_swipe_right_action) else stringResource(R.string.settings_swipe_left_action),
                                        leadingIcon = actionRight.icon(),
                                        iconContainerColor = actionRight.contentColor(),
                                        iconBgContainerColor = actionRight.containerColor(),
                                        trailingIcon = if (!isPro) Icons.Rounded.Lock else if (isLtr) swipe_right else swipe_left,
                                        options = actionOptionsContacts.map { stringResource(it.titleRes) to it.id },
                                        selectedValue = rightActionContactsId,
                                        onValueChange = { selected ->
                                            if (!isPro) {
                                                doHaptic(context, prefs)
                                                enabledShake = true
                                                showSnackbar = true
                                                enabledShakeContactsRight = true
                                                scope.launch {
                                                    delay(3000.milliseconds)
                                                    showSnackbar = false
                                                    enabledShakeContactsRight = false
                                                }
                                            } else {
                                                rightActionContactsId = selected
                                                prefs.setSwipeRightActionContacts(selected)
                                            }
                                        }
                                    )

                                    val actionLeft = SwipeActionType.fromId(leftActionContactsId)
                                    RillSelectListItem(
                                        modifier = Modifier.shake(enabledShakeContactsLeft) { enabledShakeContactsLeft = false },
                                        headline = if (isLtr) stringResource(R.string.settings_swipe_left_action) else stringResource(R.string.settings_swipe_right_action),
                                        leadingIcon = actionLeft.icon(),
                                        iconContainerColor = actionLeft.contentColor(),
                                        iconBgContainerColor = actionLeft.containerColor(),
                                        trailingIcon = if (!isPro) Icons.Rounded.Lock else if (isLtr) swipe_left else swipe_right,
                                        options = actionOptionsContacts.map { stringResource(it.titleRes) to it.id },
                                        selectedValue = leftActionContactsId,
                                        onValueChange = { selected ->
                                            if (!isPro) {
                                                doHaptic(context, prefs)
                                                enabledShake = true
                                                showSnackbar = true
                                                enabledShakeContactsLeft = true
                                                scope.launch {
                                                    delay(3000.milliseconds)
                                                    showSnackbar = false
                                                    enabledShakeContactsLeft = false
                                                }
                                            } else {
                                                leftActionContactsId = selected
                                                prefs.setSwipeLeftActionContacts(selected)
                                            }
                                        }
                                    )

                                    RillSettingsAnimatedVisibility(visible = actionLeft != SwipeActionType.NONE) {
                                        val actionLeftSecond = SwipeActionType.fromId(leftSecondActionContactsId)
                                        RillSelectListItem(
                                            modifier = Modifier.shake(enabledShakeContactsLeftSecond) { enabledShakeContactsLeftSecond = false },
                                            headline = if (isLtr) stringResource(R.string.settings_swipe_left_action_second) else stringResource(R.string.settings_swipe_right_action_second),
                                            leadingIcon = actionLeftSecond.icon(),
                                            iconContainerColor = actionLeftSecond.contentColor(),
                                            iconBgContainerColor = actionLeftSecond.containerColor(),
                                            trailingIcon = if (!isPro) Icons.Rounded.Lock else if (isLtr) swipe_left_2 else swipe_right_2,
                                            options = actionOptionsContacts.map { stringResource(it.titleRes) to it.id },
                                            selectedValue = leftSecondActionContactsId,
                                            onValueChange = { selected ->
                                                if (!isPro) {
                                                    doHaptic(context, prefs)
                                                    enabledShake = true
                                                    showSnackbar = true
                                                    enabledShakeContactsLeftSecond = true
                                                    scope.launch {
                                                        delay(3000.milliseconds)
                                                        showSnackbar = false
                                                        enabledShakeContactsLeftSecond = false
                                                    }
                                                } else {
                                                    leftSecondActionContactsId = selected
                                                    prefs.setSwipeLeftSecondActionContacts(selected)
                                                }
                                            }
                                        )
                                    }

                                    ResetButton(
                                        onClick = {
                                            if (!isPro) {
                                                doHaptic(context, prefs)
                                                enabledShake = true
                                                showSnackbar = true
                                                enabledShakeContactsRight = true
                                                enabledShakeContactsLeft = true
                                                enabledShakeContactsLeftSecond = true
                                                scope.launch {
                                                    delay(3000.milliseconds)
                                                    showSnackbar = false
                                                    enabledShakeContactsRight = false
                                                    enabledShakeContactsLeft = false
                                                    enabledShakeContactsLeftSecond = false
                                                }
                                            } else {
                                                doHaptic(context, prefs)
                                                prefs.resetSwipeActionsContacts()
                                                rightActionContactsId = prefs.getSwipeRightActionContacts()
                                                leftActionContactsId = prefs.getSwipeLeftActionContacts()
                                                leftSecondActionContactsId = prefs.getSwipeLeftSecondActionContacts()
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Recordings
                item {
                    RillSettingsAnimatedVisibility(visible = enabled) {
                        RillAnimatedSection(delayMs = 160L) {
                            Column {
                                SettingsSectionLabel(stringResource(R.string.call_recordings))
                                RillExpressiveCard {
                                    val actionRight = SwipeActionType.fromId(rightActionRecordingsId)
                                    RillSelectListItem(
                                        headline = if (isLtr) stringResource(R.string.settings_swipe_right_action) else stringResource(R.string.settings_swipe_left_action),
                                        leadingIcon = actionRight.icon(),
                                        iconContainerColor = actionRight.contentColor(),
                                        iconBgContainerColor = actionRight.containerColor(),
                                        trailingIcon = if (isLtr) swipe_right else swipe_left,
                                        options = actionOptionsRecordings.map { stringResource(it.titleRes) to it.id },
                                        selectedValue = rightActionRecordingsId,
                                        onValueChange = { selected ->
                                            rightActionRecordingsId = selected
                                            prefs.setSwipeRightActionRecordings(selected)
                                        }
                                    )

                                    val actionLeft = SwipeActionType.fromId(leftActionRecordingsId)
                                    RillSelectListItem(
                                        headline = if (isLtr) stringResource(R.string.settings_swipe_left_action) else stringResource(R.string.settings_swipe_right_action),
                                        leadingIcon = actionLeft.icon(),
                                        iconContainerColor = actionLeft.contentColor(),
                                        iconBgContainerColor = actionLeft.containerColor(),
                                        trailingIcon = if (isLtr) swipe_left else swipe_right,
                                        options = actionOptionsRecordings.map { stringResource(it.titleRes) to it.id },
                                        selectedValue = leftActionRecordingsId,
                                        onValueChange = { selected ->
                                            leftActionRecordingsId = selected
                                            prefs.setSwipeLeftActionRecordings(selected)
                                        }
                                    )

                                    ResetButton(
                                        onClick = {
                                            doHaptic(context, prefs)
                                            prefs.resetSwipeActionsRecordings()
                                            rightActionRecordingsId = prefs.getSwipeRightActionRecordings()
                                            leftActionRecordingsId = prefs.getSwipeLeftActionRecordings()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                item { SettingsBottomPadding() }
            }

            AnimatedVisibility(
                modifier = Modifier
                    .align(Alignment.BottomCenter),
                visible = showSnackbar,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                Snackbar(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(24.dp),
                    shape = MaterialTheme.shapes.large,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    action = {
                        TextButton(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                            onClick = {
                                doHapticIfNeed(context, prefs)
                                showSnackbar = false
                                navigator.navigate(DonateScreenDestination)
                            }
                        ) {
                            Text(stringResource(R.string.continue_support), color = MaterialTheme.colorScheme.primary)
                        }
                    },
                ) {
                    Text(
                        stringResource(R.string.support_project_to_unlock),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}



@Composable
fun ResetButton(onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .offset(
                x = 0.dp,
                y = (-4).dp
            ), // We'll make up for the indentation
        colors = ButtonDefaults.textButtonColors()
            .copy(containerColor = cardColor),
        shape = MaterialTheme.shapes.extraLarge.copy(
            topStart = CornerSize(cardCornerExtraSmall),
            topEnd = CornerSize(cardCornerExtraSmall)
        ),
    ) {
        Text(stringResource(R.string.settings_swipe_actions_reset))
    }
}
