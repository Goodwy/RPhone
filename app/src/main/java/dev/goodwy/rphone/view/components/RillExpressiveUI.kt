package dev.goodwy.rphone.view.components

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import android.os.VibratorManager
import android.provider.CallLog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.ripple
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.repeatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.goodwy.core.controller.util.PreferenceManager
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.debugInspectorInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.goodwy.rphone.BuildConfig
import dev.goodwy.core.R
import dev.goodwy.core.modal.data.RecordingItem
import dev.goodwy.core.controller.util.formatDate
import dev.goodwy.core.view.components.RillAvatar
import dev.goodwy.core.view.theme.customColors
import dev.goodwy.rphone.cardCornerExtraSmall
import dev.goodwy.rphone.cardSpacedBy
import dev.goodwy.rphone.controller.util.darken
import dev.goodwy.rphone.controller.util.isFoss
import dev.goodwy.rphone.controller.util.launchInternetSearch
import dev.goodwy.rphone.modal.data.CallLogEntry
import dev.goodwy.rphone.view.theme.MyColors.cardColor
import dev.goodwy.rphone.view.theme.MyColors.cardColorSelected
import dev.goodwy.rphone.view.theme.RillShapeDefaults
import dev.goodwy.rphone.view.theme.rillCornerDp
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/** Calculates grouped card corner shapes for an item based on its position in a section. */
fun rillGroupedItemShape(
    index: Int,
    total: Int,
    prefs: PreferenceManager,
    cornerRadius: Dp? = null,
    innerCorner: Dp = 4.dp
): Shape {
    val roundness = prefs.getInt(PreferenceManager.KEY_CARD_ROUNDNESS, RillShapeDefaults.DefaultRoundness)
    val extraLargeCornerDp = cornerRadius ?: rillCornerDp(RillShapeDefaults.BaseExtraLarge, roundness)
    return when {
        total <= 1 -> RoundedCornerShape(extraLargeCornerDp)
        index == 0 -> RoundedCornerShape(topStart = extraLargeCornerDp, topEnd = extraLargeCornerDp, bottomStart = innerCorner, bottomEnd = innerCorner)
        index == total - 1 -> RoundedCornerShape(topStart = innerCorner, topEnd = innerCorner, bottomStart = extraLargeCornerDp, bottomEnd = extraLargeCornerDp)
        else -> RoundedCornerShape(innerCorner)
    }
}

@Composable
fun RillGroupedCardContainer(
    shape: Shape,
    modifier: Modifier = Modifier,
    containerColor: Color = cardColor,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(containerColor),
        content = content
    )
}

// App Haptics Helper
fun doHapticIfNeed(context: android.content.Context, prefs: PreferenceManager) {
    if (prefs.getBoolean(PreferenceManager.KEY_APP_HAPTICS, true)) {
        performAppHaptic(
            context,
            prefs.getString(PreferenceManager.KEY_APP_HAPTICS_STRENGTH, "light") ?: "light",
            prefs.getFloat(PreferenceManager.KEY_HAPTICS_CUSTOM_INTENSITY, 0.5f)
        )
    }
}

fun doHaptic(context: android.content.Context, prefs: PreferenceManager) {
    performAppHaptic(
        context,
        prefs.getString(PreferenceManager.KEY_APP_HAPTICS_STRENGTH, "light") ?: "light",
        prefs.getFloat(PreferenceManager.KEY_HAPTICS_CUSTOM_INTENSITY, 0.5f)
    )
}

/**
 * strength: "light" | "strong" | "custom"
 * customIntensity: 0f..1f, only used when strength == "custom"
 */
fun performAppHaptic(
    context: android.content.Context,
    strength: String,
    customIntensity: Float = 0.5f
) {
    try {
        val durationMs: Long
        val amplitude: Int
        when (strength) {
            "strong" -> { durationMs = 40; amplitude = VibrationEffect.DEFAULT_AMPLITUDE }
            "custom" -> {
                durationMs = (10 + customIntensity * 70).toLong().coerceIn(10, 80)
                amplitude  = (40  + (customIntensity * 215)).toInt().coerceIn(40, 255)
            }
            else -> { durationMs = 2; amplitude = 6 } // light
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(VibratorManager::class.java)
            vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
        } else {
            val vibrator = context.getSystemService(Vibrator::class.java)
            vibrator?.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
        }
    } catch (_: Exception) {}
}

fun performScrollHaptic(context: android.content.Context, amplitude: Int = 60) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(VibratorManager::class.java)
            val vibrator = vm?.defaultVibrator
            val effect = VibrationEffect.createOneShot(10, amplitude.coerceIn(1, 255))
            vibrator?.vibrate(effect)
        } else {
            val vibrator = context.getSystemService(Vibrator::class.java)
            val effect = VibrationEffect.createOneShot(10, amplitude.coerceIn(1, 255))
            vibrator?.vibrate(effect)
        }
    } catch (_: Exception) {}
}

/**
 * A composable effect that triggers scroll haptics based on physical scroll distance.
 * Uses snapshotFlow to reliably track scroll position changes in real time.
 */
