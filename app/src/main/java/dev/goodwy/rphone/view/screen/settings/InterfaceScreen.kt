package dev.goodwy.rphone.view.screen.settings

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.goodwy.core.controller.util.PreferenceManager
import android.os.Build
import android.provider.Settings
import android.view.RoundedCorner
import android.view.Surface
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Abc
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AdUnits
import androidx.compose.material.icons.rounded.BlurLinear
import androidx.compose.material.icons.rounded.BlurOff
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicNone
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.RoundedCorner
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded._123
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import dev.goodwy.rphone.cardCornerExtraSmall
import dev.goodwy.rphone.view.components.RillAnimatedSection
import dev.goodwy.rphone.view.components.RillExpressiveCard
import dev.goodwy.rphone.view.components.RillListItem
import dev.goodwy.rphone.view.components.RillSwitchListItem
import dev.goodwy.rphone.view.theme.MyColors.cardColor
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import androidx.core.graphics.toColorInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ramcosta.composedestinations.generated.destinations.AppIconScreenDestination
import com.ramcosta.composedestinations.generated.destinations.AvatarsPreferenceScreenDestination
import com.ramcosta.composedestinations.generated.destinations.BlurEffectsElementsScreenDestination
import com.ramcosta.composedestinations.generated.destinations.CallerUIScreenDestination
import com.ramcosta.composedestinations.generated.destinations.DonateScreenDestination
import com.ramcosta.composedestinations.generated.destinations.FontPreferenceScreenDestination
import com.ramcosta.composedestinations.generated.destinations.LiquidGlassElementsScreenDestination
import dev.goodwy.core.R
import dev.goodwy.core.view.theme.customColors
import dev.goodwy.core.controller.util.PreferenceManager.Companion.KEY_SELECTED_APP_ICON
import dev.goodwy.rphone.bottomBarHeight
import dev.goodwy.rphone.controller.PurchaseHelper
import dev.goodwy.rphone.icons.page_header
import dev.goodwy.rphone.view.components.ColorSwatch
import dev.goodwy.rphone.view.components.NavigationIcon
import dev.goodwy.rphone.view.components.RillSelectListItem
import dev.goodwy.rphone.view.components.RillSettingsAnimatedVisibility
import dev.goodwy.rphone.view.components.SupportProjectItem
import dev.goodwy.rphone.view.components.doHapticIfNeed
import dev.goodwy.rphone.view.components.shake
import dev.goodwy.rphone.view.components.RillSelectionDialog
import dev.goodwy.rphone.view.components.RillSliderListItem
import dev.goodwy.rphone.view.components.Title
import dev.goodwy.rphone.view.theme.RillShapeDefaults
import dev.goodwy.rphone.view.theme.color_default_primary
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.core.net.toUri

data class ThemeOption(val key: String, val label: String)

private fun triggerRestartPrompt(
    scope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    context: Context
) {
    scope.launch {
        val result = snackbarHostState.showSnackbar(
            message = "Restart required to apply theme changes fully.",
            actionLabel = "Restart",
            duration = SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) {
            (context as? Activity)?.recreate()
        }
    }
}

