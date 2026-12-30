package dev.goodwy.rphone.view.screen.settings

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.AccessTimeFilled
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PeopleAlt
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import dev.goodwy.rphone.controller.util.BackupManager
import dev.goodwy.core.controller.util.PreferenceManager
import dev.goodwy.rphone.view.components.RillAnimatedSection
import dev.goodwy.rphone.view.components.RillExpressiveCard
import dev.goodwy.rphone.view.components.RillSwitchListItem
import com.ramcosta.composedestinations.generated.destinations.AutoBackupScreenDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import dev.goodwy.core.R
import dev.goodwy.rphone.cardCornerExtraSmall
import dev.goodwy.rphone.controller.PurchaseHelper
import dev.goodwy.rphone.controller.util.AutoBackupManager
import dev.goodwy.rphone.controller.util.BackupCrypto
import dev.goodwy.rphone.controller.util.BackupEncryptionMode
import dev.goodwy.rphone.controller.util.BackupKeystoreManager
import dev.goodwy.rphone.controller.util.BackupManager.getManualBackupEncryptionMode
import dev.goodwy.rphone.controller.util.BackupManager.setManualBackupEncryptionMode
import dev.goodwy.rphone.controller.util.ContactUtils.getAccountIcon
import dev.goodwy.rphone.controller.util.WrongPassphraseException
import dev.goodwy.rphone.controller.util.findFragmentActivity
import dev.goodwy.rphone.controller.util.getFileName
import dev.goodwy.rphone.controller.util.getFileSize
import dev.goodwy.rphone.controller.util.toast
import dev.goodwy.rphone.icons.background_replace
import dev.goodwy.rphone.view.components.BackupEncryptionModeDialog
import dev.goodwy.rphone.view.components.EnterBackupPassphraseDialog
import dev.goodwy.rphone.view.components.NavigationIcon
import dev.goodwy.rphone.view.components.RillIconBox
import dev.goodwy.rphone.view.components.RillListItem
import dev.goodwy.rphone.view.components.RillSettingsAnimatedVisibility
import dev.goodwy.rphone.view.components.SetBackupPassphraseDialog
import dev.goodwy.rphone.view.components.SupportingText
import dev.goodwy.rphone.view.components.Title
import dev.goodwy.rphone.view.components.backupEncryptionModeIcon
import dev.goodwy.rphone.view.components.backupEncryptionModeLabel
import dev.goodwy.rphone.view.components.doHapticIfNeed
import dev.goodwy.rphone.view.theme.MyColors.cardColor
import dev.goodwy.rphone.view.theme.color_call_button
import dev.goodwy.rphone.view.theme.color_call_end
import dev.goodwy.core.view.theme.customColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

private sealed class BackupScreenState {
    object Idle : BackupScreenState()
    object Creating : BackupScreenState()
    object Restoring : BackupScreenState()
    data class BackupSuccess(val path: String) : BackupScreenState()
    object RestoreSuccess : BackupScreenState()
    data class Error(val message: String) : BackupScreenState()
}

