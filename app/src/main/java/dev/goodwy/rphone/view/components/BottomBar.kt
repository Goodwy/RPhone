package dev.goodwy.rphone.view.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.EaseOutQuint
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import dev.goodwy.core.R
import dev.goodwy.core.controller.util.PreferenceManager
import com.ramcosta.composedestinations.generated.destinations.ContactScreenDestination
import com.ramcosta.composedestinations.generated.destinations.FavoritesScreenDestination
import com.ramcosta.composedestinations.generated.destinations.NotesScreenDestination
import com.ramcosta.composedestinations.generated.destinations.RecentScreenDestination
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import android.content.res.Configuration
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.filled.Assistant
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Lens
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Assistant
import androidx.compose.material.icons.outlined.PanoramaFishEye
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AccessTimeFilled
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.times
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.goodwy.rphone.bottomBarHeight
import dev.goodwy.rphone.liquidglass.drawBackdrop
import dev.goodwy.rphone.liquidglass.drawPlainBackdrop
import dev.goodwy.rphone.liquidglass.effects.blur
import dev.goodwy.rphone.liquidglass.effects.lens
import dev.goodwy.rphone.liquidglass.effects.colorControls
import dev.goodwy.rphone.liquidglass.highlight.Highlight
import dev.goodwy.rphone.liquidglass.LocalLiquidGlassBackdrop
import dev.goodwy.rphone.view.theme.MyColors.bottomBarColor
import com.ramcosta.composedestinations.generated.destinations.DialPadScreenDestination
import com.ramcosta.composedestinations.generated.destinations.InterfaceScreenDestination
import com.ramcosta.composedestinations.generated.destinations.NavigationScreenDestination
import com.ramcosta.composedestinations.generated.destinations.RecordingsScreenDestination
import com.ramcosta.composedestinations.generated.destinations.SearchScreenDestination
import com.ramcosta.composedestinations.generated.destinations.SettingsScreenDestination
import dev.goodwy.core.controller.RecordingsHolder
import dev.goodwy.rphone.controller.CallLogViewModel
import dev.goodwy.rphone.controller.ContactsViewModel
import dev.goodwy.rphone.feature.AppFeatures
import dev.goodwy.rphone.view.screen.DialpadDraftHolder
import dev.goodwy.rphone.view.screen.FavoritesHolder
import dev.goodwy.rphone.view.screen.NotesHolder
import dev.goodwy.rphone.view.screen.settings.SettingsHolder
import dev.goodwy.rphone.view.theme.RillShapeDefaults
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinActivityViewModel
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

private const val SLIDE_TO_OPEN_ALWAYS_ON = true
private const val SCROLL_INDICATION_ALWAYS_ON = true

// Tab routes; only show the bar when one of these is active
private val TAB_ROUTES = setOf(
    FavoritesScreenDestination.route,
    ContactScreenDestination.route,
    RecentScreenDestination.route,
    RecordingsScreenDestination.route,
    NotesScreenDestination.route,
    DialPadScreenDestination.route,
//    SettingsScreenDestination.route,
//    SearchScreenDestination.route
)

/** Describes a single bottom-navigation tab, driving both the pill-style and standard nav bars. */
data class TabSpec(
    val key: String,
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit
)

/** Parses the user-configured tab order preference into an ordered list of tab keys. */
fun parseTabOrder(raw: String?): List<String> {
    val fallback = PreferenceManager.DEFAULT_TAB_ORDER.split(",")
        .filter { it != "recordings" || AppFeatures.isCallRecorderAvailable }
    if (raw.isNullOrBlank()) return fallback
    val parsed = raw.split(",").map { it.trim() }.filter { it.isNotBlank() }
    // Ensure any tab keys missing from a stale/older saved order are still appended,
    // so newly-added tabs (like Recordings) always show up even for existing users.
    val merged = parsed.toMutableList()
    fallback.forEach { key -> if (key !in merged) merged.add(key) }
    return merged.filter { it in fallback }
}