@Composable
fun ScrollHapticsEffect(listState: LazyListState) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val prefs = koinInject<PreferenceManager>()
    val settingsVersion by prefs.settingsChanged.collectAsStateWithLifecycle()

    val scrollHapticsEnabled = remember(settingsVersion) { prefs.getBoolean(PreferenceManager.KEY_SCROLL_HAPTICS, false) }
    val cmPerHaptic = remember(settingsVersion) { prefs.getFloat(PreferenceManager.KEY_SCROLL_CM_PER_HAPTIC, 1.5f) }
    val hapticAmplitude = remember(settingsVersion) { prefs.getInt(PreferenceManager.KEY_SCROLL_HAPTIC_STRENGTH, 60) }

    // Physical pixels per cm on this screen
    val pxPerCm = with(density) { (160f / 2.54f).dp.toPx() }
    val pxThreshold = (cmPerHaptic * pxPerCm).coerceAtLeast(8f)

    LaunchedEffect(scrollHapticsEnabled, pxThreshold, hapticAmplitude) {
        if (!scrollHapticsEnabled) return@LaunchedEffect

        var lastAbsolutePx = 0f
        var hapticBucket = 0f
        var initialized = false

        snapshotFlow {
            // Use layoutInfo so we always get the real item size, not just index+offset
            val info = listState.layoutInfo
            val firstItem = info.visibleItemsInfo.firstOrNull()
            val itemSize = firstItem?.size?.toFloat()?.takeIf { it > 0f }
                ?: info.viewportSize.height.toFloat().takeIf { it > 0f }
                ?: 1f
            val index = listState.firstVisibleItemIndex
            val offset = listState.firstVisibleItemScrollOffset
            // Absolute scroll position in pixels from top of content
            index * itemSize + offset
        }.collect { absolutePx ->
            if (!initialized) {
                lastAbsolutePx = absolutePx
                initialized = true
                return@collect
            }
            val delta = kotlin.math.abs(absolutePx - lastAbsolutePx)
            lastAbsolutePx = absolutePx
            hapticBucket += delta
            if (hapticBucket >= pxThreshold) {
                val count = (hapticBucket / pxThreshold).toInt()
                hapticBucket -= count * pxThreshold
                performScrollHaptic(context, hapticAmplitude)
            }
        }
    }
}

/**
 * Scroll haptics for LazyVerticalGrid / LazyHorizontalGrid.
 */
@Composable
fun ScrollHapticsGridEffect(gridState: androidx.compose.foundation.lazy.grid.LazyGridState) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val prefs = koinInject<PreferenceManager>()
    val settingsVersion by prefs.settingsChanged.collectAsStateWithLifecycle()

    val scrollHapticsEnabled = remember(settingsVersion) { prefs.getBoolean(PreferenceManager.KEY_SCROLL_HAPTICS, false) }
    val cmPerHaptic = remember(settingsVersion) { prefs.getFloat(PreferenceManager.KEY_SCROLL_CM_PER_HAPTIC, 1.5f) }
    val hapticAmplitude = remember(settingsVersion) { prefs.getInt(PreferenceManager.KEY_SCROLL_HAPTIC_STRENGTH, 60) }

    val pxPerCm = with(density) { (160f / 2.54f).dp.toPx() }
    val pxThreshold = (cmPerHaptic * pxPerCm).coerceAtLeast(8f)

    LaunchedEffect(scrollHapticsEnabled, pxThreshold, hapticAmplitude) {
        if (!scrollHapticsEnabled) return@LaunchedEffect

        var lastAbsolutePx = 0f
        var hapticBucket = 0f
        var initialized = false

        snapshotFlow {
            val info = gridState.layoutInfo
            val firstItem = info.visibleItemsInfo.firstOrNull()
            val itemSize = firstItem?.size?.height?.toFloat()?.takeIf { it > 0f }
                ?: info.viewportSize.height.toFloat().takeIf { it > 0f }
                ?: 1f
            val index = gridState.firstVisibleItemIndex
            val offset = gridState.firstVisibleItemScrollOffset
            index * itemSize + offset
        }.collect { absolutePx ->
            if (!initialized) {
                lastAbsolutePx = absolutePx
                initialized = true
                return@collect
            }
            val delta = kotlin.math.abs(absolutePx - lastAbsolutePx)
            lastAbsolutePx = absolutePx
            hapticBucket += delta
            if (hapticBucket >= pxThreshold) {
                val count = (hapticBucket / pxThreshold).toInt()
                hapticBucket -= count * pxThreshold
                performScrollHaptic(context, hapticAmplitude)
            }
        }
    }
}

// Animated Section
/**
 * Wraps content in a staggered fade+slide-up entrance animation.
 * delayMs controls when the animation fires relative to screen entry.
 */
@Composable
fun RillAnimatedSection(
    delayMs: Long = 0L,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val prefs = koinInject<PreferenceManager>()
    val scrollAnimEnabled = remember { prefs.getBoolean(PreferenceManager.KEY_SCROLL_ANIMATION, false) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (delayMs > 0L) delay(delayMs)
        visible = true
    }
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(280),
        label = "sectionProgress"
    )
    Box(
        modifier = modifier.then(
            if (scrollAnimEnabled) {
                Modifier.graphicsLayer {
                    alpha = progress
                    translationY = (1f - progress) * 18.dp.toPx()
                }
            } else {
                Modifier
            }
        )
    ) {
        content()
    }
}

// Card

