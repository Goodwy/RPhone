package dev.goodwy.callrecorder.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.core.net.toUri
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.goodwy.callrecorder.R
import dev.goodwy.callrecorder.data.AppPreferences
import dev.goodwy.callrecorder.integrations.shizuku.ShizukuConnectionManager
import dev.goodwy.callrecorder.system.openShizukuManager
import dev.goodwy.callrecorder.ui.common.DualRecordingAvatar
import dev.goodwy.callrecorder.ui.theme.recorderScaledRadius
import dev.goodwy.callrecorder.ui.theme.recorderScaledShape
import dev.goodwy.callrecorder.ui.theme.rememberRecorderAppRoundness
import dev.goodwy.callrecorder.ui.viewmodels.*
import dev.goodwy.core.controller.util.PreferenceManagerProvider
import dev.goodwy.callrecorder.ui.theme.MyColors.cardColor
import dev.goodwy.core.controller.util.PreferenceManager
import dev.goodwy.core.controller.util.doHapticIfNeed
import dev.goodwy.core.controller.util.forceLtr
import dev.goodwy.core.controller.util.formatDate
import dev.goodwy.core.controller.util.formatDateHeader
import dev.goodwy.core.controller.util.formatPhoneNumber
import dev.goodwy.core.controller.util.resolveFormatRegion
import dev.goodwy.core.modal.data.RecordingItem
import dev.goodwy.core.modal.data.SwipeActionType
import dev.goodwy.core.view.components.PlaceholderView
import dev.goodwy.core.view.components.RillAvatar
import dev.goodwy.core.view.components.RillIconButton
import dev.goodwy.core.view.components.RillSectionHeader
import dev.goodwy.core.view.components.RillTextButton
import dev.goodwy.core.view.components.ScrollToTopButton
import dev.goodwy.core.view.components.SwipeableContainer
import dev.goodwy.core.view.components.WavySlider
import dev.goodwy.callrecorder.system.permissions.PermissionChecks
import dev.goodwy.core.controller.RecordingsHolder
import kotlinx.coroutines.launch
import java.util.*