@Composable
fun BottomBar(navController: NavController) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    if (isLandscape) return
    val prefs         = koinInject<PreferenceManager>()
    val context       = LocalContext.current
    @Suppress("UNUSED_VARIABLE")
    val settingsState by prefs.settingsChanged.collectAsStateWithLifecycle()

    val pillNav             = remember(settingsState) { prefs.getBoolean(PreferenceManager.KEY_PILL_NAV, false) }
    val iconOnly            = remember(settingsState) { prefs.getBoolean(PreferenceManager.KEY_ICON_ONLY_NAV, false) }
    val liquidGlass         = remember(settingsState) { prefs.getBoolean(PreferenceManager.KEY_LIQUID_GLASS, false) }
    val lgBottomNav         = remember(settingsState) { prefs.getBoolean(PreferenceManager.KEY_LG_BOTTOM_NAV, true) }
    val blurEffects         = remember(settingsState) { prefs.getBoolean(PreferenceManager.KEY_BLUR_EFFECTS, false) }
    val blurBottomNav       = remember(settingsState) { prefs.getBoolean(PreferenceManager.KEY_BLUR_BOTTOM_NAV, true) }
    val blurIntensity       = remember(settingsState) { prefs.getInt(PreferenceManager.KEY_BLUR_INTENSITY, 20).toFloat() }
    val showFavoritesTab    = remember(settingsState) { prefs.getBoolean(PreferenceManager.KEY_TAB_SHOW_FAVORITES, false) }
    val showCallsTab        = remember(settingsState) { prefs.getBoolean(PreferenceManager.KEY_TAB_SHOW_CALLS,     true) }
    val showContactsTab     = remember(settingsState) { prefs.getBoolean(PreferenceManager.KEY_TAB_SHOW_CONTACTS,  true) }
    val showDialpadTab      = remember(settingsState) { prefs.getBoolean(PreferenceManager.KEY_TAB_SHOW_DIALPAD, true) }
    val showRecordingsTab   = remember(settingsState) {
        AppFeatures.isCallRecorderAvailable && prefs.getBoolean(PreferenceManager.KEY_TAB_SHOW_RECORDINGS, true)
    }
    val showNotesTab        = remember(settingsState) { prefs.getBoolean(PreferenceManager.KEY_TAB_SHOW_NOTES,     false) }
    val showSearchTab       = remember(settingsState) { prefs.getBoolean(PreferenceManager.KEY_TAB_SHOW_SEARCH,     false) }
    val showSettingsTab     = remember(settingsState) { prefs.getBoolean(PreferenceManager.KEY_TAB_SHOW_SETTINGS,     true) }
    val tabOrder            = remember(settingsState) { parseTabOrder(prefs.getString(PreferenceManager.KEY_TAB_ORDER, null)) }
    val cardCorner          = remember(settingsState) { prefs.getInt(PreferenceManager.KEY_CARD_ROUNDNESS, RillShapeDefaults.DefaultRoundness) }
    val screenRoundness     = remember(settingsState) { prefs.getInt(PreferenceManager.KEY_SCREEN_ROUNDNESS, 0) }
    val labelStyle: TextStyle = MaterialTheme.typography.labelMedium

    val slideToOpen      = SLIDE_TO_OPEN_ALWAYS_ON
    val scrollIndication = SCROLL_INDICATION_ALWAYS_ON

    val callLogViewModel: CallLogViewModel = koinActivityViewModel()
    val contactsVM: ContactsViewModel = koinActivityViewModel()

    val navBackStackEntry  by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val currentRoute       = currentDestination?.route ?: ""

    val isFavoritesSelected = currentDestination?.hierarchy?.any { it.route == FavoritesScreenDestination.route } == true
    val isRecentsSelected   = currentDestination?.hierarchy?.any { it.route == RecentScreenDestination.route } == true ||
            (!showContactsTab && currentDestination?.hierarchy?.any { it.route == ContactScreenDestination.route } == true)
    val isContactsSelected  = currentDestination?.hierarchy?.any { it.route == ContactScreenDestination.route } == true
    val isDialpadSelected   = currentDestination?.hierarchy?.any { it.route == DialPadScreenDestination.route } == true
    val isRecordingsSelected = currentDestination?.hierarchy?.any {
        it.route?.contains("recording", ignoreCase = true) == true
    } == true
    val isNotesSelected     = currentDestination?.hierarchy?.any { it.route == NotesScreenDestination.route } == true
    val isSearchSelected    = currentDestination?.hierarchy?.any { it.route == SearchScreenDestination.route } == true
    val isSettingsSelected  = currentDestination?.hierarchy?.any {
        it.route == SettingsScreenDestination.route || it.route == InterfaceScreenDestination.route || it.route == NavigationScreenDestination.route
    } == true //{ it.route?.contains("settings", ignoreCase = true) == true } == true

    // Build visible tab routes dynamically based on prefs
    val visibleTabRoutes = remember(showFavoritesTab, showCallsTab, showContactsTab, showDialpadTab, showNotesTab, showSearchTab, showSettingsTab) {
        buildSet {
            if (showFavoritesTab) add(FavoritesScreenDestination.route)
            add(RecentScreenDestination.route)
            // Add contacts if Favorites and Contacts are hidden to make the View contacts button work
            add(ContactScreenDestination.route)
            if (showDialpadTab)   add(DialPadScreenDestination.route)
            if (showRecordingsTab) add(RecordingsScreenDestination.route)
            if (showNotesTab)     add(NotesScreenDestination.route)
            if (showSearchTab)    add(SearchScreenDestination.route)
            if (showSettingsTab)  add(SettingsScreenDestination.route)
            if (showSettingsTab)  add(InterfaceScreenDestination.route)
            if (showSettingsTab)  add(NavigationScreenDestination.route)
        }
    }

    val isRecordingsFromSettings = currentRoute.contains("recordings_screen", ignoreCase = true) &&
            (navBackStackEntry?.arguments?.getBoolean("openedFromSettings", false) == true ||
                    navBackStackEntry?.arguments?.getString("openedFromSettings") == "true")

    // Only render pill when a visible tab screen is active, and not while a tab screen
    // (e.g. Recordings) is showing its own full-screen onboarding content.
    val isOnTabScreen = visibleTabRoutes.any { currentRoute.contains(it, ignoreCase = true) } &&
            !isRecordingsFromSettings &&
            !NavBarVisibilityState.hideForOnboarding &&
            !NavBarVisibilityState.hideForSelectionMode &&
            !NavBarVisibilityState.hideForSettingsEntry &&
            !NavBarVisibilityState.hideForSearchResult

    // If current tab is now hidden, redirect to first visible tab. This must only fire for
    // tabs the user actually disabled in Settings > Tab Sections, not for a visible tab that's
    // just temporarily hiding the nav bar for its own onboarding content (e.g. Recordings'
    // disclaimer/permissions gate), otherwise tapping that tab would immediately get redirected
    // away again in a loop.
    val isOnHiddenTab = TAB_ROUTES.any { currentRoute.contains(it, ignoreCase = true) } &&
            visibleTabRoutes.none { currentRoute.contains(it, ignoreCase = true) } &&
            !isRecordingsFromSettings &&
            !NavBarVisibilityState.hideForSettingsEntry &&
            !NavBarVisibilityState.hideForSearchResult
    fun routeForTabKey(key: String): String? = when (key) {
        "favorites"  -> FavoritesScreenDestination.route
        "calls"      -> RecentScreenDestination.route
        "contacts"   -> ContactScreenDestination.route
        "dialpad"    -> DialPadScreenDestination.route
        "recordings" -> RecordingsScreenDestination.route
        "notes"      -> NotesScreenDestination.route
        "search"     -> SearchScreenDestination.route
        "settings"   -> SettingsScreenDestination.route
        else         -> null
    }

    LaunchedEffect(isOnHiddenTab) {
        if (isOnHiddenTab) {
            val firstVisible = tabOrder
                .asSequence()
                .mapNotNull { routeForTabKey(it) }
                .firstOrNull { it in visibleTabRoutes }
                ?: RecentScreenDestination.route
            navController.navigate(firstVisible) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = false }
                launchSingleTop = true
            }
        }
    }

    // Slide-in animation; re-triggers every time pill re-enters
    var pillVisible by remember { mutableStateOf(false) }
    LaunchedEffect(isOnTabScreen) {
        if (isOnTabScreen) {
            pillVisible = false
            delay(16.milliseconds) // one frame so Compose commits the hidden state
            pillVisible = true
        } else {
            pillVisible = false
        }
    }
    val pillOffsetY by animateFloatAsState(
        targetValue   = if (pillVisible) 0f else 220f,
        animationSpec = tween(durationMillis = 750, easing = EaseOutQuint),
        label         = "pillSlideIn"
    )
    val pillAlpha by animateFloatAsState(
        targetValue   = if (pillVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label         = "pillFadeIn"
    )

    fun doHaptic() {
        doHapticIfNeed(context, prefs)
    }

    fun navigate(route: String) {
        if (isSettingsSelected && route == SettingsScreenDestination.route) {
            // We're trying to go back to the root of the settings, like "back"
            val popped = navController.popBackStack(
                route = SettingsScreenDestination.route,
                inclusive = false
            )
            if (popped) return

            if (route == SettingsScreenDestination.route) {
                SettingsHolder.requestScrollToTop()
                return
            }

            // We're already in the settings root directory - we're not doing anything (protection against recreating)
            if (currentDestination.route == SettingsScreenDestination.route) return

            // SettingsScreen is not in the active stack - navigate to it without restoring
            navController.navigate(SettingsScreenDestination.route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
            return
        }

        // Actions when the Tab is clicked again =>
        if (isRecentsSelected && route == RecentScreenDestination.route) {
            callLogViewModel.requestScrollToTop()
            return
        }
        if (isContactsSelected && route == ContactScreenDestination.route) {
            contactsVM.requestScrollToTop()
            return
        }
        if (isFavoritesSelected && route == FavoritesScreenDestination().route) {
            FavoritesHolder.requestScrollToTop()
            return
        }
        if (isDialpadSelected && route == DialPadScreenDestination(initialNumber = "").route) {
            DialpadDraftHolder.requestToggleVisibility()
            return
        }
        if (isRecordingsSelected && route.contains("recording", ignoreCase = true)) {
            RecordingsHolder.requestScrollToTop()
            return
        }
        if (isNotesSelected && route == NotesScreenDestination().route) {
            NotesHolder.requestScrollToTop()
            return
        }
        // <=

        // If already on this route, do nothing (prevents double-tap freeze)
//        if (currentDestination?.hierarchy?.any { it.route == route } == true) return
        if (currentDestination?.route == route) return

        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState    = true
        }
    }

    val houseIcon = ImageVector.vectorResource(id = R.drawable.ic_house_fill)
    val settingsIcon = ImageVector.vectorResource(id = R.drawable.ic_settings)
    val labelFavorites = stringResource(R.string.favorites)
    val labelRecents =
        if (!showFavoritesTab && !showContactsTab) stringResource(R.string.home_tab)
        else stringResource(R.string.recents)
    val labelContacts = stringResource(R.string.contacts)
    val labelKeypad = stringResource(R.string.keypad)
    val labelRecordings = stringResource(R.string.recordings)
    val labelNotes = stringResource(R.string.notes)
    val labelSearch = stringResource(R.string.search)
    val labelSettings = stringResource(R.string.settings)
    val orderedTabs: List<TabSpec> = remember(
        tabOrder, showFavoritesTab, showCallsTab, showContactsTab, showDialpadTab, showRecordingsTab, showNotesTab, showSearchTab, showSettingsTab,
        isFavoritesSelected, isRecentsSelected, isContactsSelected, isDialpadSelected, isRecordingsSelected, isNotesSelected, isSearchSelected, isSettingsSelected
    ) {
        tabOrder.mapNotNull { key ->
            when (key) {
                "favorites" -> if (showFavoritesTab) TabSpec(
                    key             = key,
                    route           = FavoritesScreenDestination.route,
                    selected        = isFavoritesSelected,
                    selectedIcon    = Icons.Filled.Assistant,
                    unselectedIcon  = Icons.Outlined.Assistant,
                    label           = labelFavorites,
                    onClick         = { doHaptic(); navigate(FavoritesScreenDestination.route) }
                ) else null
                "calls" -> if (showCallsTab) TabSpec(
                    key             = key,
                    route           = RecentScreenDestination.route,
                    selected        = isRecentsSelected,
                    selectedIcon    = if (!showFavoritesTab && !showContactsTab) houseIcon else Icons.Rounded.AccessTimeFilled,
                    unselectedIcon  = if (!showFavoritesTab && !showContactsTab) houseIcon else Icons.Rounded.AccessTime,
                    label           = labelRecents,
                    onClick         = { doHaptic(); navigate(RecentScreenDestination.route) }
                ) else null
                "contacts" -> if (showContactsTab) TabSpec(
                    key             = key,
                    route           = ContactScreenDestination.route,
                    selected        = isContactsSelected,
                    selectedIcon    = Icons.Filled.AccountCircle,
                    unselectedIcon  = Icons.Outlined.AccountCircle,
                    label           = labelContacts,
                    onClick         = { doHaptic(); navigate(ContactScreenDestination.route) }
                ) else null
                "dialpad" -> if (showDialpadTab) TabSpec(
                    key = key,
                    route = DialPadScreenDestination(initialNumber = "").route,
                    selected       = isDialpadSelected,
                    selectedIcon   = Icons.Filled.Dialpad,
                    unselectedIcon = Icons.Filled.Dialpad,
                    label          = labelKeypad,
                    onClick        = { doHaptic(); navigate(DialPadScreenDestination(initialNumber = "").route) }
                ) else null
                "recordings" -> if (showRecordingsTab) TabSpec(
                    key            = key,
                    route          = RecordingsScreenDestination.route,
                    selected       = isRecordingsSelected,
                    selectedIcon   = Icons.Filled.Lens,
                    unselectedIcon = Icons.Outlined.PanoramaFishEye,
                    label          = labelRecordings,
                    onClick        = { doHaptic(); navigate(RecordingsScreenDestination.route) }
                ) else null
                "notes" -> if (showNotesTab) TabSpec(
                    key            = key,
                    route          = NotesScreenDestination().route,
                    selected       = isNotesSelected,
                    selectedIcon   = Icons.AutoMirrored.Filled.StickyNote2,
                    unselectedIcon = Icons.AutoMirrored.Outlined.StickyNote2,
                    label          = labelNotes,
                    onClick        = { doHaptic(); navigate(NotesScreenDestination().route) }
                ) else null
                "search" -> if (showSearchTab) TabSpec(
                    key            = key,
                    route          = SearchScreenDestination.route,
                    selected       = isSearchSelected,
                    selectedIcon   = Icons.Default.Search,
                    unselectedIcon = Icons.Default.Search,
                    label          = labelSearch,
                    onClick        = { doHaptic(); navigate(SearchScreenDestination.route) }
                ) else null
                "settings" -> if (showSettingsTab) TabSpec(
                    key            = key,
                    route          = SettingsScreenDestination.route,
                    selected       = isSettingsSelected,
                    selectedIcon   = Icons.Default.Settings,
                    unselectedIcon = settingsIcon,
                    label          = labelSettings,
                    onClick        = { doHaptic(); navigate(SettingsScreenDestination.route) }
                ) else null
                else -> null
            }
        }
    }

    if (pillNav) {
        if (!isOnTabScreen && !pillVisible) return

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.dp)
                .wrapContentHeight(align = Alignment.Bottom, unbounded = true)
                .offset { IntOffset(0, pillOffsetY.toInt()) }
                .graphicsLayer { alpha = pillAlpha },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                val globalBackdrop = LocalLiquidGlassBackdrop.current
//                val pillShape = RoundedCornerShape(32.dp)
                val pillShape =
                    if (cardCorner > 12) CircleShape
                    else if (cardCorner == 4) RoundedCornerShape(12.dp)
                    else RoundedCornerShape(16.dp)
                val itemShape =
                    if (cardCorner > 12) CircleShape
                    else if (cardCorner == 4) RoundedCornerShape(6.dp)
                    else RoundedCornerShape(10.dp)

                val useLgBottomNav = liquidGlass && lgBottomNav && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && globalBackdrop != null
                val useBlurBottomNav = blurEffects && blurBottomNav && !useLgBottomNav

                val screenWidth = configuration.screenWidthDp.dp
                val horizontalGap = 20.dp
                val maxPillWidth = (screenWidth - (horizontalGap * 2)).coerceAtLeast(100.dp)

                val scrollState = rememberScrollState()

                // Pre-calculate likely scrollable state to eliminate 1-frame startup flicker
                val estimatedTabWidth = if (iconOnly) 56.dp else 72.dp
                val estimatedTotalWidth = (orderedTabs.size * estimatedTabWidth.value).dp + 24.dp + ((orderedTabs.size - 1).coerceAtLeast(0) * 4).dp
                val likelyCanScroll = estimatedTotalWidth > maxPillWidth

                var scrollStateMeasured by remember { mutableStateOf(false) }
                LaunchedEffect(scrollState.maxValue) {
                    if (scrollState.maxValue > 0) {
                        scrollStateMeasured = true
                    }
                }
                val canScroll = if (scrollStateMeasured) scrollState.maxValue > 0 else (likelyCanScroll || scrollState.maxValue > 0)

                val indicatorProgress by animateFloatAsState(
                    targetValue   = if (pillVisible && canScroll && scrollIndication) 1f else 0f,
                    animationSpec = tween(durationMillis = 350, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)),
                    label         = "pillIndicatorProgress"
                )

                // When indicator shows: pill smoothly moves slightly UP; when it hides, settles back DOWN.
