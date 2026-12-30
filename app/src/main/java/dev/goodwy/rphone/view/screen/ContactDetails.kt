package dev.goodwy.rphone.view.screen

import android.Manifest
import android.accounts.Account
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.view.Surface
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.goodwy.rphone.controller.CallLogViewModel
import dev.goodwy.rphone.controller.ContactsViewModel
import dev.goodwy.rphone.controller.util.NoteManager
import dev.goodwy.rphone.controller.util.QrCodeUtils
import dev.goodwy.rphone.controller.util.makeCall
import dev.goodwy.core.controller.util.PreferenceManager
import dev.goodwy.rphone.view.components.*
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Help
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PeopleAlt
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import dev.goodwy.core.R
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinActivityViewModel
import org.koin.compose.koinInject
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ramcosta.composedestinations.generated.destinations.CallLogFullScreenDestination
import com.ramcosta.composedestinations.generated.destinations.ContactEditScreenDestination
import com.ramcosta.composedestinations.generated.destinations.PlaybackRouteDestination
import dev.goodwy.core.view.theme.customColors
import dev.goodwy.core.controller.util.formatContactEventDate
import dev.goodwy.core.controller.util.formatPhoneNumber
import dev.goodwy.core.controller.util.resolveFormatRegion
import dev.goodwy.core.controller.util.stringToUtcMillis
import dev.goodwy.core.view.components.RillAvatar
import dev.goodwy.core.view.components.ScrollToTopButton
import dev.goodwy.rphone.cardCornerExtraSmall
import dev.goodwy.rphone.controller.util.ContactNfcHelper
import dev.goodwy.rphone.controller.util.ContactUtils
import dev.goodwy.rphone.controller.util.copyToClipboard
import dev.goodwy.rphone.controller.util.getAddressTypeText
import dev.goodwy.rphone.controller.util.getEmailTypeText
import dev.goodwy.rphone.controller.util.getEventTypeText
import dev.goodwy.rphone.controller.util.getPhoneTypeText
import dev.goodwy.rphone.controller.util.isPackageInstalled
import dev.goodwy.rphone.controller.util.normalizePhoneNumber
import dev.goodwy.rphone.controller.util.toast
import dev.goodwy.rphone.modal.data.Contact
import dev.goodwy.rphone.view.theme.MyColors.cardColor
import dev.goodwy.rphone.cardSpacedBy
import dev.goodwy.rphone.controller.util.BlockedNumbersManager
import dev.goodwy.rphone.controller.util.CallBackgroundStore
import dev.goodwy.rphone.controller.util.CallingCardStore
import dev.goodwy.rphone.controller.util.CallingCardStyle
import dev.goodwy.rphone.controller.util.ContactShortcutUtils
import dev.goodwy.rphone.controller.util.SocialUtils.openWhatsAppChat
import dev.goodwy.rphone.controller.util.areNumbersEqual
import dev.goodwy.rphone.controller.util.forceLtr
import dev.goodwy.rphone.controller.util.hasDualSim
import dev.goodwy.rphone.feature.AppFeatures
import dev.goodwy.rphone.modal.data.ContactEmail
import dev.goodwy.rphone.modal.data.LOCAL_SOURCE_KEY
import dev.goodwy.rphone.modal.data.PRIVATE_SOURCE_KEY
import dev.goodwy.rphone.modal.data.accountSourceKey
import dev.goodwy.rphone.modal.data.getDisplayName
import dev.goodwy.rphone.modal.repository.ContactsRepository
import dev.goodwy.rphone.view.theme.color_primary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.pow
import kotlin.text.isBlank
import kotlin.time.Duration.Companion.milliseconds

