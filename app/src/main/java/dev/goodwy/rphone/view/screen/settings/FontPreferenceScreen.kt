package dev.goodwy.rphone.view.screen.settings

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import dev.goodwy.core.controller.util.PreferenceManager
import dev.goodwy.rphone.view.components.RillAnimatedSection
import dev.goodwy.rphone.view.components.RillExpressiveCard
import dev.goodwy.rphone.view.theme.*
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import android.os.Build
import android.view.Surface
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.LayoutDirection
import dev.goodwy.core.R
import dev.goodwy.rphone.cardCornerExtraSmall
import dev.goodwy.rphone.view.components.NavigationIcon
import dev.goodwy.rphone.view.components.RillDialog
import dev.goodwy.rphone.view.components.RillSliderListItem
import dev.goodwy.rphone.view.components.Title
import dev.goodwy.rphone.view.components.doHapticIfNeed
import dev.goodwy.rphone.view.theme.MyColors.cardColor
import java.io.File
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ramcosta.composedestinations.generated.destinations.DonateScreenDestination
import dev.goodwy.core.view.theme.AppFontConstants
import dev.goodwy.core.view.theme.AppFontHelper
import dev.goodwy.core.view.theme.AppFontItem
import dev.goodwy.core.view.theme.BuiltInAppFonts
import dev.goodwy.core.view.theme.customColors
import dev.goodwy.rphone.bottomBarHeight
import dev.goodwy.rphone.controller.PurchaseHelper
import dev.goodwy.rphone.controller.util.toast
import dev.goodwy.rphone.view.components.SupportProjectItem
import dev.goodwy.rphone.view.components.shake
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@SuppressLint("LocalContextGetResourceValueCall")
@Destination<RootGraph>
@Composable
fun FontPreferenceScreen(
    navigator: DestinationsNavigator
) {
    val context = LocalContext.current
    val prefs: PreferenceManager = koinInject()
    val settingsState by prefs.settingsChanged.collectAsState()
    val scope = rememberCoroutineScope()

    val savedFontValue = remember(settingsState) {
        prefs.getString(PreferenceManager.KEY_CUSTOM_FONT_PATH, AppFontConstants.FONT_ID_SYSTEM)
            ?: AppFontConstants.FONT_ID_SYSTEM
    }

    var selectedFontId by remember(savedFontValue) {
        mutableStateOf(savedFontValue.ifEmpty { AppFontConstants.FONT_ID_SYSTEM })
    }

    var fontSizeScale by remember(settingsState) {
        mutableFloatStateOf(prefs.getFloat(PreferenceManager.KEY_CUSTOM_FONT_SIZE, 1.0f))
    }

    var inspectingFontItem by remember { mutableStateOf<AppFontItem?>(null) }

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

    val fontPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null && isPro) {
            scope.launch {
                try {
                    val fontFile = File(context.filesDir, "custom_font.ttf")
                    val tempFile = File(context.cacheDir, "custom_font_tmp.ttf")
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        val inputStream = context.contentResolver.openInputStream(uri)
                            ?: throw IllegalStateException("Unable to open selected file")
                        inputStream.use { input ->
                            tempFile.outputStream().use { output -> input.copyTo(output) }
                        }
                        if (!tempFile.exists() || tempFile.length() == 0L) {
                            throw IllegalStateException("Selected font file is empty")
                        }
                        android.graphics.Typeface.createFromFile(tempFile)
                        tempFile.copyTo(fontFile, overwrite = true)
                        tempFile.delete()
                    }
                    prefs.setString(PreferenceManager.KEY_CUSTOM_FONT_PATH, fontFile.absolutePath)
                    selectedFontId = fontFile.absolutePath
                    context.toast(context.getString(R.string.custom_font_loaded))
                } catch (e: Exception) {
                    context.toast(context.getString(R.string.custom_font_load_failed, e.localizedMessage ?: ""))
                }
            }
        }
    }

    val customFile = remember(settingsState) {
        val file = File(context.filesDir, "custom_font.ttf")
        if (file.exists()) file else null
    }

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
    Scaffold(
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.systemBars.only(
                    if (isRotation90) WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                    else WindowInsetsSides.Top
                ),
                title = { Title(stringResource(R.string.font_settings_title)) },
                navigationIcon = {
                    NavigationIcon(onClick = { navigator.navigateUp() })
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { padding ->
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

        Box(
            modifier = Modifier
                .padding(top = padding.calculateTopPadding())
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 24.dp + navBarBottom),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (!isPro && proCheckDone) {
                    RillAnimatedSection(delayMs = 30L) {
                        SupportProjectItem(
                            modifier = Modifier.shake(enabledShake) { enabledShake = false },
                            onClick = { navigator.navigate(DonateScreenDestination) }
                        )
                    }
                }

                RillAnimatedSection(delayMs = 60L) {
                    Column {
                        RillExpressiveCard {
                            RillSliderListItem(
                                headline = stringResource(R.string.font_size),
                                supporting = "${(fontSizeScale * 100).roundToInt()}%",
                                leadingIcon = Icons.Rounded.FormatSize,
                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkCyan,
                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorCyan,
                                value = fontSizeScale,
                                valueRange = 0.8f..1.4f,
                                steps = 11,
                                onValueChange = { fontSizeScale = it },
                                onValueChangeFinished = {
                                    prefs.setFloat(PreferenceManager.KEY_CUSTOM_FONT_SIZE, fontSizeScale)
                                },
                                onValueClick = {
                                    fontSizeScale = 1.0f
                                    prefs.setFloat(PreferenceManager.KEY_CUSTOM_FONT_SIZE, fontSizeScale)
                                }
                            )
                        }
                    }
                }

                RillAnimatedSection(delayMs = 90L) {
                    Column {
                        SettingsSectionLabel(stringResource(R.string.fonts_section_label))
                        RillExpressiveCard {
                            BuiltInAppFonts.forEachIndexed { _, fontItem ->
                                val isSelected = (selectedFontId == fontItem.id) ||
                                        (fontItem.id == AppFontConstants.FONT_ID_SYSTEM &&
                                                (selectedFontId.isEmpty() || selectedFontId == "system" || (selectedFontId.startsWith("/") && !File(selectedFontId).exists())))

                                val targetBg = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                } else {
                                    cardColor
                                }
                                val animatedBg by animateColorAsState(targetBg, label = "fontItemBg")

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(cardCornerExtraSmall))
                                        .background(animatedBg)
                                        .clickable {
                                            doHapticIfNeed(context, prefs)
                                            selectedFontId = fontItem.id
                                            val pathToSave = if (fontItem.id == AppFontConstants.FONT_ID_SYSTEM) {
                                                null
                                            } else {
                                                fontItem.id
                                            }
                                            prefs.setString(PreferenceManager.KEY_CUSTOM_FONT_PATH, pathToSave)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = {
                                            doHapticIfNeed(context, prefs)
                                            inspectingFontItem = fontItem
                                        },
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Info,
                                            contentDescription = stringResource(R.string.font_info_content_description, fontItem.name),
                                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Spacer(Modifier.width(8.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = fontItem.name,
                                            fontFamily = fontItem.fontFamily,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${fontItem.styleTag} • ${fontItem.designer.split(",").firstOrNull() ?: fontItem.designer}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(Modifier.width(8.dp))

                                    RadioButton(
                                        selected = isSelected,
                                        onClick = {
                                            doHapticIfNeed(context, prefs)
                                            selectedFontId = fontItem.id
                                            val pathToSave = if (fontItem.id == AppFontConstants.FONT_ID_SYSTEM) {
                                                null
                                            } else {
                                                fontItem.id
                                            }
                                            prefs.setString(PreferenceManager.KEY_CUSTOM_FONT_PATH, pathToSave)
                                        }
                                    )
                                }
                            }

                            val isCustomFileActive = customFile != null && selectedFontId == customFile.absolutePath
                            Row(
                                modifier = Modifier
                                    .alpha(if (isPro) 1f else 0.6f)
                                    .clickable {
                                        doHapticIfNeed(context, prefs)
                                        if (isPro) {
                                            if (customFile != null) {
                                                selectedFontId = customFile.absolutePath
                                                prefs.setString(PreferenceManager.KEY_CUSTOM_FONT_PATH, customFile.absolutePath)
                                            } else {
                                                fontPickerLauncher.launch(arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream", "*/*"))
                                            }
                                        } else {
                                            enabledShake = true
                                            showSnackbar = true
                                            scope.launch {
                                                delay(3000.milliseconds)
                                                showSnackbar = false
                                            }
                                        }
                                    }
                                    .heightIn(68.dp)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(cardCornerExtraSmall))
                                    .background(
                                        if (isCustomFileActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                        else cardColor
                                    )
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        doHapticIfNeed(context, prefs)
                                        if (isPro) {
                                            fontPickerLauncher.launch(arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream", "*/*"))
                                        } else {
                                            enabledShake = true
                                            showSnackbar = true
                                            scope.launch {
                                                delay(3000.milliseconds)
                                                showSnackbar = false
                                            }
                                        }
                                    },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        Icons.Default.FolderOpen,
                                        contentDescription = stringResource(R.string.custom_font_pick_file),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }

                                Spacer(Modifier.width(8.dp))

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                ) {
                                    if (customFile != null) {
                                        val customFontFamily: FontFamily =
                                            remember(customFile.absolutePath) {
                                                AppFontHelper.resolveFontFamily(customFile.absolutePath)
                                            }
                                        Text(
                                            text = stringResource(R.string.custom_font),
                                            fontFamily = customFontFamily,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (isCustomFileActive) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isCustomFileActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                    } else {
                                        Text(
                                            text = stringResource(R.string.custom_font),
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Text(
                                        text = if (customFile != null) customFile.name else stringResource(R.string.custom_font_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (customFile != null) {
                                    IconButton(
                                        onClick = {
                                            doHapticIfNeed(context, prefs)
                                            customFile.delete()
                                            selectedFontId = AppFontConstants.FONT_ID_SYSTEM
                                            prefs.setString(PreferenceManager.KEY_CUSTOM_FONT_PATH, null)
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            ImageVector.vectorResource(id = R.drawable.ic_delete),
                                            contentDescription = stringResource(R.string.custom_font_delete),
                                            tint = color_call_end
                                        )
                                    }

                                    RadioButton(
                                        selected = isCustomFileActive,
                                        onClick = {
                                            doHapticIfNeed(context, prefs)
                                            if (isPro) {
                                                selectedFontId = customFile.absolutePath
                                                prefs.setString(PreferenceManager.KEY_CUSTOM_FONT_PATH, customFile.absolutePath)
                                            } else {
                                                enabledShake = true
                                                showSnackbar = true
                                                scope.launch {
                                                    delay(3000.milliseconds)
                                                    showSnackbar = false
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                SettingsBottomPadding()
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
                        .navigationBarsPadding(),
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

    inspectingFontItem?.let { fontItem ->
        FontInfoLicenseDialog(
            fontItem = fontItem,
            onDismiss = { inspectingFontItem = null }
        )
    }
}

@SuppressLint("LocalContextGetResourceValueCall")
@Composable
fun FontInfoLicenseDialog(
    fontItem: AppFontItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val prefs = koinInject<PreferenceManager>()
    var showFullLicense by remember { mutableStateOf(false) }

    RillDialog(
        onDismissRequest = onDismiss,
        title = fontItem.name,
        subtitle = fontItem.styleTag,
        icon = Icons.Outlined.Info,
        iconContainerColor = MaterialTheme.colorScheme.onPrimaryContainer,
        iconBgContainerColor = MaterialTheme.colorScheme.primaryContainer,
        confirmButton = {
            TextButton(onClick = {
                doHapticIfNeed(context, prefs)
                onDismiss()
            }) {
                Text(stringResource(R.string.close))
            }
        },
        dismissButton = {
            if (fontItem.upstreamUrl.isNotEmpty() && fontItem.upstreamUrl.startsWith("http")) {
                TextButton(onClick = {
                    doHapticIfNeed(context, prefs)
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, fontItem.upstreamUrl.toUri())
                        context.startActivity(intent)
                    } catch (_: Exception) {}
                }) {
                    Text(stringResource(R.string.font_info_view_upstream))
                }
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Designer
            Column {
                Text(
                    text = stringResource(R.string.font_info_designer_label),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = fontItem.designer,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = MaterialTheme.typography.bodySmall.lineHeight
                )
            }

            // About
            Column {
                Text(
                    text = stringResource(R.string.font_info_about_label),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = fontItem.about,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 15.sp
                )
            }

            // License
            Column {
                Text(
                    text = stringResource(R.string.font_info_license_label),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(2.dp))

                Text(
                    text = fontItem.copyrightNotice,
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = MaterialTheme.typography.bodyMedium.fontSize,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = fontItem.licenseName,
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = MaterialTheme.typography.bodyMedium.fontSize,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            doHapticIfNeed(context, prefs)
                            showFullLicense = !showFullLicense
                        },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (showFullLicense) stringResource(R.string.font_info_hide_license) else stringResource(R.string.font_info_show_license),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }

                AnimatedVisibility(visible = showFullLicense) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        doHapticIfNeed(context, prefs)
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.font_info_license_copied), fontItem.licenseText))
                                        context.toast(context.getString(R.string.font_info_license_copied))
                                    },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.copy), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Text(
                                text = fontItem.licenseText,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 12.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