@Destination<RootGraph>
@Composable
fun InterfaceScreen(navigator: DestinationsNavigator) {
    val prefs = koinInject<PreferenceManager>()
    val settingsState by prefs.settingsChanged.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val keyboardController = LocalSoftwareKeyboardController.current

    var themeMode           by remember(settingsState) { mutableStateOf(prefs.getString(PreferenceManager.KEY_THEME_MODE, "auto") ?: "auto") }
    var dynamicColors       by remember(settingsState) { mutableStateOf(prefs.getBoolean(PreferenceManager.KEY_DYNAMIC_COLORS, true)) }
    var customPrimaryColor  by remember(settingsState) { mutableStateOf(prefs.getInt("custom_primary_color", color_default_primary.toArgb())) }
    var incomingCallUI      by remember(settingsState) { mutableStateOf(prefs.getInt(PreferenceManager.KEY_INCOMING_CALL_UI_MODE, 10)) }
    var scrollAnimation     by remember(settingsState) { mutableStateOf(prefs.getBoolean(PreferenceManager.KEY_SCROLL_ANIMATION, false)) }
    var dialpadAnimation    by remember(settingsState) { mutableStateOf(prefs.getBoolean(PreferenceManager.KEY_DIALPAD_ANIMATION, true)) }
    var dialpadHideLetters  by remember(settingsState) { mutableStateOf(prefs.getBoolean(PreferenceManager.KEY_DIALPAD_HIDE_LETTERS, false)) }
    var hideVoiceSearch     by remember(settingsState) { mutableStateOf(prefs.getBoolean(PreferenceManager.KEY_HIDE_VOICE_SEARCH, false)) }
    var includeDayOfWeek    by remember(settingsState) { mutableStateOf(prefs.getBoolean(PreferenceManager.KEY_INCLUDE_DAY_OF_WEEK, true)) }
    var liquidGlass         by remember(settingsState) { mutableStateOf(prefs.getBoolean(PreferenceManager.KEY_LIQUID_GLASS, false)) }
    var blurEffects         by remember(settingsState) { mutableStateOf(prefs.getBoolean(PreferenceManager.KEY_BLUR_EFFECTS, false)) }
    var cardRoundness       by remember(settingsState) { mutableStateOf(prefs.getInt(PreferenceManager.KEY_CARD_ROUNDNESS, RillShapeDefaults.DefaultRoundness)) }
    var screenRoundness     by remember(settingsState) { mutableStateOf(prefs.getInt(PreferenceManager.KEY_SCREEN_ROUNDNESS, 0)) }
    var blurIntensity       by remember(settingsState) { mutableStateOf(prefs.getInt(PreferenceManager.KEY_BLUR_INTENSITY, 20)) }
    var isColorizedCallNotification    by remember(settingsState) { mutableStateOf(prefs.isColorizedCallNotification()) }
    val selectedKey         by remember(settingsState) { mutableStateOf(prefs.getString(KEY_SELECTED_APP_ICON, "default") ?: "default") }
    var contactsLauncherIconEnabled by remember(settingsState) { mutableStateOf(prefs.getBoolean(PreferenceManager.KEY_CONTACTS_LAUNCHER_ICON_ENABLED, true)) }

    val favoritesEnabled = prefs.getBoolean(PreferenceManager.KEY_TAB_SHOW_FAVORITES, false)
    val callsEnabled = prefs.getBoolean(PreferenceManager.KEY_TAB_SHOW_CALLS, true)
    val contactsEnabled = prefs.getBoolean(PreferenceManager.KEY_TAB_SHOW_CONTACTS, true)
    val dialpadEnabled = prefs.getBoolean(PreferenceManager.KEY_TAB_SHOW_DIALPAD, true)
    val notesEnabled = prefs.getBoolean(PreferenceManager.KEY_TAB_SHOW_NOTES, false)
    val searchEnabled = prefs.getBoolean(PreferenceManager.KEY_TAB_SHOW_SEARCH, false)
    val settingsEnabled = prefs.getBoolean(PreferenceManager.KEY_TAB_SHOW_SETTINGS, true)
    val showBottomBar = favoritesEnabled || callsEnabled || contactsEnabled || dialpadEnabled || notesEnabled || searchEnabled || settingsEnabled

    // App Name preset picker
    var showAppNameDialog by remember { mutableStateOf(false) }
    val appNamePresets = remember { buildAppNamePresets(context) }
    var selectedAppNameKey by remember(settingsState) {
        mutableStateOf(prefs.getString(PreferenceManager.KEY_APP_NAME_PRESET, "default") ?: "default")
    }

    var hexInput by remember(settingsState) { mutableStateOf(String.format("%06X", 0xFFFFFF and customPrimaryColor)) }
    var hexError by remember(settingsState) { mutableStateOf(false) }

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

    val themeOptions = listOf(
        ThemeOption("auto",    stringResource(R.string.theme_auto)),
        ThemeOption("light",   stringResource(R.string.theme_light)),
        ThemeOption("dark",    stringResource(R.string.theme_dark)),
        ThemeOption("auto_bw", stringResource(R.string.theme_auto_black_white)),
        ThemeOption("white",   stringResource(R.string.theme_white)),
        ThemeOption("black",   stringResource(R.string.theme_black))
    )

//    val presetColors2 = listOf(
//        Color(0xFF50D6FB), Color(0xFF74A6FF), Color(0xFFB18CFD), Color(0xFFD356FE),
//        Color(0xFFEE719F), Color(0xFFFF8E81), Color(0xFFFEA57C), Color(0xFFFEC679),
//        Color(0xFFFFD977), Color(0xFFFFF994), Color(0xFFEAF18F), Color(0xFFB0DC8B),
//        Color(0xFFB1C2A9), Color(0xFF9EB7BE), Color(0xFFB7A7B6), Color(0xFFB9B2A8)
//    )

    val presetColors = listOf(
        Color(0xFF78D3F7), Color(0xFF7FA5F7), Color(0xFFAB8DF6), Color(0xFFC45FF5),
        Color(0xFFDE789C), Color(0xFFEF9485), Color(0xFFF2A984), Color(0xFFF5C883),
        Color(0xFFF8DA85), Color(0xFFFDF9A0), Color(0xFFEAF19A), Color(0xFFBADB93),
        Color(0xFFB4C1AB), Color(0xFFA3B6BC), Color(0xFFB5A8B5), Color(0xFFB8B1A8)
    )

    fun applyHexColor(hex: String) {
        val cleaned = hex.trimStart('#').uppercase()
        if (cleaned.length == 6) {
            try {
                val colorInt = "#$cleaned".toColorInt()
                customPrimaryColor = colorInt
                prefs.setInt("custom_primary_color", colorInt)
                hexError = false
                triggerRestartPrompt(scope, snackbarHostState, context)
            } catch (_: Exception) { hexError = true }
        } else {
            hexError = true
        }
    }

    var showScreenCornerGuides by remember { mutableStateOf(false) }

    LaunchedEffect(showScreenCornerGuides, screenRoundness) {
        if (showScreenCornerGuides) {
            delay(800.milliseconds)
            showScreenCornerGuides = false
        }
    }

    var visible by remember { mutableStateOf(false) }
    val screenAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(350),
        label = "navigationAlpha"
    )
    LaunchedEffect(Unit) { visible = true }

    @Suppress("DEPRECATION")
    val rotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        @Suppress("UNNECESSARY_SAFE_CALL", "USELESS_ELVIS")
        (context.display?.rotation ?: Surface.ROTATION_0)
    } else {
        (context.getSystemService(Context.WINDOW_SERVICE) as? android.view.WindowManager)
            ?.defaultDisplay?.rotation ?: Surface.ROTATION_0
    }
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val isRotation90 = rotation == if (isLtr) Surface.ROTATION_90 else Surface.ROTATION_270
    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    windowInsets = WindowInsets.systemBars.only(
                        if (isRotation90) WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                        else WindowInsetsSides.Top
                    ),
                    title = { Title(stringResource(R.string.interface_settings)) },
                    navigationIcon = {
                        NavigationIcon(onClick = { navigator.navigateUp() })
                    }
                )
            },
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(
                            bottom = if (showBottomBar) bottomBarHeight else 0.dp
                        )
                )
            },
            containerColor = MaterialTheme.colorScheme.surface
        ) { padding ->
            Box(modifier = Modifier
                .padding(top = padding.calculateTopPadding())
                .fillMaxSize()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(screenAlpha),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (!isPro && proCheckDone) {
                        item {
                            RillAnimatedSection(delayMs = 30L) {
                                SupportProjectItem(
                                    modifier = Modifier.shake(enabledShake) { enabledShake = false },
                                    onClick = { navigator.navigate(DonateScreenDestination) }
                                )
                            }
                        }
                    }

                    // App Theme
                    item {
                        RillAnimatedSection(delayMs = 60L) {
                            Column {
                                SettingsSectionLabel(stringResource(R.string.app_theme))
                                RillExpressiveCard {
                                    Column(
                                        modifier = Modifier
                                            .background(
                                                color = cardColor,
                                                shape = RoundedCornerShape(cardCornerExtraSmall)
                                            )
                                            .padding(12.dp)
                                    ) {
                                        themeOptions.chunked(3).forEachIndexed { rowIndex, rowItems ->
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .then(
                                                        if (rowIndex == 0) Modifier.padding(bottom = 2.dp)
                                                        else Modifier
                                                    )
                                            ) {
                                                rowItems.forEachIndexed { lineIndex, option ->
                                                    val selected = themeMode == option.key
                                                    val interactionSource = remember { MutableInteractionSource() }
                                                    val isPressed by interactionSource.collectIsPressedAsState()
                                                    val cornerRadius by animateDpAsState(
                                                        targetValue = if (isPressed || selected) 20.dp else 8.dp,
                                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                                        label = "ButtonShape"
                                                    )
                                                    val outsideCornerRadius by animateDpAsState(
                                                        targetValue = if (isPressed || selected) 20.dp else 16.dp,
                                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                                        label = "ButtonShape"
                                                    )
                                                    val shape = remember(cornerRadius, outsideCornerRadius, rowIndex, lineIndex) {
                                                        when {
                                                            rowIndex == 0 && lineIndex == 0  -> RoundedCornerShape(
                                                                topStart = outsideCornerRadius,
                                                                topEnd = cornerRadius,
                                                                bottomEnd = cornerRadius,
                                                                bottomStart = cornerRadius
                                                            )
                                                            rowIndex == 0 && lineIndex == 2 -> RoundedCornerShape(
                                                                topStart = cornerRadius,
                                                                topEnd = outsideCornerRadius,
                                                                bottomEnd = cornerRadius,
                                                                bottomStart = cornerRadius
                                                            )
                                                            rowIndex == 1 && lineIndex == 0 -> RoundedCornerShape(
                                                                topStart = cornerRadius,
                                                                topEnd = cornerRadius,
                                                                bottomEnd = cornerRadius,
                                                                bottomStart = outsideCornerRadius
                                                            )
                                                            rowIndex == 1 && lineIndex == 2 -> RoundedCornerShape(
                                                                topStart = cornerRadius,
                                                                topEnd = cornerRadius,
                                                                bottomEnd = outsideCornerRadius,
                                                                bottomStart = cornerRadius
                                                            )
                                                            else -> RoundedCornerShape(cornerRadius)
                                                        }
                                                    }

                                                    val borderColor =
                                                        if (rowIndex == 1 && !isPro) {
                                                            val isDark = isSystemInDarkTheme()
                                                            if (themeMode == "dark" || (themeMode == "auto" && isDark)) BorderStroke(3.dp, MaterialTheme.colorScheme.customColors.colorPurple)
                                                            else BorderStroke(3.dp, MaterialTheme.colorScheme.customColors.colorDarkPurple.copy(0.4f))
                                                        } else null
                                                    Surface(
                                                        onClick = {
                                                            if (!isPro && rowIndex == 1) {
                                                                enabledShake = true
                                                                showSnackbar = true
                                                                scope.launch {
                                                                    delay(3000.milliseconds)
                                                                    showSnackbar = false
                                                                }
                                                            } else {
                                                                themeMode = option.key
                                                                prefs.setString(PreferenceManager.KEY_THEME_MODE, option.key)
                                                                triggerRestartPrompt(scope, snackbarHostState, context)
                                                            }
                                                        },
                                                        shape = shape,
                                                        color = if (selected) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(38.dp),
                                                        interactionSource = interactionSource,
                                                        border = borderColor,
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Text(
                                                                option.label,
                                                                style = MaterialTheme.typography.labelMedium,
                                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier.padding(horizontal = 8.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    RillSwitchListItem(
                                        headline = stringResource(R.string.custom_color),
                                        supporting = stringResource(R.string.custom_color_subtitle),
                                        leadingIcon = ImageVector.vectorResource(id = R.drawable.ic_colors),
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkCyan,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorCyan,
                                        checked = !dynamicColors,
                                        onCheckedChange = {
                                            if (isPro) {
                                                dynamicColors = !it
                                                prefs.setBoolean(PreferenceManager.KEY_DYNAMIC_COLORS, !it)
                                                triggerRestartPrompt(scope, snackbarHostState, context)
                                            } else {
                                                enabledShake = true
                                                showSnackbar = true
                                                scope.launch {
                                                    delay(3000.milliseconds)
                                                    showSnackbar = false
                                                }
                                            }
                                        },
                                        modifier = Modifier.alpha(if (isPro) 1f else 0.6f)
                                    )
                                    RillSettingsAnimatedVisibility(visible = !dynamicColors) {
                                        Column(modifier = Modifier
                                            .background(
                                                color = cardColor,
                                                shape = RoundedCornerShape(cardCornerExtraSmall)
                                            )
                                            .padding(vertical = 12.dp)
                                        ) {
                                            LazyRow(
                                                contentPadding = PaddingValues(horizontal = 16.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                items(presetColors) { color ->
                                                    val currentColor = customPrimaryColor == color.toArgb()

                                                    ColorSwatch(
                                                        color = color,
                                                        label = null,
                                                        selected = currentColor,
                                                        selectedColor = MaterialTheme.colorScheme.onSurface,
                                                        onClick = {
                                                            customPrimaryColor = color.toArgb()
                                                            prefs.setInt("custom_primary_color", color.toArgb())
                                                            hexInput = String.format("%06X", 0xFFFFFF and color.toArgb())
                                                            hexError = false
                                                            triggerRestartPrompt(scope, snackbarHostState, context)
                                                        }
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.height(16.dp))
                                            Row(verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp)
                                            ) {
                                                OutlinedTextField(
                                                    value = hexInput,
                                                    onValueChange = { v ->
                                                        hexInput = v.trimStart('#').uppercase().take(6)
                                                        hexError = false
                                                    },
                                                    label = { Text(stringResource(R.string.hex_color)) },
                                                    prefix = { Text("#") },
                                                    isError = hexError,
                                                    singleLine = true,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(bottom = 6.dp),
                                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                                    keyboardActions = KeyboardActions(onDone = {
                                                        applyHexColor(hexInput)
                                                        keyboardController?.hide()
                                                    }),
                                                    shape = RoundedCornerShape(12.dp),
                                                    supportingText = if (hexError) {{ Text(stringResource(R.string.hex_color_subtitle)) }} else null,
                                                )

                                                val interactionSource = remember { MutableInteractionSource() }
                                                val isPressed by interactionSource.collectIsPressedAsState()

                                                val cornerRadius by animateDpAsState(
                                                    targetValue = if (isPressed) 12.dp else 50.dp,
                                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                                    label = "ButtonShape"
                                                )
                                                Button(
                                                    modifier = Modifier.height(55.dp),
                                                    onClick = {
                                                        applyHexColor(hexInput)
                                                        keyboardController?.hide()
                                                    },
                                                    shape = RoundedCornerShape(cornerRadius),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = try {
                                                            Color("#${hexInput.trimStart('#')}".toColorInt())
                                                        } catch (_: Exception) {
                                                            MaterialTheme.colorScheme.onSurface
                                                        }
                                                    ),
                                                    interactionSource = interactionSource
                                                ) {
                                                    Icon(Icons.Rounded.Check, "Apply")
                                                }
                                            }
                                        }
                                    }
                                    RillListItem(
                                        headline = stringResource(R.string.font_settings_title),
                                        supporting = stringResource(R.string.font_settings_description),
                                        leadingIcon = ImageVector.vectorResource(id = R.drawable.ic_brand_family),
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkPurple,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorPurple,
                                        trailingIcon = Icons.Default.ChevronRight,
                                        onClick = { navigator.navigate(FontPreferenceScreenDestination) })
                                    RillSliderListItem(
                                        headline = stringResource(R.string.rounding_radius),
                                        supporting = "$cardRoundness",
                                        leadingIcon = Icons.Rounded.RoundedCorner,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkAmber,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorAmber,
                                        value = cardRoundness.toFloat().coerceAtLeast(4f),
                                        valueRange = 4f..32f,
                                        steps = 6,
                                        onValueChange = { cardRoundness = it.roundToInt() },
                                        onValueChangeFinished = {
                                            prefs.setInt(PreferenceManager.KEY_CARD_ROUNDNESS, cardRoundness)
                                        },
                                        onValueClick = {
                                            cardRoundness = RillShapeDefaults.DefaultRoundness
                                            prefs.setInt(PreferenceManager.KEY_CARD_ROUNDNESS, cardRoundness)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Liquid Glass
                    item {
                        RillAnimatedSection(delayMs = 90L) {
                            Column {
                                SettingsSectionLabel(stringResource(R.string.visual_effects))
                                RillExpressiveCard {
                                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                                        RillListItem(
                                            headline = stringResource(R.string.not_supported_on_this_device),
                                            supporting = stringResource(R.string.not_supported_on_this_device_subtitle),
                                            leadingIcon = Icons.Rounded.BlurOff,
                                            iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkRed,
                                            iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorRed,
                                            onClick = { }
                                        )
                                    } else {
                                        RillSwitchListItem(
                                            headline = stringResource(R.string.material_liquid_you_glass),
                                            supporting = stringResource(R.string.material_liquid_you_glass_subtitle),
                                            leadingIcon = Icons.Outlined.Lens,
                                            iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkPink,
                                            iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorPink,
                                            checked = liquidGlass,
                                            onCheckedChange = {
                                                liquidGlass = it
                                                prefs.setBoolean(
                                                    PreferenceManager.KEY_LIQUID_GLASS,
                                                    it
                                                )
                                            }
                                        )
                                        RillSettingsAnimatedVisibility(visible = liquidGlass) {
                                            RillListItem(
                                                headline = stringResource(R.string.liquid_glass_elements),
                                                supporting = stringResource(R.string.liquid_glass_elements_subtitle),
                                                leadingIcon = Icons.Rounded.Layers,
                                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkPink,
                                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorPink,
                                                trailingIcon = Icons.Default.ChevronRight,
                                                onClick = { navigator.navigate(LiquidGlassElementsScreenDestination) }
                                            )
                                        }
                                        RillSettingsAnimatedVisibility(visible = liquidGlass) {
                                            val defaultScreenRoundness = rememberDeviceCornerRadiusDp()
                                            RillSliderListItem(
                                                headline = stringResource(R.string.screen_corner_radius),
                                                supporting = "$screenRoundness",
                                                leadingIcon = Icons.Rounded.RoundedCorner,
                                                modifierLeadingIcon = Modifier.rotate(90f),
                                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkPink,
                                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorPink,
                                                value = screenRoundness.toFloat().coerceAtLeast(0f),
                                                valueRange = 0f..80f,
                                                steps = 0,
                                                onValueChange = {
                                                    screenRoundness = it.roundToInt()
                                                    showScreenCornerGuides = true
                                                },
                                                onValueChangeFinished = {
                                                    prefs.setInt(PreferenceManager.KEY_SCREEN_ROUNDNESS, screenRoundness)
                                                },
                                                onValueClick = {
                                                    screenRoundness = defaultScreenRoundness
                                                    prefs.setInt(PreferenceManager.KEY_SCREEN_ROUNDNESS, defaultScreenRoundness)
                                                    showScreenCornerGuides = true
                                                }
                                            )
                                        }

                                        RillSettingsAnimatedVisibility(visible = !liquidGlass) {
                                            RillSwitchListItem(
                                                headline = stringResource(R.string.material_blur_effects),
                                                supporting = stringResource(R.string.material_blur_effects_subtitle),
                                                leadingIcon = Icons.Outlined.BlurCircular,
                                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkOrange,
                                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorOrange,
                                                checked = blurEffects,
                                                onCheckedChange = {
                                                    blurEffects = it
                                                    prefs.setBoolean(
                                                        PreferenceManager.KEY_BLUR_EFFECTS,
                                                        it
                                                    )
                                                }
                                            )
                                        }
                                        RillSettingsAnimatedVisibility(visible = blurEffects && !liquidGlass) {
                                            RillListItem(
                                                headline = stringResource(R.string.blur_effect_elements),
                                                supporting = stringResource(R.string.blur_effect_elements_subtitle),
                                                leadingIcon = Icons.Rounded.Layers,
                                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkOrange,
                                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorOrange,
                                                trailingIcon = Icons.Default.ChevronRight,
                                                onClick = { navigator.navigate(BlurEffectsElementsScreenDestination) }
                                            )
                                        }
                                        RillSettingsAnimatedVisibility(visible = liquidGlass || blurEffects) {
                                            RillSliderListItem(
                                                headline = stringResource(R.string.blur_intensity),
                                                supporting = "${(blurIntensity * 5)}%",
                                                leadingIcon = if (blurIntensity == 0) Icons.Rounded.BlurOff else Icons.Rounded.BlurLinear,
                                                modifierLeadingIcon = if (blurIntensity != 0) Modifier.rotate(180f) else Modifier,
                                                iconContainerColor =
                                                    if (liquidGlass) MaterialTheme.colorScheme.customColors.colorDarkPink
                                                    else MaterialTheme.colorScheme.customColors.colorDarkOrange,
                                                iconBgContainerColor =
                                                    if (liquidGlass) MaterialTheme.colorScheme.customColors.colorPink
                                                    else MaterialTheme.colorScheme.customColors.colorOrange,
                                                value = blurIntensity.toFloat().coerceAtLeast(0f),
                                                valueRange = 0f..20f,
                                                steps = 9,
                                                onValueChange = { blurIntensity = it.roundToInt() },
                                                onValueChangeFinished = {
                                                    prefs.setInt(PreferenceManager.KEY_BLUR_INTENSITY, blurIntensity)
                                                },
                                                onValueClick = {
                                                    blurIntensity = 20
                                                    prefs.setInt(PreferenceManager.KEY_BLUR_INTENSITY, blurIntensity)
                                                }
                                            )
                                        }
                                    }
                                    RillSwitchListItem(
                                        headline = stringResource(R.string.scroll_animation),
                                        supporting = stringResource(R.string.scroll_animation_device),
                                        leadingIcon = Icons.Outlined.Animation,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkAmber,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorAmber,
                                        checked = scrollAnimation,
                                        onCheckedChange = {
                                            scrollAnimation = it
                                            prefs.setBoolean(PreferenceManager.KEY_SCROLL_ANIMATION, it)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Call UI
                    item {
                        RillAnimatedSection(delayMs = 120L) {
                            Column {
                                SettingsSectionLabel(stringResource(R.string.call_ui))
                                RillExpressiveCard {
                                    RillSelectListItem(
                                        headline = stringResource(R.string.incoming_call_ui),
                                        supporting = stringResource(R.string.incoming_call_ui_subtitle),
                                        leadingIcon = Icons.Rounded.PhoneInTalk,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkGreen,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorGreen,
                                        options = listOf(
                                            stringResource(R.string.incoming_call_ui_default_swipe) to 10,
                                            stringResource(R.string.incoming_call_ui_horizontal_swipe) to 0,
                                            stringResource(R.string.incoming_call_ui_buttons) to 1,
                                            stringResource(R.string.incoming_call_ui_slide_to_answer) to 2,
                                            stringResource(R.string.incoming_call_ui_vertical_swipe) to 3
                                        ),
                                        selectedValue = incomingCallUI,
                                        onValueChange = {
                                            incomingCallUI = it
                                            prefs.setInt(PreferenceManager.KEY_INCOMING_CALL_UI_MODE, it)
                                        }
                                    )

                                    // Caller UI -> separate page
                                    RillListItem(
                                        headline = stringResource(R.string.сaller_ui),
                                        supporting = stringResource(R.string.сaller_ui_subtitle),
                                        leadingIcon = Icons.Rounded.CallEnd,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkGreen,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorGreen,
                                        trailingIcon = Icons.Default.ChevronRight,
                                        onClick = { navigator.navigate(CallerUIScreenDestination) }
                                    )
                                    RillSwitchListItem(
                                        headline = stringResource(R.string.colorized_call_notification),
                                        supporting = stringResource(R.string.colorized_call_notification_subtitle),
                                        leadingIcon = Icons.Rounded.AdUnits,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkPurple,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorPurple,
                                        checked = isColorizedCallNotification,
                                        onCheckedChange = {
                                            isColorizedCallNotification = it
                                            prefs.setColorizedCallNotification(it)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Dialpad
                    item {
                        RillAnimatedSection(delayMs = 150L) {
                            Column {
                                SettingsSectionLabel(stringResource(R.string.keypad))
                                RillExpressiveCard {
                                    RillSwitchListItem(
                                        headline = stringResource(R.string.dialpad_animations),
                                        supporting = stringResource(R.string.dialpad_animations_subtitle),
                                        leadingIcon = Icons.Rounded._123,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkAmber,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorAmber,
                                        checked = dialpadAnimation,
                                        onCheckedChange = {
                                            dialpadAnimation = it
                                            prefs.setBoolean(PreferenceManager.KEY_DIALPAD_ANIMATION, it)
                                        }
                                    )
                                    RillSwitchListItem(
                                        headline = stringResource(R.string.hide_dialpad_letters),
                                        leadingIcon = Icons.Rounded.Abc,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkAmber,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorAmber,
                                        checked = dialpadHideLetters,
                                        onCheckedChange = {
                                            dialpadHideLetters = it
                                            prefs.setBoolean(PreferenceManager.KEY_DIALPAD_HIDE_LETTERS, it)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        RillAnimatedSection(delayMs = 180L) {
                            Column {
                                SettingsSectionLabel(stringResource(R.string.other))
                                RillExpressiveCard {
                                    RillListItem(
                                        headline = stringResource(R.string.avatars_settings),
                                        supporting = stringResource(R.string.avatars_settings_subtitle),
                                        leadingIcon = Icons.Rounded.AccountCircle,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkBlue,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorBlue,
                                        trailingIcon = Icons.Default.ChevronRight,
                                        onClick = { navigator.navigate(AvatarsPreferenceScreenDestination) }
                                    )
                                    RillSwitchListItem(
                                        headline = stringResource(R.string.settings_include_day_of_week),
                                        supporting = stringResource(R.string.settings_include_day_of_week_supporting),
                                        leadingIcon = page_header,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkAmber,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorAmber,
                                        checked = includeDayOfWeek,
                                        onCheckedChange = {
                                            includeDayOfWeek = it
                                            prefs.setBoolean(PreferenceManager.KEY_INCLUDE_DAY_OF_WEEK, it)
                                        }
                                    )
                                    RillSwitchListItem(
                                        headline = stringResource(R.string.hide_voice_search),
                                        supporting = stringResource(R.string.hide_voice_search_subtitle),
                                        leadingIcon = if (hideVoiceSearch) Icons.Rounded.MicNone else Icons.Rounded.Mic,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkAmber,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorAmber,
                                        checked = hideVoiceSearch,
                                        onCheckedChange = {
                                            hideVoiceSearch = it
                                            prefs.setBoolean(PreferenceManager.KEY_HIDE_VOICE_SEARCH, it)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        RillAnimatedSection(delayMs = 210L) {
                            Column {
                                RillExpressiveCard {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        RillListItem(
                                            headline = stringResource(R.string.language),
                                            supporting = LocalLocale.current.platformLocale.displayLanguage,
                                            leadingIcon = Icons.Rounded.Translate,
                                            iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkOliva,
                                            iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorOliva,
                                            trailingIcon = Icons.Default.ChevronRight,
                                            onClick = {
                                                try {
                                                    context.startActivity(
                                                        Intent(
                                                            Settings.ACTION_APP_LOCALE_SETTINGS,
                                                            "package:${context.packageName}".toUri()
                                                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    )
                                                } catch (_: Exception) {}
                                            }
                                        )
                                    }

                                    RillListItem(
                                        headline = stringResource(R.string.app_name_change),
                                        supporting = appNamePresets.firstOrNull { it.key == selectedAppNameKey }?.label ?: stringResource(R.string.app_launcher_name),
                                        leadingIcon = Icons.AutoMirrored.Rounded.Label,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkOliva,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorOliva,
                                        onClick = { showAppNameDialog = true }
                                    )

                                    val icons = remember { buildIcons(context) }
                                    val iconBitmap = remember(selectedKey) {
                                        val entry = icons.firstOrNull { it.key == selectedKey }
                                        if (entry != null) loadBitmapFromRes(
                                            context,
                                            entry.previewRes
                                        )?.asImageBitmap() else null
                                    }
                                    RillListItem(
                                        headline = stringResource(R.string.app_icon),
                                        supporting = stringResource(R.string.app_icon_subtitle),
                                        leadingImageBitmap = iconBitmap,
                                        onClick = {
                                            navigator.navigate(AppIconScreenDestination)
                                        }
                                    )

                                    val contactIconBitmap = remember(selectedKey) {
                                        loadBitmapFromRes(
                                            context,
                                            context.resources.getIdentifier(
                                                "ic_launcher_contacts",
                                                "mipmap",
                                                context.packageName
                                            )
                                        )?.asImageBitmap()
                                    }
                                    RillSwitchListItem(
                                        headline = stringResource(R.string.settings_contacts_shortcut_title),
                                        supporting = stringResource(R.string.settings_contacts_shortcut_description),
                                        leadingImageBitmap = contactIconBitmap,
                                        checked = contactsLauncherIconEnabled,
                                        onCheckedChange = {
                                            contactsLauncherIconEnabled = it
                                            prefs.setBoolean(PreferenceManager.KEY_CONTACTS_LAUNCHER_ICON_ENABLED, it)
                                            setExtraLauncherAliasEnabled(context, it)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    item { SettingsBottomPadding(120.dp) }
                }

                if (showAppNameDialog) {
                    RillSelectionDialog(
                        onDismissRequest = { showAppNameDialog = false },
                        title = stringResource(R.string.app_name_change),
                        icon = Icons.AutoMirrored.Rounded.Label,
                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkAmber,
                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorAmber,
                        items = appNamePresets,
                        itemLabel = { it.label },
                        onItemSelected = { entry ->
                            selectedAppNameKey = entry.key
                            scope.launch {
                                applyAppNamePreset(context, prefs, entry)
                            }
                            showAppNameDialog = false
                        },
                        isSelected = { it.key == selectedAppNameKey }
                    )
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
                            .padding(24.dp)
                            .padding(bottom = if (showBottomBar) bottomBarHeight else 0.dp),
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

        ScreenCornerGuides(
            cornerRadiusDp = screenRoundness,
            visible = showScreenCornerGuides
        )
    }
}

internal fun setExtraLauncherAliasEnabled(
    context: Context,
    enabled: Boolean
) {
    val aliasComponent = ComponentName(
        context.packageName,
        "${context.packageName}.ContactsLauncherAlias"
    )
    val newState = if (enabled)
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    else
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED

    try {
        val current = context.packageManager.getComponentEnabledSetting(aliasComponent)
        if (current != newState) {
            context.packageManager.setComponentEnabledSetting(
                aliasComponent,
                newState,
                PackageManager.DONT_KILL_APP
            )
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

@Composable
private fun ScreenCornerGuides(
    cornerRadiusDp: Int,
    visible: Boolean,
    showBottom: Boolean = true,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(320)),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = cornerRadiusDp.dp.toPx()
                if (r <= 0f) return@Canvas

                val w = size.width
                val h = size.height
                val arcR = r.coerceAtMost(minOf(w, h) / 2f)

                val strokeWidth = 3.dp.toPx()
                val shadowWidth = strokeWidth + 4.dp.toPx()

                val arcs = buildList {
                    add(Triple(arcR,      arcR,      180f)) // top-left
                    add(Triple(w - arcR,  arcR,      270f)) // top-right
                    if (showBottom) {
                        add(Triple(arcR,      h - arcR,  90f)) // bottom-left
                        add(Triple(w - arcR,  h - arcR,  0f))  // bottom-right
                    }
                }

                arcs.forEach { (cx, cy, startAngle) ->
                    drawArc(
                        color = Color.Black.copy(alpha = 0.7f),
                        startAngle = startAngle,
                        sweepAngle = 90f,
                        useCenter = false,
                        topLeft = Offset(cx - arcR, cy - arcR),
                        size = Size(arcR * 2, arcR * 2),
                        style = Stroke(width = shadowWidth, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = Color.White,
                        startAngle = startAngle,
                        sweepAngle = 90f,
                        useCenter = false,
                        topLeft = Offset(cx - arcR, cy - arcR),
                        size = Size(arcR * 2, arcR * 2),
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "$cornerRadiusDp dp",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = stringResource(R.string.screen_corner_radius_description),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp)
                )
                Text(
                    text = stringResource(R.string.screen_corner_radius_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp)
                )
            }
        }
    }
}

@Composable
fun rememberDeviceCornerRadiusDp(): Int {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return 0

    val view = LocalView.current
    val density = LocalDensity.current

    val insets = WindowInsets.displayCutout
    var radiusDp by remember { mutableIntStateOf(0) }

    LaunchedEffect(view, density, insets) {
        radiusDp = readDeviceCornerRadiusDp(view, density)
    }

    return radiusDp
}

private fun readDeviceCornerRadiusDp(view: View, density: Density): Int {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return 0
    return try {
        val insets = view.rootWindowInsets ?: return 0
        val corners = listOf(
            RoundedCorner.POSITION_TOP_LEFT,
            RoundedCorner.POSITION_TOP_RIGHT,
            RoundedCorner.POSITION_BOTTOM_LEFT,
            RoundedCorner.POSITION_BOTTOM_RIGHT
        )
        val maxRadiusPx = corners
            .mapNotNull { insets.getRoundedCorner(it)?.radius }
            .filter { it > 0 }
            .maxOrNull() ?: 0
        if (maxRadiusPx <= 0) 0
        else with(density) { maxRadiusPx.toDp().value.roundToInt() + 4 }
    } catch (_: Throwable) {
        0
    }
}