@Composable
private fun CallBackgroundRow(
    background: String?,
    saving: Boolean,
    onClick: () -> Unit
) {
    val previewDescription = stringResource(R.string.contact_call_background_preview)
    val headline = stringResource(R.string.contact_call_background)
    val supporting = when {
        saving -> stringResource(R.string.contact_call_background_saving)
        background != null -> stringResource(R.string.contact_call_background_set)
        else -> stringResource(R.string.contact_call_background_none)
    }

    if (background == null) {
        RillListItem(
            headline = headline,
            supporting = supporting,
            leadingIcon = Icons.Rounded.Wallpaper,
            onClick = onClick
        )
    } else {
        RillListItem(
            headline = headline,
            supporting = supporting,
            leadingIcon = Icons.Rounded.Wallpaper,
            onClick = onClick,
            trailingContent = {
                AsyncImage(
                    model = background,
                    contentDescription = previewDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(width = 28.dp, height = 48.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
            }
        )
    }
}

@SuppressLint("ConfigurationScreenWidthHeight")
@OptIn(ExperimentalMaterial3Api::class)
@Destination<RootGraph>
@Composable
fun ContactDetailsScreen(
    contactId: String? = null,
    phoneNumber: String? = null,
    initialName: String? = null, // If we have the subscriber's name in the call history
    isExternalView: Boolean = false,
    navController: NavController,
    navigator: DestinationsNavigator
) {
    val context = LocalContext.current
    val contactsViewModel: ContactsViewModel = koinActivityViewModel()
    val callLogViewModel: CallLogViewModel = koinActivityViewModel()

//    val allLogs by callLogViewModel.allCallLogs.collectAsStateWithLifecycle()
    val allLogs by callLogViewModel.ungroupedLogs.collectAsStateWithLifecycle()
    val isLoading by callLogViewModel.isUngroupedLoading.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        callLogViewModel.loadUngroupedLogs()
    }
    val allRecordings by AppFeatures.rememberRecordings()
    val availableAccountsForMoving = contactsViewModel.availableAccountsForMoving.collectAsStateWithLifecycle().value

    var contact by remember { mutableStateOf<Contact?>(null) }
    var contactAccount by remember { mutableStateOf<Account?>(null) }
    var isFullLoading by remember { mutableStateOf(true) }

    // Checking Permissions
    var hasContactsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { permissions ->
        hasContactsPermission = permissions
    }

    // Entrance / exit animation
    var screenVisible by remember { mutableStateOf(false) }
    var isClosing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun navigateBack() {
        if (isClosing) return // Double-Click Protection
        isClosing = true
        scope.launch {
            kotlinx.coroutines.delay(420.milliseconds)

            if (isExternalView) {
                val activity = context as? Activity
                activity?.setResult(Activity.RESULT_CANCELED)
                activity?.finish()
            } else {
                navigator.navigateUp()
            }
        }
    }

    val noContactsFound = stringResource(R.string.no_contacts_found)
    LaunchedEffect(contactId, phoneNumber, hasContactsPermission) {
        if (!hasContactsPermission) return@LaunchedEffect

        isFullLoading = true
        contact = if (contactId != null && contactId != "null") {
            contactsViewModel.getFullContactById(contactId)
        } else if (phoneNumber != null) {
            contactsViewModel.getFullContactByNumber(phoneNumber)
        } else null

        if (contact == null && contactId != null && contactId != "null") {
            if (phoneNumber != null) {
                isFullLoading = false
                return@LaunchedEffect
            } else {
                context.toast(noContactsFound)
                isFullLoading = false
                navigateBack()
                return@LaunchedEffect
            }
        }
        isFullLoading = false
    }
    val isReadOnly = remember(contact) { contact?.isReadOnly == true }

    val unknownLabel = stringResource(R.string.label_unknown)
    val displayPhone = phoneNumber
        ?: contact?.phoneDetails?.firstOrNull { it.isPrimary }?.number
        ?: contact?.phoneNumbers?.firstOrNull()
        ?: unknownLabel

    val companyAndJob = run {
        val c = contact
        when {
            c == null -> ""
            c.company.isNotBlank() && c.jobTitle.isNotBlank() -> c.jobTitle + " • " + c.company
            c.company.isNotBlank() -> c.company
            c.jobTitle.isNotBlank() -> c.jobTitle
            else -> ""
        }
    }

    var contactSources by remember { mutableStateOf<List<ContactsRepository.ContactSource>>(emptyList()) }
    LaunchedEffect(contact) {
        val c = contact
        if (c != null && !c.isPrivate) {
            val rawContacts = contactsViewModel.getContactSources(c.id)
            contactSources = rawContacts
            val first = rawContacts.firstOrNull()
            contactAccount = ContactUtils.getAccount(first?.accountName, first?.accountType)
        } else {
            contactSources = emptyList()
            contactAccount = null
        }
    }

    val defaultPhone = remember(contact) { derivedStateOf { contact?.phoneDetails?.firstOrNull { it.isPrimary } } }.value
    val videoLauncher = rememberVideoLauncher()
    val messageLauncher = rememberMessageLauncher()
    val callLauncher = rememberCallLauncher()

    fun updateDefaultPhone(phoneNumber: String, isPrimary: Boolean) {
        val c = contact ?: return
        contactsViewModel.setDefaultPhoneNumber(
            contactId = c.id,
            phoneNumber = phoneNumber,
            isPrimary = isPrimary
        )
        contact = c.copy(
            phoneDetails = c.phoneDetails.map { detail ->
                if (detail.number == phoneNumber) {
                    detail.copy(isPrimary = isPrimary)
                } else {
                    detail.copy(isPrimary = false)
                }
            }
        )
    }

//    val telecomManager = remember { context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager }
    val prefs = koinInject<PreferenceManager>()
    val displayOrder by remember {
        mutableIntStateOf(prefs.getInt(PreferenceManager.KEY_CONTACT_DISPLAY_ORDER, 0))
    }

    val region = remember { resolveFormatRegion(context) }
    val displayName = contact?.let { getDisplayName(it, displayOrder) }
        ?: initialName
        ?: phoneNumber?.let {
            if (phoneNumber.isBlank()) stringResource(R.string.label_unknown_number)
            else formatPhoneNumber(it, region).forceLtr()
        } ?: unknownLabel

    val avatarName = contact?.let { getDisplayName(it, displayOrder) }
        ?: initialName
        ?: phoneNumber?.forceLtr()
        ?: unknownLabel

    var showSimPicker by remember { mutableStateOf(false) }
    var showNumberPicker by remember { mutableStateOf(false) }
    var showMessagePicker by remember { mutableStateOf(false) }
    var showVideoPicker by remember { mutableStateOf(false) }
    var showEmailPicker by remember { mutableStateOf(false) }
    var showAddCallNotePicker by remember { mutableStateOf(false) }
    var pendingNumber by remember { mutableStateOf<String?>(null) }
    var showQrDialog by remember { mutableStateOf(false) }
    var showQrDialogPicker by remember { mutableStateOf(false) }
    var pendingQrNumber by remember { mutableStateOf<String?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showFullScreenPhoto by remember { mutableStateOf(false) }
    var showShortcutNumberPicker by remember { mutableStateOf(false) }
    var showShortcutActionPicker by remember { mutableStateOf(false) }
    var pendingShortcutNumber by remember { mutableStateOf<String?>(null) }
    var showNoteEditor by remember { mutableStateOf(false) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showSharePicker by remember { mutableStateOf(false) }
    var showSourcesDialog by remember { mutableStateOf(false) }

    var callBackground by remember { mutableStateOf<String?>(null) }
    var callingCardStyle by remember { mutableStateOf<CallingCardStyle?>(null) }
    var backgroundSaving by remember { mutableStateOf(false) }
    var showCallingCardEditor by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val settingsState by prefs.settingsChanged.collectAsStateWithLifecycle()
    val defaultCardStyle = remember(settingsState) {
        CallingCardStore.peekDefault(context) ?: CallingCardStyle.ThemeDefault
    }

    var blockedVersion by remember { mutableIntStateOf(0) }
    val knownNumbers = remember(contact, phoneNumber) {
        ((contact?.phoneNumbers ?: emptyList()) + listOfNotNull(phoneNumber)).distinct()
    }
    val blockedNumbers = remember(knownNumbers, blockedVersion) {
        knownNumbers.filter { BlockedNumbersManager.isNumberBlockedBySystem(context, it) }.toSet()
    }
    val isNumberBlocked: (String) -> Boolean = { number ->
        blockedNumbers.any { areNumbersEqual(it, number) }
    }

    val backgroundContactId = contact?.id?.takeIf { it.isNotBlank() }
    val backgroundNumbers = knownNumbers
    val backgroundKeys = remember(backgroundNumbers) {
        CallBackgroundStore.numberKeys(backgroundNumbers)
    }
    val backgroundAvailable = backgroundContactId != null || backgroundKeys.isNotEmpty()
    val backgroundErrorMessage = stringResource(R.string.contact_call_background_error)
    val backgroundNoTargetMessage = stringResource(R.string.contact_call_background_no_target)

    LaunchedEffect(backgroundContactId, backgroundNumbers) {
        callBackground = CallBackgroundStore.peek(context, backgroundContactId, backgroundNumbers)
        callingCardStyle = CallingCardStore.peek(context, backgroundContactId, backgroundNumbers)
    }

    val onBackgroundClick: () -> Unit = {
        if (!backgroundAvailable) {
            scope.launch { snackbarHostState.showSnackbar(backgroundNoTargetMessage) }
        } else {
            showCallingCardEditor = true
        }
    }

    val contactLogs = remember(contact, phoneNumber, allLogs, isLoading) {
        allLogs.filter { log ->
            val normalizedLogNumber = log.number.replace(" ", "")
            val normalizedPhoneNumber = phoneNumber?.replace(" ", "")

            (contact != null && (log.contactId == contact!!.id ||
                    contact!!.phoneNumbers.any { n -> normalizedLogNumber == n.replace(" ", "") }))
                    || (phoneNumber != null && normalizedLogNumber == normalizedPhoneNumber)
        }
    }

    // Get a list of all the contact's phone numbers
    val phoneNumbersList = remember(contact) {
        contact?.phoneDetails?.map { it.number }
            ?: if (!phoneNumber.isNullOrBlank()) {
                listOf(phoneNumber)
            } else {
                emptyList()
            }
    }

    val isFavorite = contact?.isFavorite ?: false
    val listState = rememberLazyListState()
    val showButton by remember { derivedStateOf { listState.firstVisibleItemIndex > 1 } }

    val screenAlpha by animateFloatAsState(
        targetValue = if (screenVisible && !isClosing) 1f else 0f,
        animationSpec = if (isClosing) tween(380, easing = FastOutLinearInEasing)
        else tween(500, easing = LinearOutSlowInEasing),
        label = "screenAlpha"
    )
    val screenOffsetY by animateDpAsState(
        targetValue = if (screenVisible && !isClosing) 0.dp else if (isClosing) 80.dp else 56.dp,
        animationSpec = if (isClosing) tween(400, easing = FastOutLinearInEasing)
        else spring(
            stiffness = Spring.StiffnessLow,
            dampingRatio = Spring.DampingRatioMediumBouncy
        ),
        label = "screenOffsetY"
    )
    LaunchedEffect(Unit) { screenVisible = true }
    BackHandler(enabled = !isClosing) { navigateBack() }

    val initiateCall = { number: String ->
//        placeCallWithSimPreference(context, number, simPref) {
//            pendingNumber = number; showSimPicker = true
//        }
        callLauncher.dial(number, contact)
    }

    val initiateMessage = { number: String ->
        context.startActivity(
            Intent(
                Intent.ACTION_VIEW,
                "sms:$number".toUri()
            )
        )
    }

    val initiateEmail = { email: String ->
        context.startActivity(Intent(Intent.ACTION_SENDTO,
            "mailto:$email".toUri()))
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            val currentContact = contact
            if (currentContact != null) {
                contactsViewModel.setCustomRingtone(currentContact.id, uri?.toString())
                contact = currentContact.copy(customRingtone = uri?.toString())
            }
        }
    }

    val showSimLabel = hasDualSim(context)

    val shareText = stringResource(R.string.share)
    val nameText = stringResource(R.string.name)
    val phoneNumberText = stringResource(R.string.phone_number)
    val shareContact = { number: String ->
        val name = if (displayName != number) "$nameText: $displayName\n" else ""
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "$name$phoneNumberText: $number")
        }
        context.startActivity(Intent.createChooser(intent, shareText))
    }

    val dialogContact = contact
    if (showSharePicker && dialogContact != null) {
        NumberPickerDialog(numbers = dialogContact.phoneNumbers, onDismissRequest = { showSharePicker = false }, onNumberSelected = { showSharePicker = false; shareContact(it) })
    }
    if (showNumberPicker && dialogContact != null) {
        NumberPickerDialog(numbers = dialogContact.phoneNumbers, onDismissRequest = { showNumberPicker = false }, onNumberSelected = { showNumberPicker = false; initiateCall(it) })
    }
    if (showMessagePicker && dialogContact != null) {
        NumberPickerDialog(numbers = dialogContact.phoneNumbers, onDismissRequest = { showMessagePicker = false }, onNumberSelected = { showMessagePicker = false; messageLauncher.sendMessage(it) })
    }
    if (showVideoPicker && dialogContact != null) {
        NumberPickerDialog(numbers = dialogContact.phoneNumbers, onDismissRequest = { showVideoPicker = false }, onNumberSelected = { showVideoPicker = false; videoLauncher.startVideoCall(it) })
    }
    if (showEmailPicker && dialogContact != null) {
        NumberPickerDialog(numbers = dialogContact.emails.map {it.value}, onDismissRequest = { showEmailPicker = false }, onNumberSelected = { showEmailPicker = false; initiateEmail(it) }, icon = Icons.Rounded.Email)
    }
    if (showSimPicker && pendingNumber != null) {
        SimPickerDialog(onDismissRequest = { showSimPicker = false }, onSimSelected = { handle -> pendingNumber?.let { makeCall(context, it, handle) }; showSimPicker = false })
    }
    if (showQrDialog) {
        QrCodeDialog(name = displayName, phone = pendingQrNumber ?: displayPhone, email = contact?.emails?.firstOrNull()?.value, contact = contact, onDismiss = { showQrDialog = false })
    }
    if (showQrDialogPicker && dialogContact != null) {
        NumberPickerDialog(
            numbers = dialogContact.phoneNumbers,
            onDismissRequest = { showQrDialogPicker = false },
            onNumberSelected = { pendingQrNumber = it; showQrDialogPicker = false; showQrDialog = true }
        )
    }

    val shortcutNumbers = remember(contact, phoneNumber) {
        contact?.phoneNumbers?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }
            ?: listOfNotNull(phoneNumber?.takeIf { it.isNotBlank() && it != "Unknown" })
    }
    if (showShortcutNumberPicker) {
        NumberPickerDialog(
            numbers = shortcutNumbers,
            onDismissRequest = { showShortcutNumberPicker = false },
            onNumberSelected = { number ->
                showShortcutNumberPicker = false
                pendingShortcutNumber = number
                showShortcutActionPicker = true
            }
        )
    }

    val saveText = stringResource(R.string.saved)
    val failedText = stringResource(R.string.save_failed)
    val savePhotoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/jpeg")
    ) { targetUri ->
        val sourceUri = contact?.photoUri ?: return@rememberLauncherForActivityResult
        if (targetUri != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(sourceUri.toUri())?.use { input ->
                        context.contentResolver.openOutputStream(targetUri)?.use { output ->
                            input.copyTo(output)
                        }
                    } ?: throw IllegalStateException("Cannot open source")
                    withContext(Dispatchers.Main) {
                        context.toast(saveText)
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        context.toast(failedText)
                    }
                }
            }
        }
    }
    if (showShortcutActionPicker && pendingShortcutNumber != null) {
        val shortcutNumber = pendingShortcutNumber!!
        val shortcutKeyId = contact?.id ?: shortcutNumber
        val toast = stringResource(R.string.shortcut_save_number)
        ShortcutActionDialog(
            onOpenContactInfo = {
                showShortcutActionPicker = false
                if (contact != null) {
                    ContactShortcutUtils.pinOpenContactShortcut(
                        context, contact!!.id, displayName, contact!!.photoUri
                    )
                } else {
                    context.toast(toast)
                }
            },
            onCallDirectly = {
                showShortcutActionPicker = false
                ContactShortcutUtils.pinCallShortcut(
                    context, shortcutKeyId, displayName, shortcutNumber, contact?.photoUri
                )
            },
            onDismiss = { showShortcutActionPicker = false }
        )
    }

    if (showMoveDialog) {
        val textToast = stringResource(R.string.contact_moved_successfully)
        MoveSingleContactDialog(
            contact = contact!!,
            availableAccounts = availableAccountsForMoving,
            currentAccountKey = if (contact!!.isPrivate) PRIVATE_SOURCE_KEY
            else if (contact!!.accountName == null && contact!!.accountType == null) LOCAL_SOURCE_KEY
            else accountSourceKey(contact!!.accountType, contact!!.accountName),
            contactsViewModel = contactsViewModel,
            onDismiss = {
                doHapticIfNeed(context, prefs)
                showMoveDialog = false
            },
            onSuccess = { selectedAccount, isPrivate, newContactId ->
                doHapticIfNeed(context, prefs)
                context.toast(textToast)
                // Updating local data
                contact = contact!!.copy(
                    id = newContactId,
                    accountName = selectedAccount?.name,
                    accountType = selectedAccount?.type,
                    isPrivate = isPrivate
                )
                contactAccount = selectedAccount
            }
        )
    }

    if (showDeleteDialog) {
        var trashEnabled by remember { mutableStateOf(prefs.isContactsTrashEnabled()) }
        RillDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = if (trashEnabled) stringResource(R.string.trash_contact) else stringResource(R.string.delete_contact),
            icon = ImageVector.vectorResource(id = R.drawable.ic_delete),
            iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkRed,
            iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorRed,
            confirmButton = {
                TextButton(onClick = {
                    doHapticIfNeed(context, prefs)
                    showDeleteDialog = false
                    val targetId = contact?.id?.takeIf { it.isNotBlank() } ?: contactId
                    if (targetId != null) {
                        contactsViewModel.deleteContact(targetId)
                        navigator.navigateUp()
                    }
                }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    doHapticIfNeed(context, prefs)
                    showDeleteDialog = false }
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        ) {
            Text(
                if (trashEnabled) stringResource(R.string.trash_contact_subtitle) else stringResource(R.string.delete_contact_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showCallingCardEditor) {
        CallingCardEditorDialog(
            contactName = displayName.orEmpty(),
            phoneNumber = knownNumbers.firstOrNull().orEmpty(),
            contactPhotoUri = contact?.photoUri,
            initialBackgroundUri = callBackground,
            inheritedBackgroundUri = CallBackgroundStore.defaultModel(context),
            initialStyle = callingCardStyle ?: defaultCardStyle,
            fallbackStyle = defaultCardStyle,
            onDismiss = { showCallingCardEditor = false },
            onDone = { result ->
                showCallingCardEditor = false
                scope.launch {
                    backgroundSaving = true
                    if (result.backgroundUri != callBackground) {
                        if (result.backgroundUri == null) {
                            CallBackgroundStore.clear(
                                context,
                                backgroundContactId,
                                backgroundNumbers
                            )
                            callBackground = null
                        } else {
                            val saved = CallBackgroundStore.save(
                                context,
                                backgroundContactId,
                                backgroundNumbers,
                                result.backgroundUri.toUri()
                            )
                            if (saved) {
                                callBackground = CallBackgroundStore.peek(
                                    context,
                                    backgroundContactId,
                                    backgroundNumbers
                                )
                            } else {
                                snackbarHostState.showSnackbar(backgroundErrorMessage)
                            }
                        }
                    }

                    val nextStyle = result.style
                    val storedStyle = callingCardStyle
                    when {
                        nextStyle == null -> {
                            CallingCardStore.clear(context, backgroundContactId, backgroundNumbers)
                            callingCardStyle = null
                        }
                        // Pressing Done without customizing must not pin the
                        // global default onto this contact.
                        storedStyle == null && nextStyle == defaultCardStyle -> Unit
                        nextStyle == storedStyle -> Unit
                        else -> {
                            CallingCardStore.save(
                                context,
                                backgroundContactId,
                                backgroundNumbers,
                                nextStyle
                            )
                            callingCardStyle = CallingCardStore.peek(
                                context,
                                backgroundContactId,
                                backgroundNumbers
                            )
                        }
                    }
                    backgroundSaving = false
                }
            }
        )
    }

    var editingNoteNumber by remember { mutableStateOf<String?>(null) }
    if (showNoteEditor) {
        NoteEditorDialog(
            contactName = displayName,
            phoneNumber = editingNoteNumber!!,
            onDismiss = {
                showNoteEditor = false
                editingNoteNumber = null
            }
        )
    }

    var showAboutNotesDialog by remember { mutableStateOf(false) }
    if (showAboutNotesDialog) {
        RillDialog(
            onDismissRequest = { showAboutNotesDialog = false },
            title = stringResource(R.string.about_call_notes),
            icon = Icons.AutoMirrored.Rounded.Help,
            iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkAmber,
            iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorAmber,
            confirmButton = {
                TextButton(onClick = {
                    doHapticIfNeed(context, prefs)
                    showAboutNotesDialog = false
                }) {
                    Text(
                        stringResource(R.string.close),
                        textAlign = TextAlign.End,
                    )
                }
            },
            dismissButton = {
                doHapticIfNeed(context, prefs)
                val notesDir = NoteManager.getNotesDir(context).absolutePath
                TextButton(onClick = {
                    showAboutNotesDialog = false
                    context.copyToClipboard(notesDir)
                }) {
                    Text(stringResource(R.string.copy_path))
                }
            }
        ) {
            Text(stringResource(R.string.about_call_notes_subtitle))
        }
    }

    val initiateAddCallNote = { number: String ->
        if (number != unknownLabel) {
            editingNoteNumber = number
            showNoteEditor = true
        }
    }

    if (showAddCallNotePicker && contact != null) {
        NumberPickerDialog(
            numbers = contact!!.phoneNumbers,
            onDismissRequest = { doHapticIfNeed(context, prefs); showAddCallNotePicker = false },
            onNumberSelected = { doHapticIfNeed(context, prefs); showAddCallNotePicker = false; initiateAddCallNote(it) }
        )
    }

    if (showSourcesDialog && contact != null) {
        SourcesDialog(
            contact = contact!!,
            sources = contactSources,
            navigator = navigator,
            navigateBack = { navigateBack() },
            onDismiss = {
                doHapticIfNeed(context, prefs)
                showSourcesDialog = false
            }
        )
    }

    // We track when the title should be displayed
    val showTitle by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex >= 1
        }
    }
    val titleAlpha by animateFloatAsState(
        targetValue = if (showTitle) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "titleAlpha"
    )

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

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val showCallBackground = !callBackground.isNullOrEmpty() && !isLandscape

    val scrollProgress by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            if (total <= 1) 0f
            else listState.firstVisibleItemIndex.toFloat() / (total - 1)
        }
    }
    val animatedProgress by animateFloatAsState(
        targetValue = scrollProgress,
        animationSpec = tween(300),
        label = "gradient"
    )
    Box(modifier = Modifier.fillMaxSize()) {
        if (showCallBackground) {
            val backgroundBlurDp = callingCardStyle?.blurRadiusDp ?: 0
            CallingCardWallpaperImage(
                model = callBackground,
                modifier = Modifier.fillMaxSize(),
                scale = callingCardStyle?.bgScale ?: CallingCardStyle.DEFAULT_BG_SCALE,
                offsetX = callingCardStyle?.bgOffsetX ?: 0f,
                offsetY = callingCardStyle?.bgOffsetY ?: 0f,
                blurDp = backgroundBlurDp
            )

            val alphaFraction = (animatedProgress / 0.3f).pow(0.7f).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to MaterialTheme.colorScheme.surface.copy(
                                    alpha = lerp(0f, 1f, alphaFraction)
                                ),
                                0.6f to MaterialTheme.colorScheme.surface,
                                1f to MaterialTheme.colorScheme.surface
                            )
                        )
                )
            }
        }

        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    windowInsets = WindowInsets.systemBars.only(
                        if (isRotation90) WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                        else WindowInsetsSides.Top
                    ),
                    title = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer { alpha = titleAlpha }
                        ) {
                            TitleLight(displayName)
                        }
                    },
                    navigationIcon = {
                        NavigationIcon(
                            modifier = Modifier
                                .padding(start = 12.dp, end = 10.dp)
                                .background(
                                    MaterialTheme.colorScheme.surface.copy(0.68f),
                                    CircleShape
                                ),
                            onClick = { navigateBack() })
                    },
                    actions = {
                        Spacer(modifier = Modifier.size(8.dp))
                        if (contact != null) {
                            val interactionSource = remember { MutableInteractionSource() }
                            val isPressed by interactionSource.collectIsPressedAsState()
                            val cornerRadius by animateDpAsState(
                                if (isPressed) 8.dp else 40.dp,
                                spring(stiffness = Spring.StiffnessMediumLow),
                                label = "ButtonShapeAnimation"
                            )
                            IconButton(
                                onClick = {
                                    doHapticIfNeed(context, prefs)
                                    contact?.let { thisContact ->
                                        val newFavorite = !thisContact.isFavorite
                                        contact = thisContact.copy(isFavorite = newFavorite)
                                        contactsViewModel.toggleFavorite(thisContact)
                                    }
                                },
                                interactionSource = interactionSource,
                                modifier = Modifier.width(32.dp),
                                shape = RoundedCornerShape(cornerRadius),
                                colors = if (isFavorite) IconButtonDefaults.iconButtonColors(
                                    contentColor = MaterialTheme.colorScheme.primary,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer
                                ) else IconButtonDefaults.iconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surface.copy(0.68f)
                                )
                            ) {
                                Icon(
                                    if (isFavorite) Icons.Default.Star else Icons.Default.StarOutline,
                                    stringResource(if (isFavorite) R.string.remove_from_favorites else R.string.add_to_favorites))
                            }
                            if (!isReadOnly) {
                                Spacer(modifier = Modifier.size(8.dp))
                                IconButton(
                                    onClick = {
                                        doHapticIfNeed(context, prefs)
                                        if (contactSources.size > 1) {
                                            showSourcesDialog = true
                                        } else {
                                            navController.navigate(ContactEditScreenDestination(contactId = contact!!.id).route) {
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                    },
                                    colors = IconButtonDefaults.iconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surface.copy(0.68f)
                                    )
                                ) { Icon(Icons.Outlined.Edit, stringResource(R.string.edit_contact)) }
                            }
                        } else if (!phoneNumber.isNullOrBlank()) {
                            IconButton(
                                onClick = {
                                    doHapticIfNeed(context, prefs)
                                    navigator.navigate(ContactEditScreenDestination(initialPhone = phoneNumber, initialName = initialName))
                                },
                                colors = IconButtonDefaults.iconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surface.copy(0.68f)
                                )
                            ) { Icon(Icons.Rounded.PersonAdd, stringResource(R.string.add_contact)) }
                        }
                        if (contact != null) {
                            IconButton(
                                onClick = {
                                    doHapticIfNeed(context, prefs)
                                    scope.launch {
                                        val lastIndex = listState.layoutInfo.totalItemsCount - 2
                                        listState.animateScrollToItem(lastIndex)
                                    }
                                },
                                colors = IconButtonDefaults.iconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surface.copy(0.68f)
                                )
                            ) { Icon(ImageVector.vectorResource(id = R.drawable.ic_settings_account_box), stringResource(R.string.contacts_settings)) }
                        }
                        Spacer(modifier = Modifier.size(4.dp))
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            }
        ) { innerPadding ->
            Box(modifier = Modifier
//            .padding(innerPadding)
                .padding(
                    top = innerPadding.calculateTopPadding(),
                    start = 0.dp,
                    end = 0.dp,
                    bottom = 0.dp
                )
                .fillMaxSize()
                .alpha(screenAlpha)
                .offset(y = screenOffsetY)
            ) {
                if (!hasContactsPermission) {
                    PermissionDeniedView(
                        icon = Icons.Rounded.People,
                        title = stringResource(R.string.contacts_permission),
                        description = stringResource(R.string.contacts_permission_description),
                        onGrantClick = { permissionLauncher.launch(Manifest.permission.READ_CONTACTS) }
                    )
                } else if (isFullLoading) {
                    RillLoadingIndicatorView()
                } else {
                    if (isLandscape) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.Top
                        ) {
                            // Left column - avatar
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .then(
                                        if (isRotation90) Modifier.navigationBarsPadding()
                                        else Modifier
                                    )
                                    .padding(bottom = 24.dp)
                                    .fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                RillAvatar(
                                    name = avatarName,
                                    photoUri = contact?.photoUri,
                                    modifier = Modifier
                                        .size(180.dp)
                                        .clickable { showFullScreenPhoto = true },
                                    shape = CircleShape
                                )
                            }

                            // Right column contains all other content
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .weight(1.7f),
                                contentPadding = PaddingValues(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                item {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = displayName,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            style = MaterialTheme.typography.headlineLarge,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        )
                                        if (contact?.nickname != "") {
                                            contact?.nickname?.let {
                                                Spacer(modifier = Modifier.height(12.dp))
                                                Text(
                                                    text = it,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    textAlign = TextAlign.Center,
                                                )
                                            }
                                        }
                                        if (companyAndJob != "") {
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Text(
                                                text = companyAndJob,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                style = MaterialTheme.typography.bodyMedium,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }

                                item {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surface)
                                            .padding(vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        RillExpressiveButton(
                                            modifier = Modifier.weight(1f),
                                            icon = Icons.Rounded.Phone,
                                            label = stringResource(R.string.call),
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            enabled = (contact != null && contact?.phoneNumbers?.isNotEmpty() == true) || displayPhone != unknownLabel,
                                            onClick = {
                                                doHapticIfNeed(context, prefs)
                                                val c = contact
                                                if (c != null && defaultPhone != null) initiateCall(defaultPhone.number)
                                                else if (c != null && c.phoneNumbers.size > 1) showNumberPicker = true
                                                else if (displayPhone != unknownLabel) initiateCall(displayPhone)
                                            })
                                        val messageImageVector: ImageVector =
                                            ImageVector.vectorResource(id = R.drawable.ic_message_filled)
                                        RillExpressiveButton(
                                            modifier = Modifier.weight(1f),
                                            icon = messageImageVector,
                                            label = stringResource(R.string.message),
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            enabled = (contact != null && contact?.phoneNumbers?.isNotEmpty() == true) || displayPhone != unknownLabel,
                                            onClick = {
                                                doHapticIfNeed(context, prefs)
                                                val c = contact
                                                if (c != null && defaultPhone != null) messageLauncher.sendMessage(defaultPhone.number, c)
                                                else if (c != null && c.phoneNumbers.size > 1) showMessagePicker = true
                                                else if (displayPhone != unknownLabel) messageLauncher.sendMessage(displayPhone)
                                            })
                                        val videoImageVector: ImageVector =
                                            ImageVector.vectorResource(id = R.drawable.ic_video_camera)
                                        RillExpressiveButton(
                                            modifier = Modifier.weight(1f),
                                            icon = videoImageVector,
                                            label = stringResource(R.string.video),
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            enabled = (contact != null && contact?.phoneNumbers?.isNotEmpty() == true) || displayPhone != unknownLabel,
                                            onClick = {
                                                doHapticIfNeed(context, prefs)
                                                val c = contact
                                                if (c != null && defaultPhone != null) videoLauncher.startVideoCall(defaultPhone.number, c)
                                                else if (c != null && c.phoneNumbers.size > 1) showVideoPicker = true
                                                else if (displayPhone != unknownLabel) videoLauncher.startVideoCall(displayPhone)
                                            })
                                        RillExpressiveButton(
                                            modifier = Modifier.weight(1f),
                                            icon = Icons.Rounded.Email,
                                            label = stringResource(R.string.email),
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            enabled = contact?.emails?.isNotEmpty() == true,
                                            onClick = {
                                                doHapticIfNeed(context, prefs)
                                                val c = contact
                                                if (c != null && c.emails.size > 1) showEmailPicker =
                                                    true
                                                else if (c != null && c.emails.isNotEmpty()) initiateEmail(
                                                    c.emails.first().value
                                                )
                                            })
                                    }
                                }

                                // Contact Info
                                item {
                                    RillExpressiveCard(title = stringResource(R.string.contact_info)) {
                                        val screenWidth = configuration.screenWidthDp.dp
                                        val middleOfScreen = screenWidth / 3
                                        val offsetMenu = DpOffset(middleOfScreen, (-24).dp)
                                        if (contact != null) {
                                            val messageImageVector: ImageVector =
                                                ImageVector.vectorResource(id = R.drawable.ic_message_outline)
                                            val numberSize = contact!!.phoneDetails.size
                                            contact!!.phoneDetails.forEachIndexed { index, phoneDetail ->
                                                val recentText = stringResource(R.string.recent_number)
                                                val recent = if (normalizePhoneNumber(phoneDetail.number) == phoneNumber && numberSize > 1) " • $recentText" else ""
                                                val isDefault = defaultPhone != null && phoneDetail.number == defaultPhone.number && numberSize > 1
                                                val default = stringResource(R.string.default_number)
                                                val label =
                                                    if (isDefault) getPhoneTypeText(context, phoneDetail.type, phoneDetail.label) + " • $default" + recent
                                                    else getPhoneTypeText(context, phoneDetail.type, phoneDetail.label) + recent
                                                val interactionSource = remember { MutableInteractionSource() }
                                                Box {
                                                    var showOverflowMenu by remember { mutableStateOf(false) }
                                                    val numberBlocked = isNumberBlocked(phoneDetail.number)
                                                    RillListItem(
                                                        headline = formatPhoneNumber(phoneDetail.number, region).forceLtr(),
                                                        supporting = label,
                                                        leadingIcon = if (numberBlocked) Icons.Rounded.Block
                                                        else if (isDefault) ImageVector.vectorResource(id = R.drawable.ic_phone_star)
                                                        else Icons.Rounded.Phone,
                                                        iconContainerColor =
                                                            if (numberBlocked) MaterialTheme.colorScheme.customColors.colorDarkRed
                                                            else if (isDefault) MaterialTheme.colorScheme.onSecondaryContainer else null,
                                                        iconBgContainerColor =
                                                            if (numberBlocked) MaterialTheme.colorScheme.customColors.colorRed
                                                            else if (isDefault) MaterialTheme.colorScheme.primaryContainer else null,
                                                        trailingIcon = messageImageVector,
                                                        modifierTrailingIcon = Modifier
                                                            .padding(end = 8.dp)
                                                            .size(24.dp)
                                                            .combinedClickable(
                                                                interactionSource = interactionSource,
                                                                indication = ripple(
                                                                    bounded = false,
                                                                    radius = 24.dp
                                                                ),
                                                                onClick = {
                                                                    doHapticIfNeed(context, prefs)
                                                                    initiateMessage(phoneDetail.number)
                                                                }
                                                            ),
                                                        onClick = { initiateCall(phoneDetail.number) },
                                                        onLongClick = { showOverflowMenu = true }
                                                    )
                                                    // Dropdown menu
                                                    DropdownMenu(
                                                        shape = MaterialTheme.shapes.large,
                                                        expanded = showOverflowMenu,
                                                        onDismissRequest = { showOverflowMenu = false },
                                                        offset = offsetMenu,
                                                    ) {
                                                        DropdownMenuItem(
                                                            contentPadding = PaddingValues(horizontal = 24.dp),
                                                            text = {
                                                                Text(
                                                                    phoneDetail.number.forceLtr(),
                                                                    style = MaterialTheme.typography.bodyLarge,
                                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                                )
                                                            },
                                                            onClick = { },
                                                            enabled = false
                                                        )
                                                        DropdownMenuItem(
                                                            contentPadding = PaddingValues(horizontal = 24.dp),
                                                            text = { Text(if (numberBlocked) stringResource(R.string.action_unblock_number) else stringResource(R.string.action_block_number)) },
                                                            onClick = {
                                                                doHapticIfNeed(context, prefs)
                                                                showOverflowMenu = false
                                                                if (numberBlocked) {
                                                                    BlockedNumbersManager.unblock(context, phoneDetail.number)
                                                                } else {
                                                                    BlockedNumbersManager.block(context, phoneDetail.number)
                                                                }
                                                                blockedVersion++
                                                            }
                                                        )
                                                        DropdownMenuItem(
                                                            contentPadding = PaddingValues(horizontal = 24.dp),
                                                            text = { Text(stringResource(R.string.add_note)) },
                                                            onClick = {
                                                                doHapticIfNeed(context, prefs)
                                                                showOverflowMenu = false
                                                                editingNoteNumber = phoneDetail.number
                                                                showNoteEditor = true
                                                            }
                                                        )
                                                        DropdownMenuItem(
                                                            contentPadding = PaddingValues(horizontal = 24.dp),
                                                            text = { Text(stringResource(R.string.copy)) },
                                                            onClick = {
                                                                doHapticIfNeed(context, prefs)
                                                                showOverflowMenu = false
                                                                context.copyToClipboard(phoneDetail.number)
                                                            }
                                                        )
                                                        if (numberSize > 1) {
                                                            if (phoneDetail.number == defaultPhone?.number) {
                                                                val textToast = stringResource(R.string.default_phone_number_cleared)
                                                                DropdownMenuItem(
                                                                    contentPadding = PaddingValues(horizontal = 24.dp),
                                                                    text = { Text(stringResource(R.string.clear_default)) },
                                                                    onClick = {
                                                                        doHapticIfNeed(context, prefs)
                                                                        showOverflowMenu = false
                                                                        updateDefaultPhone(phoneDetail.number, false)
                                                                        context.toast(textToast)
                                                                    }
                                                                )
                                                            } else {
                                                                val message = stringResource(
                                                                    R.string.default_phone_set,
                                                                    phoneDetail.number.forceLtr()
                                                                )
                                                                DropdownMenuItem(
                                                                    contentPadding = PaddingValues(horizontal = 24.dp),
                                                                    text = { Text(stringResource(R.string.set_as_default)) },
                                                                    onClick = {
                                                                        doHapticIfNeed(context, prefs)
                                                                        showOverflowMenu = false
                                                                        updateDefaultPhone(phoneDetail.number, true)
                                                                        context.toast(message)
                                                                    }
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }

                                            contact!!.emails.forEachIndexed { index, email ->
                                                val label = getEmailTypeText(context, email.type, email.label)
                                                RillListItem(
                                                    headline = email.value,
                                                    supporting = label,
                                                    leadingIcon = Icons.Rounded.Email,
                                                    onClick = { initiateEmail(email.value) },
                                                    onLongClick = { context.copyToClipboard(email.value) }
                                                )
                                            }

                                            if (contact!!.phoneDetails.isEmpty() && contact!!.emails.isEmpty()) {
                                                if (isReadOnly) {
                                                    RillListItem(
                                                        headline = stringResource(R.string.no_contact_details),
                                                        onClick = { }
                                                    )
                                                } else {
                                                    RillListItem(
                                                        headline = stringResource(R.string.add_phone),
                                                        leadingIcon = Icons.Rounded.Add,
                                                        onClick = {
                                                            if (contactSources.size > 1) {
                                                                showSourcesDialog = true
                                                            } else {
                                                                navController.navigate(ContactEditScreenDestination(contactId = contact!!.id).route) {
                                                                    launchSingleTop = true
                                                                    restoreState = true
                                                                }
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                        } else if (!phoneNumber.isNullOrBlank()) {
                                            Box {
                                                var showOverflowMenu by remember { mutableStateOf(false) }
                                                RillListItem(
                                                    headline = formatPhoneNumber(phoneNumber, region).forceLtr(),
                                                    leadingIcon = Icons.Rounded.Phone,
                                                    onClick = { initiateCall(phoneNumber) },
                                                    onLongClick = { showOverflowMenu = true }
                                                )
                                                // Dropdown menu
                                                DropdownMenu(
                                                    shape = MaterialTheme.shapes.large,
                                                    expanded = showOverflowMenu,
                                                    onDismissRequest = { showOverflowMenu = false },
                                                    offset = offsetMenu,
                                                ) {
                                                    DropdownMenuItem(
                                                        contentPadding = PaddingValues(horizontal = 24.dp),
                                                        text = {
                                                            Text(
                                                                phoneNumber.forceLtr(),
                                                                style = MaterialTheme.typography.bodyLarge,
                                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                            )
                                                        },
                                                        onClick = { },
                                                        enabled = false
                                                    )
                                                    val numberBlocked = isNumberBlocked(phoneNumber)
                                                    DropdownMenuItem(
                                                        contentPadding = PaddingValues(horizontal = 24.dp),
                                                        text = { Text(if (numberBlocked) stringResource(R.string.action_unblock_number) else stringResource(R.string.action_block_number)) },
                                                        onClick = {
                                                            doHapticIfNeed(context, prefs)
                                                            showOverflowMenu = false
                                                            if (numberBlocked) {
                                                                BlockedNumbersManager.unblock(context, phoneNumber)
                                                            } else {
                                                                BlockedNumbersManager.block(context, phoneNumber)
                                                            }
                                                            blockedVersion++
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        contentPadding = PaddingValues(horizontal = 24.dp),
                                                        text = { Text(stringResource(R.string.copy)) },
                                                        onClick = {
                                                            doHapticIfNeed(context, prefs)
                                                            showOverflowMenu = false
                                                            context.copyToClipboard(phoneNumber)
                                                        }
                                                    )
                                                }
                                            }
                                        } else {
                                            RillListItem(
                                                headline = stringResource(R.string.label_unknown_number),
                                                leadingIcon = Icons.Rounded.QuestionMark,
                                                onClick = {}
                                            )
                                        }
                                    }
                                }

                                // Call Notes section (between Contact Info and Recent Activity)
                                if (!isReadOnly && phoneNumbersList.isNotEmpty()) item {
                                    var refreshTrigger by remember { mutableIntStateOf(0) }

                                    // Get all the notes for all issues
                                    val allNotes = remember(contact, refreshTrigger) {
                                        if (phoneNumbersList.isNotEmpty()) {
                                            NoteManager.getAllNotesForNumbers(context, phoneNumbersList)
                                        } else {
                                            emptyMap()
                                        }
                                    }
                                    // Refresh after closing the editor
                                    LaunchedEffect(showNoteEditor) {
                                        if (!showNoteEditor) {
                                            refreshTrigger++
                                        }
                                    }

                                    RillExpressiveCard(
                                        title = stringResource(R.string.call_notes),
                                        trailingIcon = Icons.AutoMirrored.Outlined.HelpOutline,
                                        onTrailingIconClick = {
                                            doHapticIfNeed(context, prefs)
                                            showAboutNotesDialog = true
                                        }
                                    ) {
                                        if (allNotes.isEmpty()) {
                                            // No notes; display the "Add" button
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(
                                                        color = cardColor,
                                                        shape = MaterialTheme.shapes.extraLarge.copy(
                                                            topStart = CornerSize(
                                                                cardCornerExtraSmall
                                                            ),
                                                            topEnd = CornerSize(cardCornerExtraSmall)
                                                        )
                                                    )
                                                    .combinedClickable(
                                                        onClick = {
                                                            doHapticIfNeed(context, prefs)
                                                            if (contact != null && contact!!.phoneNumbers.size > 1) showAddCallNotePicker =
                                                                true
                                                            else if (displayPhone != unknownLabel) initiateAddCallNote(
                                                                displayPhone
                                                            )
                                                        }
                                                    )
                                                    .padding(vertical = 16.dp, horizontal = 24.dp)
                                            ) {
                                                Text(
                                                    text = "+ " + stringResource(R.string.add_note),
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                )
                                            }
                                        } else {
                                            // Here is a list of all notes
                                            allNotes.forEach { (number, noteContent) ->
                                                val annotated = buildClickableAnnotatedString(noteContent)
                                                RillListItem(
                                                    headline = number,
                                                    annotated = annotated,
                                                    leadingIcon = Icons.AutoMirrored.Outlined.StickyNote2,
                                                    onClick = {
                                                        editingNoteNumber = number
                                                        showNoteEditor = true
                                                    },
                                                    onLongClick = {
                                                        if (noteContent.isNotBlank()) {
                                                            context.copyToClipboard(noteContent)
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                val notes = contact?.notes
                                if (!notes.isNullOrBlank()) {
                                    item {
                                        RillExpressiveCard(title = stringResource(R.string.notes_contact)) {
                                            val annotated = buildClickableAnnotatedString(notes)
                                            RillListItem(
                                                annotated = annotated,
                                                leadingIcon = Icons.AutoMirrored.Rounded.StickyNote2,
                                                onClick = {},
                                                onLongClick = {
                                                    context.copyToClipboard(notes)
                                                }
                                            )
                                        }
                                    }
                                }

                                // Events & Addresses
                                if (contact != null && (contact!!.events.isNotEmpty() || contact!!.addresses.isNotEmpty())) {
                                    item {
                                        RillExpressiveCard(
                                            title = stringResource(R.string.other_information),
                                        ) {
                                            contact!!.events.forEachIndexed { index, event ->
                                                val isBirthday =
                                                    event.type == ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY
                                                val label = getEventTypeText(context, event.type, event.label)
                                                val formattedDate = remember(event.date, isBirthday) {
                                                    formatContactEventDate(
                                                        rawDate = event.date,
                                                        withYear = !isBirthday || !event.date.startsWith("--"),
                                                        showAge = isBirthday
                                                    )
                                                }
                                                RillListItem(
                                                    headline = formattedDate,
                                                    supporting = label,
                                                    leadingIcon = if (isBirthday) Icons.Outlined.Cake else Icons.Outlined.Event,
                                                    onClick = {
                                                        val eventMillis = stringToUtcMillis(event.date)
                                                        if (eventMillis != null) {
                                                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                                                timeInMillis = eventMillis
                                                            }
                                                            val currentYear = Calendar.getInstance().get(Calendar.YEAR)
                                                            val calendar = Calendar.getInstance().apply {
                                                                set(Calendar.YEAR, currentYear)
                                                                set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                                                                set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                                                                set(Calendar.HOUR_OF_DAY, 12)
                                                                set(Calendar.MINUTE, 0)
                                                                set(Calendar.SECOND, 0)
                                                                set(Calendar.MILLISECOND, 0)
                                                            }
                                                            val uri =
                                                                "content://com.android.calendar/time/${calendar.timeInMillis}".toUri()
                                                            try {
                                                                context.startActivity(
                                                                    Intent(
                                                                        Intent.ACTION_VIEW,
                                                                        uri
                                                                    )
                                                                )
                                                            } catch (_: Exception) {}
                                                        }
                                                    },
                                                    onLongClick = {
                                                        val copyDate = formatContactEventDate(
                                                            rawDate = event.date,
                                                            withYear = !isBirthday || !event.date.startsWith("--"),
                                                            showAge = false
                                                        )
                                                        context.copyToClipboard(copyDate)
                                                    }
                                                )
                                            }
                                            contact!!.addresses.forEachIndexed { index, address ->
                                                val interactionSource = remember { MutableInteractionSource() }
                                                val label =
                                                    getAddressTypeText(context, address.type, address.label)
                                                RillListItem(
                                                    headline = address.formattedAddress,
                                                    supporting = label,
                                                    leadingIcon = Icons.Rounded.LocationOn,
                                                    trailingIcon = Icons.Outlined.Directions,
                                                    modifierTrailingIcon = Modifier
                                                        .padding(end = 8.dp)
                                                        .size(24.dp)
                                                        .combinedClickable(
                                                            interactionSource = interactionSource,
                                                            indication = ripple(
                                                                bounded = false,
                                                                radius = 24.dp
                                                            ),
                                                            onClick = {
                                                                doHapticIfNeed(context, prefs)
                                                                val encodedAddress = Uri.encode(address.formattedAddress)
                                                                try {
                                                                    context.startActivity(
                                                                        Intent(
                                                                            Intent.ACTION_VIEW,
                                                                            "google.navigation:q=$encodedAddress".toUri()
                                                                        )
                                                                    )
                                                                } catch (_: Exception) {}
                                                            }),
                                                    onClick = {
                                                        val encodedAddress = Uri.encode(address.formattedAddress)
                                                        try {
                                                            context.startActivity(
                                                                Intent(
                                                                    Intent.ACTION_VIEW,
                                                                    "geo:0,0?q=$encodedAddress".toUri()
                                                                )
                                                            )
                                                        } catch (_: Exception) {}
                                                    },
                                                    onLongClick = { context.copyToClipboard(address.formattedAddress) }
                                                )
                                            }
                                        }
                                    }
                                }

                                // Recent Activity
                                if (contactLogs.isNotEmpty()) {
                                    val hasMultipleNumbers = contactLogs.distinctBy { it.number }.size > 1 || (contact?.phoneNumbers != null && contact?.phoneNumbers?.size!! > 1)
                                    item {
                                        RillExpressiveCard(
                                            title = stringResource(R.string.recent_activity),
                                        ) {
                                            Column(modifier = Modifier.animateContentSize()) {
                                                contactLogs.take(3).forEachIndexed { index, log ->
                                                    val matchingRecording = remember(log, allRecordings) {
                                                        findMatchingRecording(log, allRecordings)
                                                    }
                                                    CallLogTileSimple(
                                                        log,
                                                        showNumber = hasMultipleNumbers,
                                                        showSimLabel = showSimLabel,
                                                        matchingRecording = matchingRecording,
                                                        onRecordingClick = { rec ->
                                                            navigator.navigate(
                                                                PlaybackRouteDestination(
                                                                    recordingUri = rec.uri.toString()
                                                                )
                                                            )
                                                        },
                                                    )
                                                    if (index < 2 && index < contactLogs.size - 1) {
                                                        Spacer(modifier = Modifier.height(2.dp))
                                                    }
                                                }
                                                if (contactLogs.size > 3) {
                                                    val finalContactId = if (contact?.id != null) contact!!.id
                                                    else if (contactId != "null") contactId else null
                                                    val finalPhoneNumber = phoneNumber
                                                        ?: contact?.phoneNumbers?.firstOrNull()
                                                        ?: contactLogs.firstOrNull()?.number
                                                    TextButton(
                                                        onClick = {
                                                            doHapticIfNeed(context, prefs)
                                                            navigator.navigate(CallLogFullScreenDestination(
                                                                contactId = finalContactId,
                                                                phoneNumber = finalPhoneNumber,
                                                                numbersList = contact?.phoneNumbers?.toTypedArray()
                                                            ))
                                                        },
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .offset(x = 0.dp, y = (-2).dp), // We'll make up for the indentation
                                                        colors = ButtonDefaults.textButtonColors().copy(containerColor = cardColor),
                                                        shape = MaterialTheme.shapes.extraLarge.copy(
                                                            topStart = CornerSize(cardCornerExtraSmall),
                                                            topEnd = CornerSize(cardCornerExtraSmall)
                                                        ),
                                                    ) {
                                                        Text(stringResource(R.string.show_full_history))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Contact Settings
                                if (phoneNumbersList.isNotEmpty()) item {
                                    RillExpressiveCard(title = stringResource(R.string.contacts_settings)) {
                                        if (contact != null && !isReadOnly) {
                                            val customRingtoneLabel = stringResource(R.string.ringtone_custom)
                                            val currentRingtone = contact!!.customRingtone?.let { uriStr ->
                                                runCatching { RingtoneManager.getRingtone(context,
                                                    uriStr.toUri())?.getTitle(context) }.getOrNull() ?: customRingtoneLabel
                                            } ?: stringResource(R.string.default_number)
                                            val contactRingtone = stringResource(R.string.contact_ringtone)
                                            RillListItem(
                                                headline = contactRingtone,
                                                supporting = currentRingtone,
                                                leadingIcon = Icons.Rounded.MusicNote,
                                                onClick = {
                                                    val intent =
                                                        Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                                            putExtra(
                                                                RingtoneManager.EXTRA_RINGTONE_TYPE,
                                                                RingtoneManager.TYPE_RINGTONE
                                                            )
                                                            putExtra(
                                                                RingtoneManager.EXTRA_RINGTONE_TITLE,
                                                                contactRingtone
                                                            )
                                                            putExtra(
                                                                RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                                                contact!!.customRingtone?.toUri()
                                                            )
                                                        }
                                                    ringtonePickerLauncher.launch(intent)
                                                }
                                            )
                                            CallBackgroundRow(
                                                background = callBackground,
                                                saving = backgroundSaving,
                                                onClick = onBackgroundClick
                                            )
                                        }
                                        val interactionSource = remember { MutableInteractionSource() }
                                        RillListItem(
                                            headline = stringResource(R.string.share),
                                            supporting = stringResource(R.string.share_subtitle),
                                            leadingIcon = Icons.Rounded.Share,
                                            trailingIcon = Icons.Rounded.QrCode2,
                                            modifierTrailingIcon = Modifier
                                                .padding(end = 8.dp)
                                                .size(24.dp)
                                                .combinedClickable(
                                                    interactionSource = interactionSource,
                                                    indication = ripple(
                                                        bounded = false,
                                                        radius = 24.dp
                                                    ),
                                                    onClick = {
                                                        doHapticIfNeed(context, prefs)
                                                        pendingQrNumber = null; showQrDialog = true
                                                    }
                                                ),
                                            onClick = {
                                                if (contact != null && contact!!.phoneNumbers.size > 1) showSharePicker = true
                                                else shareContact(displayPhone) }
                                        )
                                        if (contact != null || shortcutNumbers.isNotEmpty()) {
                                            RillListItem(
                                                headline = stringResource(R.string.add_to_home_screen),
                                                leadingIcon = Icons.Rounded.Widgets,
                                                onClick = {
                                                    if (contact != null) {
                                                        if (shortcutNumbers.size > 1) {
                                                            showShortcutNumberPicker = true
                                                        } else if (shortcutNumbers.isEmpty()) {
                                                            ContactShortcutUtils.pinOpenContactShortcut(
                                                                context,
                                                                contact!!.id,
                                                                displayName,
                                                                contact!!.photoUri
                                                            )
                                                        } else {
                                                            pendingShortcutNumber = shortcutNumbers.first()
                                                            showShortcutActionPicker = true
                                                        }
                                                    } else if (shortcutNumbers.isNotEmpty()) {
                                                        val shortcutNumber = shortcutNumbers.first()
                                                        ContactShortcutUtils.pinCallShortcut(
                                                            context,
                                                            shortcutNumber,
                                                            displayName,
                                                            shortcutNumber,
                                                            null
                                                        )
                                                    }
                                                }
                                            )
                                        }
                                        if (contact != null && contactSources.size < 2 && !isReadOnly) {
                                            RillListItem(
                                                headline = stringResource(R.string.move_contact),
                                                supporting = stringResource(R.string.move_to_another_account),
                                                leadingIcon = Icons.AutoMirrored.Rounded.DriveFileMove,
                                                onClick = { showMoveDialog = true }
                                            )
                                        }
                                        val contactNumbers = if (contact != null) contact!!.phoneNumbers else listOf(displayPhone)
                                        val contactBlocked = contactNumbers.isNotEmpty() && contactNumbers.all { isNumberBlocked(it) }
                                        if (contactNumbers.isNotEmpty()) {
                                            RillListItem(
                                                headline =
                                                    if (contactBlocked) {
                                                        if (contact != null) stringResource(R.string.contact_unblock)
                                                        else stringResource(R.string.action_unblock_number)
                                                    } else {
                                                        if (contact != null) stringResource(R.string.contact_block)
                                                        else stringResource(R.string.action_block_number)
                                                    },
                                                supporting = if (contactBlocked) stringResource(R.string.contact_unblock_supporting)
                                                    else stringResource(R.string.contact_block_supporting),
                                                leadingIcon = if (contactBlocked) Icons.Rounded.LockOpen else Icons.Rounded.Block,
                                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkRed,
                                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorRed,
                                                onClick = {
                                                    contactNumbers.forEach { number ->
                                                        if (contactBlocked) {
                                                            BlockedNumbersManager.unblock(context, number)
                                                        } else {
                                                            BlockedNumbersManager.block(context, number)
                                                        }
                                                    }
                                                    blockedVersion++
                                                }
                                            )
                                        }
                                        if (contact != null) {
                                            RillListItem(
                                                headline = stringResource(R.string.delete),
                                                leadingIcon = ImageVector.vectorResource(id = R.drawable.ic_delete),
                                                iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkRed,
                                                iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorRed,
                                                onClick = { showDeleteDialog = true }
                                            )
                                        }
                                    }
                                }

                                // Contact Sources
                                if (contact != null && contactSources.size > 1) {
                                    item {
                                        RillExpressiveCard(title = stringResource(R.string.contact_sources)) {
                                            contactSources.forEachIndexed { index, source ->
                                                val readOnly = if (source.isReadOnly) " • " + stringResource(R.string.view_only) else ""
                                                val account = ContactUtils.getAccount(source.accountName, source.accountType)
                                                SourceItem(
                                                    modifier = Modifier.combinedClickable(
                                                        onClick = {
                                                            doHapticIfNeed(context, prefs)
                                                            showSourcesDialog = true
                                                        }
                                                    ),
                                                    leadingIcon = ContactUtils.getAccountIcon(account, contact!!.isPrivate),
                                                    headline = ContactUtils.getAccountName(account) + readOnly,
                                                    supporting = ContactUtils.getFriendlyAccountName(account),
                                                )
                                            }
                                        }
                                    }
                                } else if (contact != null) {
                                    item {
                                        RillExpressiveCard(title = stringResource(R.string.contact_sources)) {
                                            val readOnly = if (isReadOnly) " • " + stringResource(R.string.view_only) else ""
                                            SourceItem(
                                                modifier = Modifier,
                                                leadingIcon = ContactUtils.getAccountIcon(contactAccount, contact!!.isPrivate),
                                                headline = if (contactAccount != null) ContactUtils.getAccountName(contactAccount!!) + readOnly
                                                        else ContactUtils.getFriendlyAccountName(null, contact!!.isPrivate),
                                                supporting = if (contactAccount != null) ContactUtils.getFriendlyAccountName(contactAccount) else null,
                                            )
                                        }
                                    }
                                }

                                item { Spacer(modifier = Modifier.height(100.dp)) }
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            item {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier.wrapContentSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        RillAvatar(
                                            name = avatarName,
                                            photoUri = contact?.photoUri,
                                            modifier = Modifier
                                                .size(180.dp)
                                                .clickable { showFullScreenPhoto = true },
                                            shape = CircleShape
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(20.dp))
                                    Text(
                                        text = displayName,
                                        style = MaterialTheme.typography.headlineLarge.copy(
                                            shadow = Shadow(
                                                color = MaterialTheme.colorScheme.surface,
                                                offset = Offset(0f, 1.5f),
                                                blurRadius = 4f
                                            )
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    if (contact?.nickname != "") {
                                        contact?.nickname?.let {
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Text(
                                                text = it,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    shadow = Shadow(
                                                        color = MaterialTheme.colorScheme.surface,
                                                        offset = Offset(0f, 1.5f),
                                                        blurRadius = 4f
                                                    )
                                                ),
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }
                                    if (companyAndJob != "") {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = companyAndJob,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                shadow = Shadow(
                                                    color = MaterialTheme.colorScheme.surface,
                                                    offset = Offset(0f, 1.5f),
                                                    blurRadius = 4f
                                                )
                                            ),
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }

//                            stickyHeader {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (showCallBackground) Color.Transparent else MaterialTheme.colorScheme.surface,
                                        )
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    RillExpressiveButton(
                                        modifier = Modifier.weight(1f),
                                        icon = Icons.Rounded.Phone,
                                        label = stringResource(R.string.call),
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        enabled = (contact != null && contact?.phoneNumbers?.isNotEmpty() == true) || displayPhone != unknownLabel,
                                        onClick = {
                                            doHapticIfNeed(context, prefs)
                                            val c = contact
                                            if (c != null && defaultPhone != null) initiateCall(defaultPhone.number)
                                            else if (c != null && c.phoneNumbers.size > 1) showNumberPicker = true
                                            else if (displayPhone != unknownLabel) initiateCall(displayPhone)
                                        })
                                    val messageImageVector: ImageVector =
                                        ImageVector.vectorResource(id = R.drawable.ic_message_filled)
                                    RillExpressiveButton(
                                        modifier = Modifier.weight(1f),
                                        icon = messageImageVector,
                                        label = stringResource(R.string.message),
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        enabled = (contact != null && contact?.phoneNumbers?.isNotEmpty() == true) || displayPhone != unknownLabel,
                                        onClick = {
                                            doHapticIfNeed(context, prefs)
                                            val c = contact
                                            if (c != null && defaultPhone != null) messageLauncher.sendMessage(defaultPhone.number, c)
                                            else if (c != null && c.phoneNumbers.size > 1) showMessagePicker = true
                                            else if (displayPhone != unknownLabel) messageLauncher.sendMessage(displayPhone)
                                        })
                                    val videoImageVector: ImageVector =
                                        ImageVector.vectorResource(id = R.drawable.ic_video_camera)
                                    RillExpressiveButton(
                                        modifier = Modifier.weight(1f),
                                        icon = videoImageVector,
                                        label = stringResource(R.string.video),
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        enabled = (contact != null && contact?.phoneNumbers?.isNotEmpty() == true) || displayPhone != unknownLabel,
                                        onClick = {
                                            doHapticIfNeed(context, prefs)
                                            val c = contact
                                            if (c != null && defaultPhone != null) videoLauncher.startVideoCall(defaultPhone.number, c)
                                            else if (c != null && c.phoneNumbers.size > 1) showVideoPicker = true
                                            else if (displayPhone != unknownLabel) videoLauncher.startVideoCall(displayPhone)
                                        })
                                    RillExpressiveButton(
                                        modifier = Modifier.weight(1f),
                                        icon = Icons.Rounded.Email,
                                        label = stringResource(R.string.email),
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        enabled = contact?.emails?.isNotEmpty() == true,
                                        onClick = {
                                            doHapticIfNeed(context, prefs)
                                            val c = contact
                                            if (c != null && c.emails.size > 1) showEmailPicker =
                                                true
                                            else if (c != null && c.emails.isNotEmpty()) initiateEmail(
                                                c.emails.first().value
                                            )
                                        })
                                }
                            }

                            // Contact Info
                            item {
                                RillExpressiveCard(
                                    title = stringResource(R.string.contact_info),
                                ) {
                                    val screenWidth = configuration.screenWidthDp.dp
                                    val middleOfScreen = screenWidth / 3
                                    val offsetMenu = DpOffset(middleOfScreen, (-24).dp)
                                    if (contact != null) {
                                        val messageImageVector: ImageVector =
                                            ImageVector.vectorResource(id = R.drawable.ic_message_outline)
                                        val whatsappImageVector: ImageVector =
                                            ImageVector.vectorResource(id = R.drawable.ic_whatsapp)
                                        val numberSize = contact!!.phoneDetails.size
                                        val whatsappInstall =
                                            context.isPackageInstalled("com.whatsapp") || context.isPackageInstalled(
                                                "com.whatsapp.w4b"
                                            )
                                        contact!!.phoneDetails.forEachIndexed { index, phoneDetail ->
                                            val recentText = stringResource(R.string.recent_number)
                                            val recent = if (normalizePhoneNumber(phoneDetail.number) == phoneNumber && numberSize > 1) " • $recentText" else ""
                                            val isDefault = defaultPhone != null && phoneDetail.number == defaultPhone.number && numberSize > 1
                                            val default = stringResource(R.string.default_number)
                                            val label =
                                                if (isDefault) getPhoneTypeText(context, phoneDetail.type, phoneDetail.label) + " • $default" + recent
                                                else getPhoneTypeText(context, phoneDetail.type, phoneDetail.label) + recent
                                            Box {
                                                var showOverflowMenu by remember { mutableStateOf(false) }
                                                val numberBlocked = isNumberBlocked(phoneDetail.number)
                                                RillListItem(
                                                    headline = formatPhoneNumber(phoneDetail.number, region).forceLtr(),
                                                    supporting = label,
                                                    leadingIcon = if (numberBlocked) Icons.Rounded.Block
                                                    else if (isDefault) ImageVector.vectorResource(id = R.drawable.ic_phone_star)
                                                    else Icons.Rounded.Phone,
                                                    iconContainerColor =
                                                        if (numberBlocked) MaterialTheme.colorScheme.customColors.colorDarkRed
                                                        else if (isDefault) MaterialTheme.colorScheme.onSecondaryContainer else null,
                                                    iconBgContainerColor =
                                                        if (numberBlocked) MaterialTheme.colorScheme.customColors.colorRed
                                                        else if (isDefault) MaterialTheme.colorScheme.primaryContainer else null,
                                                    preTrailingIcon = if (whatsappInstall) whatsappImageVector else null,
                                                    modifierPreTrailingIcon = Modifier
                                                        .padding(end = 8.dp)
                                                        .size(24.dp)
                                                        .combinedClickable(
                                                            interactionSource = null,
                                                            indication = ripple(
                                                                bounded = false,
                                                                radius = 24.dp
                                                            ),
                                                            onClick = {
                                                                doHapticIfNeed(context, prefs)
                                                                openWhatsAppChat(
                                                                    context,
                                                                    phoneDetail.number
                                                                )
                                                            }),
                                                    trailingIcon = messageImageVector,
                                                    modifierTrailingIcon = Modifier
                                                        .padding(end = 8.dp)
                                                        .size(24.dp)
                                                        .combinedClickable(
                                                            interactionSource = null,
                                                            indication = ripple(
                                                                bounded = false,
                                                                radius = 24.dp
                                                            ),
                                                            onClick = {
                                                                doHapticIfNeed(context, prefs)
                                                                initiateMessage(phoneDetail.number)
                                                            }),
                                                    onClick = { initiateCall(phoneDetail.number) },
                                                    onLongClick = { showOverflowMenu = true }
                                                )
                                                // Dropdown menu
                                                DropdownMenu(
                                                    shape = MaterialTheme.shapes.large,
                                                    expanded = showOverflowMenu,
                                                    onDismissRequest = {
                                                        showOverflowMenu = false
                                                    },
                                                    offset = offsetMenu,
                                                ) {
                                                    DropdownMenuItem(
                                                        contentPadding = PaddingValues(horizontal = 24.dp),
                                                        text = {
                                                            Text(
                                                                phoneDetail.number.forceLtr(),
                                                                style = MaterialTheme.typography.bodyLarge,
                                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                            )
                                                        },
                                                        onClick = { },
                                                        enabled = false
                                                    )
                                                    DropdownMenuItem(
                                                        contentPadding = PaddingValues(horizontal = 24.dp),
                                                        text = { Text(if (numberBlocked) stringResource(R.string.action_unblock_number) else stringResource(R.string.action_block_number)) },
                                                        onClick = {
                                                            doHapticIfNeed(context, prefs)
                                                            showOverflowMenu = false
                                                            if (numberBlocked) {
                                                                BlockedNumbersManager.unblock(context, phoneDetail.number)
                                                            } else {
                                                                BlockedNumbersManager.block(context, phoneDetail.number)
                                                            }
                                                            blockedVersion++
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        contentPadding = PaddingValues(
                                                            horizontal = 24.dp
                                                        ),
                                                        text = { Text(stringResource(R.string.add_note)) },
                                                        onClick = {
                                                            doHapticIfNeed(context, prefs)
                                                            showOverflowMenu = false
                                                            editingNoteNumber = phoneDetail.number
                                                            showNoteEditor = true
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        contentPadding = PaddingValues(
                                                            horizontal = 24.dp
                                                        ),
                                                        text = { Text(stringResource(R.string.copy)) },
                                                        onClick = {
                                                            doHapticIfNeed(context, prefs)
                                                            showOverflowMenu = false
                                                            context.copyToClipboard(phoneDetail.number)
                                                        }
                                                    )
                                                    if (numberSize > 1) {
                                                        if (phoneDetail.number == defaultPhone?.number) {
                                                            val textToast = stringResource(R.string.default_phone_number_cleared)
                                                            DropdownMenuItem(
                                                                contentPadding = PaddingValues(
                                                                    horizontal = 24.dp
                                                                ),
                                                                text = { Text(stringResource(R.string.clear_default)) },
                                                                onClick = {
                                                                    doHapticIfNeed(context, prefs)
                                                                    showOverflowMenu = false
                                                                    updateDefaultPhone(
                                                                        phoneDetail.number,
                                                                        false
                                                                    )
                                                                    context.toast(textToast)
                                                                }
                                                            )
                                                        } else {
                                                            val message = stringResource(
                                                                R.string.default_phone_set,
                                                                phoneDetail.number.forceLtr()
                                                            )
                                                            DropdownMenuItem(
                                                                contentPadding = PaddingValues(
                                                                    horizontal = 24.dp
                                                                ),
                                                                text = { Text(stringResource(R.string.set_as_default)) },
                                                                onClick = {
                                                                    doHapticIfNeed(context, prefs)
                                                                    showOverflowMenu = false
                                                                    updateDefaultPhone(
                                                                        phoneDetail.number,
                                                                        true
                                                                    )
                                                                    context.toast(message)
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        contact!!.emails.forEachIndexed { index, email ->
                                            val label =
                                                getEmailTypeText(context, email.type, email.label)
                                            RillListItem(
                                                headline = email.value,
                                                supporting = label,
                                                leadingIcon = Icons.Rounded.Email,
                                                onClick = { initiateEmail(email.value) },
                                                onLongClick = { context.copyToClipboard(email.value) }
                                            )
                                        }

                                        if (contact!!.phoneDetails.isEmpty() && contact!!.emails.isEmpty()) {
                                            if (isReadOnly) {
                                                RillListItem(
                                                    headline = stringResource(R.string.no_contact_details),
                                                    onClick = { }
                                                )
                                            } else {
                                                RillListItem(
                                                    headline = stringResource(R.string.add_phone),
                                                    leadingIcon = Icons.Rounded.Add,
                                                    onClick = {
                                                        if (contactSources.size > 1) {
                                                            showSourcesDialog = true
                                                        } else {
                                                            navController.navigate(ContactEditScreenDestination(contactId = contact!!.id).route) {
                                                                launchSingleTop = true
                                                                restoreState = true
                                                            }
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    } else if (!phoneNumber.isNullOrBlank()) {
                                        Box {
                                            var showOverflowMenu by remember { mutableStateOf(false) }
                                            RillListItem(
                                                headline = formatPhoneNumber(phoneNumber, region).forceLtr(),
                                                leadingIcon = Icons.Rounded.Phone,
                                                onClick = { initiateCall(phoneNumber) },
                                                onLongClick = { showOverflowMenu = true }
                                            )
                                            // Dropdown menu
                                            DropdownMenu(
                                                shape = MaterialTheme.shapes.large,
                                                expanded = showOverflowMenu,
                                                onDismissRequest = { showOverflowMenu = false },
                                                offset = offsetMenu,
                                            ) {
                                                DropdownMenuItem(
                                                    contentPadding = PaddingValues(horizontal = 24.dp),
                                                    text = {
                                                        Text(
                                                            phoneNumber.forceLtr(),
                                                            style = MaterialTheme.typography.bodyLarge,
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        )
                                                    },
                                                    onClick = { },
                                                    enabled = false
                                                )
                                                val numberBlocked = isNumberBlocked(phoneNumber)
                                                DropdownMenuItem(
                                                    contentPadding = PaddingValues(horizontal = 24.dp),
                                                    text = { Text(if (numberBlocked) stringResource(R.string.action_unblock_number) else stringResource(R.string.action_block_number)) },
                                                    onClick = {
                                                        doHapticIfNeed(context, prefs)
                                                        showOverflowMenu = false
                                                        if (numberBlocked) {
                                                            BlockedNumbersManager.unblock(context, phoneNumber)
                                                        } else {
                                                            BlockedNumbersManager.block(context, phoneNumber)
                                                        }
                                                        blockedVersion++
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    contentPadding = PaddingValues(horizontal = 24.dp),
                                                    text = { Text(stringResource(R.string.copy)) },
                                                    onClick = {
                                                        doHapticIfNeed(context, prefs)
                                                        showOverflowMenu = false
                                                        context.copyToClipboard(phoneNumber)
                                                    }
                                                )
                                            }
                                        }
                                    } else {
                                        RillListItem(
                                            headline = stringResource(R.string.label_unknown_number),
                                            leadingIcon = Icons.Rounded.QuestionMark,
                                            onClick = {}
                                        )
                                    }
                                }
                            }

                            // Call Notes section (between Contact Info and Recent Activity)
                            if (!isReadOnly && phoneNumbersList.isNotEmpty()) item {
                                var refreshTrigger by remember { mutableIntStateOf(0) }

                                // Get all the notes for all issues
                                val allNotes = remember(contact, refreshTrigger) {
                                    if (phoneNumbersList.isNotEmpty()) {
                                        NoteManager.getAllNotesForNumbers(context, phoneNumbersList)
                                    } else {
                                        emptyMap()
                                    }
                                }
                                // Refresh after closing the editor
                                LaunchedEffect(showNoteEditor) {
                                    if (!showNoteEditor) {
                                        refreshTrigger++
                                    }
                                }

                                RillExpressiveCard(
                                    title = stringResource(R.string.call_notes),
                                    trailingIcon = Icons.AutoMirrored.Outlined.HelpOutline,
                                    onTrailingIconClick = {
                                        doHapticIfNeed(context, prefs)
                                        showAboutNotesDialog = true
                                    }
                                ) {
                                    if (allNotes.isEmpty()) {
                                        // No notes; display the "Add" button
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(
                                                    color = cardColor,
                                                    shape = MaterialTheme.shapes.extraLarge.copy(
                                                        topStart = CornerSize(cardCornerExtraSmall),
                                                        topEnd = CornerSize(cardCornerExtraSmall)
                                                    )
                                                )
                                                .combinedClickable(
                                                    onClick = {
                                                        doHapticIfNeed(context, prefs)
                                                        if (contact != null && contact!!.phoneNumbers.size > 1) showAddCallNotePicker =
                                                            true
                                                        else if (displayPhone != unknownLabel) initiateAddCallNote(
                                                            displayPhone
                                                        )
                                                    }
                                                )
                                                .padding(vertical = 16.dp, horizontal = 24.dp)
                                        ) {
                                            Text(
                                                text = "+ " + stringResource(R.string.add_note),
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            )
                                        }
                                    } else {
                                        // Here is a list of all notes
                                        allNotes.forEach { (number, noteContent) ->
                                            val annotated = buildClickableAnnotatedString(noteContent)
                                            RillListItem(
                                                headline = number,
                                                annotated = annotated,
                                                leadingIcon = Icons.AutoMirrored.Outlined.StickyNote2,
                                                onClick = {
                                                    editingNoteNumber = number
                                                    showNoteEditor = true
                                                },
                                                onLongClick = {
                                                    if (noteContent.isNotBlank()) {
                                                        context.copyToClipboard(noteContent)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            val notes = contact?.notes
                            if (!notes.isNullOrBlank()) {
                                item {
                                    RillExpressiveCard(title = stringResource(R.string.notes_contact)) {
                                        val annotated = buildClickableAnnotatedString(notes)
                                        RillListItem(
                                            annotated = annotated,
                                            leadingIcon = Icons.AutoMirrored.Rounded.StickyNote2,
                                            onClick = {},
                                            onLongClick = {
                                                context.copyToClipboard(notes)
                                            }
                                        )
                                    }
                                }
                            }

                            // Events & Addresses
                            if (contact != null && (contact!!.events.isNotEmpty() || contact!!.addresses.isNotEmpty())) {
                                item {
                                    RillExpressiveCard(
                                        title = stringResource(R.string.other_information)
                                    ) {
                                        contact!!.events.forEachIndexed { index, event ->
                                            val isBirthday =
                                                event.type == ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY
                                            val label = getEventTypeText(context, event.type, event.label)
                                            val formattedDate = remember(event.date, isBirthday) {
                                                formatContactEventDate(
                                                    rawDate = event.date,
                                                    withYear = !isBirthday || !event.date.startsWith("--"),
                                                    showAge = isBirthday
                                                )
                                            }
                                            RillListItem(
                                                headline = formattedDate,
                                                supporting = label,
                                                leadingIcon = if (isBirthday) Icons.Outlined.Cake else Icons.Outlined.Event,
                                                onClick = {
                                                    val eventMillis = stringToUtcMillis(event.date)
                                                    if (eventMillis != null) {
                                                        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                                            timeInMillis = eventMillis
                                                        }
                                                        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
                                                        val calendar = Calendar.getInstance().apply {
                                                            set(Calendar.YEAR, currentYear)
                                                            set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                                                            set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                                                            set(Calendar.HOUR_OF_DAY, 12)
                                                            set(Calendar.MINUTE, 0)
                                                            set(Calendar.SECOND, 0)
                                                            set(Calendar.MILLISECOND, 0)
                                                        }
                                                        val uri =
                                                            "content://com.android.calendar/time/${calendar.timeInMillis}".toUri()
                                                        try {
                                                            context.startActivity(
                                                                Intent(
                                                                    Intent.ACTION_VIEW,
                                                                    uri
                                                                )
                                                            )
                                                        } catch (_: Exception) {}
                                                    }
                                                },
                                                onLongClick = {
                                                    val copyDate = formatContactEventDate(
                                                        rawDate = event.date,
                                                        withYear = !isBirthday || !event.date.startsWith("--"),
                                                        showAge = false
                                                    )
                                                    context.copyToClipboard(copyDate)
                                                }
                                            )
                                        }
                                        contact!!.addresses.forEachIndexed { index, address ->
                                            val interactionSource = remember { MutableInteractionSource() }
                                            val label =
                                                getAddressTypeText(context, address.type, address.label)
                                            RillListItem(
                                                headline = address.formattedAddress,
                                                supporting = label,
                                                leadingIcon = Icons.Rounded.LocationOn,
                                                trailingIcon = Icons.Outlined.Directions,
                                                modifierTrailingIcon = Modifier
                                                    .padding(end = 8.dp)
                                                    .size(24.dp)
                                                    .combinedClickable(
                                                        interactionSource = interactionSource,
                                                        indication = ripple(
                                                            bounded = false,
                                                            radius = 24.dp
                                                        ),
                                                        onClick = {
                                                            doHapticIfNeed(context, prefs)
                                                            val encodedAddress = Uri.encode(address.formattedAddress)
                                                            try {
                                                                context.startActivity(
                                                                    Intent(
                                                                        Intent.ACTION_VIEW,
                                                                        "google.navigation:q=$encodedAddress".toUri()
                                                                    )
                                                                )
                                                            } catch (_: Exception) {}
                                                        }
                                                    ),
                                                onClick = {
                                                    val encodedAddress = Uri.encode(address.formattedAddress)
                                                    try {
                                                        context.startActivity(
                                                            Intent(
                                                                Intent.ACTION_VIEW,
                                                                "geo:0,0?q=$encodedAddress".toUri()
                                                            )
                                                        )
                                                    } catch (_: Exception) {}
                                                },
                                                onLongClick = { context.copyToClipboard(address.formattedAddress) }
                                            )
                                        }
                                    }
                                }
                            }

                            // Recent Activity
                            if (contactLogs.isNotEmpty()) {
                                val hasMultipleNumbers = contactLogs.distinctBy { it.number }.size > 1 || (contact?.phoneNumbers != null && contact?.phoneNumbers?.size!! > 1)
                                item {
                                    RillExpressiveCard(
                                        title = stringResource(R.string.recent_activity),
                                    ) {
                                        Column(modifier = Modifier.animateContentSize()) {
                                            contactLogs.take(3).forEachIndexed { index, log ->
                                                val matchingRecording = remember(log, allRecordings) {
                                                    findMatchingRecording(log, allRecordings)
                                                }
                                                CallLogTileSimple(
                                                    log,
                                                    showNumber = hasMultipleNumbers,
                                                    showSimLabel = showSimLabel,
                                                    matchingRecording = matchingRecording,
                                                    onRecordingClick = { rec ->
                                                        navigator.navigate(
                                                            PlaybackRouteDestination(
                                                                recordingUri = rec.uri.toString()
                                                            )
                                                        )
                                                    },
                                                )
                                                if (index < 2 && index < contactLogs.size - 1) {
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                }
                                            }
                                            if (contactLogs.size > 3) {
                                                val finalContactId = if (contact?.id != null) contact!!.id else if (contactId != "null") contactId else null
                                                val finalPhoneNumber = phoneNumber ?: contact?.phoneNumbers?.firstOrNull() ?: contactLogs.firstOrNull()?.number
                                                TextButton(
                                                    onClick = {
                                                        doHapticIfNeed(context, prefs)
                                                        navigator.navigate(CallLogFullScreenDestination(
                                                            contactId = finalContactId,
                                                            phoneNumber = finalPhoneNumber,
                                                            numbersList = contact?.phoneNumbers?.toTypedArray()
                                                        ))
                                                    },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .offset(x = 0.dp, y = (-2).dp), // We'll make up for the indentation
                                                    colors = ButtonDefaults.textButtonColors().copy(containerColor = cardColor),
                                                    shape = MaterialTheme.shapes.extraLarge.copy(
                                                        topStart = CornerSize(cardCornerExtraSmall),
                                                        topEnd = CornerSize(cardCornerExtraSmall)
                                                    ),
                                                ) {
                                                    Text(stringResource(R.string.show_full_history))
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Contact Settings
                            if (phoneNumbersList.isNotEmpty()) item {
                                RillExpressiveCard(title = stringResource(R.string.contacts_settings)) {
                                    if (contact != null && !isReadOnly) {
                                        val customRingtoneLabel = stringResource(R.string.ringtone_custom)
                                        val currentRingtone = contact!!.customRingtone?.let { uriStr ->
                                            runCatching { RingtoneManager.getRingtone(context,
                                                uriStr.toUri())?.getTitle(context) }.getOrNull() ?: customRingtoneLabel
                                        } ?: stringResource(R.string.default_number)
                                        val contactRingtone = stringResource(R.string.contact_ringtone)
                                        RillListItem(
                                            headline = contactRingtone,
                                            supporting = currentRingtone,
                                            leadingIcon = Icons.Rounded.MusicNote,
                                            onClick = {
                                                val intent =
                                                    Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                                        putExtra(
                                                            RingtoneManager.EXTRA_RINGTONE_TYPE,
                                                            RingtoneManager.TYPE_RINGTONE
                                                        )
                                                        putExtra(
                                                            RingtoneManager.EXTRA_RINGTONE_TITLE,
                                                            contactRingtone
                                                        )
                                                        putExtra(
                                                            RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                                            contact!!.customRingtone?.toUri()
                                                        )
                                                    }
                                                ringtonePickerLauncher.launch(intent)
                                            }
                                        )
                                        CallBackgroundRow(
                                            background = callBackground,
                                            saving = backgroundSaving,
                                            onClick = onBackgroundClick
                                        )
                                    }
                                    val interactionSource = remember { MutableInteractionSource() }
                                    RillListItem(
                                        headline = stringResource(R.string.share),
                                        supporting = stringResource(R.string.share_subtitle),
                                        leadingIcon = Icons.Rounded.Share,
                                        trailingIcon = Icons.Rounded.QrCode2,
                                        modifierTrailingIcon = Modifier
                                            .padding(end = 8.dp)
                                            .size(24.dp)
                                            .combinedClickable(
                                                interactionSource = interactionSource,
                                                indication = ripple(
                                                    bounded = false,
                                                    radius = 24.dp
                                                ),
                                                onClick = {
                                                    doHapticIfNeed(context, prefs)
                                                    pendingQrNumber = null; showQrDialog = true
                                                }
                                            ),
                                        onClick = {
                                            if (contact != null && contact!!.phoneNumbers.size > 1) showSharePicker = true
                                            else shareContact(displayPhone)
                                        }
                                    )
                                    if (contact != null || shortcutNumbers.isNotEmpty()) {
                                        RillListItem(
                                            headline = stringResource(R.string.add_to_home_screen),
                                            leadingIcon = Icons.Rounded.Widgets,
                                            onClick = {
                                                if (contact != null) {
                                                    if (shortcutNumbers.size > 1) {
                                                        showShortcutNumberPicker = true
                                                    } else if (shortcutNumbers.isEmpty()) {
                                                        ContactShortcutUtils.pinOpenContactShortcut(
                                                            context,
                                                            contact!!.id,
                                                            displayName,
                                                            contact!!.photoUri
                                                        )
                                                    } else {
                                                        pendingShortcutNumber = shortcutNumbers.first()
                                                        showShortcutActionPicker = true
                                                    }
                                                } else if (shortcutNumbers.isNotEmpty()) {
                                                    val shortcutNumber = shortcutNumbers.first()
                                                    ContactShortcutUtils.pinCallShortcut(
                                                        context,
                                                        shortcutNumber,
                                                        displayName,
                                                        shortcutNumber,
                                                        null
                                                    )
                                                }
                                            }
                                        )
                                    }
                                    if (contact != null && contactSources.size < 2 && !isReadOnly) {
                                        RillListItem(
                                            headline = stringResource(R.string.move_contact),
                                            supporting = stringResource(R.string.move_to_another_account),
                                            leadingIcon = Icons.AutoMirrored.Rounded.DriveFileMove,
                                            onClick = { showMoveDialog = true }
                                        )
                                    }
                                    val contactNumbers = if (contact != null) contact!!.phoneNumbers else listOf(displayPhone)
                                    val contactBlocked = contactNumbers.isNotEmpty() && contactNumbers.all { isNumberBlocked(it) }
                                    if (contactNumbers.isNotEmpty()) {
                                        RillListItem(
                                            headline =
                                                if (contactBlocked) {
                                                    if (contact != null) stringResource(R.string.contact_unblock)
                                                    else stringResource(R.string.action_unblock_number)
                                                } else {
                                                    if (contact != null) stringResource(R.string.contact_block)
                                                    else stringResource(R.string.action_block_number)
                                                },
                                            supporting = if (contactBlocked) stringResource(R.string.contact_unblock_supporting)
                                                else stringResource(R.string.contact_block_supporting),
                                            leadingIcon = if (contactBlocked) Icons.Rounded.LockOpen else Icons.Rounded.Block,
                                            iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkRed,
                                            iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorRed,
                                            onClick = {
                                                contactNumbers.forEach { number ->
                                                    if (contactBlocked) {
                                                        BlockedNumbersManager.unblock(context, number)
                                                    } else {
                                                        BlockedNumbersManager.block(context, number)
                                                    }
                                                }
                                                blockedVersion++
                                            }
                                        )
                                    }
                                    if (contact != null) {
                                        RillListItem(
                                            headline = stringResource(R.string.delete),
                                            leadingIcon = ImageVector.vectorResource(id = R.drawable.ic_delete),
                                            iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkRed,
                                            iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorRed,
                                            onClick = { showDeleteDialog = true }
                                        )
                                    }
                                }
                            }

                            // Contact Sources
                            if (contact != null && contactSources.size > 1) {
                                item {
                                    RillExpressiveCard(title = stringResource(R.string.contact_sources)) {
                                        contactSources.forEachIndexed { index, source ->
                                            val readOnly = if (source.isReadOnly) " • " + stringResource(R.string.view_only) else ""
                                            val account = ContactUtils.getAccount(source.accountName, source.accountType)
                                            SourceItem(
                                                modifier = Modifier.combinedClickable(
                                                    onClick = {
                                                        doHapticIfNeed(context, prefs)
                                                        showSourcesDialog = true
                                                    },
                                                ),
                                                leadingIcon = ContactUtils.getAccountIcon(account, contact!!.isPrivate),
                                                headline = ContactUtils.getAccountName(account) + readOnly,
                                                supporting = ContactUtils.getFriendlyAccountName(account),
                                            )
                                        }
                                    }
                                }
                            } else if (contact != null) {
                                item {
                                    RillExpressiveCard(title = stringResource(R.string.contact_sources)) {
                                        val readOnly = if (isReadOnly) " • " + stringResource(R.string.view_only) else ""
                                        SourceItem(
                                            modifier = Modifier,
                                            leadingIcon = ContactUtils.getAccountIcon(contactAccount, contact!!.isPrivate),
                                            headline = if (contactAccount != null) ContactUtils.getAccountName(contactAccount!!) + readOnly
                                                    else ContactUtils.getFriendlyAccountName(null, contact!!.isPrivate),
                                            supporting = if (contactAccount != null) ContactUtils.getFriendlyAccountName(contactAccount) else null,
                                        )
                                    }
                                }
                            }

                            item { Spacer(modifier = Modifier.height(100.dp)) }
                        }

                    }

                    ScrollToTopButton(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(bottom = 24.dp, end = 24.dp),
                        visible = showButton,
                        onClick = {
                            doHapticIfNeed(context, prefs)
                            scope.launch { listState.animateScrollToItem(0) }
                        }
                    )
                }
            }

            if (showFullScreenPhoto) {
                Dialog(
                    onDismissRequest = { showFullScreenPhoto = false },
                    properties = androidx.compose.ui.window.DialogProperties(
                        usePlatformDefaultWidth = false,
                        decorFitsSystemWindows = false
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                    ) {
                        if (contact?.photoUri != null) {
                            AsyncImage(
                                model = contact?.photoUri,
                                contentDescription = displayName,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable { showFullScreenPhoto = false },
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable { showFullScreenPhoto = false },
                                contentAlignment = Alignment.Center
                            ) {
                                RillAvatar(
                                    name = avatarName,
                                    photoUri = null,
                                    modifier = Modifier.size(200.dp),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SpringIconButton(
                                onClick = {
                                    doHapticIfNeed(context, prefs)
                                    showFullScreenPhoto = false }
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    stringResource(R.string.back),
                                    tint = Color.White
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )

                            if (contact?.photoUri != null) {
                                SpringIconButton(
                                    onClick = {
                                        doHapticIfNeed(context, prefs)
                                        val safeName = displayName
                                            .replace(Regex("[^A-Za-z0-9._-]"), "_")
                                            .ifBlank { "contact" }
                                        savePhotoLauncher.launch("$safeName.jpg")
                                    }
                                ) {
                                    Icon(
                                        Icons.Rounded.Save,
                                        contentDescription = stringResource(R.string.save),
                                        tint = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun QrCodeDialog(
    name: String,
    phone: String?,
    email: String?,
    contact: Contact? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val prefs: PreferenceManager = koinInject()

    val vCard = remember(contact, name, phone, email) {
        if (contact != null) {
            QrCodeUtils.generateVCard(contact)
        } else {
            QrCodeUtils.generateVCard(name, phone, email)
        }
    }
    val qrBitmap = remember(vCard) { QrCodeUtils.generateQrCode(vCard, 600) }
    val isNfcAvailable = remember(context) { ContactNfcHelper.isNfcAvailable(context) }
    val isNfcEnabled = remember(context) { ContactNfcHelper.isNfcEnabled(context) }

    DisposableEffect(activity, vCard) {
        if (activity != null && isNfcEnabled) {
            ContactNfcHelper.pushNdefMessage(activity, vCard)
        }
        onDispose {
            if (activity != null && isNfcEnabled) {
                ContactNfcHelper.clearNdefMessage(activity)
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    stringResource(R.string.contact_qr),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(16.dp))
                qrBitmap?.let {
                    Image(
                        bitmap = it.asImageBitmap(),
                        contentDescription = "QR Code",
                        modifier = Modifier
                            .size(240.dp)
                            .background(Color.White, MaterialTheme.shapes.medium)
                            .padding(12.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
                if (!phone.isNullOrBlank()) {
                    Text(
                        phone,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isNfcAvailable) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = CircleShape,
                        color = if (isNfcEnabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Nfc,
                                contentDescription = "NFC",
                                modifier = Modifier.size(16.dp),
                                tint = if (isNfcEnabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isNfcEnabled) stringResource(R.string.tap_phone_to_share_NFC) else stringResource(R.string.nfc_is_turned_off),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isNfcEnabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            doHapticIfNeed(context, prefs)
                            if (contact != null) {
                                QrCodeUtils.shareVCardFile(context, contact)
                            } else {
                                val tempContact = Contact(
                                    id = "",
                                    givenName = name,
                                    phoneNumbers = listOfNotNull(phone),
                                    emails = listOfNotNull(email?.let { ContactEmail(value = it) })
                                )
                                QrCodeUtils.shareVCardFile(context, tempContact)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text(
                            stringResource(R.string.share),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            doHapticIfNeed(context, prefs)
                            QrCodeUtils.copyToClipboard(context, vCard, name) },
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text(
                            stringResource(R.string.copy),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                Button(
                    onClick = {
                        doHapticIfNeed(context, prefs)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(
                        stringResource(R.string.close),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun buildClickableAnnotatedString(text: String): AnnotatedString {
    val urlPattern = android.util.Patterns.WEB_URL
    return buildAnnotatedString {
        var lastIdx = 0
        val matcher = urlPattern.matcher(text)
        while (matcher.find()) {
            val start = matcher.start()
            val end = matcher.end()
            append(text.substring(lastIdx, start))
            val rawUrl = matcher.group()
            val fullUrl = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "https://$rawUrl"
            val link = LinkAnnotation.Url(
                url = fullUrl,
                styles = TextLinkStyles(
                    style = SpanStyle(
                        color = color_primary,
                        textDecoration = TextDecoration.Underline
                    )
                )
            )
            withLink(link) {
                append(rawUrl)
            }
            lastIdx = end
        }
        append(text.substring(lastIdx))
    }
}


@Composable
fun SourceItem(
    modifier: Modifier,
    leadingIcon: ImageVector,
    headline: String,
    supporting: String?,
//    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier,
        color = cardColor,
        shape = RoundedCornerShape(cardCornerExtraSmall),
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (supporting != null) {
                    Text(
                        text = supporting,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun SourcesDialog(
    contact: Contact,
    sources: List<ContactsRepository.ContactSource>,
    navigator: DestinationsNavigator,
    navigateBack: () -> Unit,
    onDismiss: () -> Unit,
    showClose: Boolean = true
) {
    val contactsViewModel: ContactsViewModel = koinActivityViewModel()
    var sourceData by remember { mutableStateOf<Map<String, Contact>>(emptyMap()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(sources) {
        isLoading = true
        val data = mutableMapOf<String, Contact>()
        sources.forEach { source ->
            try {
                val contactData = contactsViewModel.getRawContactData(source.rawContactId)
                if (contactData != null) {
                    data[source.rawContactId] = contactData
                }
            } catch (_: Exception) {
            }
        }
        sourceData = data
        isLoading = false
    }

    val properties =
        if (showClose) DialogProperties(usePlatformDefaultWidth = false)
        else DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        )
    RillDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.contact_sources),
        icon = Icons.Rounded.PeopleAlt,
        confirmButton = {
            if (showClose) TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        },
        properties = properties
    ) {
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 600.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(cardSpacedBy)
            ) {
                Text(
                    stringResource(R.string.unmerging_contacts_description),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .padding(bottom = 16.dp)
                )

                RillExpressiveCard(shape = MaterialTheme.shapes.large) {
                    sources.forEachIndexed { _, source ->
                        val account = ContactUtils.getAccount(source.accountName, source.accountType)
                        val contactData = sourceData[source.rawContactId]

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(cardCornerExtraSmall),
                            colors = CardDefaults.cardColors(
                                containerColor = if (source.isReadOnly) cardColor.copy(0.6f) else cardColor
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (!source.isReadOnly) {
                                            onDismiss()
                                            navigator.navigate(
                                                ContactEditScreenDestination(
                                                    contactId = contact.id,
                                                    rawContactId = source.rawContactId,
                                                    isEditingSource = true
                                                )
                                            )
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (contactData != null) {
                                    RillAvatar(
                                        name = contactData.displayName,
                                        photoUri = contactData.photoUri,
                                        modifier = Modifier.size(42.dp)
                                    )
                                } else {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = ContactUtils.getAccountIcon(account, contact.isPrivate),
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                if (contactData != null) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(start = 14.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        val readOnly = if (source.isReadOnly) " • " + stringResource(R.string.view_only) else ""
                                        if (contactData.displayName.isNotBlank()) {
                                            Text(
                                                modifier = Modifier.padding(start = 2.dp),
                                                text = contactData.displayName + readOnly,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        } else {
                                            Text(
                                                modifier = Modifier.padding(start = 2.dp),
                                                text = readOnly,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }

                                        if (contactData.phoneDetails.isNotEmpty()) {
                                            Text(
                                                modifier = Modifier.padding(start = 2.dp),
                                                text = contactData.phoneDetails.joinToString(", ") { it.number },
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        } else if (contactData.emails.isNotEmpty()) {
                                            Text(
                                                modifier = Modifier.padding(start = 2.dp),
                                                text =  contactData.emails.joinToString(", ") { it.value },
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                modifier = Modifier.size(16.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = ContactUtils.getAccountIcon(account, contact.isPrivate),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(10.dp),
                                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = ContactUtils.getAccountName(account),
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            contactsViewModel.unmergeAll(contact.id)
                            onDismiss()
                            navigateBack()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset(x = 0.dp, y = (-4).dp),
                        shape = MaterialTheme.shapes.large.copy(
                            topStart = CornerSize(cardCornerExtraSmall),
                            topEnd = CornerSize(cardCornerExtraSmall)
                        ),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.CallSplit, null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.unlink))
                    }
                }
            }
        }
    }
}