@Composable
fun RillExpressiveCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    onTrailingIconClick: (() -> Unit)? = null,
    shape: Shape = MaterialTheme.shapes.extraLarge,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant, //cardColor,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent), // To make the dividers visible
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
//            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(cardSpacedBy)
        ) {
            if (title != null || icon != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            color = containerColor,
                            shape = RoundedCornerShape(cardCornerExtraSmall)
                        )
                        .padding(horizontal = if (icon != null) 20.dp else 24.dp).padding(top = 16.dp, bottom = 14.dp)
                ) {
                    if (icon != null) {
                        Icon(
                            icon, null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    if (title != null) {
                        Text(
                            modifier = Modifier.weight(1f),
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (trailingIcon != null) {
                        Spacer(Modifier.width(16.dp))
                        Icon(
                            trailingIcon, null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(18.dp)
                                .then(
                                    if (onTrailingIconClick != null) {
                                        val interactionSource = remember { MutableInteractionSource() }
                                        Modifier.combinedClickable(
                                            interactionSource = interactionSource,
                                            indication = ripple(bounded = false, radius = 18.dp),
                                            onClick = onTrailingIconClick
                                        )
                                    } else Modifier
                                )
                        )
                    }
                }
            }
            content()
        }
    }
}

// Expressive Button
@Composable
fun RillExpressiveButton(
    onClick: () -> Unit,
    icon: ImageVector,
    label: String? = null,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    size: Dp = 56.dp,
    iconSize: Dp = 28.dp,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val cornerRadius by animateDpAsState(
        targetValue = if (isPressed && enabled) (size / 4) else (size / 2f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "ButtonShape"
    )

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Surface(
            onClick = if (enabled) onClick else ({}),
            modifier = Modifier
                .height(size)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(cornerRadius)), //.scale(scale),
            shape = RoundedCornerShape(cornerRadius),
            color = if (enabled) containerColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
            contentColor = if (enabled) contentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            interactionSource = interactionSource,
            shadowElevation = 0.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, modifier = Modifier.size(iconSize))
            }
        }
        if (label != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    shadow = Shadow(
                        color = MaterialTheme.colorScheme.surface,
                        offset = Offset(0f, 1.5f),
                        blurRadius = 4f
                    )
                ),
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
//                modifier = Modifier
//                    .background(MaterialTheme.colorScheme.surface, CircleShape)
//                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

// Stat Card

@Composable
fun RillStatCard(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    containerColor: Color = cardColor,
    iconTint: Color = MaterialTheme.colorScheme.primary
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Colored icon background
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = iconTint.copy(alpha = 0.15f),
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        icon, null,
                        tint = iconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// Icon Container Helper
/**
 * Renders a colored square icon box with translucent tinted background.
 * iconContainerColor = null falls back to secondaryContainer theming.
 */
@Composable
internal fun RillIconBox(
    icon: ImageVector,
    iconContainerColor: Color?,
    iconBgContainerColor: Color? = null,
    shape: Shape = CircleShape,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val iconScale by animateFloatAsState(
        targetValue = if (appeared) 1f else 0.5f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "iconScale"
    )
    val iconAlpha by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = tween(250),
        label = "iconAlpha"
    )

    val bgColor = iconBgContainerColor ?: iconContainerColor?.copy(alpha = 0.15f)
        ?: MaterialTheme.colorScheme.secondaryContainer
    val fgColor = iconContainerColor
        ?: MaterialTheme.colorScheme.onSecondaryContainer

    Surface(
        modifier = modifier
            .size(size)
            .scale(iconScale)
            .alpha(iconAlpha),
        shape = shape,
        color = bgColor,
        shadowElevation = 0.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon, null,
                tint = fgColor,
                modifier = Modifier.size(size * 0.55f)
            )
        }
    }
}