//                val currentBottomPadding = 16.dp - (6.dp * indicatorProgress)
                val indicatorSlotHeight = 18.dp * indicatorProgress

                val coroutineScope = rememberCoroutineScope()
                val pillWidthScale = remember { Animatable(1f) }
                var pillAnimJob by remember { mutableStateOf<Job?>(null) }

                fun triggerPillWidthAnimation() {
                    pillAnimJob?.cancel()
                    pillAnimJob = coroutineScope.launch {
                        pillWidthScale.animateTo(
                            targetValue = 1.07f,
                            animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing)
                        )
                        pillWidthScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                stiffness = Spring.StiffnessMediumLow,
                                dampingRatio = Spring.DampingRatioMediumBouncy
                            )
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalGap),
//                        .padding(bottom = currentBottomPadding),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    var rowCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
                    val childCoordinates = remember { mutableMapOf<String, LayoutCoordinates>() }
                    val tabBounds = remember { mutableStateMapOf<String, Rect>() }
                    var isSliding by remember { mutableStateOf(false) }
                    var slideDragOffset by remember { mutableFloatStateOf(0f) }
                    var dragStartViewportX by remember { mutableFloatStateOf(0f) }
                    var hoveredTabKey by remember { mutableStateOf<String?>(null) }
                    var pressedTabKey by remember { mutableStateOf<String?>(null) }

                    fun updateTabBounds(rowCoords: LayoutCoordinates?) {
                        val rc = rowCoords ?: return
                        if (!rc.isAttached) return
                        childCoordinates.forEach { (key, coords) ->
                            if (coords.isAttached) {
                                val pos = rc.localPositionOf(coords, Offset.Zero)
                                tabBounds[key] = Rect(
                                    pos.x,
                                    pos.y,
                                    pos.x + coords.size.width,
                                    pos.y + coords.size.height
                                )
                            }
                        }
                    }

                    LaunchedEffect(scrollState.value, rowCoordinates) {
                        updateTabBounds(rowCoordinates)
                    }

                    var lastSelectedKey by remember { mutableStateOf<String?>(null) }
                    val currentSelectedTab = orderedTabs.firstOrNull { it.selected }
                    LaunchedEffect(currentSelectedTab?.key) {
                        if (currentSelectedTab != null) {
                            lastSelectedKey = currentSelectedTab.key
                        }
                    }
                    val effectiveSelectedTab = currentSelectedTab ?: orderedTabs.firstOrNull { it.key == lastSelectedKey }
                    val selectedTab = effectiveSelectedTab
                    val selectedRect = selectedTab?.let { tabBounds[it.key] }
                    val boundsReady = selectedRect != null

                    val highlightPillProgress by animateFloatAsState(
                        targetValue = if (pillVisible) 1f else 0f,
                        animationSpec = tween(
                            durationMillis = if (pillVisible) 400 else 450,
                            easing = if (pillVisible) CubicBezierEasing(0.2f, 0f, 0f, 1f) else CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
                        ),
                        label = "highlightPillProgress"
                    )

                    val sortedTabsWithBounds = remember(orderedTabs, tabBounds.toMap(), scrollState.value) {
                        orderedTabs.mapNotNull { tab ->
                            tabBounds[tab.key]?.let { rect ->
                                val contentRect = Rect(
                                    rect.left + scrollState.value,
                                    rect.top,
                                    rect.right + scrollState.value,
                                    rect.bottom
                                )
                                Pair(tab, contentRect)
                            }
                        }.sortedBy { it.second.left }
                    }

                    val viewportFingerX = dragStartViewportX + slideDragOffset
                    val currentContentCenterX = viewportFingerX + scrollState.value
                    val targetWidth = selectedRect?.width ?: 0f
                    val targetTop = selectedRect?.top ?: 0f
                    val targetHeight = selectedRect?.height ?: 0f

                    var calcWidth = targetWidth
                    var calcHeight = targetHeight
                    var calcTop = targetTop
                    var closestKey = selectedTab?.key

                    if (sortedTabsWithBounds.isNotEmpty()) {
                        val first = sortedTabsWithBounds.first()
                        val last = sortedTabsWithBounds.last()

                        if (currentContentCenterX <= first.second.center.x) {
                            calcWidth = first.second.width
                            calcHeight = first.second.height
                            calcTop = first.second.top
                            closestKey = first.first.key
                        } else if (currentContentCenterX >= last.second.center.x) {
                            calcWidth = last.second.width
                            calcHeight = last.second.height
                            calcTop = last.second.top
                            closestKey = last.first.key
                        } else {
                            for (i in 0 until sortedTabsWithBounds.size - 1) {
                                val leftItem = sortedTabsWithBounds[i]
                                val rightItem = sortedTabsWithBounds[i + 1]
                                val cLeft = leftItem.second.center.x
                                val cRight = rightItem.second.center.x
                                if (currentContentCenterX in cLeft..cRight) {
                                    val span = cRight - cLeft
                                    val fraction = if (span > 0f) ((currentContentCenterX - cLeft) / span).coerceIn(0f, 1f) else 0f
                                    calcWidth = leftItem.second.width + fraction * (rightItem.second.width - leftItem.second.width)
                                    calcHeight = leftItem.second.height + fraction * (rightItem.second.height - leftItem.second.height)
                                    calcTop = leftItem.second.top + fraction * (rightItem.second.top - leftItem.second.top)
                                    closestKey = if (fraction < 0.5f) leftItem.first.key else rightItem.first.key
                                    break
                                }
                            }
                        }
                    }

                    LaunchedEffect(closestKey, isSliding) {
                        if (isSliding && closestKey != null && closestKey != hoveredTabKey) {
                            hoveredTabKey = closestKey
                            doHaptic()
                        }
                    }

                    val localDensity = LocalDensity.current
                    val currentFingerViewportX by rememberUpdatedState(dragStartViewportX + slideDragOffset)
                    val currentCalcWidth by rememberUpdatedState(calcWidth)

                    LaunchedEffect(isSliding) {
                        if (!isSliding) return@LaunchedEffect
                        val edgeThresholdPx = with(localDensity) { 64.dp.toPx() }
                        val edgeMarginPx = with(localDensity) { 24.dp.toPx() }
                        val baseScrollSpeed = with(localDensity) { 5.dp.toPx() }
                        val maxScrollSpeed = with(localDensity) { 7.5.dp.toPx() }

                        while (isActive && isSliding) {
                            val rowWidth = rowCoordinates?.size?.width?.toFloat() ?: 0f
                            if (rowWidth > 0f && scrollState.maxValue > 0) {
                                val fingerX = currentFingerViewportX
                                val pillW = currentCalcWidth
                                val pillLeft = fingerX - (pillW / 2f)
                                val pillRight = fingerX + (pillW / 2f)

                                val scrollDelta: Float = when {
                                    (fingerX > rowWidth - edgeThresholdPx || pillRight > rowWidth - edgeMarginPx) -> {
                                        val overDist = (fingerX - (rowWidth - edgeThresholdPx)).coerceAtLeast(0f)
                                        val factor = (overDist / edgeThresholdPx).coerceIn(0f, 1f)
                                        val speed = baseScrollSpeed + factor * (maxScrollSpeed - baseScrollSpeed)
                                        val canScrollAmount = (scrollState.maxValue - scrollState.value).toFloat()
                                        if (canScrollAmount > 0f) speed.coerceAtMost(canScrollAmount) else 0f
                                    }
                                    (fingerX < edgeThresholdPx || pillLeft < edgeMarginPx) -> {
                                        val overDist = (edgeThresholdPx - fingerX).coerceAtLeast(0f)
                                        val factor = (overDist / edgeThresholdPx).coerceIn(0f, 1f)
                                        val speed = baseScrollSpeed + factor * (maxScrollSpeed - baseScrollSpeed)
                                        val canScrollAmount = scrollState.value.toFloat()
                                        if (canScrollAmount > 0f) -speed.coerceAtMost(canScrollAmount) else 0f
                                    }
                                    else -> 0f
                                }

                                if (scrollDelta != 0f) {
                                    scrollState.scrollBy(scrollDelta)
                                    updateTabBounds(rowCoordinates)
                                }
                            }
                            delay(16.milliseconds)
                        }
                    }

                    val animPillWidth by animateFloatAsState(
                        targetValue = if (isSliding) calcWidth else targetWidth,
                        animationSpec = spring(
                            stiffness = Spring.StiffnessMediumLow,
                            dampingRatio = Spring.DampingRatioMediumBouncy
                        ),
                        label = "slidingPillWidth"
                    )

                    val animPillLeft by animateFloatAsState(
                        targetValue = if (isSliding) (viewportFingerX - (calcWidth / 2f)) else (selectedRect?.left ?: 0f),
                        animationSpec = if (isSliding) {
                            spring(stiffness = Spring.StiffnessHigh)
                        } else {
                            snap() //spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioMediumBouncy)
                        },
                        label = "slidingPillLeft"
                    )

                    val selectedPressed = pressedTabKey == selectedTab?.key
                    val pressScaleBoost by animateFloatAsState(
                        targetValue   = if (selectedPressed || isSliding) 0.1f * highlightPillProgress else 0f,
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                        label         = "pressScaleBoost"
                    )

                    val activeNavBg = MaterialTheme.colorScheme.primaryContainer

                    val pillContent: @Composable () -> Unit = {
                        Row(
                            modifier = Modifier
                                .onGloballyPositioned { rowCoords ->
                                    rowCoordinates = rowCoords
                                    updateTabBounds(rowCoords)
                                }
                                .drawBehind {
                                    if (slideToOpen && boundsReady && selectedRect != null && animPillWidth > 0f && highlightPillProgress > 0.005f) {
                                        val cornerRadiusPx = calcHeight / 2f
                                        val scaleF =
                                            0.85f + 0.15f * highlightPillProgress + pressScaleBoost
                                        val scaledW = animPillWidth * scaleF
                                        val currentH = if (isSliding) calcHeight else targetHeight
                                        val scaledH = currentH * scaleF
                                        val currentTop = if (isSliding) calcTop else targetTop
                                        val leftOffset =
                                            animPillLeft + (animPillWidth - scaledW) / 2f
                                        val topOffset = currentTop + (currentH - scaledH) / 2f
                                        drawRoundRect(
                                            color = activeNavBg.copy(alpha = activeNavBg.alpha * highlightPillProgress),
                                            topLeft = Offset(leftOffset, topOffset),
                                            size = Size(scaledW, scaledH),
                                            cornerRadius = CornerRadius(
                                                cornerRadiusPx * scaleF,
                                                cornerRadiusPx * scaleF
                                            )
                                        )
                                    }
                                }
                                .horizontalScroll(scrollState, enabled = !isSliding)
                                .padding(horizontal = 9.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment     = Alignment.CenterVertically
                        ) {
                            orderedTabs.forEach { tab ->
                                key(tab.key) {
                                    val bringIntoViewRequester = remember { BringIntoViewRequester() }
                                    LaunchedEffect(tab.selected) {
                                        if (tab.selected && !isSliding) {
                                            try {
                                                bringIntoViewRequester.bringIntoView()
                                            } catch (_: Throwable) { }
                                        }
                                    }
                                    PillNavItem(
                                        modifier       = Modifier
                                            .bringIntoViewRequester(bringIntoViewRequester)
                                            .onGloballyPositioned { coords ->
                                                childCoordinates[tab.key] = coords
                                                rowCoordinates?.let { parentCoords ->
                                                    if (coords.isAttached && parentCoords.isAttached) {
                                                        val pos = parentCoords.localPositionOf(
                                                            coords,
                                                            Offset.Zero
                                                        )
                                                        tabBounds[tab.key] = Rect(
                                                            pos.x,
                                                            pos.y,
                                                            pos.x + coords.size.width,
                                                            pos.y + coords.size.height
                                                        )
                                                    }
                                                }
                                            },
                                        selected       = tab.selected,
                                        selectedIcon   = tab.selectedIcon,
                                        unselectedIcon = tab.unselectedIcon,
                                        label          = tab.label,
                                        shape          = itemShape,
                                        iconOnly       = iconOnly,
                                        isHovered      = isSliding && (hoveredTabKey == tab.key),
                                        isSliding      = isSliding,
                                        slideToOpen    = slideToOpen,
                                        boundsReady    = boundsReady,
                                        onSlideDragStart = {
                                            isSliding = true
                                            slideDragOffset = 0f
                                            dragStartViewportX = selectedRect?.center?.x ?: 0f
                                            hoveredTabKey = tab.key
                                        },
                                        onSlideDrag    = { delta ->
                                            slideDragOffset += delta
                                        },
                                        onSlideDragEnd = {
                                            if (isSliding) {
                                                val targetKey = hoveredTabKey ?: closestKey
                                                val targetTab = orderedTabs.firstOrNull { it.key == targetKey }
                                                if (targetTab != null && !targetTab.selected) {
                                                    triggerPillWidthAnimation()
                                                    targetTab.onClick()
                                                }
                                            }
                                            isSliding = false
                                            slideDragOffset = 0f
                                            hoveredTabKey = null
                                        },
                                        onSlideDragCancel = {
                                            isSliding = false
                                            slideDragOffset = 0f
                                            hoveredTabKey = null
                                        },
                                        onPressedChange = { pressed ->
                                            pressedTabKey = if (pressed) tab.key else null
                                        },
                                        onClick        = {
                                            triggerPillWidthAnimation()
                                            tab.onClick()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(indicatorSlotHeight)
                                .graphicsLayer {
                                    alpha = indicatorProgress.coerceIn(0f, 1f)
                                    scaleX = 0.85f + (0.15f * indicatorProgress)
                                    scaleY = 0.85f + (0.15f * indicatorProgress)
                                },
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            if (indicatorProgress > 0.01f) {
                                ScrollIndicatorPill(scrollState = scrollState)
                            }
                        }
                        Spacer(Modifier.height(2.dp))

                        val mainPillModifier = Modifier
                            .graphicsLayer {
                                scaleX = pillWidthScale.value
                            }
//                        .animateContentSize(
//                            animationSpec = spring(
//                                stiffness = Spring.StiffnessMediumLow,
//                                dampingRatio = Spring.DampingRatioMediumBouncy
//                            )
//                        )
                            .widthIn(max = maxPillWidth)

                        if (useLgBottomNav) {
                            Surface(
                                shape           = pillShape,
                                color           = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.35f),
                                shadowElevation = 0.dp,
                                tonalElevation  = 0.dp,
                                modifier = mainPillModifier.drawBackdrop(
                                    backdrop = globalBackdrop,
                                    shape = { pillShape },
                                    effects = {
                                        val d = density
                                        colorControls(saturation = 1.4f)
                                        blur(blurIntensity * d)
                                        lens(
                                            refractionHeight = 23f * d,
                                            refractionAmount = 64f * d
                                        )
                                    },
                                    highlight = { Highlight.Default }
                                )
                            ) { pillContent() }
                        } else if (useBlurBottomNav && globalBackdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Surface(
                                shape           = pillShape,
                                color           = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                                shadowElevation = 0.dp,
                                tonalElevation  = 0.dp,
                                modifier        = mainPillModifier
                                    .animateContentSize(
                                        animationSpec = spring(
                                            stiffness = Spring.StiffnessMediumLow,
                                            dampingRatio = Spring.DampingRatioMediumBouncy
                                        )
                                    )
                                    .drawPlainBackdrop(
                                        backdrop = globalBackdrop,
                                        shape = { pillShape },
                                        effects = { blur(blurIntensity * density) }
                                    )
                            ) { pillContent() }
                        } else {
                            Surface(
                                shape           = pillShape,
                                color           = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shadowElevation = 8.dp,
                                tonalElevation  = 4.dp,
                                modifier        = mainPillModifier
                            ) { pillContent() }
                        }
                    }
                }
            }
        }
    } else {
        val localDensity = LocalDensity.current
        var barHeightPx by remember { mutableFloatStateOf(0f) }
        val fallbackOffsetPx = with(localDensity) { 160.dp.toPx() }
        val maxOffsetPx = if (barHeightPx > 0f) barHeightPx else fallbackOffsetPx

        val navBarOffsetY by animateFloatAsState(
            targetValue   = if (isOnTabScreen) 0f else maxOffsetPx,
            animationSpec = tween(
                durationMillis = if (isOnTabScreen) 420 else 700,
                easing         = if (isOnTabScreen) CubicBezierEasing(0.2f, 0f, 0f, 1f) else CubicBezierEasing(0.3f, 0f, 0.2f, 1f)
            ),
            label         = "navBarOffsetY"
        )
        val navBarAlpha by animateFloatAsState(
            targetValue   = if (isOnTabScreen) 1f else 0f,
            animationSpec = tween(
                durationMillis = if (isOnTabScreen) 350 else 650,
                easing         = if (isOnTabScreen) LinearEasing else CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
            ),
            label         = "navBarAlpha"
        )
        if (!isOnTabScreen && navBarAlpha <= 0.005f && navBarOffsetY >= maxOffsetPx * 0.95f) return

        val globalBackdrop = LocalLiquidGlassBackdrop.current
        val useLgBottomNav =
            liquidGlass && lgBottomNav && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && globalBackdrop != null
        val useBlurBottomNav =
            blurEffects && blurBottomNav && !useLgBottomNav && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && globalBackdrop != null
        val navBarShape =
            if (useLgBottomNav) RoundedCornerShape(
                topStart = 12.dp,
                topEnd = 12.dp,
                bottomStart = screenRoundness.dp,
                bottomEnd = screenRoundness.dp
            )
            else RoundedCornerShape(0.dp)

        val standardScrollState = rememberScrollState()
        val screenWidth = configuration.screenWidthDp.dp
        val standardEdgePadding = 14.dp
        val standardAvailableWidth = (screenWidth - 2 * standardEdgePadding).coerceAtLeast(0.dp)
        val minItemWidth = if (iconOnly) 64.dp else 72.dp
        val naturalItemWidth = standardAvailableWidth / orderedTabs.size.coerceAtLeast(1)
        val likelyCanStandardScroll = (orderedTabs.size * minItemWidth.value).dp > standardAvailableWidth
        var standardScrollMeasured by remember { mutableStateOf(false) }
        LaunchedEffect(standardScrollState.maxValue) {
            if (standardScrollState.maxValue > 0) {
                standardScrollMeasured = true
            }
        }
        val canStandardScroll = if (standardScrollMeasured) standardScrollState.maxValue > 0 else (likelyCanStandardScroll || standardScrollState.maxValue > 0)
        val itemWidth = if (canStandardScroll) minItemWidth else naturalItemWidth.coerceAtLeast(minItemWidth)

        val standardIndicatorProgress by animateFloatAsState(
            targetValue   = if (isOnTabScreen && canStandardScroll && scrollIndication) 1f else 0f,
            animationSpec = tween(durationMillis = 320, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)),
            label         = "standardIndicatorProgress"
        )

        val standardDensity = LocalDensity.current
        var standardRowCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
        val standardChildCoordinates = remember { mutableMapOf<String, LayoutCoordinates>() }
        val standardTabBounds = remember { mutableStateMapOf<String, Rect>() }
        var standardIsSliding by remember { mutableStateOf(false) }
        var standardSlideDragOffset by remember { mutableFloatStateOf(0f) }
        var standardDragStartViewportX by remember { mutableFloatStateOf(0f) }
        var standardHoveredTabKey by remember { mutableStateOf<String?>(null) }
        var pressedTabKey by remember { mutableStateOf<String?>(null) }

        fun updateStandardTabBounds(rowCoords: LayoutCoordinates?) {
            val rc = rowCoords ?: return
            if (!rc.isAttached) return
            standardChildCoordinates.forEach { (key, coords) ->
                if (coords.isAttached) {
                    val pos = rc.localPositionOf(coords, Offset.Zero)
                    standardTabBounds[key] = Rect(
                        pos.x,
                        pos.y,
                        pos.x + coords.size.width,
                        pos.y + coords.size.height
                    )
                }
            }
        }

        LaunchedEffect(standardScrollState.value, standardRowCoordinates) {
            updateStandardTabBounds(standardRowCoordinates)
        }

        var standardLastSelectedKey by remember { mutableStateOf<String?>(null) }
        val standardCurrentSelectedTab = orderedTabs.firstOrNull { it.selected }
        LaunchedEffect(standardCurrentSelectedTab?.key) {
            if (standardCurrentSelectedTab != null) {
                standardLastSelectedKey = standardCurrentSelectedTab.key
            }
        }
        val standardEffectiveSelectedTab = standardCurrentSelectedTab ?: orderedTabs.firstOrNull { it.key == standardLastSelectedKey }
        val standardSelectedTab = standardEffectiveSelectedTab
        val standardSelectedRect = standardSelectedTab?.let { standardTabBounds[it.key] }
        val standardBoundsReady = standardSelectedRect != null

        val standardHighlightPillProgress by animateFloatAsState(
            targetValue = if (isOnTabScreen) 1f else 0f,
            animationSpec = tween(
                durationMillis = if (isOnTabScreen) 400 else 450,
                easing = if (isOnTabScreen) CubicBezierEasing(0.2f, 0f, 0f, 1f) else CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
            ),
            label = "standardHighlightPillProgress"
        )

        val standardSortedTabs = remember(orderedTabs, standardTabBounds.toMap(), standardScrollState.value) {
            orderedTabs.mapNotNull { tab ->
                standardTabBounds[tab.key]?.let { rect ->
                    val contentRect = Rect(
                        rect.left + standardScrollState.value,
                        rect.top,
                        rect.right + standardScrollState.value,
                        rect.bottom
                    )
                    Pair(tab, contentRect)
                }
            }.sortedBy { it.second.left }
        }

        val standardViewportFingerX = standardDragStartViewportX + standardSlideDragOffset
        val standardContentCenterX = standardViewportFingerX + standardScrollState.value
        val standardTargetWidth = standardSelectedRect?.width ?: 0f
        val standardTargetTop = standardSelectedRect?.top ?: 0f
        val standardTargetHeight = standardSelectedRect?.height ?: 0f

        var standardCalcWidth = standardTargetWidth
        var standardCalcHeight = standardTargetHeight
        var standardCalcTop = standardTargetTop
        var standardClosestKey = standardSelectedTab?.key

        if (standardSortedTabs.isNotEmpty()) {
            val first = standardSortedTabs.first()
            val last = standardSortedTabs.last()

            if (standardContentCenterX <= first.second.center.x) {
                standardCalcWidth = first.second.width
                standardCalcHeight = first.second.height
                standardCalcTop = first.second.top
                standardClosestKey = first.first.key
            } else if (standardContentCenterX >= last.second.center.x) {
                standardCalcWidth = last.second.width
                standardCalcHeight = last.second.height
                standardCalcTop = last.second.top
                standardClosestKey = last.first.key
            } else {
                for (i in 0 until standardSortedTabs.size - 1) {
                    val leftItem = standardSortedTabs[i]
                    val rightItem = standardSortedTabs[i + 1]
                    val cLeft = leftItem.second.center.x
                    val cRight = rightItem.second.center.x
                    if (standardContentCenterX in cLeft..cRight) {
                        val span = cRight - cLeft
                        val fraction = if (span > 0f) ((standardContentCenterX - cLeft) / span).coerceIn(0f, 1f) else 0f
                        standardCalcWidth = leftItem.second.width + fraction * (rightItem.second.width - leftItem.second.width)
                        standardCalcHeight = leftItem.second.height + fraction * (rightItem.second.height - leftItem.second.height)
                        standardCalcTop = leftItem.second.top + fraction * (rightItem.second.top - leftItem.second.top)
                        standardClosestKey = if (fraction < 0.5f) leftItem.first.key else rightItem.first.key
                        break
                    }
                }
            }
        }

        LaunchedEffect(standardClosestKey, standardIsSliding) {
            if (standardIsSliding && standardClosestKey != null && standardClosestKey != standardHoveredTabKey) {
                standardHoveredTabKey = standardClosestKey
                doHaptic()
            }
        }

        val standardLiveFingerViewportX by rememberUpdatedState(standardDragStartViewportX + standardSlideDragOffset)
        val standardLiveCalcWidth by rememberUpdatedState(standardCalcWidth)

        LaunchedEffect(standardIsSliding) {
            if (!standardIsSliding) return@LaunchedEffect
            val edgeThresholdPx = with(standardDensity) { 64.dp.toPx() }
            val edgeMarginPx = with(standardDensity) { 24.dp.toPx() }
            val baseScrollSpeed = with(standardDensity) { 5.dp.toPx() }
            val maxScrollSpeed = with(standardDensity) { 7.5.dp.toPx() }

            while (isActive && standardIsSliding) {
                val rowWidth = standardRowCoordinates?.size?.width?.toFloat() ?: 0f
                if (rowWidth > 0f && standardScrollState.maxValue > 0) {
                    val fingerX = standardLiveFingerViewportX
                    val pillW = standardLiveCalcWidth
                    val pillLeft = fingerX - (pillW / 2f)
                    val pillRight = fingerX + (pillW / 2f)

                    val scrollDelta: Float = when {
                        (fingerX > rowWidth - edgeThresholdPx || pillRight > rowWidth - edgeMarginPx) -> {
                            val overDist = (fingerX - (rowWidth - edgeThresholdPx)).coerceAtLeast(0f)
                            val factor = (overDist / edgeThresholdPx).coerceIn(0f, 1f)
                            val speed = baseScrollSpeed + factor * (maxScrollSpeed - baseScrollSpeed)
                            val canScrollAmount = (standardScrollState.maxValue - standardScrollState.value).toFloat()
                            if (canScrollAmount > 0f) speed.coerceAtMost(canScrollAmount) else 0f
                        }
                        (fingerX < edgeThresholdPx || pillLeft < edgeMarginPx) -> {
                            val overDist = (edgeThresholdPx - fingerX).coerceAtLeast(0f)
                            val factor = (overDist / edgeThresholdPx).coerceIn(0f, 1f)
                            val speed = baseScrollSpeed + factor * (maxScrollSpeed - baseScrollSpeed)
                            val canScrollAmount = standardScrollState.value.toFloat()
                            if (canScrollAmount > 0f) -speed.coerceAtMost(canScrollAmount) else 0f
                        }
                        else -> 0f
                    }

                    if (scrollDelta != 0f) {
                        standardScrollState.scrollBy(scrollDelta)
                        updateStandardTabBounds(standardRowCoordinates)
                    }
                }
                delay(16.milliseconds)
            }
        }

        val standardAnimPillWidth by animateFloatAsState(
            targetValue = if (standardIsSliding) standardCalcWidth else standardTargetWidth,
            animationSpec = spring(
                stiffness = Spring.StiffnessMediumLow,
                dampingRatio = Spring.DampingRatioLowBouncy
            ),
            label = "standardSlidingPillWidth"
        )

        val standardAnimPillLeft by animateFloatAsState(
            targetValue = if (standardIsSliding) (standardViewportFingerX - (standardCalcWidth / 2f)) else (standardSelectedRect?.left ?: 0f),
            animationSpec = if (standardIsSliding) {
                spring(stiffness = Spring.StiffnessHigh)
            } else {
                snap() //spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioLowBouncy)
            },
            label = "standardSlidingPillLeft"
        )

        val selectedPressed = pressedTabKey == standardSelectedTab?.key
        val pressScaleBoost by animateFloatAsState(
            targetValue   = if (selectedPressed) 0.08f * standardHighlightPillProgress else 0f,
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            label         = "pressScaleBoost"
        )

        val standardActiveNavBg = MaterialTheme.colorScheme.primaryContainer

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.dp)
                .wrapContentHeight(align = Alignment.Bottom, unbounded = true)
                .offset { IntOffset(0, (pillOffsetY).toInt()) }
                .graphicsLayer { alpha = navBarAlpha },
            contentAlignment = Alignment.BottomCenter
        ) {
            val navBarModifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .onSizeChanged { size ->
                    if (size.height > 0) {
                        barHeightPx = size.height.toFloat()
                    }
                }

            val navBarContent: @Composable () -> Unit = {
                Column(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!useLgBottomNav) {
                        HorizontalDivider(thickness = 0.4.dp, color = MaterialTheme.colorScheme.surface)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(bottomBarHeight)
                            .onGloballyPositioned { rowCoords ->
                                standardRowCoordinates = rowCoords
                                updateStandardTabBounds(rowCoords)
                            }
                            .drawBehind {
                                if (slideToOpen && standardBoundsReady && standardSelectedRect != null && standardAnimPillWidth > 0f && standardHighlightPillProgress > 0.005f) {
                                    val cornerRadiusPx = standardCalcHeight / 2f
                                    val scaleF =
                                        0.85f + 0.15f * standardHighlightPillProgress + pressScaleBoost
                                    val scaledW = standardAnimPillWidth * scaleF
                                    val currentH =
                                        if (standardIsSliding) standardCalcHeight else standardTargetHeight
                                    val scaledH = currentH * scaleF
                                    val currentTop =
                                        if (standardIsSliding) standardCalcTop else standardTargetTop
                                    val leftOffset =
                                        standardAnimPillLeft + (standardAnimPillWidth - scaledW) / 2f
                                    val topOffset = currentTop + (currentH - scaledH) / 2f
                                    drawRoundRect(
                                        color = standardActiveNavBg.copy(alpha = standardActiveNavBg.alpha * standardHighlightPillProgress),
                                        topLeft = Offset(leftOffset, topOffset),
                                        size = Size(scaledW, scaledH),
                                        cornerRadius = CornerRadius(
                                            cornerRadiusPx * scaleF,
                                            cornerRadiusPx * scaleF
                                        )
                                    )
                                }
                            }
//                            .padding(horizontal = standardEdgePadding - 2.dp)
                            .horizontalScroll(standardScrollState, enabled = !standardIsSliding),
                        horizontalArrangement = if (canStandardScroll) Arrangement.spacedBy(4.dp) else Arrangement.Center,
                        verticalAlignment     = Alignment.CenterVertically
                    ) {
                        Spacer(Modifier.width(standardEdgePadding - 2.dp))
                        orderedTabs.forEach { tab ->
                            key(tab.key) {
                                val bringIntoViewRequester = remember { BringIntoViewRequester() }
                                LaunchedEffect(tab.selected) {
                                    if (tab.selected && !standardIsSliding) {
                                        try {
                                            bringIntoViewRequester.bringIntoView()
                                        } catch (_: Throwable) {
                                        }
                                    }
                                }
                                AnimatedNavBarItem(
                                    selected       = tab.selected,
                                    selectedIcon   = tab.selectedIcon,
                                    unselectedIcon = tab.unselectedIcon,
                                    label          = tab.label,
                                    iconOnly       = iconOnly,
                                    labelStyle     = labelStyle,
                                    modifier       = Modifier
                                        .bringIntoViewRequester(bringIntoViewRequester)
                                        .width(itemWidth),
                                    isHovered      = standardIsSliding && (standardHoveredTabKey == tab.key),
                                    isSliding      = standardIsSliding,
                                    slideToOpen    = slideToOpen,
                                    boundsReady    = standardBoundsReady,
                                    onSlideDragStart = {
                                        standardIsSliding = true
                                        standardSlideDragOffset = 0f
                                        standardDragStartViewportX = standardSelectedRect?.center?.x ?: 0f
                                        standardHoveredTabKey = tab.key
                                    },
                                    onSlideDrag    = { delta ->
                                        standardSlideDragOffset += delta
                                    },
                                    onSlideDragEnd = {
                                        if (standardIsSliding) {
                                            val targetKey = standardHoveredTabKey ?: standardClosestKey
                                            val targetTab = orderedTabs.firstOrNull { it.key == targetKey }
                                            if (targetTab != null && !targetTab.selected) {
                                                targetTab.onClick()
                                            }
                                        }
                                        standardIsSliding = false
                                        standardSlideDragOffset = 0f
                                        standardHoveredTabKey = null
                                    },
                                    onSlideDragCancel = {
                                        standardIsSliding = false
                                        standardSlideDragOffset = 0f
                                        standardHoveredTabKey = null
                                    },
                                    onIndicatorPositioned = { coords ->
                                        standardChildCoordinates[tab.key] = coords
                                        standardRowCoordinates?.let { parentCoords ->
                                            if (coords.isAttached && parentCoords.isAttached) {
                                                val pos = parentCoords.localPositionOf(coords, Offset.Zero)
                                                standardTabBounds[tab.key] = Rect(
                                                    pos.x,
                                                    pos.y,
                                                    pos.x + coords.size.width,
                                                    pos.y + coords.size.height
                                                )
                                            }
                                        }
                                    },
                                    onPressedChange = { pressed ->
                                        pressedTabKey = if (pressed) tab.key else null
                                    },
                                    onClick        = tab.onClick
                                )
                            }
                        }
                        Spacer(Modifier.width(standardEdgePadding - 2.dp))
                    }
                }
            }

            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp * standardIndicatorProgress)
                        .graphicsLayer {
                            alpha = standardIndicatorProgress.coerceIn(0f, 1f)
                        },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    if (standardIndicatorProgress > 0.01f) {
                        ScrollIndicatorPill(scrollState = standardScrollState)
                    }
                }
                Spacer(Modifier.height(2.dp))
                if (useLgBottomNav) {
                    Surface(
                        shape           = navBarShape,
                        color           = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.35f),
                        shadowElevation = 0.dp,
                        tonalElevation  = 0.dp,
                        modifier        = navBarModifier
                            .drawBackdrop(
                                backdrop = globalBackdrop,
                                shape = { navBarShape },
                                effects = {
                                    val d = density
                                    colorControls(saturation = 1.4f)
                                    blur(blurIntensity * d)
                                    lens(
                                        refractionHeight = 23f * d,
                                        refractionAmount = 64f * d
                                    )
                                },
                                highlight = { Highlight.Default }
                            )
                    ) { navBarContent() }
                } else if (useBlurBottomNav) {
                    Surface(
                        shape           = navBarShape,
                        color           = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                        shadowElevation = 0.dp,
                        tonalElevation  = 0.dp,
                        modifier        = navBarModifier
                            .drawPlainBackdrop(
                                backdrop = globalBackdrop,
                                shape    = { navBarShape },
                                effects  = { blur(blurIntensity * density) }
                            )
                    ) { navBarContent() }
                } else {
                    Surface(
                        shape           = navBarShape,
                        color           = bottomBarColor,
                        shadowElevation = 0.dp,
                        tonalElevation  = 0.dp,
                        modifier        = navBarModifier
                    ) { navBarContent() }
                }
            }
        }
    }
}