@SuppressLint("LocalContextGetResourceValueCall")
@Destination<RootGraph>
@Composable
fun BackupScreen(
    navigator: DestinationsNavigator,
    initialTab: Int = 0
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = koinInject<PreferenceManager>()
    val settingsState by prefs.settingsChanged.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(initialTab) }
    var screenState by remember { mutableStateOf<BackupScreenState>(BackupScreenState.Idle) }
    var autoBackupEnabled by remember(settingsState) { mutableStateOf(prefs.isAutoBackupEnabled()) }
    val folderUriStr = remember(settingsState) { prefs.getAutoBackupFolderUri() }
    val isFolderSet = !folderUriStr.isNullOrBlank()

    // Backup options state
    var backupSettings by remember { mutableStateOf(true) }
    var backupCallBackgrounds by remember { mutableStateOf(true) }
    var backupNotes by remember { mutableStateOf(true) }
    var backupContacts by remember { mutableStateOf(false) }
    var backupPrivateContacts by remember { mutableStateOf(false) }
    var backupCallLogs by remember { mutableStateOf(false) }
    var backupRecordings by remember { mutableStateOf(false) }

    val hasAnyBackupSelected = backupSettings || backupCallBackgrounds || backupNotes ||
            backupContacts || backupPrivateContacts || backupCallLogs || backupRecordings

    // Encryption options state
    var manualEncryptionMode by remember { mutableStateOf(getManualBackupEncryptionMode(prefs)) }
    var showEncryptionModeDialog by remember { mutableStateOf(false) }
    var showCreatePassphraseDialog by remember { mutableStateOf(false) }
    var pendingSavePassphrase by remember { mutableStateOf<CharArray?>(null) }
    val isDeviceLockAvailable = remember(context) { BackupKeystoreManager.isDeviceLockAvailable(context) }

    // Restore state
    var selectedRestoreFile by remember { mutableStateOf<File?>(null) }
    var restoreProbe by remember { mutableStateOf<BackupCrypto.BackupProbe?>(null) }
    var unlockedHeader by remember { mutableStateOf<BackupCrypto.BackupHeader?>(null) }
    var unlockedDek by remember { mutableStateOf<ByteArray?>(null) }
    var keystoreKeyMatchesDevice by remember { mutableStateOf(true) }
    var showUnlockPassphraseDialog by remember { mutableStateOf(false) }
    var unlockPassphraseError by remember { mutableStateOf<String?>(null) }
    var isUnlocking by remember { mutableStateOf(false) }
    var restoreContents by remember { mutableStateOf<BackupManager.BackupContents?>(null) }
    var restoreSettings by remember { mutableStateOf(true) }
    var restoreCallBackgrounds by remember { mutableStateOf(true) }
    var restoreNotes by remember { mutableStateOf(true) }
    var restoreContacts by remember { mutableStateOf(false) }
    var restorePrivateContacts by remember { mutableStateOf(false) }
    var restoreCallLogs by remember { mutableStateOf(false) }
    var restoreRecordings by remember { mutableStateOf(false) }

    var restoreOriginalName by remember { mutableStateOf<String?>(null) }
    var restoreOriginalSize by remember { mutableStateOf<Long?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            unlockedDek?.fill(0)
            unlockedDek = null
            pendingSavePassphrase?.fill('\u0000')
            pendingSavePassphrase = null
            runCatching { File(context.cacheDir, "restore_page_tmp.rphone").delete() }
        }
    }

    fun clearUnlockedRestoreState() {
        unlockedDek?.fill(0)
        unlockedDek = null
        unlockedHeader = null
        restoreContents = null
        unlockPassphraseError = null
        isUnlocking = false
        keystoreKeyMatchesDevice = true
    }

    fun applyInspectedContents(contents: BackupManager.BackupContents) {
        restoreContents = contents
        restoreSettings = contents.hasSettings
        restoreCallBackgrounds = contents.hasCallBackgrounds
        restoreNotes = contents.hasNotes
        restoreContacts = contents.hasContacts
        restorePrivateContacts = contents.hasPrivateContacts
        restoreCallLogs = contents.hasCallLogs
        restoreRecordings = contents.hasRecordings
    }

    fun launchKeystoreUnlock(file: File, header: BackupCrypto.BackupHeader.Keystore) {
        val activity = context.findFragmentActivity()
        if (activity == null) {
            screenState = BackupScreenState.Error(context.getString(R.string.backup_error_read_file))
            return
        }
        BackupKeystoreManager.authenticateForBackupRestore(
            activity = activity,
            title = context.getString(R.string.backup_keystore_prompt_title),
            subtitle = context.getString(R.string.backup_keystore_prompt_subtitle),
            onSuccess = {
                isUnlocking = true
                scope.launch(Dispatchers.IO) {
                    var unwrappedDek: ByteArray? = null
                    try {
                        val dek = BackupKeystoreManager.unwrapDekWithDeviceKey(header)
                        unwrappedDek = dek
                        val contents = BackupManager.inspectBackup(file, header, dek)
                        withContext(Dispatchers.Main) {
                            unlockedDek?.fill(0)
                            unlockedHeader = header
                            unlockedDek = dek
                            isUnlocking = false
                            applyInspectedContents(contents)
                        }
                    } catch (e: Exception) {
                        unwrappedDek?.fill(0)
                        withContext(Dispatchers.Main) {
                            isUnlocking = false
                            screenState = BackupScreenState.Error(
                                e.message ?: context.getString(R.string.backup_error_read_file)
                            )
                        }
                    }
                }
            },
            onError = { _, _ ->
                isUnlocking = false
            }
        )
    }

    fun unlockPassphraseBackup(passphrase: CharArray) {
        val file = selectedRestoreFile
        val header = (restoreProbe as? BackupCrypto.BackupProbe.EncryptedPassphrase)?.header
        if (file == null || header == null) {
            passphrase.fill('\u0000')
            return
        }
        isUnlocking = true
        unlockPassphraseError = null
        scope.launch(Dispatchers.IO) {
            var unwrappedDek: ByteArray? = null
            try {
                val dek = BackupCrypto.unwrapDekWithPassphrase(header, passphrase)
                unwrappedDek = dek
                val contents = BackupManager.inspectBackup(file, header, dek)
                withContext(Dispatchers.Main) {
                    unlockedDek?.fill(0)
                    unlockedHeader = header
                    unlockedDek = dek
                    isUnlocking = false
                    showUnlockPassphraseDialog = false
                    applyInspectedContents(contents)
                }
            } catch (_: WrongPassphraseException) {
                unwrappedDek?.fill(0)
                withContext(Dispatchers.Main) {
                    isUnlocking = false
                    unlockPassphraseError = context.getString(R.string.backup_passphrase_incorrect)
                }
            } catch (e: Exception) {
                unwrappedDek?.fill(0)
                withContext(Dispatchers.Main) {
                    isUnlocking = false
                    unlockPassphraseError = e.message ?: context.getString(R.string.backup_error_read_file)
                }
            } finally {
                passphrase.fill('\u0000')
            }
        }
    }

    val hasAnyRestoreSelected = restoreContents != null && (
            (restoreSettings && restoreContents!!.hasSettings) ||
            (restoreCallBackgrounds && restoreContents!!.hasCallBackgrounds) ||
            (restoreNotes && restoreContents!!.hasNotes) ||
            (restoreContacts && restoreContents!!.hasContacts) ||
            (restorePrivateContacts && restoreContents!!.hasPrivateContacts) ||
            (restoreCallLogs && restoreContents!!.hasCallLogs) ||
            (restoreRecordings && restoreContents!!.hasRecordings)
    )

    // File Launchers
    val saveBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        val passphraseToUse = pendingSavePassphrase
        pendingSavePassphrase = null
        if (uri == null) {
            passphraseToUse?.fill('\u0000')
            return@rememberLauncherForActivityResult
        }
        val encryptionConfig = when {
            passphraseToUse != null -> BackupManager.BackupEncryptionConfig.Passphrase(passphraseToUse)
            manualEncryptionMode == BackupEncryptionMode.KEYSTORE -> BackupManager.BackupEncryptionConfig.Keystore
            else -> BackupManager.BackupEncryptionConfig.None
        }
        screenState = BackupScreenState.Creating
        scope.launch(Dispatchers.IO) {
            try {
                val ok = context.contentResolver.openOutputStream(uri)?.use { output ->
                    BackupManager.writeBackup(
                        context = context,
                        outputStream = output,
                        backupSettings = backupSettings,
                        backupCallBackgrounds = backupCallBackgrounds,
                        backupNotes = backupNotes,
                        backupContacts = backupContacts,
                        backupPrivateContacts = backupPrivateContacts,
                        backupCallLogs = backupCallLogs,
                        backupRecordings = backupRecordings,
                        encryption = encryptionConfig,
                    )
                } ?: false
                withContext(Dispatchers.Main) {
                    screenState = if (ok) {
                        BackupScreenState.BackupSuccess("Backup saved successfully")
                    } else {
                        BackupScreenState.Error(context.getString(R.string.backup_error_save))
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    screenState = BackupScreenState.Error(e.message ?: context.getString(R.string.backup_error_save))
                }
            } finally {
                passphraseToUse?.fill('\u0000')
            }
        }
    }

    val restoreFilePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            clearUnlockedRestoreState()
            scope.launch(Dispatchers.IO) {
                try {
                    val originalName = context.getFileName(uri) ?: "restore_page_tmp.rphone"
                    val originalSize = context.getFileSize(uri)

                    val tmpFile = File(context.cacheDir, "restore_page_tmp.rphone")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        tmpFile.outputStream().use { output -> input.copyTo(output) }
                    }
                    val probe = BackupManager.probeBackup(tmpFile)
                    val plainContents = if (probe is BackupCrypto.BackupProbe.Unencrypted) {
                        BackupManager.inspectBackup(tmpFile)
                    } else null
                    val matchesDeviceKey = if (probe is BackupCrypto.BackupProbe.EncryptedKeystore) {
                        BackupKeystoreManager.matchesCurrentDeviceKey(probe.header.keyFingerprint)
                    } else true

                    withContext(Dispatchers.Main) {
                        selectedRestoreFile = tmpFile
                        restoreOriginalName = originalName
                        restoreOriginalSize = originalSize
                        restoreProbe = probe
                        keystoreKeyMatchesDevice = matchesDeviceKey
                        when (probe) {
                            is BackupCrypto.BackupProbe.Unencrypted -> {
                                plainContents?.let { applyInspectedContents(it) }
                            }
                            is BackupCrypto.BackupProbe.EncryptedPassphrase -> {
                                showUnlockPassphraseDialog = true
                            }
                            is BackupCrypto.BackupProbe.EncryptedKeystore -> {
                                if (matchesDeviceKey) {
                                    launchKeystoreUnlock(tmpFile, probe.header)
                                }
                            }
                            is BackupCrypto.BackupProbe.InvalidOrUnsupported -> {
                                restoreContents = null
                            }
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        screenState = BackupScreenState.Error(e.message ?: context.getString(R.string.backup_error_read_file))
                    }
                }
            }
        }
    }

    fun executeShare() {
        screenState = BackupScreenState.Creating
        scope.launch(Dispatchers.IO) {
            val file = BackupManager.createBackup(
                context = context,
                backupSettings = backupSettings,
                backupCallBackgrounds = backupCallBackgrounds,
                backupNotes = backupNotes,
                backupContacts = backupContacts,
                backupPrivateContacts = backupPrivateContacts,
                backupCallLogs = backupCallLogs,
                backupRecordings = backupRecordings,
            )
            withContext(Dispatchers.Main) {
                if (file != null) {
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.provider",
                        file
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/octet-stream"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.backup_share_button)))
                    screenState = BackupScreenState.BackupSuccess(file.absolutePath)
                } else {
                    screenState = BackupScreenState.Error(context.getString(R.string.backup_error_create))
                }
            }
        }
    }

    fun executeRestore() {
        val file = selectedRestoreFile ?: return
        screenState = BackupScreenState.Restoring
        scope.launch(Dispatchers.IO) {
            try {
                val ok = BackupManager.restoreBackup(
                    context = context,
                    backupFile = file,
                    restoreSettings = restoreSettings,
                    restoreCallBackgrounds = restoreCallBackgrounds,
                    restoreNotes = restoreNotes,
                    restoreContacts = restoreContacts,
                    restorePrivateContacts = restorePrivateContacts,
                    restoreCallLogs = restoreCallLogs,
                    restoreRecordings = restoreRecordings,
                    encryptedHeader = unlockedHeader,
                    dek = unlockedDek,
                )
                withContext(Dispatchers.Main) {
                    screenState = if (ok) BackupScreenState.RestoreSuccess else BackupScreenState.Error(context.getString(R.string.backup_error_restore))
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    screenState = BackupScreenState.Error(e.message ?: context.getString(R.string.backup_error_unknown))
                }
            }
        }
    }

    val purchaseHelper: PurchaseHelper = koinInject()
    val isPro by purchaseHelper.isPro.collectAsStateWithLifecycle()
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
                title = { Title(stringResource(R.string.backup_and_restore)) },
                navigationIcon = {
                    NavigationIcon(onClick = { navigator.navigateUp() })
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            contentPadding = PaddingValues(16.dp)
        ) {
            item {
                RillAnimatedSection(delayMs = 30L) {
                    RillExpressiveCard {
                        if (isPro || autoBackupEnabled) {
                            val isFolderMissing = autoBackupEnabled && !isFolderSet
                            RillSwitchListItem(
                                headline = stringResource(R.string.backup_auto_backup_title),
                                supporting = if (isFolderMissing) stringResource(R.string.auto_backup_folder_none_hint)
                                            else if (autoBackupEnabled) stringResource(R.string.backup_auto_backup_enabled)
                                            else stringResource(R.string.backup_auto_backup_disabled),
                                supportingColor = if (isFolderMissing) MaterialTheme.colorScheme.error else null,
                                leadingIcon = Icons.Rounded.CloudSync,
                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkPurple,
                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorPurple,
                                checked = autoBackupEnabled,
                                onCheckedChange = { checked ->
                                    autoBackupEnabled = checked
                                    prefs.setAutoBackupEnabled(checked)
                                    if (checked) {
                                        AutoBackupManager.scheduleAutoBackup(context)
                                    } else {
                                        AutoBackupManager.cancelAutoBackup(context)
                                    }
                                },
                                onClick = {
                                    navigator.navigate(AutoBackupScreenDestination())
                                }
                            )
                        } else {
                            RillListItem(
                                headline = stringResource(R.string.backup_auto_backup_title),
                                supporting = stringResource(R.string.backup_auto_backup_disabled),
                                leadingIcon = Icons.Rounded.CloudSync,
                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkPurple,
                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorPurple,
                                trailingIcon = Icons.Default.ChevronRight,
                                onClick = { navigator.navigate(AutoBackupScreenDestination) })
                        }
                    }
                }
            }

            // Pill Tab Selector
            item {
                RillAnimatedSection(delayMs = 60L) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.background(MaterialTheme.colorScheme.surface).fillMaxWidth().padding(bottom = 6.dp)
                    ) {
                        val tabs = listOf(
                            stringResource(R.string.create_backup) to Icons.Rounded.Backup,
                            stringResource(R.string.restore_backup) to Icons.Rounded.Restore
                        )
                        tabs.forEachIndexed { index, (label, icon) ->
                            val isSelected = selectedTab == index
                            val bgAnim by animateColorAsState(
                                targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceDim,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "tabBg_$index"
                            )
                            val fgAnim by animateColorAsState(
                                targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "tabFg_$index"
                            )

                            val interactionSource = remember { MutableInteractionSource() }
                            val isPressed by interactionSource.collectIsPressedAsState()
                            val cornerRadius by animateDpAsState(
                                targetValue = if (isPressed || isSelected) 50.dp else 8.dp,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "ButtonShape"
                            )
                            val shape = remember(cornerRadius, index) {
                                when (index) {
                                    0 -> RoundedCornerShape(
                                        topStart = 50.dp,
                                        topEnd = cornerRadius,
                                        bottomEnd = cornerRadius,
                                        bottomStart = 50.dp
                                    )

                                    else -> RoundedCornerShape(
                                        topStart = cornerRadius,
                                        topEnd = 50.dp,
                                        bottomEnd = 50.dp,
                                        bottomStart = cornerRadius
                                    )
                                }
                            }
                            val weight by animateFloatAsState(
                                targetValue = if (isSelected) 1f else 0.9f,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "ButtonWeight"
                            )
                            Surface(
                                onClick = {
                                    doHapticIfNeed(context, prefs)
                                    selectedTab = index
                                },
                                shape = shape,
                                color = bgAnim,
                                modifier = Modifier.weight(weight),
                                interactionSource = interactionSource,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = fgAnim,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        lineHeight = MaterialTheme.typography.labelMedium.lineHeight,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = FontWeight.SemiBold,
                                        color = fgAnim
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Tab Create Backup
            if (selectedTab == 0) {
                item {
                    RillAnimatedSection(delayMs = 90L) {
                        Column {
                            Text(
                                text = stringResource(R.string.select_data_to_backup),
                                style = MaterialTheme.typography.bodySmall,
                                lineHeight = MaterialTheme.typography.bodyMedium.fontSize, //14.sp
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp)
                            )
                            RillExpressiveCard {
                                RillSwitchListItem(
                                    headline = stringResource(R.string.settings),
                                    supporting = stringResource(R.string.backup_settings_supporting),
                                    leadingIcon = ImageVector.vectorResource(id = R.drawable.ic_settings),
                                    iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkOliva,
                                    iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorOliva,
                                    checked = backupSettings,
                                    onCheckedChange = { backupSettings = it }
                                )
                                RillSwitchListItem(
                                    headline = stringResource(R.string.backup_call_backgrounds_title),
                                    supporting = stringResource(R.string.backup_call_backgrounds_supporting),
                                    leadingIcon = background_replace,
                                    iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkPurple,
                                    iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorPurple,
                                    checked = backupCallBackgrounds,
                                    onCheckedChange = { backupCallBackgrounds = it }
                                )
                                RillSwitchListItem(
                                    headline = stringResource(R.string.contacts),
                                    supporting = stringResource(R.string.backup_contacts_supporting),
                                    leadingIcon = Icons.Rounded.PeopleAlt,
                                    iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkBlue,
                                    iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorBlue,
                                    checked = backupContacts,
                                    onCheckedChange = { backupContacts = it }
                                )
                                RillSwitchListItem(
                                    headline = stringResource(R.string.private_contacts),
                                    supporting = stringResource(R.string.backup_private_contacts_supporting),
                                    leadingIcon = getAccountIcon(null, true),
                                    iconContainerColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    iconBgContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    checked = backupPrivateContacts,
                                    onCheckedChange = { backupPrivateContacts = it }
                                )
                                RillSwitchListItem(
                                    headline = stringResource(R.string.recents),
                                    supporting = stringResource(R.string.backup_call_logs_supporting),
                                    leadingIcon = Icons.Rounded.AccessTimeFilled,
                                    iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkGreen,
                                    iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorGreen,
                                    checked = backupCallLogs,
                                    onCheckedChange = { backupCallLogs = it }
                                )
                                RillSwitchListItem(
                                    headline = stringResource(R.string.call_notes),
                                    supporting = stringResource(R.string.backup_call_notes_supporting),
                                    leadingIcon = Icons.AutoMirrored.Filled.StickyNote2,
                                    iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkAmber,
                                    iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorAmber,
                                    checked = backupNotes,
                                    onCheckedChange = { backupNotes = it }
                                )
                                RillSwitchListItem(
                                    headline = stringResource(R.string.call_recordings),
                                    supporting = stringResource(R.string.backup_recordings_supporting),
                                    leadingIcon = Icons.Filled.Lens,
                                    iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkRed,
                                    iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorRed,
                                    checked = backupRecordings,
                                    onCheckedChange = { backupRecordings = it }
                                )
                            }
                        }
                    }
                }

                item {
                    RillAnimatedSection(delayMs = 120L) {
                        Column {
                            Text(
                                text = stringResource(R.string.backup_encryption_section),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp)
                            )
                            RillExpressiveCard {
                                RillListItem(
                                    headline = stringResource(R.string.backup_encryption_title),
                                    supporting = backupEncryptionModeLabel(manualEncryptionMode),
                                    leadingIcon = backupEncryptionModeIcon(manualEncryptionMode),
                                    iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkPurple,
                                    iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorPurple,
                                    trailingIcon = Icons.Default.ChevronRight,
                                    onClick = {
                                        doHapticIfNeed(context, prefs)
                                        showEncryptionModeDialog = true
                                    }
                                )
                                RillSettingsAnimatedVisibility(visible = manualEncryptionMode != BackupEncryptionMode.NONE) {
                                    val bgColor =
                                        if (manualEncryptionMode == BackupEncryptionMode.KEYSTORE) MaterialTheme.colorScheme.customColors.colorRed
                                        else cardColor
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(bgColor, RoundedCornerShape(cardCornerExtraSmall))
                                            .padding(horizontal = 16.dp, vertical = 12.dp)
                                    ) {
                                        SupportingText(
                                            text = when (manualEncryptionMode) {
                                                BackupEncryptionMode.PASSPHRASE -> stringResource(R.string.backup_encryption_passphrase_hint)
                                                BackupEncryptionMode.KEYSTORE -> stringResource(R.string.backup_encryption_keystore_hint)
                                                BackupEncryptionMode.NONE -> ""
                                            },
                                            color =
                                                if (manualEncryptionMode == BackupEncryptionMode.KEYSTORE) MaterialTheme.colorScheme.customColors.colorDarkRed
                                                else null
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    RillAnimatedSection(delayMs = 150L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
//                            Button(
//                                onClick = {
//                                    doHapticIfNeed(context, prefs)
//                                    executeShare()
//                                },
//                                enabled = hasAnyBackupSelected,
//                                shape = CircleShape,
//                                colors = ButtonDefaults.filledTonalButtonColors(
//                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
//                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
//                                ),
//                                modifier = Modifier
//                                    .weight(0.9f)
//                                    .height(52.dp),
//                                contentPadding = PaddingValues(horizontal = 16.dp)
//                            ) {
//                                Icon(Icons.Default.Share, contentDescription = stringResource(R.string.backup_share_button), modifier = Modifier.size(20.dp))
//                                Spacer(Modifier.width(8.dp))
//                                Text(stringResource(R.string.backup_share_button), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
//                            }

                            Button(
                                onClick = {
                                    doHapticIfNeed(context, prefs)
                                    when (manualEncryptionMode) {
                                        BackupEncryptionMode.NONE -> {
                                            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                                            saveBackupLauncher.launch("RPhone_Backup_$timestamp.rphone")
                                        }
                                        BackupEncryptionMode.PASSPHRASE -> {
                                            showCreatePassphraseDialog = true
                                        }
                                        BackupEncryptionMode.KEYSTORE -> {
                                            if (!BackupKeystoreManager.isDeviceLockAvailable(context)) {
                                                screenState = BackupScreenState.Error(
                                                    context.getString(R.string.backup_error_keystore_unavailable)
                                                )
                                            } else {
                                                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                                                saveBackupLauncher.launch("RPhone_Backup_$timestamp.rphone")
                                            }
                                        }
                                    }
                                },
                                enabled = hasAnyBackupSelected,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .height(52.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp)
                            ) {
                                Icon(
                                    imageVector = if (manualEncryptionMode == BackupEncryptionMode.NONE) Icons.Default.Save else Icons.Rounded.Lock,
                                    contentDescription = stringResource(R.string.backup_save_button),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.backup_save_button), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            // Tab Restore Backup
            if (selectedTab == 1) {
                item {
                    RillAnimatedSection(delayMs = 180L) {
                        Column {
                            Text(
                                text = stringResource(R.string.restore_select_file_hint),
                                style = MaterialTheme.typography.bodySmall,
                                lineHeight = MaterialTheme.typography.bodyMedium.fontSize, //14.sp
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp)
                            )
                            RillExpressiveCard {
                                Column(
                                    modifier = Modifier
                                        .clickable {
                                            doHapticIfNeed(context, prefs)
                                            restoreFilePickerLauncher.launch("*/*")
                                        }
                                        .background(cardColor)
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    val hasAnyRestore = restoreContents != null && (
                                            restoreContents!!.hasSettings ||
                                                    restoreContents!!.hasCallBackgrounds ||
                                                    restoreContents!!.hasNotes ||
                                                    restoreContents!!.hasContacts ||
                                                    restoreContents!!.hasPrivateContacts ||
                                                    restoreContents!!.hasCallLogs ||
                                                    restoreContents!!.hasRecordings
                                            )
                                    val isEncryptedLocked = selectedRestoreFile != null && restoreContents == null && (
                                            restoreProbe is BackupCrypto.BackupProbe.EncryptedPassphrase ||
                                                    restoreProbe is BackupCrypto.BackupProbe.EncryptedKeystore
                                            )
                                    val isWrongDeviceKeystore =
                                        restoreProbe is BackupCrypto.BackupProbe.EncryptedKeystore && !keystoreKeyMatchesDevice
                                    val isInvalidFile = selectedRestoreFile != null && !isEncryptedLocked && !hasAnyRestore

                                    RillIconBox(
                                        icon = when {
                                            isWrongDeviceKeystore -> Icons.Rounded.Lock
                                            isEncryptedLocked -> Icons.Rounded.Lock
                                            isInvalidFile -> Icons.Rounded.QuestionMark
                                            selectedRestoreFile != null -> Icons.Rounded.CloudDone
                                            else -> Icons.Rounded.Upload
                                        },
                                        iconContainerColor = when {
                                            isWrongDeviceKeystore || isInvalidFile -> MaterialTheme.colorScheme.errorContainer
                                            isEncryptedLocked -> MaterialTheme.colorScheme.customColors.colorDarkPurple
                                            else -> MaterialTheme.colorScheme.onSecondaryContainer
                                        },
                                        iconBgContainerColor = when {
                                            isWrongDeviceKeystore || isInvalidFile -> MaterialTheme.colorScheme.onErrorContainer
                                            isEncryptedLocked -> MaterialTheme.colorScheme.customColors.colorPurple
                                            else -> MaterialTheme.colorScheme.secondaryContainer
                                        },
                                        shape = CircleShape,
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = if (selectedRestoreFile != null) {
                                            restoreOriginalName ?: selectedRestoreFile!!.name
                                        } else {
                                            stringResource(R.string.restore_no_file_selected)
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = if (selectedRestoreFile != null) {
                                            val size = restoreOriginalSize ?: selectedRestoreFile!!.length()
                                            stringResource(R.string.restore_file_size, size / 1024)
                                        } else {
                                            stringResource(R.string.restore_tap_to_choose)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        textAlign = TextAlign.Center,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (isEncryptedLocked) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = when {
                                                isWrongDeviceKeystore -> stringResource(R.string.backup_keystore_wrong_device_title)
                                                restoreProbe is BackupCrypto.BackupProbe.EncryptedKeystore ->
                                                    stringResource(R.string.backup_encrypted_locked_keystore)
                                                else -> stringResource(R.string.backup_encrypted_locked_passphrase)
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            textAlign = TextAlign.Center,
                                            color = if (isWrongDeviceKeystore) MaterialTheme.colorScheme.error
                                            else MaterialTheme.colorScheme.primary
                                        )
                                    } else if (selectedRestoreFile != null && restoreProbe is BackupCrypto.BackupProbe.InvalidOrUnsupported) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = stringResource(R.string.backup_error_invalid_file),
                                            style = MaterialTheme.typography.bodySmall,
                                            textAlign = TextAlign.Center,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    if (selectedRestoreFile != null) {
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = stringResource(R.string.restore_tap_to_choose_another),
                                            style = MaterialTheme.typography.bodySmall,
                                            textAlign = TextAlign.Center,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Locked encrypted backup banner / unlock action
                if (selectedRestoreFile != null && restoreContents == null) {
                    val probe = restoreProbe
                    if (probe is BackupCrypto.BackupProbe.EncryptedKeystore && !keystoreKeyMatchesDevice) {
                        item {
                            RillAnimatedSection(delayMs = 170L) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.Warning,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = stringResource(R.string.backup_keystore_wrong_device_title),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = stringResource(R.string.backup_keystore_wrong_device_message),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else if (probe is BackupCrypto.BackupProbe.EncryptedPassphrase ||
                        probe is BackupCrypto.BackupProbe.EncryptedKeystore
                    ) {
                        item {
                            RillAnimatedSection(delayMs = 170L) {
                                Button(
                                    onClick = {
                                        doHapticIfNeed(context, prefs)
                                        when (probe) {
                                            is BackupCrypto.BackupProbe.EncryptedPassphrase -> {
                                                unlockPassphraseError = null
                                                showUnlockPassphraseDialog = true
                                            }
                                            is BackupCrypto.BackupProbe.EncryptedKeystore -> {
                                                selectedRestoreFile?.let { file ->
                                                    launchKeystoreUnlock(file, probe.header)
                                                }
                                            }
                                            else -> {}
                                        }
                                    },
                                    enabled = !isUnlocking,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp)
                                ) {
                                    Icon(
                                        imageVector = if (probe is BackupCrypto.BackupProbe.EncryptedKeystore) Icons.Rounded.Fingerprint else Icons.Rounded.Key,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.backup_passphrase_unlock_button),
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (restoreContents != null) {
                    val contents = restoreContents!!
                    item {
                        RillAnimatedSection(delayMs = 210L) {
                            Column {
                                Text(
                                    text = stringResource(R.string.restore_select_items_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp)
                                )
                                RillExpressiveCard {
                                    if (contents.version > 0 || contents.createdAt > 0L || contents.encryptionMode != BackupEncryptionMode.NONE) Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(cardColor, RoundedCornerShape(cardCornerExtraSmall))
                                            .padding(16.dp)
                                    ) {
                                        if (contents.encryptionMode != BackupEncryptionMode.NONE) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Lock,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = when (contents.encryptionMode) {
                                                        BackupEncryptionMode.PASSPHRASE -> stringResource(R.string.backup_encrypted_badge_passphrase)
                                                        BackupEncryptionMode.KEYSTORE -> stringResource(R.string.backup_encrypted_badge_keystore)
                                                        BackupEncryptionMode.NONE -> ""
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            Spacer(Modifier.height(4.dp))
                                        }
                                        // Version
                                        if (contents.version > 0) {
                                            Text(
                                                modifier = Modifier.padding(horizontal = 4.dp),
                                                text = stringResource(R.string.restore_backup_version, contents.version),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        // Date
                                        if (contents.createdAt > 0L) {
                                            val formatted = remember(contents.createdAt) { formatBackupDate(contents.createdAt) }
                                            if (formatted != null) {
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    modifier = Modifier.padding(horizontal = 4.dp),
                                                    text = stringResource(R.string.restore_backup_created_at, formatted),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        // Warning if the version is newer
                                        if (contents.version > BackupManager.BACKUP_VERSION) {
                                            Spacer(Modifier.height(10.dp))
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.errorContainer
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        Icons.Default.Warning,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        text = stringResource(
                                                            R.string.restore_backup_newer_version_warning,
                                                            contents.version,
                                                            BackupManager.BACKUP_VERSION
                                                        ),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        lineHeight = MaterialTheme.typography.bodyMedium.fontSize, //14.sp
                                                        color = MaterialTheme.colorScheme.onErrorContainer
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    RillSwitchListItem(
                                        headline = stringResource(R.string.settings),
                                        supporting = if (contents.hasSettings) stringResource(R.string.backup_settings_supporting) else stringResource(R.string.restore_not_in_backup),
                                        leadingIcon = ImageVector.vectorResource(id = R.drawable.ic_settings),
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkOliva,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorOliva,
                                        checked = restoreSettings,
                                        onCheckedChange = { restoreSettings = it },
                                        enabled = contents.hasSettings
                                    )
                                    RillSwitchListItem(
                                        headline = stringResource(R.string.backup_call_backgrounds_title),
                                        supporting = if (contents.hasCallBackgrounds) stringResource(R.string.backup_call_backgrounds_supporting) else stringResource(R.string.restore_not_in_backup),
                                        leadingIcon = background_replace,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkPurple,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorPurple,
                                        checked = restoreCallBackgrounds,
                                        onCheckedChange = { restoreCallBackgrounds = it },
                                        enabled = contents.hasCallBackgrounds
                                    )
                                    RillSwitchListItem(
                                        headline = stringResource(R.string.contacts),
                                        supporting = if (contents.hasContacts) stringResource(R.string.backup_contacts_supporting) else stringResource(R.string.restore_not_in_backup),
                                        leadingIcon = Icons.Rounded.PeopleAlt,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkBlue,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorBlue,
                                        checked = restoreContacts,
                                        onCheckedChange = { restoreContacts = it },
                                        enabled = contents.hasContacts
                                    )
                                    RillSwitchListItem(
                                        headline = stringResource(R.string.private_contacts),
                                        supporting = if (contents.hasPrivateContacts) stringResource(R.string.backup_private_contacts_supporting) else stringResource(R.string.restore_not_in_backup),
                                        leadingIcon = getAccountIcon(null, true),
                                        iconContainerColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                        iconBgContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        checked = restorePrivateContacts,
                                        onCheckedChange = { restorePrivateContacts = it },
                                        enabled = contents.hasPrivateContacts
                                    )
                                    RillSwitchListItem(
                                        headline = stringResource(R.string.recents),
                                        supporting = if (contents.hasCallLogs) stringResource(R.string.backup_call_logs_supporting) else stringResource(R.string.restore_not_in_backup),
                                        leadingIcon = Icons.Rounded.AccessTimeFilled,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkGreen,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorGreen,
                                        checked = restoreCallLogs,
                                        onCheckedChange = { restoreCallLogs = it },
                                        enabled = contents.hasCallLogs
                                    )
                                    RillSwitchListItem(
                                        headline = stringResource(R.string.call_notes),
                                        supporting = if (contents.hasNotes) stringResource(R.string.backup_call_notes_supporting) else stringResource(R.string.restore_not_in_backup),
                                        leadingIcon = Icons.AutoMirrored.Filled.StickyNote2,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkAmber,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorAmber,
                                        checked = restoreNotes,
                                        onCheckedChange = { restoreNotes = it },
                                        enabled = contents.hasNotes
                                    )
                                    RillSwitchListItem(
                                        headline = stringResource(R.string.call_recordings),
                                        supporting = if (contents.hasRecordings) stringResource(R.string.backup_recordings_supporting) else stringResource(R.string.restore_not_in_backup),
                                        leadingIcon = Icons.Filled.Lens,
                                        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkRed,
                                        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorRed,
                                        checked = restoreRecordings,
                                        onCheckedChange = { restoreRecordings = it },
                                        enabled = contents.hasRecordings
                                    )
                                }
                            }
                        }
                    }

                    item {
                        RillAnimatedSection(delayMs = 240L) {
                            Button(
                                onClick = { executeRestore() },
                                enabled = hasAnyRestoreSelected,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp)
                            ) {
                                Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.restore_selected_button), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            item { SettingsBottomPadding() }
        }
    }

    // Dialogs for States
    when (val state = screenState) {
        is BackupScreenState.Creating -> {
            AlertDialog(
                onDismissRequest = {},
                confirmButton = {},
                icon = { CircularProgressIndicator(modifier = Modifier.size(36.dp)) },
                title = { Text(stringResource(R.string.backup_creating_title), fontWeight = FontWeight.Bold) },
                text = { Text(stringResource(R.string.backup_creating_message)) }
            )
        }
        is BackupScreenState.Restoring -> {
            AlertDialog(
                onDismissRequest = {},
                confirmButton = {},
                icon = { CircularProgressIndicator(modifier = Modifier.size(36.dp)) },
                title = { Text(stringResource(R.string.backup_restoring_title), fontWeight = FontWeight.Bold) },
                text = { Text(stringResource(R.string.backup_restoring_message)) }
            )
        }
        is BackupScreenState.BackupSuccess -> {
            AlertDialog(
                onDismissRequest = { screenState = BackupScreenState.Idle },
                icon = { Icon(Icons.Default.CheckCircle, contentDescription = null, tint = color_call_button, modifier = Modifier.size(36.dp)) },
                title = { Text(stringResource(R.string.backup_success_title), fontWeight = FontWeight.Bold) },
                text = { Text(stringResource(R.string.backup_success_message, state.path)) },
                confirmButton = {
                    TextButton(onClick = { screenState = BackupScreenState.Idle }) {
                        Text(stringResource(R.string.ok))
                    }
                }
            )
        }
        is BackupScreenState.RestoreSuccess -> {
            AlertDialog(
                onDismissRequest = { screenState = BackupScreenState.Idle },
                icon = { Icon(Icons.Default.CheckCircle, contentDescription = null, tint = color_call_button, modifier = Modifier.size(36.dp)) },
                title = { Text(stringResource(R.string.restore_success_title), fontWeight = FontWeight.Bold) },
                text = { Text(stringResource(R.string.restore_success_message)) },
                confirmButton = {
                    TextButton(onClick = { screenState = BackupScreenState.Idle }) {
                        Text(stringResource(R.string.ok))
                    }
                }
            )
        }
        is BackupScreenState.Error -> {
            AlertDialog(
                onDismissRequest = { screenState = BackupScreenState.Idle },
                icon = { Icon(Icons.Default.Error, contentDescription = null, tint = color_call_end, modifier = Modifier.size(36.dp)) },
                title = { Text(stringResource(R.string.backup_error_title), fontWeight = FontWeight.Bold) },
                text = { Text(state.message) },
                confirmButton = {
                    TextButton(onClick = { screenState = BackupScreenState.Idle }) {
                        Text(stringResource(R.string.ok))
                    }
                }
            )
        }
        BackupScreenState.Idle -> {}
    }

    if (showEncryptionModeDialog) {
        BackupEncryptionModeDialog(
            selectedMode = manualEncryptionMode,
            isDeviceLockAvailable = isDeviceLockAvailable,
            onModeSelected = { selected ->
                if (selected == BackupEncryptionMode.KEYSTORE && !BackupKeystoreManager.isDeviceLockAvailable(context)) {
                    context.toast(context.getString(R.string.backup_error_keystore_unavailable))
                } else {
                    manualEncryptionMode = selected
                    setManualBackupEncryptionMode(selected, prefs)
                }
            },
            onDismissRequest = { showEncryptionModeDialog = false },
        )
    }

    if (showCreatePassphraseDialog) {
        SetBackupPassphraseDialog(
            confirmLabel = stringResource(R.string.backup_save_button),
            onConfirm = { chars ->
                showCreatePassphraseDialog = false
                pendingSavePassphrase?.fill('\u0000')
                pendingSavePassphrase = chars
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                saveBackupLauncher.launch("RPhone_Backup_$timestamp.rphone")
            },
            onDismissRequest = { showCreatePassphraseDialog = false },
        )
    }

    if (showUnlockPassphraseDialog) {
        EnterBackupPassphraseDialog(
            errorMessage = unlockPassphraseError,
            isUnlocking = isUnlocking,
            onUnlock = { chars -> unlockPassphraseBackup(chars) },
            onDismissRequest = {
                showUnlockPassphraseDialog = false
                unlockPassphraseError = null
            },
        )
    }

    if (isUnlocking && !showUnlockPassphraseDialog) {
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            icon = { CircularProgressIndicator(modifier = Modifier.size(36.dp)) },
            title = { Text(stringResource(R.string.backup_unlocking_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.backup_unlocking_message)) }
        )
    }
}

private fun formatBackupDate(epochMillis: Long): String? {
    if (epochMillis <= 0L) return null
    return runCatching {
        SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault())
            .format(Date(epochMillis))
    }.getOrNull()
}