// List Item

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CallLogListItem(
    log: CallLogEntry,
    headline: String,
    supporting: String? = null,
    supportingTextColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f),
    leadingIcon: ImageVector? = null,
    iconContainerColor: Color? = null,
    iconBgContainerColor: Color? = null,
    supportingIcon: ImageVector? = null,
    supportingIconColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f),
    avatarName: String? = null,
    photoUri: String? = null,
    onClick: () -> Unit,
    onCallClick: () -> Unit,
    onAvatarClick: (() -> Unit)? = null,
    onAvatarLongClick: (() -> Unit)? = null,
    onAddClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onShowHistory: () -> Unit,
    doHaptic: () -> Unit,
    directCall: Boolean,
    isMenuOpen: Boolean = false,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    selectionMode: Boolean = false,
    showSimLabel: Boolean
) {
    val context = LocalContext.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isMenuOpen) 0.97f else if (isPressed) 0.95f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "ListItemScale"
    )

    val interactionSourceCall = remember { MutableInteractionSource() }
    val isPressedCall by interactionSourceCall.collectIsPressedAsState()
    val scaleCall by animateFloatAsState(
        targetValue = if (isPressedCall) 1.2f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "ListItemScale"
    )

    var isExpanded by remember { mutableStateOf(false) }

    Surface(
        color = if (isSelected) cardColorSelected else cardColor,
        modifier = modifier
            .fillMaxWidth()
            .scale(scale),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = {
                        doHaptic()
                        if (directCall) onCallClick()
                        else if (selectionMode) onClick()
                        else { isExpanded = !isExpanded }
                    },
                    onLongClick = onLongClick
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectionMode && isSelected) {
                    var appeared by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { appeared = true }
                    val iconScale by animateFloatAsState(
                        targetValue = if (appeared) 1f else 0.5f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "iconScale"
                    )
                    val iconAlpha by animateFloatAsState(
                        targetValue = if (appeared) 1f else 0f,
                        animationSpec = tween(250),
                        label = "iconAlpha"
                    )
                    RillAvatar(
                        name = "",
                        modifier = Modifier.size(48.dp)
                            .scale(iconScale)
                            .alpha(iconAlpha),
                        icon = Icons.Rounded.Check,
                        iconContainerColor = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                } else if (avatarName != null || photoUri != null) {
                    RillAvatar(
                        name = avatarName ?: "",
                        photoUri = photoUri,
                        modifier = Modifier.size(48.dp)
                            .then(
                                if (onAvatarClick != null)
                                    Modifier.combinedClickable(
                                        interactionSource = null,
                                        indication = ripple(bounded = false, radius = 32.dp),
                                        onClick = {
                                            doHaptic()
                                            onAvatarClick()
                                        },
                                        onLongClick = onAvatarLongClick
                                    )
                                else Modifier
                            )
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                } else if (leadingIcon != null) {
                    RillIconBox(
                        icon = leadingIcon,
                        iconContainerColor = iconContainerColor,
                        iconBgContainerColor = iconBgContainerColor
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(end = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.bodyLarge,
                        lineHeight = MaterialTheme.typography.bodyMedium.lineHeight,
                        maxLines = if (isExpanded) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.animateContentSize(
                            animationSpec = spring()
                        )
                    )
                    AnimatedVisibility(
                        visible = !isExpanded,
                        enter = expandVertically(
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            expandFrom = Alignment.Bottom
                        ) + fadeIn(animationSpec = tween(180, delayMillis = 40)),
                        exit = shrinkVertically(
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            shrinkTowards = Alignment.Bottom
                        ) + fadeOut(animationSpec = tween(150)),
                        label = "supportingVisibility"
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (supportingIcon != null) {
                                Icon(
                                    supportingIcon, null,
                                    tint = supportingIconColor,
                                    modifier = Modifier.size(MaterialTheme.typography.bodyLarge.fontSize.value.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }

                            if (supporting != null) {
                                Text(
                                    text = supporting,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = supportingTextColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Icon(
                    imageVector = if (directCall) Icons.Outlined.Info else Icons.Outlined.Phone, null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(28.dp)
                        .scale(scaleCall)
                        .combinedClickable(
                            interactionSource = interactionSourceCall,
                            indication = ripple(bounded = false, radius = 28.dp),
                            onClick = {
                                doHaptic()
                                if (directCall) { isExpanded = !isExpanded } else onCallClick()
                            },
                            onLongClick = if (!selectionMode) onAvatarLongClick else onLongClick
                        )
                )
                Spacer(modifier = Modifier.width(6.dp))
            }

            AnimatedVisibility(
                visible = isExpanded && !isSelected,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                val subItems = remember(log) {
                    log.subLogs.ifEmpty { listOf(log) }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 16.dp)
                ) {
                    subItems.forEach { subLog ->
                        val subIcon = when (subLog.type) {
                            CallLog.Calls.INCOMING_TYPE -> Icons.AutoMirrored.Filled.CallReceived
                            CallLog.Calls.OUTGOING_TYPE -> Icons.AutoMirrored.Filled.CallMade
                            CallLog.Calls.MISSED_TYPE   -> Icons.AutoMirrored.Filled.CallMissed
                            CallLog.Calls.REJECTED_TYPE -> Icons.AutoMirrored.Filled.CallMissed
                            CallLog.Calls.BLOCKED_TYPE  -> Icons.Filled.Block
                            else                        -> Icons.Default.Call
                        }
                        val subColor = when (subLog.type) {
                            CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.primary
                        }
                        val subTypeLabel = when (subLog.type) {
                            CallLog.Calls.INCOMING_TYPE -> stringResource(R.string.incoming)
                            CallLog.Calls.OUTGOING_TYPE -> stringResource(R.string.outgoing)
                            CallLog.Calls.MISSED_TYPE   -> stringResource(R.string.missed)
                            CallLog.Calls.REJECTED_TYPE -> stringResource(R.string.rejected)
                            CallLog.Calls.BLOCKED_TYPE  -> stringResource(R.string.blocked)
                            else                        -> stringResource(R.string.call)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = subIcon,
                                contentDescription = null,
                                tint = subColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            val simLabel = if (showSimLabel && subLog.simLabel != null) " • " + subLog.simLabel else ""
                            Text(
                                text = simLabel + subTypeLabel,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = subColor
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = context.formatDate(subLog.date, true),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (subLog.duration > 0) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "(${android.text.format.DateUtils.formatElapsedTime(subLog.duration)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    RillExpressiveCard(
                        shape = MaterialTheme.shapes.large
                    ) {
                        TileMoreItem(
                            headline = stringResource(R.string.details),
                            leadingIcon = Icons.Outlined.Info,
                            onClick = {
                                doHaptic()
                                onClick()
                            }
                        )
                        TileMoreItem(
                            headline = stringResource(R.string.show_full_history),
                            leadingIcon = Icons.Rounded.History,
                            onClick = onShowHistory
                        )
                        TileMoreItem(
                            headline = stringResource(R.string.lookup),
                            leadingIcon = Icons.Rounded.TravelExplore,
                            onClick = {
                                doHaptic()
                                context.launchInternetSearch(log.number)
                            }
                        )
                        if (log.contactId == null && onAddClick != null) TileMoreItem(
                            headline = stringResource(R.string.add_contact),
                            leadingIcon = Icons.Rounded.PersonAdd,
                            onClick = onAddClick
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TileMoreItem(
    headline: String,
    leadingIcon: ImageVector,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.98f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "ListItemScale"
    )

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(cardCornerExtraSmall),
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale),
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(1f)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = onClick,
                )
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RillIconBox(
                icon = leadingIcon,
                iconContainerColor = MaterialTheme.colorScheme.onSurface,
                iconBgContainerColor = MaterialTheme.colorScheme.surface,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                modifier = Modifier.weight(1f),
                text = headline,
                style = MaterialTheme.typography.bodyLarge,
                lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CallLogListItemSimple(
    headline: String,
    supporting: String? = null,
    leadingIcon: ImageVector? = null,
    iconContainerColor: Color? = null,
    iconBgContainerColor: Color? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    isMenuOpen: Boolean = false,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    matchingRecording: RecordingItem? = null,
    onRecordingClick: ((RecordingItem) -> Unit)? = null,
) {
    val context = LocalContext.current
    val prefs = koinInject<PreferenceManager>()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isMenuOpen) 0.97f else if (isPressed) 0.95f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "ListItemScale"
    )

    Surface(
        color = if (selected) cardColorSelected else cardColor,
        shape = RoundedCornerShape(cardCornerExtraSmall),
        modifier = modifier
            .fillMaxWidth()
            .scale(scale),
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = {
                        doHapticIfNeed(context, prefs)
                        onClick()
                    },
                    onLongClick = onLongClick
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected) {
                RillIconBox(
                    icon = Icons.Rounded.Check,
                    iconContainerColor = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(16.dp))
            } else if (leadingIcon != null) {
                RillIconBox(
                    icon = leadingIcon,
                    iconContainerColor = iconContainerColor,
                    iconBgContainerColor = iconBgContainerColor
                )
                Spacer(modifier = Modifier.width(16.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.bodyLarge,
//                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (supporting != null) {
                    Text(
                        text = supporting,
                        style = MaterialTheme.typography.bodyMedium,
                        color = iconContainerColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (matchingRecording != null && onRecordingClick != null) {
                val interactionSourceRecording = remember { MutableInteractionSource() }
                Spacer(modifier = Modifier.width(12.dp))
                Icon(
                    Icons.Rounded.PlayCircle, stringResource(R.string.recording),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(24.dp)
                        .combinedClickable(
                            interactionSource = interactionSourceRecording,
                            indication = ripple(
                                bounded = false,
                                radius = 24.dp
                            ),
                            onClick = {
                                doHapticIfNeed(context, prefs)
                                onRecordingClick(matchingRecording)
                            }
                        )
                )
            } else Spacer(modifier = Modifier.width(6.dp))
        }
    }
}

// Heading for Settings
@Composable
fun HeadlineText(
    text: String,
    maxLines: Int = 2,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    @SuppressLint("ModifierParameter") modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
//        fontWeight = FontWeight.SemiBold,
        maxLines = maxLines,
        overflow = overflow,
        modifier = modifier
    )
}

// Supporting for Settings
@Composable
fun SupportingText(
    text: String,
    color: Color? = null,
    maxLines: Int = Int.MAX_VALUE,
    @SuppressLint("ModifierParameter") modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = color ?: MaterialTheme.colorScheme.onSurfaceVariant.copy(0.8f),
        lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RillListItem(
    headline: String? = null,
    supporting: String? = null,
    supportingColor: Color? = null,
    annotated: AnnotatedString? = null,
    leadingIcon: ImageVector? = null,
    shape: Shape = CircleShape,
    leadingImageBitmap: ImageBitmap? = null,
    iconContainerColor: Color? = null,
    iconBgContainerColor: Color? = null,
    trailingIcon: ImageVector? = null,
    preTrailingIcon: ImageVector? = null,
    avatarName: String? = null,
    photoUri: String? = null,
    onClick: () -> Unit,
    onAvatarClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    isMenuOpen: Boolean = false,
    modifier: Modifier = Modifier,
    modifierLeadingIcon: Modifier = Modifier,
    modifierTrailingIcon: Modifier = Modifier.size(20.dp),
    modifierPreTrailingIcon: Modifier = Modifier.size(20.dp),
    paddingVertical: Dp = 14.dp,
    trailingContent: (@Composable RowScope.() -> Unit)? = null
) {
    val context = LocalContext.current
    val prefs = koinInject<PreferenceManager>()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isMenuOpen) 0.97f else if (isPressed) 0.95f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "ListItemScale"
    )

    Surface(
        color = cardColor,
        shape = RoundedCornerShape(cardCornerExtraSmall),
        modifier = modifier
            .fillMaxWidth()
            .scale(scale),
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = {
                        doHapticIfNeed(context, prefs)
                        onClick()
                    },
                    onLongClick = onLongClick
                )
                .padding(horizontal = 16.dp, vertical = paddingVertical),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (avatarName != null || photoUri != null) {
                RillAvatar(
                    name = avatarName ?: "",
                    photoUri = photoUri,
                    modifier = Modifier
                        .size(48.dp)
                        .then(
                            if (onAvatarClick != null)
                                Modifier.combinedClickable(onClick = {
                                    doHapticIfNeed(context, prefs)
                                    onAvatarClick()
                                })
                            else Modifier
                        )
                )
                Spacer(modifier = Modifier.width(16.dp))
            } else if (leadingIcon != null) {
                RillIconBox(
                    icon = leadingIcon,
                    iconContainerColor = iconContainerColor,
                    iconBgContainerColor = iconBgContainerColor,
                    shape = shape,
                    modifier = modifierLeadingIcon
                )
                Spacer(modifier = Modifier.width(16.dp))
            } else if (leadingImageBitmap != null) {
                Image(
                    bitmap = leadingImageBitmap,
                    contentDescription = null,
                    modifier = modifierLeadingIcon
                        .size(44.dp)
                        .clip(CircleShape)
                )
                Spacer(modifier = Modifier.width(16.dp))
            } else {
                Spacer(modifier = Modifier.width(8.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (headline != null) {
                    HeadlineText(text = headline)
                }
                if (supporting != null) {
                    SupportingText(
                        text = supporting,
                        color = supportingColor
                    )
                }
                if (annotated != null) {
                    Text(
                        text = annotated,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.8f),
                        lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
//                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (preTrailingIcon != null) {
                Spacer(modifier = Modifier.width(12.dp))
                Icon(
                    preTrailingIcon, null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = modifierPreTrailingIcon
                )
            }

            if (trailingIcon != null) {
                Spacer(modifier = Modifier.width(12.dp))
                Icon(
                    trailingIcon, null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = modifierTrailingIcon
                )
            }
            if (trailingContent != null) {
                Spacer(modifier = Modifier.width(8.dp))
                trailingContent()
            }
        }
    }
}

// Switch List Item

@Composable
fun RillSwitchListItem(
    headline: String,
    supporting: String? = null,
    leadingIcon: ImageVector? = null,
    leadingImageBitmap: ImageBitmap? = null,
    iconContainerColor: Color? = null,
    iconBgContainerColor: Color? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    val prefs = koinInject<PreferenceManager>()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "SwitchItemScale"
    )

    Surface(
        enabled = enabled,
        onClick = {
            doHapticIfNeed(context, prefs)
            onCheckedChange(!checked)
        },
        shape = RoundedCornerShape(cardCornerExtraSmall),
        color = cardColor, //Color.Transparent,
        modifier = modifier
            .fillMaxWidth()
            .scale(scale),
        shadowElevation = 0.dp,
        interactionSource = interactionSource
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                RillIconBox(
                    icon = leadingIcon,
                    iconContainerColor = iconContainerColor,
                    iconBgContainerColor = iconBgContainerColor
                )
                Spacer(modifier = Modifier.width(16.dp))
            } else if (leadingImageBitmap != null) {
                Image(
                    bitmap = leadingImageBitmap,
                    contentDescription = null,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                )
                Spacer(modifier = Modifier.width(16.dp))
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HeadlineText(text = headline)
                if (supporting != null) {
                    SupportingText(text = supporting)
                }
            }

            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = checked && enabled,
                onCheckedChange = {
                    doHapticIfNeed(context, prefs)
                    onCheckedChange(it)
                },
                enabled = enabled,
//                colors = SwitchDefaults.colors(
//                    checkedThumbColor = MaterialTheme.colorScheme.primary,
//                    checkedTrackColor = MaterialTheme.colorScheme.primaryContainer,
//                    uncheckedThumbColor = MaterialTheme.colorScheme.outline,
//                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
//                )
            )
        }
    }
}

@Composable
fun RillSwitchListItem(
    headline: String,
    supporting: String? = null,
    supportingColor: Color? = null,
    leadingIcon: ImageVector? = null,
    iconContainerColor: Color? = null,
    iconBgContainerColor: Color? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    val prefs = koinInject<PreferenceManager>()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "SwitchItemScale"
    )
//    val alpha = if (checked) 1f else 0.6f

    Surface(
        onClick = {
            doHapticIfNeed(context, prefs)
            onClick()
        },
        shape = RoundedCornerShape(cardCornerExtraSmall),
        color = cardColor,
        modifier = modifier
            .fillMaxWidth()
            .scale(scale),
        shadowElevation = 0.dp,
        interactionSource = interactionSource,
        enabled = enabled
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                RillIconBox(
                    icon = leadingIcon,
                    iconContainerColor = iconContainerColor,
                    iconBgContainerColor = iconBgContainerColor,
//                    modifier = Modifier.alpha(alpha)
                )
                Spacer(modifier = Modifier.width(16.dp))
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HeadlineText(
                    text = headline,
//                    modifier = Modifier.alpha(alpha)
                )
                if (supporting != null) {
                    SupportingText(
                        text = supporting,
                        color = supportingColor
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                Icons.Default.ChevronRight, null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
//                modifier = Modifier.size(20.dp).alpha(alpha)
            )
            Spacer(modifier = Modifier.width(6.dp))
            VerticalDivider(thickness = 1.dp, modifier = Modifier.height(38.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = checked && enabled,
                onCheckedChange = {
                    doHapticIfNeed(context, prefs)
                    onCheckedChange(it)
                },
                enabled = enabled,
//                colors = SwitchDefaults.colors(
//                    checkedThumbColor = MaterialTheme.colorScheme.primary,
//                    checkedTrackColor = MaterialTheme.colorScheme.primaryContainer,
//                    uncheckedThumbColor = MaterialTheme.colorScheme.outline,
//                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
//                )
            )
        }
    }
}

@Composable
fun RillSelectListItem(
    headline: String,
    supporting: String? = null,
    leadingIcon: ImageVector? = null,
    iconContainerColor: Color? = null,
    iconBgContainerColor: Color? = null,
    trailingIcon: ImageVector? = null,
    options: List<Pair<String, Int>>,
    selectedValue: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs = koinInject<PreferenceManager>()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "SelectItemScale"
    )
    var showSelectionScreen by remember { mutableStateOf(false) }
    val currentOption = remember(selectedValue, options) {
        options.find { it.second == selectedValue }?.first ?: options.firstOrNull()?.first ?: ""
    }

    Surface(
        onClick = {
            doHapticIfNeed(context, prefs)
            showSelectionScreen = true
        },
        shape = RoundedCornerShape(cardCornerExtraSmall),
        color = cardColor,
        modifier = modifier
            .fillMaxWidth()
            .scale(scale),
        shadowElevation = 0.dp,
        interactionSource = interactionSource
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                RillIconBox(
                    icon = leadingIcon,
                    iconContainerColor = iconContainerColor,
                    iconBgContainerColor = iconBgContainerColor
                )
                Spacer(modifier = Modifier.width(16.dp))
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HeadlineText(text = headline)
                val displaySupporting = supporting ?: currentOption
                if (displaySupporting.isNotBlank()) {
                    SupportingText(text = displaySupporting)
                }
            }

            if (trailingIcon != null) {
                Spacer(modifier = Modifier.width(12.dp))
                Icon(
                    trailingIcon, null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }

    if (showSelectionScreen) {
        RillSelectionDialog(
            onDismissRequest = { showSelectionScreen = false },
            title = headline,
            icon = leadingIcon,
            iconContainerColor = iconContainerColor,
            iconBgContainerColor = iconBgContainerColor,
            items = options,
            itemLabel = { it.first },
            onItemSelected = { onValueChange(it.second) },
            isSelected = { it.second == selectedValue }
        )
    }
}

@Composable
fun RillSliderListItem(
    headline: String,
    supporting: String,
    leadingIcon: ImageVector? = null,
    iconContainerColor: Color? = null,
    iconBgContainerColor: Color? = null,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    onValueClick: ((Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
    modifierLeadingIcon: Modifier = Modifier,
) {
    val stepSize = remember(valueRange, steps) {
        if (steps > 0) {
            (valueRange.endInclusive - valueRange.start) / (steps + 1)
        } else {
            1f
        }
    }

    fun adjustValue(delta: Float) {
        val newValue = (value + delta).coerceIn(valueRange.start, valueRange.endInclusive)
        if (newValue != value) {
            onValueChange(newValue)
            onValueChangeFinished()
        }
    }

    Surface(
        shape = RoundedCornerShape(cardCornerExtraSmall),
        color = cardColor, //Color.Transparent,
        modifier = modifier
            .fillMaxWidth(),
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .padding(start = 16.dp)
                .padding(top = 8.dp, bottom = 8.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                RillIconBox(
                    icon = leadingIcon,
                    iconContainerColor = iconContainerColor,
                    iconBgContainerColor = iconBgContainerColor,
                    modifier = modifierLeadingIcon
                )
                Spacer(modifier = Modifier.width(16.dp))
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.padding(end = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HeadlineText(
                        text = headline,
                        modifier = Modifier.weight(1f)
                    )

                    AutoRepeatIconButton(
                        onRepeat = { adjustValue(-stepSize) },
                        enabled = value > valueRange.start,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "Decrease",
                            tint = if (value > valueRange.start)
                                MaterialTheme.colorScheme.primary
                            else
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        )
                    }
                    Text(
                        text = supporting,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                        lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                        modifier = Modifier
                            .then(
                                if (onValueClick != null) Modifier.clickable(
                                    indication = ripple(bounded = false, radius = 32.dp),
                                    interactionSource = null,
                                ) { onValueClick(value) } else Modifier
                            )
                    )
                    AutoRepeatIconButton(
                        onRepeat = { adjustValue(+stepSize) },
                        enabled = value < valueRange.endInclusive,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Increase",
                            tint = if (value < valueRange.endInclusive)
                                MaterialTheme.colorScheme.primary
                            else
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        )
                    }
                }
                Slider(
                    value = value,
                    onValueChange = onValueChange,
                    valueRange = valueRange,
                    steps = steps,
                    onValueChangeFinished = onValueChangeFinished,
                    modifier = Modifier.fillMaxWidth().padding(end = 16.dp)
                )
            }
        }
    }
}

@Composable
private fun AutoRepeatIconButton(
    onRepeat: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val currentOnRepeat by rememberUpdatedState(onRepeat)
    val scope = rememberCoroutineScope()

    var repeatJob by remember { mutableStateOf<Job?>(null) }
    var didRepeat by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { repeatJob?.cancel() }
    }

    IconButton(
        onClick = {
            if (!didRepeat) currentOnRepeat()
            didRepeat = false
        },
        enabled = enabled,
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                didRepeat = false

                repeatJob?.cancel()
                repeatJob = scope.launch {
                    delay(400.milliseconds)
                    didRepeat = true
                    while (isActive) {
                        currentOnRepeat()
                        delay(60.milliseconds)
                    }
                }

                waitForUpOrCancellation()
                repeatJob?.cancel()
                repeatJob = null
            }
        }
    ) { content() }
}

@Composable
fun RillFilterChip(
    label: String,
    selected: Boolean,
    onClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "chipColor"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurface,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "chipLabelColor"
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.04f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "chipScale"
    )
    FilterChip(
        modifier = modifier.scale(scale),
        selected = selected,
        onClick = { onClick(label) },
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        },
        shape = MaterialTheme.shapes.largeIncreased,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = containerColor,
            labelColor = labelColor,
            selectedContainerColor = containerColor,
            selectedLabelColor = labelColor
        ),
        elevation = FilterChipDefaults.filterChipElevation(elevation = 0.dp),
        leadingIcon = leadingIcon,
    )
}