// Animated standard nav bar item
@Composable
private fun AnimatedNavBarItem(
    selected: Boolean,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    label: String,
    iconOnly: Boolean,
    labelStyle: TextStyle,
    modifier: Modifier = Modifier,
    isHovered: Boolean = false,
    isSliding: Boolean = false,
    slideToOpen: Boolean = false,
    boundsReady: Boolean = false,
    onSlideDragStart: () -> Unit = {},
    onSlideDrag: (Float) -> Unit = {},
    onSlideDragEnd: () -> Unit = {},
    onSlideDragCancel: () -> Unit = {},
    onIndicatorPositioned: (LayoutCoordinates) -> Unit = {},
    onPressedChange: (Boolean) -> Unit = {},
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    LaunchedEffect(isPressed) { onPressedChange(isPressed) }

    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnSlideDragStart by rememberUpdatedState(onSlideDragStart)
    val currentOnSlideDrag by rememberUpdatedState(onSlideDrag)
    val currentOnSlideDragEnd by rememberUpdatedState(onSlideDragEnd)
    val currentOnSlideDragCancel by rememberUpdatedState(onSlideDragCancel)
    val coroutineScope = rememberCoroutineScope()

    val iconSize by animateDpAsState(
        targetValue   = if (/*selected ||*/ (/*isSliding &&*/ isHovered)) 26.dp else 24.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label         = "${label}Size"
    )
    val scale by animateFloatAsState(
        targetValue   = when {
            isPressed -> 1.04f
//            selected  -> 1.04f
            else      -> 1f
        },
        animationSpec = if (isPressed) tween(durationMillis = 80, easing = FastOutSlowInEasing)
        else if (selected) spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioMediumBouncy)
        else tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label         = "${label}Scale"
    )

    val activeNavBg = MaterialTheme.colorScheme.primaryContainer
    val activeNavFg = MaterialTheme.colorScheme.onPrimaryContainer

    val hasCustomHighlight = slideToOpen && boundsReady
    val isCoveredByPill = if (slideToOpen) {
        if (isSliding) isHovered else selected
    } else {
        selected
    }

    val indicatorAlpha by animateFloatAsState(
        targetValue   = if (hasCustomHighlight) 0f else if (selected) 1f else 0f,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label         = "${label}IndicatorAlpha"
    )

    val iconTint by animateColorAsState(
        targetValue   = if (isCoveredByPill) activeNavFg else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label         = "${label}IconTint"
    )

    val indicatorShape = RoundedCornerShape(50)

    val gestureModifier = if (slideToOpen && selected) {
        Modifier.pointerInput(Unit) {
            val touchSlop = viewConfiguration.touchSlop
            val longPressTimeout = viewConfiguration.longPressTimeoutMillis

            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var isDragging = false
                var pressInteraction: PressInteraction.Press? = null

                val pressJob = coroutineScope.launch {
                    val press = PressInteraction.Press(down.position)
                    pressInteraction = press
                    interactionSource.emit(press)
                }

                val longPressJob = coroutineScope.launch {
                    delay(longPressTimeout.milliseconds)
                    if (!isDragging) {
                        pressJob.cancel()
                    }
                }

                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break

                        if (change.changedToUp()) {
                            longPressJob.cancel()
                            if (isDragging) {
                                change.consume()
                                currentOnSlideDragEnd()
                            } else {
                                change.consume()
                                currentOnClick()
                            }
                            break
                        }

                        if (!change.pressed) {
                            longPressJob.cancel()
                            if (isDragging) currentOnSlideDragCancel()
                            break
                        }

                        val totalDeltaX = change.position.x - down.position.x
                        val totalDeltaY = change.position.y - down.position.y

                        if (!isDragging) {
                            if (kotlin.math.abs(totalDeltaX) > touchSlop && kotlin.math.abs(totalDeltaX) > kotlin.math.abs(totalDeltaY)) {
                                isDragging = true
                                longPressJob.cancel()
                                coroutineScope.launch {
                                    pressInteraction?.let {
                                        interactionSource.emit(PressInteraction.Cancel(it))
                                    }
                                }
                                change.consume()
                                currentOnSlideDragStart()
                                currentOnSlideDrag(totalDeltaX)
                            } else if (kotlin.math.abs(totalDeltaY) > touchSlop) {
                                longPressJob.cancel()
                            }
                        } else {
                            val delta = change.positionChange().x
                            change.consume()
                            currentOnSlideDrag(delta)
                        }
                    }
                } finally {
                    longPressJob.cancel()
                    coroutineScope.launch {
                        pressInteraction?.let {
                            interactionSource.emit(PressInteraction.Release(it))
                        }
                    }
                }
            }
        }
    } else {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .then(gestureModifier)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .onGloballyPositioned { onIndicatorPositioned(it) }
                .clip(indicatorShape)
                .background(activeNavBg.copy(alpha = indicatorAlpha))
                .padding(horizontal = 16.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Crossfade(
                targetState   = selected,
                animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
                label         = "${label}IconCrossfade"
            ) { sel ->
                Icon(
                    imageVector        = if (sel) selectedIcon else unselectedIcon,
                    contentDescription = label,
                    modifier           = Modifier
                        .size(iconSize)
                        .scale(scale),
                    tint               = iconTint
                )
            }
        }
        if (!iconOnly) {
            Spacer(Modifier.height(3.dp))
            Text(
                text     = label,
                style    = labelStyle,
                color    = if (isHovered /*selected || (isSliding && isHovered)*/) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                softWrap = false,
//                modifier           = Modifier.scale(scale),
            )
        }
    }
}