@Composable
fun HomeScreen(
    appVersion: String,
    onSettingsClick: () -> Unit,
    onRecordingClick: (RecordingItem, String) -> Unit = { _, _ -> },
    onSelectionModeChanged: (Boolean) -> Unit = {},
    onRillDialerSettingsClick: () -> Unit = {},
    rillDialerSettingsButton: (@Composable () -> Unit)? = null,
    onBackClick: (() -> Unit)? = null,
    onOpenContactInfo: ((RecordingItem) -> Unit)? = null,
    openedFromSettings: Boolean = false,
    modifier: Modifier = Modifier
) {
    val vm: HomeViewModel = viewModel()
    val playbackVm: PlaybackViewModel = viewModel()
    val recordings     by vm.recordings.collectAsState()
    val isLoading      by vm.isLoading.collectAsState()
    val query          by vm.searchQuery.collectAsState()
    val filterTab      by vm.filterTab.collectAsState()
    val sortConfig     by vm.sortConfig.collectAsState()
    val selectedUris   by vm.selectedUris.collectAsState()
    val isSelectionMode = selectedUris.isNotEmpty()
    val context = LocalContext.current

    val homeListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val showButton by remember {
        derivedStateOf {
            homeListState.firstVisibleItemIndex > 2
        }
    }

    val region = remember { resolveFormatRegion(context) }
    val rphonePrefs = remember(context) { PreferenceManagerProvider.get(context) }
    val includeDayOfWeek by remember { mutableStateOf(rphonePrefs.getBoolean(PreferenceManager.KEY_INCLUDE_DAY_OF_WEEK, true)) }
    val pillNav = remember { rphonePrefs.getBoolean(PreferenceManager.KEY_PILL_NAV, false) }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var checkTrigger by remember { mutableIntStateOf(0) }

    // Let the host (Rill Phone Recordings tab) know when the recording-selection pill is
    // showing, so it can smoothly animate its own bottom navigation pill out of the way instead
    // of the two pills overlapping.
    LaunchedEffect(isSelectionMode) { onSelectionModeChanged(isSelectionMode) }
    DisposableEffect(Unit) { onDispose { onSelectionModeChanged(false) } }

    LaunchedEffect(Unit) {
        RecordingsHolder.scrollToTop.collect {
            homeListState.animateScrollToItem(0)
        }
    }

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    BackHandler(enabled = isSelectionMode) { vm.clearSelection() }
    BackHandler(enabled = !isSelectionMode && query.isNotBlank()) {
        vm.searchQuery.value = ""
        keyboardController?.hide()
        focusManager.clearFocus()
    }

    val recordingEnabledState = remember(checkTrigger) {
        AppPreferences(context).isCallRecordingEnabled()
    }
    val isShizukuInstalled = remember(checkTrigger) {
        PermissionChecks.isShizukuInstalled(context)
    }
    val isShizukuRunning = remember(checkTrigger) {
        PermissionChecks.isShizukuRunning()
    }
    val hasShizukuPermission = remember(checkTrigger) {
        PermissionChecks.hasShizukuPermission(context)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                checkTrigger++
                vm.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showBulkDeleteConfirm by remember { mutableStateOf(false) }

    var expandedRecordingUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(expandedRecordingUri) {
        if (expandedRecordingUri != null) {
            playbackVm.load(expandedRecordingUri!!)
        } else {
            playbackVm.resetOnLeave()
        }
    }

    LaunchedEffect(isSelectionMode) {
        if (isSelectionMode && expandedRecordingUri != null) {
            expandedRecordingUri = null
        }
    }

    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface
    ) { _ ->
        val grouped: Map<String, List<RecordingItem>> = remember(recordings) {
            recordings.groupBy { it.date?.time?.let {context.formatDateHeader(it, includeDayOfWeek) } ?: "\u2014" }
        }

        val showBanner = !recordingEnabledState || !isShizukuInstalled || !isShizukuRunning || !hasShizukuPermission
        Column(modifier = Modifier.fillMaxSize()) {
            if (showBanner) {
                val title = when {
                    !recordingEnabledState -> stringResource(dev.goodwy.core.R.string.call_recording_disabled_banner_title)
                    !isShizukuInstalled    -> stringResource(dev.goodwy.core.R.string.recording_banner_shizuku_not_installed_title)
                    !isShizukuRunning      -> stringResource(dev.goodwy.core.R.string.recording_banner_shizuku_not_running_title)
                    else -> stringResource(dev.goodwy.core.R.string.recording_banner_shizuku_no_permission_title)
                }
                val subtitle = when {
                    !recordingEnabledState -> stringResource(dev.goodwy.core.R.string.call_recording_disabled_banner_subtitle)
                    !isShizukuInstalled    -> stringResource(dev.goodwy.core.R.string.recording_banner_shizuku_not_installed_subtitle)
                    !isShizukuRunning      -> stringResource(dev.goodwy.core.R.string.recording_banner_shizuku_not_running_subtitle)
                    else  -> stringResource(dev.goodwy.core.R.string.recording_banner_shizuku_no_permission_subtitle)
                }
                CallRecordingDisabledBanner(
                    title = title,
                    subtitle = subtitle,
                    onClick = {
                        when {
                            !recordingEnabledState -> onSettingsClick()
                            !isShizukuInstalled -> {
                                context.openShizukuManager()
                            }
                            !isShizukuRunning -> {
                                try {
                                    val launchIntent = context.packageManager.getLaunchIntentForPackage(
                                        PermissionChecks.SHIZUKU_PACKAGE
                                    )?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                                    if (launchIntent != null) context.startActivity(launchIntent)
                                } catch (_: Exception) {}
                            }
                            else -> {
                                try {
                                    ShizukuConnectionManager.requestPermission()
                                } catch (_: Exception) {}
                            }
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            FilterPillRow(
                filterTab = filterTab,
                sortConfig = sortConfig,
                onFilterChange = { vm.filterTab.value = it },
                onSortChange   = { vm.sortConfig.value = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )

            when {
                isLoading && recordings.isEmpty() -> {
                    Box(modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                recordings.isEmpty() -> {
                    val isFavourites = filterTab == FilterTab.FAVOURITES
                    val hasQuery = query.isNotBlank()
                    val icon = when {
                        hasQuery -> Icons.Outlined.SearchOff
                        isFavourites -> Icons.Outlined.FavoriteBorder
                        else -> Icons.Outlined.MicNone
                    }
                    val title = when {
                        hasQuery -> stringResource(dev.goodwy.core.R.string.no_results)
                        isFavourites -> stringResource(dev.goodwy.core.R.string.no_favorites_yet)
                        else -> stringResource(dev.goodwy.core.R.string.no_recordings_yet)
                    }
                    val description  = when {
                        hasQuery     -> null
                        isFavourites -> stringResource(dev.goodwy.core.R.string.no_favorites_recordings_yet_description)
                        else         -> stringResource(dev.goodwy.core.R.string.no_recordings_yet_description)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .padding(bottom = 28.dp),
                        contentAlignment = Alignment.Center) {
                        PlaceholderView(
                            icon = icon,
                            title = title,
                            description = description
                        )
                    }
                }
                else -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        dev.goodwy.callrecorder.ui.common.ScrollHapticsEffect(listState = homeListState)
                        LazyColumn(
                            state = homeListState,
                            modifier = Modifier
                                .fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 120.dp)
                        ) {
                            grouped.forEach { (dateLabel, items) ->
                                stickyHeader(key = "header_$dateLabel") {
                                    RillSectionHeader(
                                        title = dateLabel,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surface)
                                            .padding(horizontal = 36.dp, vertical = 8.dp)
                                            .animateItem(
                                                fadeInSpec = tween(340),
                                                placementSpec = spring(stiffness = Spring.StiffnessLow),
                                                fadeOutSpec = tween(220)
                                            )
                                    )
                                }
                                item(key = "group_$dateLabel") {
                                    RecordingGroupCard(
                                        items = items,
                                        searchQuery = query,
                                        isSelectionMode = isSelectionMode,
                                        selectedUris = selectedUris,
                                        expandedUri = expandedRecordingUri,
                                        onExpandChange = { expandedRecordingUri = it },
                                        onFavouriteToggle = { vm.toggleFavourite(it) },
                                        onRecordingClick  = { recording -> onRecordingClick(recording, query) },
                                        onToggleSelect    = { vm.toggleSelection(it.uri) },
                                        onOpenContactInfo = onOpenContactInfo,
                                        modifier = Modifier.animateItem(fadeInSpec = tween(380, easing = FastOutSlowInEasing), placementSpec = spring(stiffness = Spring.StiffnessLow), fadeOutSpec = tween(240)),
                                        region = region,
                                        rphonePrefs = rphonePrefs
                                    )
                                }
                            }
                        }

                        // Floating selection bar
                        // Use graphicsLayer instead of AnimatedVisibility so the Surface shadow
                        // is captured in the same render layer as the content — preventing the
                        // one-frame shadow "blink" that AnimatedVisibility causes on Surface.
                        val density = LocalDensity.current
                        val offsetPx = with(density) { 110.dp.toPx() }
                        val barAlpha by animateFloatAsState(
                            targetValue   = if (isSelectionMode) 1f else 0f,
                            animationSpec = tween(300, easing = FastOutSlowInEasing),
                            label = "barAlpha"
                        )
                        val barTranslateY by animateFloatAsState(
                            targetValue   = if (isSelectionMode) 0f else offsetPx,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness    = Spring.StiffnessMediumLow
                            ),
                            label = "barTranslate"
                        )
                        // Only keep in composition while visible to avoid wasted recompositions
                        if (barAlpha > 0f) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 20.dp, vertical = 48.dp)
                                    .graphicsLayer {
                                        alpha = barAlpha
                                        translationY = barTranslateY
                                    }
                            ) {
                                SelectionBar(
                                    count       = selectedUris.size,
                                    total       = recordings.size,
                                    onCancel    = { vm.clearSelection() },
                                    onSelectAll = { vm.selectAll(recordings.map { it.uri }) },
                                    onDeselect = { vm.clearSelection() },
                                    onShare     = {
                                        val uris = ArrayList(selectedUris.toList())
                                        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                            type = "audio/*"
                                            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        @SuppressLint("LocalContextGetResourceValueCall")
                                        context.startActivity(Intent.createChooser(intent, context.getString(dev.goodwy.core.R.string.recording_share)))
                                    },
                                    onDelete    = { showBulkDeleteConfirm = true },
                                )
                            }
                        }

                        val bottomBarHeight = 64.dp
                        ScrollToTopButton(
                            modifier = Modifier
                                .then(
                                    if (isLandscape || openedFromSettings) Modifier
                                        .navigationBarsPadding()
                                        .padding(bottom = 12.dp, end = 32.dp)
                                    else if (pillNav) Modifier
                                        .navigationBarsPadding()
                                        .padding(bottom = 92.dp + 8.dp, end = 32.dp)
                                    else Modifier
                                        .navigationBarsPadding()
                                        .padding(bottom = bottomBarHeight + 12.dp, end = 32.dp)
                                ),
                            visible = showButton && selectedUris.isEmpty(),
                            onClick = {
                                doHapticIfNeed(context)
                                scope.launch {
                                    homeListState.animateScrollToItem(0)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showBulkDeleteConfirm) {
        val count = selectedUris.size
        AlertDialog(
            modifier = Modifier.padding(20.dp),
            properties = DialogProperties(usePlatformDefaultWidth = false),
            onDismissRequest = { showBulkDeleteConfirm = false },
            shape = recorderScaledShape(rememberRecorderAppRoundness(), 28f),
            icon = { Icon(ImageVector.vectorResource(id = R.drawable.ic_delete), contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(dev.goodwy.core.R.string.recording_delete_dialog_title)) },
            text  = { Text(stringResource(dev.goodwy.core.R.string.recording_delete_dialog_message, count)) },
            confirmButton = {
                Button(
                    onClick = { showBulkDeleteConfirm = false; vm.deleteSelected(context) },
                    colors  = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text(stringResource(dev.goodwy.core.R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { showBulkDeleteConfirm = false }) { Text(stringResource(dev.goodwy.core.R.string.cancel)) } }
        )
    }

}

// Floating selection action bar
@Composable
private fun SelectionBar(
    count: Int,
    total: Int,
    onCancel: () -> Unit,
    onSelectAll: () -> Unit,
    onDeselect: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val appRoundness = rememberRecorderAppRoundness()
    Surface(
        shape          = recorderScaledShape(appRoundness, 28f),
        color          = MaterialTheme.colorScheme.secondaryContainer,
        tonalElevation = 6.dp,
        shadowElevation = 2.dp,
        modifier       = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RillIconButton(
                onClick = { doHapticIfNeed(context); onCancel() },
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(dev.goodwy.core.R.string.cancel)
            )
            RillTextButton(
                onClick = { doHapticIfNeed(context); if (count < total) onSelectAll() else onDeselect() },
                text = stringResource(dev.goodwy.core.R.string.selected_items, count),
                toast = if (count < total) stringResource(dev.goodwy.core.R.string.select_all) else stringResource(
                    dev.goodwy.core.R.string.deselect_all)
            )
            Spacer(modifier = Modifier.weight(1f))
            RillIconButton(
                onClick = { doHapticIfNeed(context); onShare() },
                enabled = count > 0,
                imageVector = Icons.Default.Share,
                contentDescription = stringResource(dev.goodwy.core.R.string.share)
            )
            RillIconButton(
                onClick = { doHapticIfNeed(context); onDelete() },
                enabled = count > 0,
                imageVector = ImageVector.vectorResource(id = dev.goodwy.core.R.drawable.ic_delete),
                contentDescription = stringResource(dev.goodwy.core.R.string.delete),
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}

// Filter + Sort pills
@Composable
private fun FilterPillRow(
    filterTab: FilterTab,
    sortConfig: SortConfig,
    onFilterChange: (FilterTab) -> Unit,
    onSortChange: (SortConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    var showSortMenu by remember { mutableStateOf(false) }
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterPill(label = stringResource(dev.goodwy.core.R.string.filter_all), selected = filterTab == FilterTab.ALL, icon = Icons.AutoMirrored.Outlined.List, onClick = { onFilterChange(FilterTab.ALL) })
        FilterPill(label = stringResource(dev.goodwy.core.R.string.favorites), selected = filterTab == FilterTab.FAVOURITES, icon = Icons.Outlined.FavoriteBorder, onClick = { onFilterChange(FilterTab.FAVOURITES) })
        Spacer(Modifier.weight(1f))
        Box {
            val sortLabel = when (sortConfig.field) {
                SortField.TIME, SortField.DATE -> stringResource(dev.goodwy.core.R.string.date)
                SortField.NAME -> stringResource(dev.goodwy.core.R.string.name)
            }
            FilterPill(
                label = sortLabel,
                selected = true,
                icon = Icons.AutoMirrored.Outlined.Sort,
                trailingIcon = if (sortConfig.order == SortOrder.DESC) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
                onClick = { showSortMenu = true }
            )
            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }, shape = recorderScaledShape(rememberRecorderAppRoundness(), 16f)) {
                SortOption.entries.forEach { opt ->
                    val selected = sortConfig.field == opt.field && sortConfig.order == opt.order
                    DropdownMenuItem(
                        text = { Text(stringResource(opt.labelRes), fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
                        leadingIcon = { Icon(opt.icon, null, tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) },
                        trailingIcon = if (selected) {{ Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp)) }} else null,
                        onClick = { onSortChange(SortConfig(opt.field, opt.order)); showSortMenu = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterPill(label: String, selected: Boolean, icon: ImageVector, trailingIcon: ImageVector? = null, onClick: () -> Unit) {
    val containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val contentColor   = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(onClick = onClick, shape = recorderScaledShape(rememberRecorderAppRoundness(), 20f), color = containerColor, contentColor = contentColor, tonalElevation = 0.dp) {
        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (trailingIcon != null) Icon(trailingIcon, contentDescription = null, modifier = Modifier.size(14.dp))
        }
    }
}

// Sort options
private enum class SortOption(val labelRes: Int, val field: SortField, val order: SortOrder, val icon: ImageVector) {
    DATE_DESC(dev.goodwy.core.R.string.newest_first,  SortField.TIME, SortOrder.DESC, Icons.Rounded.ArrowDownward),
    DATE_ASC (dev.goodwy.core.R.string.oldest_first,  SortField.TIME, SortOrder.ASC,  Icons.Rounded.ArrowUpward),
    NAME_ASC (dev.goodwy.core.R.string.name_a_z,    SortField.NAME, SortOrder.ASC,  Icons.Rounded.ArrowDownward),
    NAME_DESC(dev.goodwy.core.R.string.name_z_a,    SortField.NAME, SortOrder.DESC, Icons.Rounded.ArrowUpward)
}

// Recording group card
@Composable
private fun RecordingGroupCard(
    items: List<RecordingItem>,
    searchQuery: String,
    isSelectionMode: Boolean,
    selectedUris: Set<Uri>,
    expandedUri: Uri?,
    onExpandChange: (Uri?) -> Unit,
    onFavouriteToggle: (RecordingItem) -> Unit,
    onRecordingClick:  (RecordingItem) -> Unit,
    onToggleSelect:    (RecordingItem) -> Unit,
    onOpenContactInfo: ((RecordingItem) -> Unit)? = null,
    modifier: Modifier = Modifier,
    region: String,
    rphonePrefs: PreferenceManager
) {
    val appRoundness = rememberRecorderAppRoundness()
    val cardRadius = recorderScaledRadius(appRoundness, 28f)
    Column(
        modifier  = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items.forEachIndexed { index, item ->
            val isSelected = item.uri in selectedUris
            val radius = if (isSelected) cardRadius else 4.dp
            val rowShape = RoundedCornerShape(
                topStart = if (index == 0) cardRadius else radius,
                topEnd = if (index == 0) cardRadius else radius,
                bottomStart = if (index == items.lastIndex) cardRadius else radius,
                bottomEnd = if (index == items.lastIndex) cardRadius else radius
            )
            RecordingRow(
                item            = item,
                searchQuery     = searchQuery,
                isSelectionMode = isSelectionMode,
                isSelected      = isSelected,
                isExpanded      = expandedUri == item.uri,
                shape           = rowShape,
                onFavouriteToggle = { onFavouriteToggle(item) },
                onClick         = {
                    if (isSelectionMode) onToggleSelect(item)
                    else onRecordingClick(item); onExpandChange(null)
                },
                onExpandToggle  = {
                    if (expandedUri == item.uri) onExpandChange(null)
                    else onExpandChange(item.uri)
                },
                onEnterSelectionMode = { onToggleSelect(item) },
                onOpenContactInfo = onOpenContactInfo,
                region = region,
                rphonePrefs = rphonePrefs
            )
        }
    }
}

// Single recording row
@Composable
private fun RecordingRow(
    item: RecordingItem,
    searchQuery: String,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isExpanded: Boolean,
    shape: Shape = RoundedCornerShape(0.dp),
    onFavouriteToggle: () -> Unit,
    onClick: () -> Unit,
    onExpandToggle: () -> Unit,
    onEnterSelectionMode: () -> Unit,
    onOpenContactInfo: ((RecordingItem) -> Unit)? = null,
    region: String,
    rphonePrefs: PreferenceManager
) {
    val vm: HomeViewModel = viewModel()
    val context = LocalContext.current
    var leftSwipeKey by remember { mutableStateOf(SwipeActionType.fromId(rphonePrefs.getSwipeLeftActionRecordings())) }
    var rightSwipeKey by remember { mutableStateOf(SwipeActionType.fromId(rphonePrefs.getSwipeRightActionRecordings())) }

    LaunchedEffect(rphonePrefs) {
        rphonePrefs.settingsChanged.collect {
            leftSwipeKey  = SwipeActionType.fromId(rphonePrefs.getSwipeLeftActionRecordings())
            rightSwipeKey = SwipeActionType.fromId(rphonePrefs.getSwipeRightActionRecordings())
        }
    }

    val isIncoming = item.direction == "in"
    val accentColor = if (isIncoming) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
    val directionIcon  = if (isIncoming) Icons.AutoMirrored.Rounded.CallReceived else Icons.AutoMirrored.Rounded.CallMade
    val directionLabel = if (isIncoming) stringResource(dev.goodwy.core.R.string.incoming) else stringResource(dev.goodwy.core.R.string.outgoing)
    val timeStr = item.date?.time?.let { context.formatDate(it, true)} ?: ""
    val displayName = when {
        item.isMergedCall || item.isMultiCall -> {
            val p1 = item.contactName?.ifBlank { null } ?: formatPhoneNumber(item.phoneNumber, region).forceLtr()
            val p2 = item.secondContactName?.ifBlank { null } ?: item.secondPhoneNumber ?: ""
            if (p2.isNotBlank()) "$p1 & $p2" else p1
        }

        else -> item.contactName?.ifBlank { null }
            ?: if (item.phoneNumber == "Unknown") stringResource(dev.goodwy.core.R.string.label_unknown_number)
                else formatPhoneNumber(item.phoneNumber, region).forceLtr()
    }

    var showMenu        by remember { mutableStateOf(false) }
    var showInfoDialog  by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    fun executeRecordingAction(actionKey: SwipeActionType) {
        when (actionKey) {
            SwipeActionType.SHARE -> {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "audio/*"
                    putExtra(Intent.EXTRA_STREAM, item.uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                @SuppressLint("LocalContextGetResourceValueCall")
                context.startActivity(
                    Intent.createChooser(
                        intent,
                        context.getString(dev.goodwy.core.R.string.recording_share)
                    )
                )
            }
            SwipeActionType.DELETE -> {
                showDeleteConfirm = true
            }
            SwipeActionType.FAVORITE -> {
                onFavouriteToggle()
            }
            SwipeActionType.VIEW -> {
                showInfoDialog = true
            }
            SwipeActionType.SELECT -> {
                onEnterSelectionMode()
            }
            SwipeActionType.CALL -> {
                if (item.phoneNumber.isNotBlank()) {
                    val dialIntent = Intent(Intent.ACTION_CALL,
                        "tel:${Uri.encode(item.phoneNumber)}".toUri()).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    try {
                        context.startActivity(dialIntent)
                    } catch (e: Exception) {
                        context.startActivity(Intent(Intent.ACTION_DIAL,
                            "tel:${Uri.encode(item.phoneNumber)}".toUri()).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        })
                    }
                }
            }
            else -> { }
        }
    }

    var photoBitmap by remember(item.phoneNumber) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(item.phoneNumber) { photoBitmap = vm.loadContactPhoto(context, item.phoneNumber) }
    var secondPhotoBitmap by remember(item.secondPhoneNumber) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(item.secondPhoneNumber) {
        if (!item.secondPhoneNumber.isNullOrBlank()) {
            secondPhotoBitmap = vm.loadContactPhoto(context, item.secondPhoneNumber!!)
        }
    }

    val lowerQuery = searchQuery.trim().lowercase()
    val noteSnippet: String? = remember(item.noteText, lowerQuery) {
        if (lowerQuery.isNotBlank() && item.noteText.lowercase().contains(lowerQuery))
            buildNoteSnippet(item.noteText, lowerQuery) else null
    }

    // Animated selection background
    val rowBg by animateColorAsState(
        targetValue  = if (isSelected) MaterialTheme.colorScheme.primaryContainer else cardColor,
        animationSpec = tween(220),
        label = "rowBg"
    )

    SwipeableContainer(
        enabled =  !isSelectionMode,
        swipeRightAction = rightSwipeKey,
        swipeLeftAction = leftSwipeKey,
        swipeLeftSecondAction = SwipeActionType.NONE,
        doHaptic = { doHapticIfNeed(context) },
        onSwipeRight = { executeRecordingAction(rightSwipeKey) },
        onSwipeLeft = { executeRecordingAction(leftSwipeKey) },
        onSwipeLeftSecond = { },
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(rowBg, shape)
            .combinedClickable(
                onLongClick = { if (isSelectionMode) showMenu = true else onEnterSelectionMode() }
            ) {
                doHapticIfNeed(context)
                if (isSelectionMode) {
                    onClick()
                } else {
                    onExpandToggle()
                }
            }
        ) {
            Column {
                ListItem(
                    leadingContent = {
                        Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                            // Avatar alpha — fades out when selection mode enters
                            val avatarAlpha by animateFloatAsState(
                                targetValue   = if (isSelectionMode) 0f else 1f,
                                animationSpec = tween(280, easing = FastOutSlowInEasing),
                                label = "avatarAlpha"
                            )
                            // Checkbox layer scale + alpha — animates in with a bouncy spring
                            val checkLayerScale by animateFloatAsState(
                                targetValue   = if (isSelectionMode) 1f else 0.65f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                                label = "checkLayerScale"
                            )
                            val checkLayerAlpha by animateFloatAsState(
                                targetValue   = if (isSelectionMode) 1f else 0f,
                                animationSpec = tween(260, easing = FastOutSlowInEasing),
                                label = "checkLayerAlpha"
                            )
                            // Inner scale pulses when selected/deselected
                            val innerBounce by animateFloatAsState(
                                targetValue   = if (isSelected) 1f else 0.88f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                label = "innerBounce"
                            )
                            val tickAlpha by animateFloatAsState(
                                targetValue   = if (isSelected) 1f else 0f,
                                animationSpec = tween(200, easing = FastOutSlowInEasing),
                                label = "tickAlpha"
                            )
                            val tickScale by animateFloatAsState(
                                targetValue   = if (isSelected) 1f else 0.4f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                label = "tickScale"
                            )

                            // Avatar layer (always in tree, fades behind checkbox)
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .graphicsLayer { alpha = avatarAlpha }
                                    .clip(CircleShape)
                                    .background(accentColor.copy(alpha = 0.12f))
                                    .then(
                                        if (onOpenContactInfo != null && !isSelectionMode) Modifier
                                            .combinedClickable(onLongClick = {
                                                showMenu = true
                                            }) {
                                                if (item.phoneNumber != "Unknown") doHapticIfNeed(
                                                    context
                                                ); onOpenContactInfo(item)
                                            }
                                        else Modifier),
                                contentAlignment = Alignment.Center
                            ) {
                                if (item.isMultiCall && !item.secondPhoneNumber.isNullOrBlank()) {
                                    val p1 = item.contactName?.ifBlank { null } ?: if (item.phoneNumber != "Unknown") item.phoneNumber.forceLtr() else "Unknown"
                                    val p2 = item.secondContactName?.ifBlank { null } ?: item.secondPhoneNumber!!.forceLtr()
                                    DualRecordingAvatar(
                                        name1 = p1,
                                        number1 = item.phoneNumber,
                                        photo1 = photoBitmap,
                                        name2 = p2,
                                        number2 = item.secondPhoneNumber ?: "",
                                        photo2 = secondPhotoBitmap,
                                        size = 48.dp
                                    )
                                } else {
                                    RillAvatar(
                                        name = item.contactName?.ifBlank { null } ?: if (item.phoneNumber != "Unknown") item.phoneNumber.forceLtr() else "Unknown",
                                        photoUri = item.photoUri,
                                        modifier = Modifier.size(48.dp)
                                    )
                                }
                            }

                            // Checkbox layer (overlaid, fades/scales in on selection mode)
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .graphicsLayer {
                                        alpha = checkLayerAlpha; scaleX = checkLayerScale; scaleY =
                                        checkLayerScale
                                    }
                                    .scale(innerBounce)
                                    .clip(CircleShape)
                                    .background(if (isSelected) accentColor.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .then(
                                        if (isSelected) Modifier else Modifier.border(
                                            1.5.dp,
                                            MaterialTheme.colorScheme.outline,
                                            CircleShape
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = stringResource(dev.goodwy.core.R.string.recording_selected),
                                    tint = accentColor,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .graphicsLayer {
                                            alpha = tickAlpha; scaleX = tickScale; scaleY =
                                            tickScale
                                        }
                                )
                            }
                        }
                    },
                    headlineContent = {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    supportingContent = {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (item.isMergedCall || item.isMultiCall) {
                                val num1 = item.phoneNumber
                                val num2 = item.secondPhoneNumber ?: ""
                                val subText = if (item.isMergedCall) {
                                    if (num2.isNotBlank()) "$num1 • $num2" else num1
                                } else {
                                    if (num2.isNotBlank()) {
                                        stringResource(dev.goodwy.core.R.string.recording_multi_call_one_on_hold, num1, num2)
                                    } else {
                                        stringResource(dev.goodwy.core.R.string.recording_multi_call_two_connected)
                                    }
                                }
                                Text(
                                    text = subText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = directionIcon, contentDescription = null, tint = accentColor, modifier = Modifier.size(MaterialTheme.typography.bodyMedium.fontSize.value.dp))
                                Text(text = directionLabel, style = MaterialTheme.typography.bodyMedium, color = accentColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (timeStr.isNotBlank()) {
                                    Text("\u00b7", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(timeStr, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (item.sizeBytes > 0) {
                                    Text("\u00b7", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(formatSize(item.sizeBytes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (noteSnippet != null) {
                                val highlightColor = MaterialTheme.colorScheme.primary
                                val annotated = buildAnnotatedString {
                                    val lower = noteSnippet.lowercase()
                                    var start = 0
                                    while (true) {
                                        val idx = lower.indexOf(lowerQuery, start)
                                        if (idx == -1) { withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) { append(noteSnippet.substring(start)) }; break }
                                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) { append(noteSnippet.substring(start, idx)) }
                                        withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.Bold, background = highlightColor.copy(alpha = 0.15f))) { append(noteSnippet.substring(idx, idx + lowerQuery.length)) }
                                        start = idx + lowerQuery.length
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.AutoMirrored.Rounded.Notes, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                                    Text(annotated, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    },
                    trailingContent = {
                        AnimatedContent(
                            targetState = isSelectionMode,
                            transitionSpec = { fadeIn(tween(180)).togetherWith(fadeOut(tween(140))) },
                            label = "trailing"
                        ) { inSelMode ->
                            if (!inSelMode) {
//                                IconButton(onClick = onFavouriteToggle, modifier = Modifier.size(36.dp)) {
//                                    Icon(
//                                        imageVector = if (item.isFavourite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
//                                        contentDescription = if (item.isFavourite) stringResource(dev.goodwy.core.R.string.remove_from_favorites) else stringResource(dev.goodwy.core.R.string.add_to_favorites),
//                                        tint = if (item.isFavourite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
//                                        modifier = Modifier.size(20.dp)
//                                    )
//                                }
                                IconButton(onClick = { doHapticIfNeed(context); onClick() }, modifier = Modifier.size(36.dp)) {
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = stringResource(dev.goodwy.core.R.string.details),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            } else {
                                Spacer(Modifier.size(36.dp))
                            }
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )

                AnimatedVisibility(
                    visible = isExpanded && !isSelected,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    val vm: PlaybackViewModel = viewModel()
                    val isPlaying by vm.isPlaying.collectAsState()
                    val position by vm.currentPosition.collectAsState()
                    val duration by vm.duration.collectAsState()
                    val playbackSpeed by vm.playbackSpeed.collectAsState()

                    var displayPosition by remember { mutableFloatStateOf(0f) }
                    LaunchedEffect(isPlaying, position) {
                        if (!isPlaying) displayPosition = position.toFloat()
                    }
                    LaunchedEffect(isPlaying) {
                        if (!isPlaying) return@LaunchedEffect
                        while (true) {
                            withFrameNanos {
                                val currentMs = vm.player.currentPosition.coerceAtLeast(0L).toFloat()
                                displayPosition += (currentMs - displayPosition) * 0.35f
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .padding(top = 8.dp, bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalIconButton(
                            onClick = { vm.seekBack() },
                            modifier = Modifier.size(36.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        ) {
                            Icon(
                                Icons.Rounded.Replay5,
                                contentDescription = stringResource(dev.goodwy.core.R.string.recording_seek_back),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        FilledIconButton(
                            onClick = { vm.togglePlayPause() },
                            modifier = Modifier.size(48.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = accentColor)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(if (isPlaying) dev.goodwy.core.R.string.recording_pause else dev.goodwy.core.R.string.recording_play),
                                modifier = Modifier.size(36.dp),
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        FilledTonalIconButton(
                            onClick = { vm.seekForward() },
                            modifier = Modifier.size(36.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        ) {
                            Icon(
                                Icons.Rounded.Forward5,
                                contentDescription = stringResource(dev.goodwy.core.R.string.recording_seek_forward),
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                            var isSeeking by remember { mutableStateOf(false) }
                            var seekValue by remember { mutableFloatStateOf(0f) }

                            val displayMs: Float = when {
                                isSeeking -> seekValue * duration
                                else      -> displayPosition
                            }

                            val sliderPosition = if (duration > 0) (displayMs / duration).coerceIn(0f, 1f) else 0f

                            WavySlider(
                                value = sliderPosition.coerceIn(0f, 1f),
                                onValueChange = { newVal ->
                                    if (!isSeeking) seekValue = sliderPosition
                                    isSeeking = true
                                    seekValue = newVal
                                },
                                onValueChangeFinished = {
                                    if (duration > 0) {
                                        val targetMs = (seekValue * duration).toLong()
                                        vm.seekTo(targetMs)
                                        displayPosition = targetMs.toFloat()
                                    }
                                    isSeeking = false
                                },
                                isPlaying = isPlaying,
                                activeColor = accentColor,
                                inactiveColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                handleColor = accentColor,
                                sliderHeight = 32.dp,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = formatMs(if (isSeeking) (seekValue * duration).toLong() else displayMs.toLong()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                SpeedCycleButton(currentSpeed = playbackSpeed, onCycle = { vm.setPlaybackSpeed(nextSpeed(playbackSpeed)) })
                                Text(text = formatMs(duration), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // Context menu — only when NOT already in selection mode from long-press on this item
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                shape = recorderScaledShape(rememberRecorderAppRoundness(), 16f)
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(dev.goodwy.core.R.string.select)) },
                    leadingIcon = { Icon(Icons.Outlined.CheckCircle, contentDescription = null) },
                    onClick = { showMenu = false; onEnterSelectionMode() }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                if (onOpenContactInfo != null && item.phoneNumber != "Unknown") {
                    DropdownMenuItem(
                        text = { Text(if (item.isMultiCall) stringResource(dev.goodwy.core.R.string.view_contacts) else stringResource(dev.goodwy.core.R.string.view_contact)) },
                        leadingIcon = { Icon(Icons.Rounded.AccountCircle, contentDescription = null) },
                        onClick = {
                            showMenu = false
                            onOpenContactInfo(item)
                        }
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(dev.goodwy.core.R.string.details)) },
                    leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                    onClick = { showMenu = false; showInfoDialog = true }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(dev.goodwy.core.R.string.share)) },
                    leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                    onClick = {
                        showMenu = false
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "audio/*"
                            putExtra(Intent.EXTRA_STREAM, item.uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        @SuppressLint("LocalContextGetResourceValueCall")
                        context.startActivity(Intent.createChooser(intent, context.getString(dev.goodwy.core.R.string.recording_share)))
                    }
                )
                DropdownMenuItem(
                    text = { Text(if (item.isFavourite) stringResource(dev.goodwy.core.R.string.remove_from_favorites)
                                else stringResource(dev.goodwy.core.R.string.add_to_favorites)) },
                    leadingIcon = { Icon(if (item.isFavourite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder, contentDescription = null) },
                    onClick = { showMenu = false; onFavouriteToggle() }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                DropdownMenuItem(
                    text = { Text(stringResource(dev.goodwy.core.R.string.delete), color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(ImageVector.vectorResource(id = R.drawable.ic_delete), contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    onClick = { showMenu = false; showDeleteConfirm = true }
                )
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            modifier = Modifier.padding(20.dp),
            properties = DialogProperties(usePlatformDefaultWidth = false),
            onDismissRequest = { showDeleteConfirm = false },
            shape = recorderScaledShape(rememberRecorderAppRoundness(), 28f),
            icon  = { Icon(ImageVector.vectorResource(id = R.drawable.ic_delete), contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(dev.goodwy.core.R.string.recording_delete_dialog_title)) },
            text = {
                Text(
                    stringResource(
                        dev.goodwy.core.R.string.recording_delete_dialog_message,
                        item.contactName ?: item.phoneNumber
                    )
                )
            },
            confirmButton = {
                Button(onClick = { showDeleteConfirm = false; vm.deleteRecording(context, item) }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text(stringResource(dev.goodwy.core.R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(dev.goodwy.core.R.string.cancel)) } }
        )
    }

    if (showInfoDialog) {
        RecordingInfoDialog(item = item, onDismiss = { showInfoDialog = false })
    }
}

@Composable
fun RecordingInfoDialog(item: RecordingItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val isIncoming  = item.direction == "in"
    val accentColor = if (isIncoming) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
    AlertDialog(
        modifier = Modifier.padding(20.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        onDismissRequest = onDismiss,
        shape = recorderScaledShape(rememberRecorderAppRoundness(), 28f),
        icon  = {
            Box(modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(imageVector = if (isIncoming) Icons.AutoMirrored.Rounded.CallReceived else Icons.AutoMirrored.Rounded.CallMade, contentDescription = null, tint = accentColor, modifier = Modifier.size(24.dp))
            }
        },
        title = { Text(stringResource(dev.goodwy.core.R.string.details), fontWeight = FontWeight.SemiBold) },
        text  = {
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                if (item.isMultiCall) {
                    InfoRow(
                        stringResource(dev.goodwy.core.R.string.recording_info_type),
                        stringResource(
                            if (item.isMergedCall) dev.goodwy.core.R.string.recording_info_merged_call
                            else dev.goodwy.core.R.string.recording_info_multi_party_call
                        )
                    )
                    InfoRow(stringResource(dev.goodwy.core.R.string.recording_info_contact_1), item.contactName ?: "\u2014")
                    InfoRow(stringResource(dev.goodwy.core.R.string.recording_info_number_1), item.phoneNumber)
                    InfoRow(stringResource(dev.goodwy.core.R.string.recording_info_contact_2), item.secondContactName ?: "\u2014")
                    InfoRow(stringResource(dev.goodwy.core.R.string.recording_info_number_2), item.secondPhoneNumber ?: "\u2014")
                } else {
                    InfoRow(stringResource(dev.goodwy.core.R.string.after_call_action_contact), item.contactName ?: "\u2014")
                    InfoRow(stringResource(dev.goodwy.core.R.string.phone_number),    item.phoneNumber)
                }
                InfoRow(stringResource(dev.goodwy.core.R.string.direction), if (isIncoming) stringResource(dev.goodwy.core.R.string.incoming) else stringResource(dev.goodwy.core.R.string.outgoing))
                InfoRow(stringResource(dev.goodwy.core.R.string.date),      item.date?.time?.let { context.formatDateHeader(it)} ?: "\u2014") //item.date?.let { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(it) } ?: "\u2014")
                InfoRow(stringResource(dev.goodwy.core.R.string.time),      item.date?.time?.let { context.formatDate(it, true)} ?: "\u2014")
                InfoRow(stringResource(dev.goodwy.core.R.string.duration),  if (item.durationMs > 0L) formatDurationMs(item.durationMs) else "\u2014")
                InfoRow(stringResource(dev.goodwy.core.R.string.size),      formatSize(item.sizeBytes))
                InfoRow(stringResource(dev.goodwy.core.R.string.format),    item.extension.uppercase().ifBlank { "\u2014" })
                InfoRow(stringResource(dev.goodwy.core.R.string.favorite),  if (item.isFavourite) stringResource(dev.goodwy.core.R.string.yes) else stringResource(dev.goodwy.core.R.string.no))
                if (item.noteText.isNotBlank()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Text(stringResource(dev.goodwy.core.R.string.recording_notes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(item.noteText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(dev.goodwy.core.R.string.close)) } }
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.4f))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(0.6f), textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

// Call recording disabled banner
@Composable
fun CallRecordingDisabledBanner(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = recorderScaledShape(rememberRecorderAppRoundness(), 16f),
        color = MaterialTheme.colorScheme.errorContainer,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 14.sp,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f)
                )
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
            )
        }
    }
}

// Helpers
private fun buildNoteSnippet(noteText: String, query: String): String {
    val idx   = noteText.lowercase().indexOf(query.lowercase())
    if (idx == -1) return noteText.take(80)
    val start  = (idx - 20).coerceAtLeast(0)
    val end    = (idx + query.length + 40).coerceAtMost(noteText.length)
    val prefix = if (start > 0) "\u2026" else ""
    val suffix = if (end < noteText.length) "\u2026" else ""
    return "$prefix${noteText.substring(start, end)}$suffix"
}

private fun formatSize(bytes: Long): String = when { bytes < 1024 -> "${bytes}B"; bytes < 1024 * 1024 -> "${bytes / 1024}KB"; else -> "${"%.1f".format(bytes / (1024.0 * 1024.0))}MB" }
private fun formatDurationMs(ms: Long): String { val mins = ms / 60_000; val secs = (ms % 60_000) / 1_000; return "%d:%02d".format(mins, secs) }