// Scroll Animated Item

/** Wraps a list item with a scroll-in fade+slide animation when enabled in preferences. */
@Composable
fun RillScrollAnimatedItem(
    delayMs: Long = 0L,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val prefs = koinInject<PreferenceManager>()
    // Must be keyed on settingsVersion so toggling the setting in InterfaceScreen updates immediately.
    val settingsVersion by prefs.settingsChanged.collectAsStateWithLifecycle()
    val scrollAnimEnabled = remember(settingsVersion) { prefs.getBoolean(PreferenceManager.KEY_SCROLL_ANIMATION, false) }

    if (scrollAnimEnabled) {
        // Fresh key on composition entry ensures the entrance animation replays on scroll-back.
        val animKey = remember { Any() }
        key(animKey) {
            RillAnimatedSection(delayMs = delayMs, modifier = modifier, content = content)
        }
    } else {
        Box(modifier = modifier) { content() }
    }
}

/** FAB that optionally renders a frosted-glass background blur when useBlur is true. */
@Composable
fun RillBlurFab(
    onClick: () -> Unit,
    shape: RoundedCornerShape,
    useBlur: Boolean,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    if (useBlur) {
        FloatingActionButton(
            onClick = onClick,
            containerColor = containerColor,
            contentColor = contentColor,
            shape = shape,
            elevation = FloatingActionButtonDefaults.elevation(0.dp),
            modifier = modifier
        ) { content() }
    } else {
        FloatingActionButton(
            onClick = onClick,
            containerColor = containerColor,
            contentColor = contentColor,
            shape = shape,
            elevation = FloatingActionButtonDefaults.elevation(0.dp),
            modifier = modifier
        ) { content() }
    }
}