// Pill nav item
@Composable
private fun PillNavItem(
    selected: Boolean,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    label: String,
    shape: Shape,
    iconOnly: Boolean,
    modifier: Modifier = Modifier,
    isHovered: Boolean = false,
    isSliding: Boolean = false,
    slideToOpen: Boolean = false,
    boundsReady: Boolean = false,
    onSlideDragStart: () -> Unit = {},
    onSlideDrag: (Float) -> Unit = {},
    onSlideDragEnd: () -> Unit = {},
    onSlideDragCancel: () -> Unit = {},
    onPressedChange: (Boolean) -> Unit = {},
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    LaunchedEffect(isPressed) { onPressedChange(isPressed) }

    val activeNavBg = MaterialTheme.colorScheme.primaryContainer
    val activeNavFg = MaterialTheme.colorScheme.onPrimaryContainer

    val hasCustomHighlight = slideToOpen && boundsReady
    val isCoveredByPill = if (slideToOpen) {
        if (isSliding) isHovered else selected
    } else {
        selected
    }

    val bgAlpha by animateFloatAsState(
        targetValue   = if (hasCustomHighlight) 0f else if (selected) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label         = "${label}BgAlpha"
    )
    val iconTint by animateColorAsState(
        targetValue   = if (isCoveredByPill) activeNavFg
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label         = "${label}IconTint"
    )
    // Tap-press squish -> spring back bounce
    val scale by animateFloatAsState(
        targetValue   = when {
//            isPressed -> 0.94f
            isHovered || isPressed -> 1.08f
            selected  -> 1.04f
            else      -> 1f
        },
        animationSpec = if (isPressed)
            tween(durationMillis = 80, easing = FastOutSlowInEasing)
        else if (selected || isHovered)
            spring(stiffness = Spring.StiffnessLow, dampingRatio = Spring.DampingRatioMediumBouncy)
        else
            tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label         = "${label}Scale"
    )

    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnSlideDragStart by rememberUpdatedState(onSlideDragStart)
    val currentOnSlideDrag by rememberUpdatedState(onSlideDrag)
    val currentOnSlideDragEnd by rememberUpdatedState(onSlideDragEnd)
    val currentOnSlideDragCancel by rememberUpdatedState(onSlideDragCancel)
    val coroutineScope = rememberCoroutineScope()

    val gestureModifier = if (slideToOpen && selected) {
        Modifier.pointerInput(Unit) {
            val touchSlop = viewConfiguration.touchSlop
            val longPressTimeout = viewConfiguration.longPressTimeoutMillis

            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var isDragging = false
                var pressInteraction: PressInteraction.Press? = null

                val pressJob = coroutineScope.launch {
                    val press = PressInteraction.Press(down.position)
                    pressInteraction = press
                    interactionSource.emit(press)
                }

                val longPressJob = coroutineScope.launch {
                    delay(longPressTimeout.milliseconds)
                    if (!isDragging) {
                        pressJob.cancel()
                    }
                }

                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break

                        if (change.changedToUp()) {
                            longPressJob.cancel()
                            if (isDragging) {
                                change.consume()
                                currentOnSlideDragEnd()
                            } else {
                                change.consume()
                                currentOnClick()
                            }
                            break
                        }

                        if (!change.pressed) {
                            longPressJob.cancel()
                            if (isDragging) currentOnSlideDragCancel()
                            break
                        }

                        val totalDeltaX = change.position.x - down.position.x
                        val totalDeltaY = change.position.y - down.position.y

                        if (!isDragging) {
                            if (kotlin.math.abs(totalDeltaX) > touchSlop && kotlin.math.abs(totalDeltaX) > kotlin.math.abs(totalDeltaY)) {
                                isDragging = true
                                longPressJob.cancel()
                                coroutineScope.launch {
                                    pressInteraction?.let {
                                        interactionSource.emit(PressInteraction.Cancel(it))
                                    }
                                }
                                change.consume()
                                currentOnSlideDragStart()
                                currentOnSlideDrag(totalDeltaX)
                            } else if (kotlin.math.abs(totalDeltaY) > touchSlop) {
                                longPressJob.cancel()
                            }
                        } else {
                            val delta = change.positionChange().x
                            change.consume()
                            currentOnSlideDrag(delta)
                        }
                    }
                } finally {
                    longPressJob.cancel()
                    coroutineScope.launch {
                        pressInteraction?.let {
                            interactionSource.emit(PressInteraction.Release(it))
                        }
                    }
                }
            }
        }
    } else {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
    }

    Box(
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .background(activeNavBg.copy(alpha = bgAlpha))
            .then(gestureModifier)
            .padding(horizontal = if (iconOnly) 16.dp else 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        if (iconOnly) {
            Crossfade(
                targetState   = selected,
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                label         = "${label}IconCrossfade"
            ) { sel ->
                Icon(
                    imageVector        = if (sel) selectedIcon else unselectedIcon,
                    contentDescription = label,
                    modifier           = Modifier.size(24.dp),
                    tint               = iconTint
                )
            }
        } else {
            Row(
                modifier = Modifier.animateContentSize(
                    animationSpec = spring(
                        stiffness    = Spring.StiffnessMediumLow,
                        dampingRatio = Spring.DampingRatioMediumBouncy
                    )
                ),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Crossfade(
                    targetState   = selected,
                    animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                    label         = "${label}IconCrossfade"
                ) { sel ->
                    Icon(
                        imageVector        = if (sel) selectedIcon else unselectedIcon,
                        contentDescription = label,
                        modifier           = Modifier.size(24.dp),
                        tint               = iconTint
                    )
                }
                AnimatedVisibility(
                    visible = selected,
                    enter = expandHorizontally(
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioMediumBouncy),
                        expandFrom = Alignment.Start
                    ) + fadeIn(tween(durationMillis = 350)),
                    exit = shrinkHorizontally(
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
                        shrinkTowards = Alignment.Start
                    ) + fadeOut(tween(durationMillis = 250))
                ) {
                    Text(
                        text  = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isCoveredByPill) activeNavFg else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

// Floating pill with horizontal line indicator
@Composable
private fun ScrollIndicatorPill(
    scrollState: ScrollState
) {
    val coroutineScope = rememberCoroutineScope()
    val isDark = androidx.core.graphics.ColorUtils.calculateLuminance(MaterialTheme.colorScheme.surface.toArgb()) < 0.5
    val primaryColor = MaterialTheme.colorScheme.primary

    val indicatorColor = remember(primaryColor, isDark) {
        val argb = primaryColor.toArgb()
        val hsl = FloatArray(3)
        androidx.core.graphics.ColorUtils.colorToHSL(argb, hsl)
        if (isDark) {
            hsl[2] = hsl[2].coerceAtLeast(0.72f)
        } else {
            hsl[2] = hsl[2].coerceAtMost(0.38f)
        }
        Color(androidx.core.graphics.ColorUtils.HSLToColor(hsl))
    }

    val trackColor = if (isDark) {
        Color.White.copy(alpha = 0.18f)
    } else {
        Color.Black.copy(alpha = 0.12f)
    }

    val indicatorPillShape = RoundedCornerShape(percent = 50)
    val trackWidth = 44.dp
    val trackHeight = 3.5.dp

    val viewport = scrollState.viewportSize.toFloat()
    val total = (scrollState.maxValue + scrollState.viewportSize).toFloat()
    val visibleRatio = if (total > 0f) (viewport / total).coerceIn(0.2f, 0.8f) else 0.5f
    val thumbWidth = trackWidth * visibleRatio
    val maxTravel = trackWidth - thumbWidth
    val scrollFraction = if (scrollState.maxValue > 0) {
        (scrollState.value.toFloat() / scrollState.maxValue.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val thumbOffset = maxTravel * scrollFraction
    val animatedOffset by animateDpAsState(
        targetValue   = thumbOffset,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label         = "indicatorThumbOffset"
    )

    Box(
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .width(trackWidth)
                .height(trackHeight)
                .clip(indicatorPillShape)
                .background(trackColor)
                .pointerInput(scrollState.maxValue) {
                    detectTapGestures { tapOffset ->
                        if (scrollState.maxValue > 0) {
                            val targetFraction =
                                (tapOffset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            coroutineScope.launch {
                                scrollState.animateScrollTo((targetFraction * scrollState.maxValue).roundToInt())
                            }
                        }
                    }
                }
        ) {
            Box(
                modifier = Modifier
                    .offset(x = animatedOffset)
                    .width(thumbWidth)
                    .fillMaxHeight()
                    .clip(indicatorPillShape)
                    .background(indicatorColor)
            )
        }
    }
}