@Composable
fun ColorSwatch(
    color: Color?,
    label: String?,
    selected: Boolean,
    selectedColor: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit
) {
    val borderColor = if (selected) {
        selectedColor
    } else {
        color?.darken() ?: MaterialTheme.colorScheme.outlineVariant
    }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val cornerRadius by animateDpAsState(
        targetValue = if (isPressed || selected) 12.dp else 50.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "ButtonShape"
    )

    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(cornerRadius))
            .background(color ?: MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(if (selected) 3.dp else 2.dp, borderColor, RoundedCornerShape(cornerRadius))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick, interactionSource = interactionSource),
        contentAlignment = Alignment.Center
    ) {
        if (color == null) {
            Text(
                text = "A",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = label,
                tint = if (color.luminance() > 0.5f) Color.Black else Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SupportProjectItem(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = koinInject<PreferenceManager>()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "ListItemScale"
    )

    Surface(
        color = MaterialTheme.colorScheme.customColors.colorPurple.copy(0.9f), //cardColor,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier
            .fillMaxWidth()
            .scale(scale),
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = {
                        if (prefs.getBoolean(PreferenceManager.KEY_APP_HAPTICS, true)) {
                            performAppHaptic(
                                context,
                                prefs.getString(PreferenceManager.KEY_APP_HAPTICS_STRENGTH, "light") ?: "light",
                                prefs.getFloat(PreferenceManager.KEY_HAPTICS_CUSTOM_INTENSITY, 0.5f)
                            )
                        }
                        onClick()
                    },
                )
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.Top
        ) {
            var appeared by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { appeared = true }
            val iconScale by animateFloatAsState(
                targetValue = if (appeared) 1f else 0.5f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "iconScale"
            )
            val iconAlpha by animateFloatAsState(
                targetValue = if (appeared) 1f else 0f,
                animationSpec = tween(250),
                label = "iconAlpha"
            )

            Surface(
                modifier = Modifier
                    .size(44.dp)
                    .scale(iconScale)
                    .alpha(iconAlpha),
                shape = RoundedCornerShape(14.dp),
                color = Color.White,
                shadowElevation = 0.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        ImageVector.vectorResource(id = R.drawable.ic_plus_support), null,
                        tint = MaterialTheme.colorScheme.customColors.colorDarkPurple,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(16.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .wrapContentHeight(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val isFoss = isFoss()
                Text(
                    modifier = Modifier.graphicsLayer { alpha = 0.999f }, // Forces Compose to render the text on a separate layer to which the MIUI 12 inversion does not apply
                    text = if (!isFoss) stringResource(R.string.project_support)
                            else stringResource(R.string.support_development),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.customColors.colorDarkPurple,
                    lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    modifier = Modifier.graphicsLayer { alpha = 0.999f }, // Forces Compose to render the text on a separate layer to which the MIUI 12 inversion does not apply
                    text = if (!isFoss) stringResource(R.string.project_support_summary)
                            else stringResource(R.string.support_development_description3),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.customColors.colorDarkPurple,
                    lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@SuppressLint("SuspiciousModifierThen")
@Composable
fun Modifier.shake(enabled: Boolean, onAnimationFinish: () -> Unit): Modifier = then(
    composed(
        factory = {
            val distance by animateFloatAsState(
                targetValue = if (enabled) 12f else 0f,
                animationSpec = repeatable(
                    iterations = 3,
                    animation = tween(durationMillis = 70, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                finishedListener = { onAnimationFinish.invoke() }, label = ""
            )

            Modifier.graphicsLayer {
                translationX = if (enabled) distance else 0f
            }
        },
        inspectorInfo = debugInspectorInfo {
            name = "shake"
            properties["enabled"] = enabled
        }
    )
)
