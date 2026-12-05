package dev.goodwy.rphone.view.screen

import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CrueltyFree
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PostAdd
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.*
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.goodwy.rphone.R
import dev.goodwy.rphone.controller.ContactsViewModel
import dev.goodwy.rphone.controller.util.ContactUtils
import dev.goodwy.rphone.controller.util.getAddressTypeText
import dev.goodwy.rphone.controller.util.getEmailTypeText
import dev.goodwy.rphone.controller.util.getEventTypeText
import dev.goodwy.rphone.controller.util.getPhoneTypeText
import dev.goodwy.rphone.modal.data.Contact
import dev.goodwy.rphone.modal.data.ContactAddress
import dev.goodwy.rphone.modal.data.ContactEmail
import dev.goodwy.rphone.modal.data.ContactEvent
import dev.goodwy.rphone.modal.data.ContactPhoneDetail
import dev.goodwy.rphone.modal.data.getDisplayName
import dev.goodwy.rphone.view.components.MoveToAccountDialog
import dev.goodwy.rphone.view.components.NavigationIcon
import dev.goodwy.rphone.view.components.RillAvatar
import dev.goodwy.rphone.view.components.ScrollToTopButton
import dev.goodwy.rphone.view.theme.customColors
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import dev.goodwy.rphone.controller.util.CallBackgroundStore
import dev.goodwy.rphone.controller.util.CallingCardStore
import dev.goodwy.rphone.controller.util.CallingCardStyle
import dev.goodwy.rphone.controller.util.PreferenceManager
import dev.goodwy.rphone.private_only
import dev.goodwy.rphone.view.components.AvatarCropDialog
import dev.goodwy.rphone.view.components.RillDialog
import dev.goodwy.rphone.view.theme.RillShapeDefaults
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinActivityViewModel
import androidx.core.net.toUri
import dev.goodwy.rphone.cardCornerExtraSmall
import dev.goodwy.rphone.cardSpacedBy
import dev.goodwy.rphone.controller.util.formatContactEventDate
import dev.goodwy.rphone.controller.util.stringToUtcMillis
import dev.goodwy.rphone.controller.util.toast
import dev.goodwy.rphone.controller.util.utcMillisToString
import dev.goodwy.rphone.modal.data.LOCAL_SOURCE_KEY
import dev.goodwy.rphone.modal.data.PRIVATE_SOURCE_KEY
import dev.goodwy.rphone.modal.data.accountSourceKey
import dev.goodwy.rphone.modal.repository.ContactsRepository
import dev.goodwy.rphone.view.components.TitleLight
import dev.goodwy.rphone.view.components.doHapticIfNeed
import dev.goodwy.rphone.view.theme.rillCornerDp
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

private val blankPhoneDetail = ContactPhoneDetail(Phone.TYPE_MOBILE, null, "")
private val blankEvent = ContactEvent(Event.TYPE_BIRTHDAY, null, "")
private val blankAddress = ContactAddress(StructuredPostal.TYPE_HOME, null, "")
private val blankEmail = ContactEmail(Email.TYPE_HOME, null, "")
private val paddingHorizontal = 48.dp

@OptIn(ExperimentalMaterial3Api::class)
@Destination<RootGraph>
@Composable
fun ContactEditScreen(
    contactId: String? = null,
    rawContactId: String? = null,
    isEditingSource: Boolean = false,
    isExternalEdit: Boolean = false,
    initialName: String? = null,
    initialPhone: String? = null,
    navigator: DestinationsNavigator
) {
    val context = LocalContext.current
    val prefs = koinInject<PreferenceManager>()
    val contactsVM: ContactsViewModel = koinActivityViewModel()
    val availableAccounts by contactsVM.availableAccounts.collectAsStateWithLifecycle()
    val availableAccountsForMoving by contactsVM.availableAccountsForMoving.collectAsStateWithLifecycle()

    val roundness = prefs.getInt(PreferenceManager.KEY_CARD_ROUNDNESS, RillShapeDefaults.DefaultRoundness)
    val cornerLargeDp = rillCornerDp(RillShapeDefaults.BaseLarge, roundness)
    val cornerLargeIncreasedDp = rillCornerDp(RillShapeDefaults.BaseLargeIncreased, roundness)

    val listState = rememberLazyListState()
    val showButton by remember { derivedStateOf { listState.firstVisibleItemIndex > 2 } }

    // Retrieving data for a specific RawContact
    var rawContactData by remember { mutableStateOf<Contact?>(null) }
    LaunchedEffect(rawContactId) {
        if (isEditingSource && rawContactId != null) {
            rawContactData = contactsVM.getRawContactData(rawContactId)
        }
    }

    var fullContact by remember { mutableStateOf<Contact?>(null) }
    var isLoadingContact by remember { mutableStateOf(false) }

    LaunchedEffect(contactId) {
        if (contactId != null && contactId != "0" && contactId != "null" && !isEditingSource) {
            isLoadingContact = true
            fullContact = contactsVM.getFullContactById(contactId)
            isLoadingContact = false
        }
    }

    val existingContact = if (isEditingSource && rawContactData != null) {
        rawContactData
    } else {
        fullContact
    }

    val isMovable = remember(existingContact) {
        existingContact?.isMovable == true
    }

    var contactSources by remember {
        mutableStateOf<List<ContactsRepository.ContactSource>>(emptyList())
    }
    var showSourcesDialog by remember { mutableStateOf(false) }

    LaunchedEffect(existingContact) {
        val c = existingContact
        if (c != null && !c.isPrivate && c.hasMultipleSources) {
            contactSources = contactsVM.getContactSources(c.id)
        } else {
            contactSources = emptyList()
        }
    }

    var namePrefix by remember(existingContact) { mutableStateOf(existingContact?.namePrefix ?: "") }
    var givenName by remember(existingContact) { mutableStateOf(existingContact?.givenName ?: initialName ?: "") }
    var middleName by remember(existingContact) { mutableStateOf(existingContact?.middleName ?: "") }
    var familyName by remember(existingContact) { mutableStateOf(existingContact?.familyName ?: "") }
    var nameSuffix by remember(existingContact) { mutableStateOf(existingContact?.nameSuffix ?: "") }
    var nickname by remember(existingContact) { mutableStateOf(existingContact?.nickname ?: "") }
    var company by remember(existingContact) { mutableStateOf(existingContact?.company ?: "") }
    var jobTitle by remember(existingContact) { mutableStateOf(existingContact?.jobTitle ?: "") }
    var notes by remember(existingContact) { mutableStateOf(existingContact?.notes) }
    var photoUri by remember(existingContact) { mutableStateOf<String?>(existingContact?.photoUri) }
    var isFavorite by remember(existingContact) { mutableStateOf<Boolean>(existingContact?.isFavorite ?: false) }

    var callBackground by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedBackgroundUri by remember { mutableStateOf<Uri?>(null) }
    var tempCallBackground by remember { mutableStateOf<String?>(null) }
    var tempPhotoUri by remember { mutableStateOf<String?>(null) }
    var cropTargetUriString by remember { mutableStateOf<String?>(null) }
    var tempBackgroundDeleted by remember { mutableStateOf(false) }
    var callingCardStyle by remember { mutableStateOf<CallingCardStyle?>(null) }
    var tempCallingCardStyle by remember { mutableStateOf<CallingCardStyle?>(null) }
    var tempCallingCardStyleCleared by remember { mutableStateOf(false) }
    var defaultCallingCardStyle by remember { mutableStateOf(CallingCardStyle.ThemeDefault) }
    var showCallingCardEditor by remember { mutableStateOf(false) }

    val isNewContact = !isEditingSource && (contactId == null || contactId == "0" || contactId == "null")
    var isPrivate by remember(existingContact?.id) { mutableStateOf(existingContact?.isPrivate ?: false) }
    var userChangedAccount by remember(existingContact?.id) { mutableStateOf(false) }
    var selectedAccount by remember(existingContact?.id) {
        val lastUsed = contactsVM.getLastUsedAccount()
        mutableStateOf(
            when {
                // If you're editing an existing private contact
                existingContact?.isPrivate == true -> {
                    isPrivate = true
                    availableAccounts.find {
                        it.name == existingContact.accountName && it.type == existingContact.accountType
                    }
                }
                // If you're editing an existing public contact
                existingContact != null && !existingContact.isPrivate -> {
                    isPrivate = false
                    availableAccounts.find {
                        it.name == existingContact.accountName && it.type == existingContact.accountType
                    }
                }
                // New contact from the most recently used account
                lastUsed != null && lastUsed.name == private_only -> {
                    isPrivate = true
                    null
                }
                lastUsed != null -> {
                    isPrivate = false
                    availableAccounts.find { it.name == lastUsed.name && it.type == lastUsed.type }
                }
                // Default: device
                else -> {
                    isPrivate = false
                    null
                }
            }
        )
    }
    LaunchedEffect(availableAccounts, existingContact?.id) {
        if (userChangedAccount) return@LaunchedEffect
        val lastUsed = contactsVM.getLastUsedAccount()
        selectedAccount = when {
            existingContact?.isPrivate == true -> {
                isPrivate = true
                availableAccounts.find {
                    it.name == existingContact.accountName && it.type == existingContact.accountType
                }
            }
            existingContact != null && !existingContact.isPrivate -> {
                isPrivate = false
                availableAccounts.find {
                    it.name == existingContact.accountName && it.type == existingContact.accountType
                }
            }
            lastUsed != null && lastUsed.name == private_only -> {
                isPrivate = true
                null
            }
            lastUsed != null -> {
                isPrivate = false
                availableAccounts.find { it.name == lastUsed.name && it.type == lastUsed.type }
            }
            else -> {
                isPrivate = false
                null
            }
        }
    }

    val phoneNumbers = remember(existingContact) {
        mutableStateListOf<String>().apply {
            if (existingContact != null && existingContact.phoneNumbers.isNotEmpty()) {
                addAll(existingContact.phoneNumbers)

                // Adding a New Phone Number for an Existing Contact
                if (!initialPhone.isNullOrBlank()) {
                    val cleanInitial = initialPhone.replace(Regex("[^0-9+]"), "")
                    val alreadyPresent = any { it.replace(Regex("[^0-9+]"), "") == cleanInitial }
                    if (!alreadyPresent) {
                        if (size == 1 && this[0].isBlank()) {
                            this[0] = initialPhone
                        } else {
                            add(initialPhone)
                        }
                    }
                }
            } else if (!initialPhone.isNullOrBlank()) {
                add(initialPhone)
            }
            if (isEmpty()) add("")
        }
    }

    val phoneDetails = remember(existingContact) {
        mutableStateListOf<ContactPhoneDetail>().apply {
            if (existingContact != null && existingContact.phoneDetails.isNotEmpty()) {
                addAll(existingContact.phoneDetails)

                // Adding a New Number to the Details
                if (!initialPhone.isNullOrBlank()) {
                    val cleanInitial = initialPhone.replace(Regex("[^0-9+]"), "")
                    val alreadyPresent = any { it.number.replace(Regex("[^0-9+]"), "") == cleanInitial }
                    if (!alreadyPresent) {
                        if (size == 1 && this[0].number.isBlank()) {
                            this[0] = ContactPhoneDetail(Phone.TYPE_MOBILE, null, initialPhone)
                        } else {
                            add(ContactPhoneDetail(Phone.TYPE_MOBILE, null, initialPhone))
                        }
                    }
                }
            } else if (!initialPhone.isNullOrBlank()) {
                add(ContactPhoneDetail(Phone.TYPE_MOBILE, null, initialPhone))
            }
            if (isEmpty()) add(blankPhoneDetail)
        }
    }
    
    val emails = remember(existingContact) { 
        mutableStateListOf<ContactEmail>().apply {
            if (existingContact != null && existingContact.emails.isNotEmpty()) {
                addAll(existingContact.emails)
            }
            if (isEmpty()) add(blankEmail)
        } 
    }

    val events = remember(existingContact) {
        mutableStateListOf<ContactEvent>().apply {
            if (existingContact != null && existingContact.events.isNotEmpty()) {
                addAll(existingContact.events)
            }
            if (isEmpty()) add(blankEvent)
        }
    }
    
    val addresses = remember(existingContact) { 
        mutableStateListOf<ContactAddress>().apply {
            if (existingContact != null && existingContact.addresses.isNotEmpty()) {
                addAll(existingContact.addresses)
            }
            if (isEmpty()) add(blankAddress)
        } 
    }

    var nextRowId by remember(existingContact?.id) { mutableLongStateOf(0L) }
    val phoneRowIds = remember(existingContact?.id, phoneDetails.size) {
        mutableStateListOf<Long>().apply { repeat(phoneDetails.size) { add(nextRowId++) } }
    }
    val emailRowIds = remember(existingContact?.id, emails.size) {
        mutableStateListOf<Long>().apply { repeat(emails.size) { add(nextRowId++) } }
    }
    val eventRowIds = remember(existingContact?.id, events.size) {
        mutableStateListOf<Long>().apply { repeat(events.size) { add(nextRowId++) } }
    }
    val addressRowIds = remember(existingContact?.id, addresses.size) {
        mutableStateListOf<Long>().apply { repeat(addresses.size) { add(nextRowId++) } }
    }

    val scope = rememberCoroutineScope()

    // Follow the numbers currently in the form so a new contact gets its card
    // stored under the number the user actually types.
    val backgroundNumbers = remember(existingContact, initialPhone, phoneNumbers.toList()) {
        ((existingContact?.phoneNumbers ?: emptyList()) +
                phoneNumbers +
                listOfNotNull(initialPhone))
            .filter { it.isNotBlank() }
            .distinct()
    }
    val backgroundContactId = existingContact?.id?.takeIf { it.isNotBlank() }
    val backgroundKeys = remember(backgroundNumbers) {
        CallBackgroundStore.numberKeys(backgroundNumbers)
    }
    val backgroundAvailable = backgroundContactId != null || backgroundKeys.isNotEmpty()
    val backgroundNoTargetMessage = stringResource(R.string.contact_call_background_no_target)

    LaunchedEffect(backgroundContactId, backgroundNumbers) {
        callBackground = CallBackgroundStore.peek(context, backgroundContactId, backgroundNumbers)
        callingCardStyle = CallingCardStore.peek(context, backgroundContactId, backgroundNumbers)
        defaultCallingCardStyle =
            CallingCardStore.peekDefault(context) ?: CallingCardStyle.ThemeDefault
    }

    fun applyCallingCardBackground(next: String?) {
        val current = if (tempBackgroundDeleted) null else (tempCallBackground ?: callBackground)
        when {
            next == null -> {
                if (current != null) {
                    tempBackgroundDeleted = true
                    tempCallBackground = null
                    selectedBackgroundUri = null
                    callBackground = null
                }
            }
            next == current -> Unit
            else -> {
                tempCallBackground = next
                selectedBackgroundUri = next.toUri()
                tempBackgroundDeleted = false
            }
        }
    }

    val onBackgroundClick: () -> Unit = {
        if (!backgroundAvailable) {
            scope.launch { snackbarHostState.showSnackbar(backgroundNoTargetMessage) }
        } else {
            showCallingCardEditor = true
        }
    }

    val currentContactForPreview = remember(
        namePrefix, givenName, middleName, familyName, nameSuffix, nickname, company, jobTitle, notes,
        phoneNumbers.toList()
    ) {
        Contact(
            id = "",
            namePrefix = namePrefix,
            givenName = givenName,
            middleName = middleName,
            familyName = familyName,
            nameSuffix = nameSuffix,
            nickname = nickname,
            company = company,
            jobTitle = jobTitle,
            notes = notes,
            phoneNumbers = phoneNumbers.filter { it.isNotBlank() }
        )
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                cropTargetUriString = uri.toString()
            }
        }
    )
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // Track Changes
    fun hasChanges(): Boolean {
        val finalPhotoUri = tempPhotoUri ?: photoUri

        val currentContact = Contact(
            id = existingContact?.id ?: contactId?.takeUnless { it == "null" } ?: "0",
            namePrefix = namePrefix,
            givenName = givenName,
            middleName = middleName,
            familyName = familyName,
            nameSuffix = nameSuffix,
            nickname = nickname,
            company = company,
            jobTitle = jobTitle,
            phoneNumbers = phoneNumbers.filter { it.isNotBlank() },
            phoneDetails = phoneDetails.filter { it.number.isNotBlank() },
            emails = emails.filter { it.value.isNotBlank() },
            addresses = addresses.filter { it.formattedAddress.isNotBlank() },
            events = events.filter { it.date.isNotBlank() },
            notes = notes,
            photoUri = finalPhotoUri,
            isFavorite = isFavorite,
//            customRingtone=null,
            accountName = selectedAccount?.name,
            accountType = selectedAccount?.type,
            isPrivate = isPrivate,
            rawContactIds = existingContact?.rawContactIds ?: emptyList(),
            hasMultipleSources = existingContact?.hasMultipleSources ?: false,
            sourceAccountKeys = when {
                isPrivate -> setOf(PRIVATE_SOURCE_KEY)
                else -> setOf(accountSourceKey(selectedAccount?.type, selectedAccount?.name))
            }
        )

        val originalContact = existingContact?.copy(
            customRingtone = null,
            sourceAccountKeys = existingContact.effectiveSourceKeys
        ) ?: Contact(
            id = "0",
            namePrefix = "",
            givenName = initialName ?: "",
            middleName = "",
            familyName = "",
            nameSuffix = "",
            nickname = "",
            company = "",
            jobTitle = "",
            phoneNumbers = if (!initialPhone.isNullOrBlank()) listOf(initialPhone) else emptyList(),
            phoneDetails = if (!initialPhone.isNullOrBlank()) listOf(ContactPhoneDetail(Phone.TYPE_MOBILE, null, initialPhone)) else emptyList(),
            emails = emptyList(),
            addresses = emptyList(),
            events = emptyList(),
            notes = null,
            photoUri = null,
            isFavorite = false,
            isPrivate = false
        )

        val hasPhotoChange = tempPhotoUri != null ||
                (existingContact?.photoUri != finalPhotoUri)

        val hasBackgroundChange = selectedBackgroundUri != null ||
                tempCallBackground != null ||
                tempBackgroundDeleted

        val hasCallingCardStyleChange = tempCallingCardStyle != null ||
                tempCallingCardStyleCleared

        return currentContact != originalContact || hasBackgroundChange ||
                hasCallingCardStyleChange || hasPhotoChange
    }

    fun closeScreen(isSaved: Boolean = false) {
        if (isExternalEdit) {
            val activity = context as? Activity
            activity?.setResult(if (isSaved) Activity.RESULT_OK else Activity.RESULT_CANCELED)
            activity?.finish()
        } else {
            navigator.navigateUp()
        }
    }

    val viewOnly = stringResource(R.string.view_only)
    LaunchedEffect(existingContact, isMovable, contactSources) {
        val c = existingContact ?: return@LaunchedEffect
        if (isMovable) return@LaunchedEffect

        if (c.hasMultipleSources) {
            if (contactSources.isNotEmpty()) {
                showSourcesDialog = true
            }
        } else {
            context.toast(viewOnly)
            closeScreen(isSaved = false)
        }
    }

    if (showSourcesDialog && existingContact != null) {
        SourcesDialog(
            contact = existingContact,
            sources = contactSources,
            navigator = navigator,
            navigateBack = { closeScreen(isSaved = false) },
            onDismiss = {
                doHapticIfNeed(context, prefs)
                showSourcesDialog = false
            },
            showClose = false
        )
    }

    // Status for the exit confirmation dialog
    var showExitDialog by remember { mutableStateOf(false) }
    BackHandler(enabled = !showSourcesDialog) {
        if (hasChanges()) {
            showExitDialog = true
        } else {
            closeScreen(isSaved = false)
        }
    }

    fun exitWithoutSaving() {
        // Reset temporary changes
        tempPhotoUri = null
        selectedBackgroundUri = null
        tempCallBackground = null
        tempBackgroundDeleted = false
        tempCallingCardStyle = null
        tempCallingCardStyleCleared = false

        // If the photo was temporarily modified, we'll restore the original
        if (existingContact?.photoUri != null) {
            photoUri = existingContact.photoUri
        }

        // Restore original background if it was deleted temporarily
        if (existingContact != null) {
            callBackground = CallBackgroundStore.peek(context, backgroundContactId, backgroundNumbers)
        }

        closeScreen(isSaved = false)
    }

    var showSnackbarLocalContact by remember { mutableStateOf(false) }
    val backgroundErrorMessage = stringResource(R.string.contact_call_background_error)
    fun saveAndExit() {
        val finalPhotoUri = tempPhotoUri ?: photoUri

        val contactToSave = Contact(
            id = if (isEditingSource) rawContactData?.id ?: "0" else contactId ?: "0",
            namePrefix = namePrefix,
            givenName = givenName,
            middleName = middleName,
            familyName = familyName,
            nameSuffix = nameSuffix,
            nickname = nickname,
            company = company,
            jobTitle = jobTitle,
            phoneNumbers = phoneNumbers.filter { it.isNotBlank() },
            phoneDetails = phoneDetails.filter { it.number.isNotBlank() },
            emails = emails.filter { it.value.isNotBlank() },
            addresses = addresses.filter { it.formattedAddress.isNotBlank() },
            events = events.filter { it.date.isNotBlank() },
            notes = notes,
            photoUri = finalPhotoUri,
            isFavorite = isFavorite,
//            customRingtone=null,
            accountName = selectedAccount?.name,
            accountType = selectedAccount?.type,
            isPrivate = isPrivate,
        )
        scope.launch {
            // Guard: creating a Local contact (no account, not private) is
            //    forbidden by the system when the default account for new contacts
            //    is Cloud/SIM (Android 16+). Do not save; show a message instead,
            //    keep the user's input on screen.
            val isCreatingNew = !isEditingSource && (contactId == null || contactId == "0" || contactId == "null")
            if (isCreatingNew && !isPrivate && selectedAccount == null &&
                !contactsVM.canCreateLocalContacts() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            ) {
                showSnackbarLocalContact = true
                scope.launch {
                    delay(4000.milliseconds)
                    showSnackbarLocalContact = false
                }
                return@launch
            }

            val targetBackgroundContactId: String?
            if (isEditingSource && rawContactId != null) {
                // Update only the specific RawContact
                contactsVM.updateRawContact(rawContactId, contactToSave)
                targetBackgroundContactId = backgroundContactId
            } else if (isPrivate && contactId != null && contactId != "0" && contactId != "null" && !contactId.startsWith("p")) {
                // If a contact becomes private and previously had a public ID
                // First, save it as private
                val savedId = contactsVM.saveContact(contactToSave)
                targetBackgroundContactId = savedId ?: backgroundContactId
                if (selectedBackgroundUri == null && !tempBackgroundDeleted) {
                    CallBackgroundStore.carryBlocking(context, backgroundContactId, savedId, backgroundNumbers)
                }
                if (tempCallingCardStyle == null && !tempCallingCardStyleCleared) {
                    CallingCardStore.carryBlocking(context, backgroundContactId, savedId, backgroundNumbers)
                }
                // Next, we delete the public version without wiping the carried background
                contactsVM.deleteContactAndWait(contactId, clearBackground = false)
            } else {
                val savedId = contactsVM.saveContact(contactToSave)
                targetBackgroundContactId = savedId ?: backgroundContactId
            }

            // Editing the Background
            if (selectedBackgroundUri != null) {
                // If a new background has been selected, save it
                val saved = CallBackgroundStore.save(
                    context,
                    targetBackgroundContactId,
                    backgroundNumbers,
                    selectedBackgroundUri!!
                )
                if (saved) {
                    callBackground = CallBackgroundStore.peek(context, targetBackgroundContactId, backgroundNumbers)
                    selectedBackgroundUri = null
                    tempCallBackground = null
                    tempBackgroundDeleted = false
                } else {
                    snackbarHostState.showSnackbar(backgroundErrorMessage)
                }
            } else if (tempBackgroundDeleted) {
                // If the background was removed (and not replaced with a new one)
                CallBackgroundStore.clear(context, targetBackgroundContactId, backgroundNumbers)
                if (backgroundContactId != null && backgroundContactId != targetBackgroundContactId) {
                    CallBackgroundStore.clear(context, backgroundContactId, backgroundNumbers)
                }
                callBackground = null
                tempBackgroundDeleted = false
            }

            // Editing the calling card font and name colour
            if (tempCallingCardStyleCleared) {
                CallingCardStore.clear(context, targetBackgroundContactId, backgroundNumbers)
                if (backgroundContactId != null && backgroundContactId != targetBackgroundContactId) {
                    CallingCardStore.clear(context, backgroundContactId, backgroundNumbers)
                }
                callingCardStyle = null
            } else {
                tempCallingCardStyle?.let { style ->
                    CallingCardStore.save(
                        context,
                        targetBackgroundContactId,
                        backgroundNumbers,
                        style
                    )
                    callingCardStyle = CallingCardStore.peek(
                        context,
                        targetBackgroundContactId,
                        backgroundNumbers
                    )
                }
            }

            // Clear all temporary data
            tempPhotoUri = null
            selectedBackgroundUri = null
            tempCallBackground = null
            tempBackgroundDeleted = false
            tempCallingCardStyle = null
            tempCallingCardStyleCleared = false

            closeScreen(isSaved = true)
        }
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text(stringResource(R.string.unsaved_changes)) },
            text = { Text(stringResource(R.string.unsaved_changes_subtitle)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        doHapticIfNeed(context, prefs)
                        showExitDialog = false

                        scope.launch {
                            saveAndExit()
                        }
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        doHapticIfNeed(context, prefs)
                        showExitDialog = false
                        exitWithoutSaving()
                    }
                ) {
                    Text(stringResource(R.string.cancel))
                }
            },
            icon = {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        )
    }

    if (showCallingCardEditor) {
        val previewName = getDisplayName(currentContactForPreview)
        val shownStyle = if (tempCallingCardStyleCleared) {
            defaultCallingCardStyle
        } else {
            tempCallingCardStyle ?: callingCardStyle ?: defaultCallingCardStyle
        }
        CallingCardEditorDialog(
            contactName = previewName.ifBlank { stringResource(R.string.label_unknown) },
            phoneNumber = phoneNumbers.firstOrNull { it.isNotBlank() }.orEmpty(),
            contactPhotoUri = tempPhotoUri ?: photoUri,
            initialBackgroundUri =
                if (tempBackgroundDeleted) null else (tempCallBackground ?: callBackground),
            inheritedBackgroundUri = CallBackgroundStore.defaultModel(context),
            initialStyle = shownStyle,
            fallbackStyle = defaultCallingCardStyle,
            onDismiss = { showCallingCardEditor = false },
            onDone = { result ->
                applyCallingCardBackground(result.backgroundUri)
                val next = result.style
                when {
                    next == null -> {
                        if (callingCardStyle != null) {
                            tempCallingCardStyle = null
                            tempCallingCardStyleCleared = true
                        } else {
                            // Nothing stored, so there is nothing to discard.
                            tempCallingCardStyle = null
                            tempCallingCardStyleCleared = false
                        }
                    }
                    next == shownStyle -> Unit
                    else -> {
                        tempCallingCardStyle = next
                        tempCallingCardStyleCleared = false
                    }
                }
                showCallingCardEditor = false
            }
        )
    }

    if (cropTargetUriString != null) {
        val targetUri = remember(cropTargetUriString) {
            val str = cropTargetUriString!!
            if (str.startsWith("/")) {
                Uri.fromFile(java.io.File(str))
            } else {
                str.toUri()
            }
        }
        AvatarCropDialog(
            imageUri = targetUri,
            onDismiss = { cropTargetUriString = null },
            onCropSuccess = { croppedUri ->
                tempPhotoUri = croppedUri.toString()
                cropTargetUriString = null
            }
        )
    }

    var showFieldsDialog by remember { mutableStateOf(false) }
    var showNamePrefix by remember { mutableStateOf(false) }
    var showMiddleName by remember { mutableStateOf(false) }
    var showNameSuffix by remember { mutableStateOf(false) }
    var showNickname by remember { mutableStateOf(false) }
    var showJobTitle by remember { mutableStateOf(false) }

    val hasNamePrefix = namePrefix.isNotBlank()
    val hasMiddleName = middleName.isNotBlank()
    val hasNameSuffix = nameSuffix.isNotBlank()
    val hasNickname = nickname.isNotBlank()
    val hasJobTitle = jobTitle.isNotBlank()

    LaunchedEffect(hasNamePrefix) { if (hasNamePrefix) showNamePrefix = true }
    LaunchedEffect(hasMiddleName) { if (hasMiddleName) showMiddleName = true }
    LaunchedEffect(hasNameSuffix) { if (hasNameSuffix) showNameSuffix = true }
    LaunchedEffect(hasNickname) { if (hasNickname) showNickname = true }
    LaunchedEffect(hasJobTitle) { if (hasJobTitle) showJobTitle = true }

    if (showFieldsDialog) {
        val sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = false,
            confirmValueChange = { true }
        )

        ModalBottomSheet(
            onDismissRequest = { showFieldsDialog = false },
            sheetState = sheetState,
            dragHandle = null
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                // Drag handle
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                        modifier = Modifier.size(width = 36.dp, height = 4.dp)
                    ) {}
                }

                Text(
                    stringResource(R.string.add_field),
                    modifier = Modifier.padding(start = 24.dp, top = 8.dp),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight(),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp)
                ) {
                    item {
                        FieldOption(
                            title = stringResource(R.string.prefix),
                            description = stringResource(R.string.prefix_description),
                            icon = Icons.Rounded.Person,
                            isSelected = showNamePrefix,
                            onToggle = { doHapticIfNeed(context, prefs); showNamePrefix = !showNamePrefix }
                        )
                        FieldOption(
                            title = stringResource(R.string.middle_name),
                            description = stringResource(R.string.middle_name_description),
                            icon = Icons.Rounded.Person,
                            isSelected = showMiddleName,
                            onToggle = { doHapticIfNeed(context, prefs); showMiddleName = !showMiddleName }
                        )
                        FieldOption(
                            title = stringResource(R.string.suffix),
                            description = stringResource(R.string.suffix_description),
                            icon = Icons.Rounded.Person,
                            isSelected = showNameSuffix,
                            onToggle = { doHapticIfNeed(context, prefs); showNameSuffix = !showNameSuffix }
                        )
                        FieldOption(
                            title = stringResource(R.string.nickname),
                            description = stringResource(R.string.nickname_description),
                            icon = Icons.Rounded.CrueltyFree,
                            isSelected = showNickname,
                            onToggle = { doHapticIfNeed(context, prefs); showNickname = !showNickname }
                        )
                        FieldOption(
                            title = stringResource(R.string.job_title),
                            description = stringResource(R.string.job_title_description),
                            icon = Icons.Rounded.Work,
                            isSelected = showJobTitle,
                            onToggle = { doHapticIfNeed(context, prefs); showJobTitle = !showJobTitle }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    var showPicker by remember { mutableStateOf(false) }
    // We only show this selection for new contacts
    if (showPicker && isNewContact) {
        MoveToAccountDialog(
            title = stringResource(R.string.save_to_account),
            icon = Icons.Rounded.SwitchAccount,
            availableAccounts = availableAccountsForMoving,
            localAllowed = contactsVM.canCreateLocalContacts(),
            currentAccountKey = if (isPrivate) PRIVATE_SOURCE_KEY
                            else if (selectedAccount == null) LOCAL_SOURCE_KEY
                            else accountSourceKey(selectedAccount!!.type, selectedAccount!!.name),
            onDismiss = { showPicker = false },
            onAccountSelected = { account, private ->
                userChangedAccount = true
                selectedAccount = account
                isPrivate = private
                // If a contact becomes private, we reset the account
                if (private) {
                    selectedAccount = null
                }
                showPicker = false
            }
        )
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

    val blurRadius by animateDpAsState(
        if (showSourcesDialog) 16.dp else 0.dp, tween(220), label = "bgBlur"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                    Modifier.blur(blurRadius)
                else
                    Modifier
            )
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0),
            topBar = {
                TopAppBar(
                    windowInsets = WindowInsets.systemBars.only(
                        if (isRotation90) WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                        else WindowInsetsSides.Top
                    ),
                    title = { TitleLight(
                        if (isNewContact) stringResource(R.string.create_contact)
                        else stringResource(R.string.edit_contact))
                    },
                    navigationIcon = {
                        NavigationIcon(onClick = {
                            if (hasChanges()) {
                                showExitDialog = true
                            } else {
                                closeScreen(isSaved = false)
                            }
                        })
                    },
                    actions = {
                        Spacer(modifier = Modifier.size(8.dp))
                        if (existingContact != null) {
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
                                    isFavorite = !isFavorite
                                },
                                interactionSource = interactionSource,
                                modifier = Modifier.width(32.dp),
                                shape = RoundedCornerShape(cornerRadius),
                                colors = if (isFavorite) IconButtonDefaults.iconButtonColors(
                                    contentColor = MaterialTheme.colorScheme.primary,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer
                                ) else IconButtonDefaults.iconButtonColors()
                            ) {
                                Icon(
                                    if (isFavorite) Icons.Default.Star else Icons.Default.StarOutline,
                                    stringResource(R.string.favorites)
                                )
                            }
                            Spacer(modifier = Modifier.size(8.dp))
                        }
                        if (isMovable || isNewContact) Button(
                            onClick = {
                                doHapticIfNeed(context, prefs)
                                scope.launch { saveAndExit() }
                            },
                            enabled = (namePrefix.isNotBlank() || givenName.isNotBlank() || middleName.isNotBlank() ||
                                    familyName.isNotBlank() || nameSuffix.isNotBlank() || nickname.isNotBlank() ||
                                    company.isNotBlank() || jobTitle.isNotBlank()) &&
                                    (phoneNumbers.any { it.isNotBlank() } || emails.map {it.value}.any { it.isNotBlank() }),
                            modifier = Modifier.then(if (isNewContact) Modifier.padding(end = 12.dp) else Modifier),
                            shape = RoundedCornerShape(24.dp),
                            elevation = ButtonDefaults.buttonElevation(0.dp)
                        ) {
                            Text(stringResource(R.string.save))
                        }
                        if (!isNewContact && contactId != null) {
                            var showSelectionMenuOuter by remember { mutableStateOf(false) }
                            val numericContactId = contactId.toLongOrNull()
                            val canOpenExternally = numericContactId != null && numericContactId > 0L && !contactId.startsWith("p")
                            // Delete confirmation dialog
                            if (showDeleteConfirm) {
                                var trashEnabled by remember { mutableStateOf(prefs.isContactsTrashEnabled()) }
                                RillDialog(
                                    onDismissRequest = { showDeleteConfirm = false },
                                    title = if (trashEnabled) stringResource(R.string.trash_contact) else stringResource(R.string.delete_contact),
                                    icon = ImageVector.vectorResource(id = R.drawable.ic_delete),
                                    iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkRed,
                                    iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorRed,
                                    confirmButton = {
                                        TextButton(onClick = {
                                            doHapticIfNeed(context, prefs)
                                            showDeleteConfirm = false
                                            contactsVM.deleteContact(contactId)
                                            closeScreen(isSaved = true)
                                        }) {
                                            Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                                        }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = {
                                            doHapticIfNeed(context, prefs)
                                            showDeleteConfirm = false }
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
                            Box {
                                IconButton(onClick = {
                                    doHapticIfNeed(context, prefs)
                                    showSelectionMenuOuter = true }
                                ) {
                                    Icon(
                                        Icons.Default.MoreVert,
                                        null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                DropdownMenu(
                                    shape = MaterialTheme.shapes.large,
                                    expanded = showSelectionMenuOuter,
                                    onDismissRequest = { showSelectionMenuOuter = false }
                                ) {
                                    if (canOpenExternally) {
                                        DropdownMenuItem(
                                            contentPadding = PaddingValues(start = 20.dp, end = 24.dp),
                                            text = { Text(stringResource(R.string.open)) },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, stringResource(R.string.open)) },
                                            onClick = {
                                                doHapticIfNeed(context, prefs)
                                                showSelectionMenuOuter = false
                                                val intent = Intent(Intent.ACTION_EDIT).apply {
                                                    data = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, numericContactId)
                                                }
                                                try {
                                                    context.startActivity(intent)
                                                } catch (_: Exception) {}
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        contentPadding = PaddingValues(start = 20.dp, end = 24.dp),
                                        text = { Text(stringResource(R.string.delete)) },
                                        leadingIcon = {
                                            Icon(
                                                ImageVector.vectorResource(id = R.drawable.ic_delete),
                                                stringResource(R.string.delete),
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = {
                                            doHapticIfNeed(context, prefs)
                                            showSelectionMenuOuter = false
                                            showDeleteConfirm = true
                                        }
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.size(2.dp))
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                if (isLoadingContact && existingContact == null) {
                    CircularProgressIndicator()
                } else {
                    val configuration = LocalConfiguration.current
                    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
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
                                    .padding(
                                        top = innerPadding.calculateTopPadding(),
                                        bottom = 24.dp
                                    )
                                    .fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(start = 24.dp, top = 16.dp)
                                        .background(
                                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                            shape = RoundedCornerShape(cornerLargeIncreasedDp)
                                        )
                                        .padding(vertical = 24.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(contentAlignment = Alignment.BottomEnd) {
                                        val displayPhotoUri = tempPhotoUri ?: photoUri
                                        RillAvatar(
                                            name = getDisplayName(currentContactForPreview),
                                            photoUri = displayPhotoUri,
                                            modifier = Modifier.size(120.dp),
                                            shape = CircleShape
                                        )

                                        if (displayPhotoUri != null) {
                                            SmallFloatingActionButton(
                                                onClick = {
                                                    doHapticIfNeed(context, prefs)
                                                    photoUri = null
                                                    tempPhotoUri = null
                                                },
                                                containerColor = MaterialTheme.colorScheme.customColors.colorRed,
                                                contentColor = MaterialTheme.colorScheme.customColors.colorDarkRed,
                                                shape = CircleShape,
                                                elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .align(Alignment.BottomStart)
                                                    .offset(x = (-8).dp, y = 0.dp)
                                                    .border(
                                                        border = BorderStroke(
                                                            3.dp,
                                                            MaterialTheme.colorScheme.surfaceContainerLowest
                                                        ),
                                                        shape = CircleShape
                                                    )
                                            ) {
                                                Icon(
                                                    ImageVector.vectorResource(id = R.drawable.ic_delete),
                                                    stringResource(R.string.delete),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }

                                            SmallFloatingActionButton(
                                                onClick = {
                                                    doHapticIfNeed(context, prefs)
                                                    cropTargetUriString = displayPhotoUri
                                                },
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                                shape = CircleShape,
                                                elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .align(Alignment.TopEnd)
                                                    .offset(x = 8.dp, y = 0.dp)
                                                    .border(
                                                        border = BorderStroke(
                                                            3.dp,
                                                            MaterialTheme.colorScheme.surfaceContainerLowest
                                                        ),
                                                        shape = CircleShape
                                                    )
                                            ) {
                                                Icon(
                                                    ImageVector.vectorResource(id = R.drawable.ic_page_info),
                                                    stringResource(R.string.action_crop),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }

                                        SmallFloatingActionButton(
                                            onClick = {
                                                doHapticIfNeed(context, prefs)
                                                photoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            shape = CircleShape,
                                            elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                                            modifier = Modifier
                                                .size(40.dp)
                                                .align(Alignment.BottomEnd)
                                                .offset(x = 8.dp, y = 0.dp)
                                                .border(
                                                    border = BorderStroke(
                                                        3.dp,
                                                        MaterialTheme.colorScheme.surfaceContainerLowest
                                                    ),
                                                    shape = CircleShape
                                                )
                                        ) {
                                            Icon(
                                                if (displayPhotoUri != null) Icons.Outlined.Edit else Icons.Rounded.Add,
                                                if (displayPhotoUri != null) stringResource(R.string.edit) else stringResource(R.string.add_photo),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(32.dp))
                                    Box(contentAlignment = Alignment.BottomEnd) {
                                        // A pending delete removes the background on save, so stop
                                        // showing either the temporary or the stored one right away.
                                        val displayBackground =
                                            if (tempBackgroundDeleted) null else (tempCallBackground ?: callBackground)
                                        val previewCardStyle = if (tempCallingCardStyleCleared) {
                                            CallingCardStyle.ThemeDefault
                                        } else {
                                            tempCallingCardStyle ?: callingCardStyle ?: CallingCardStyle.ThemeDefault
                                        }
                                        if (displayBackground != null) {
                                            CallingCardWallpaperImage(
                                                model = displayBackground,
                                                contentDescription = stringResource(R.string.contact_call_background_preview),
                                                scale = previewCardStyle.bgScale,
                                                offsetX = previewCardStyle.bgOffsetX,
                                                offsetY = previewCardStyle.bgOffsetY,
                                                blurDp = previewCardStyle.blurRadiusDp,
                                                modifier = Modifier
                                                    .size(width = 82.dp, height = 160.dp)
                                                    .clip(RoundedCornerShape(RillShapeDefaults.BaseMedium))
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 82.dp, height = 160.dp)
                                                    .clip(RoundedCornerShape(RillShapeDefaults.BaseMedium))
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Wallpaper,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(40.dp)
                                                )
                                            }
                                        }

                                        if (displayBackground != null) {
                                            SmallFloatingActionButton(
                                                onClick = {
                                                    doHapticIfNeed(context, prefs)
                                                    // If this is a temporary background (not yet saved)
                                                    if (tempCallBackground != null) {
                                                        tempCallBackground = null
                                                        selectedBackgroundUri = null
                                                        tempBackgroundDeleted = true
                                                    } else if (callBackground != null) {
                                                        // If this is a saved background, mark it for deletion when saving
                                                        tempBackgroundDeleted = true
                                                        callBackground = null
                                                    }
                                                },
                                                containerColor = MaterialTheme.colorScheme.customColors.colorRed,
                                                contentColor = MaterialTheme.colorScheme.customColors.colorDarkRed,
                                                shape = CircleShape,
                                                elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .align(Alignment.BottomStart)
                                                    .offset(x = (-16).dp, y = 12.dp)
                                                    .border(
                                                        border = BorderStroke(
                                                            3.dp,
                                                            MaterialTheme.colorScheme.surfaceContainerLowest
                                                        ),
                                                        shape = CircleShape
                                                    )
                                            ) {
                                                Icon(
                                                    ImageVector.vectorResource(id = R.drawable.ic_delete),
                                                    stringResource(R.string.contact_call_background_remove),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }

                                        SmallFloatingActionButton(
                                            onClick = { doHapticIfNeed(context, prefs); onBackgroundClick() },
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            shape = CircleShape,
                                            elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                                            modifier = Modifier
                                                .size(40.dp)
                                                .align(Alignment.BottomEnd)
                                                .offset(x = 16.dp, y = 12.dp)
                                                .border(
                                                    border = BorderStroke(
                                                        3.dp,
                                                        MaterialTheme.colorScheme.surfaceContainerLowest
                                                    ),
                                                    shape = CircleShape
                                                )
                                        ) {
                                            Icon(
                                                if (displayBackground != null) Icons.Outlined.Edit else Icons.Rounded.Add,
                                                if (displayBackground != null) stringResource(R.string.contact_call_background_change)
                                                else stringResource(R.string.contact_call_background_set),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Right column contains all other content
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .weight(1.7f)
                                    .padding(top = innerPadding.calculateTopPadding())
                                    .fillMaxSize()
                                    .imePadding(),
                                contentPadding = PaddingValues(vertical = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(32.dp)
                            ) {
                                item {
                                    var appeared by remember { mutableStateOf(false) }
                                    LaunchedEffect(Unit) { appeared = true }
                                    val rowScale by animateFloatAsState(
                                        targetValue = if (appeared) 1f else 0.5f,
                                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                        label = "rowScale"
                                    )
                                    val rowAlpha by animateFloatAsState(
                                        targetValue = if (appeared) 1f else 0f,
                                        animationSpec = tween(150),
                                        label = "rowAlpha"
                                    )
                                    Column(
                                        modifier = Modifier
                                            .animateContentSize(
                                                animationSpec = spring(
                                                    stiffness = Spring.StiffnessMediumLow,
                                                    dampingRatio = Spring.DampingRatioMediumBouncy
                                                )
                                            )
                                            .scale(rowScale)
                                            .alpha(rowAlpha),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        AnimatedVisibility(
                                            visible = showNamePrefix,
                                            enter = expandVertically() + fadeIn(),
                                            exit = shrinkVertically() + fadeOut()
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                TextField(
                                                    value = namePrefix,
                                                    onValueChange = { namePrefix = it },
                                                    label = { Text(stringResource(R.string.prefix), modifier = Modifier.padding(vertical = 2.dp)) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxWidth()
                                                        .padding(start = paddingHorizontal),
                                                    shape = RoundedCornerShape(cornerLargeDp),
                                                    colors = TextFieldDefaults.colors(
                                                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                        focusedIndicatorColor = Color.Transparent,
                                                        unfocusedIndicatorColor = Color.Transparent
                                                    )
                                                )
                                                IconButton(
                                                    modifier = Modifier.padding(top = 8.dp),
                                                    onClick = {
                                                        doHapticIfNeed(context, prefs)
                                                        namePrefix = ""
                                                        showNamePrefix = false
                                                    }
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.RemoveCircleOutline,
                                                        null,
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                        }
                                        TextField(
                                            value = givenName,
                                            onValueChange = { givenName = it },
                                            label = { Text(stringResource(R.string.first_name), modifier = Modifier.padding(vertical = 2.dp)) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = paddingHorizontal),
                                            shape = RoundedCornerShape(cornerLargeDp),
                                            colors = TextFieldDefaults.colors(
                                                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                focusedIndicatorColor = Color.Transparent,
                                                unfocusedIndicatorColor = Color.Transparent
                                            )
                                        )
                                        AnimatedVisibility(
                                            visible = showMiddleName,
                                            enter = expandVertically() + fadeIn(),
                                            exit = shrinkVertically() + fadeOut()
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                TextField(
                                                    value = middleName,
                                                    onValueChange = { middleName = it },
                                                    label = { Text(stringResource(R.string.middle_name), modifier = Modifier.padding(vertical = 2.dp)) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxWidth()
                                                        .padding(start = paddingHorizontal),
                                                    shape = RoundedCornerShape(cornerLargeDp),
                                                    colors = TextFieldDefaults.colors(
                                                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                        focusedIndicatorColor = Color.Transparent,
                                                        unfocusedIndicatorColor = Color.Transparent
                                                    )
                                                )
                                                IconButton(
                                                    modifier = Modifier.padding(top = 8.dp),
                                                    onClick = {
                                                        doHapticIfNeed(context, prefs)
                                                        middleName = ""
                                                        showMiddleName = false
                                                    }
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.RemoveCircleOutline,
                                                        null,
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                        }
                                        TextField(
                                            value = familyName,
                                            onValueChange = { familyName = it },
                                            label = { Text(stringResource(R.string.last_name), modifier = Modifier.padding(vertical = 2.dp)) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = paddingHorizontal),
                                            shape = RoundedCornerShape(cornerLargeDp),
                                            colors = TextFieldDefaults.colors(
                                                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                focusedIndicatorColor = Color.Transparent,
                                                unfocusedIndicatorColor = Color.Transparent
                                            )
                                        )
                                        AnimatedVisibility(
                                            visible = showNameSuffix,
                                            enter = expandVertically() + fadeIn(),
                                            exit = shrinkVertically() + fadeOut()
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                TextField(
                                                    value = nameSuffix,
                                                    onValueChange = { nameSuffix = it },
                                                    label = { Text(stringResource(R.string.suffix), modifier = Modifier.padding(vertical = 2.dp)) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxWidth()
                                                        .padding(start = paddingHorizontal),
                                                    shape = RoundedCornerShape(cornerLargeDp),
                                                    colors = TextFieldDefaults.colors(
                                                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                        focusedIndicatorColor = Color.Transparent,
                                                        unfocusedIndicatorColor = Color.Transparent
                                                    )
                                                )
                                                IconButton(
                                                    modifier = Modifier.padding(top = 8.dp),
                                                    onClick = {
                                                        doHapticIfNeed(context, prefs)
                                                        nameSuffix = ""
                                                        showNameSuffix = false
                                                    }
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.RemoveCircleOutline,
                                                        null,
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                        }
                                        AnimatedVisibility(
                                            visible = showNickname,
                                            enter = expandVertically() + fadeIn(),
                                            exit = shrinkVertically() + fadeOut()
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                TextField(
                                                    value = nickname,
                                                    onValueChange = { nickname = it },
                                                    label = { Text(stringResource(R.string.nickname), modifier = Modifier.padding(vertical = 2.dp)) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxWidth()
                                                        .padding(start = paddingHorizontal),
                                                    shape = RoundedCornerShape(cornerLargeDp),
                                                    colors = TextFieldDefaults.colors(
                                                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                        focusedIndicatorColor = Color.Transparent,
                                                        unfocusedIndicatorColor = Color.Transparent
                                                    )
                                                )
                                                IconButton(
                                                    modifier = Modifier.padding(top = 8.dp),
                                                    onClick = {
                                                        doHapticIfNeed(context, prefs)
                                                        nickname = ""
                                                        showNickname = false
                                                    }
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.RemoveCircleOutline,
                                                        null,
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Organization
                                item {
                                    var appeared by remember { mutableStateOf(false) }
                                    LaunchedEffect(Unit) { appeared = true }
                                    val rowScale by animateFloatAsState(
                                        targetValue = if (appeared) 1f else 0.5f,
                                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                        label = "rowScale"
                                    )
                                    val rowAlpha by animateFloatAsState(
                                        targetValue = if (appeared) 1f else 0f,
                                        animationSpec = tween(150),
                                        label = "rowAlpha"
                                    )
                                    Column(
                                        modifier = Modifier
                                            .animateContentSize(
                                                animationSpec = spring(
                                                    stiffness = Spring.StiffnessMediumLow,
                                                    dampingRatio = Spring.DampingRatioMediumBouncy
                                                )
                                            )
                                            .scale(rowScale)
                                            .alpha(rowAlpha),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        TextField(
                                            value = company,
                                            onValueChange = { company = it },
                                            label = { Text(stringResource(R.string.company), modifier = Modifier.padding(vertical = 2.dp)) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = paddingHorizontal),
                                            shape = RoundedCornerShape(cornerLargeDp),
                                            colors = TextFieldDefaults.colors(
                                                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                focusedIndicatorColor = Color.Transparent,
                                                unfocusedIndicatorColor = Color.Transparent
                                            )
                                        )
                                        AnimatedVisibility(
                                            visible = showJobTitle,
                                            enter = expandVertically() + fadeIn(),
                                            exit = shrinkVertically() + fadeOut()
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                TextField(
                                                    value = jobTitle,
                                                    onValueChange = { jobTitle = it },
                                                    label = { Text(stringResource(R.string.job_title), modifier = Modifier.padding(vertical = 2.dp)) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxWidth()
                                                        .padding(start = paddingHorizontal),
                                                    shape = RoundedCornerShape(cornerLargeDp),
                                                    colors = TextFieldDefaults.colors(
                                                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                        focusedIndicatorColor = Color.Transparent,
                                                        unfocusedIndicatorColor = Color.Transparent
                                                    )
                                                )
                                                IconButton(
                                                    modifier = Modifier.padding(top = 8.dp),
                                                    onClick = {
                                                        doHapticIfNeed(context, prefs)
                                                        jobTitle = ""
                                                        showJobTitle = false
                                                    }
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.RemoveCircleOutline,
                                                        null,
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                item {
                                    Column(
                                        modifier = Modifier.animateContentSize(
                                            animationSpec = spring(
                                                stiffness = Spring.StiffnessMediumLow,
                                                dampingRatio = Spring.DampingRatioMediumBouncy
                                            )
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        phoneDetails.forEachIndexed { index, phoneDetail ->
                                            key(phoneRowIds.getOrElse(index) { index }) {
                                                EditPhoneField(
                                                    value = phoneDetail.number,
                                                    onValueChange = {
                                                        if (index < phoneDetails.size && index < phoneNumbers.size) {
                                                            phoneDetails[index] = ContactPhoneDetail(phoneDetail.type, phoneDetail.label, it)
                                                            phoneNumbers[index] = it
                                                        }
                                                    },
                                                    label = getPhoneTypeText(context, phoneDetail.type, phoneDetail.label),
                                                    onDelete = if (phoneDetails.size > 1) {
                                                        {
                                                            if (index < phoneDetails.size && index < phoneNumbers.size) {
                                                                phoneDetails.removeAt(index)
                                                                phoneNumbers.removeAt(index)
                                                                if (index < phoneRowIds.size) phoneRowIds.removeAt(index)
                                                            }
                                                        }
                                                    } else null,
                                                    onLabelChange = { newLabel, newType ->
                                                        val newTypeValue = newType ?: Phone.TYPE_CUSTOM
                                                        phoneDetails[index] = ContactPhoneDetail(
                                                            type = newTypeValue,
                                                            label = if (newType == null) newLabel else null,
                                                            number = phoneDetail.number
                                                        )
                                                        phoneNumbers[index] = phoneDetail.number
                                                    },
                                                    cornerDp = cornerLargeDp,
                                                )
                                            }
                                        }
                                        AddButton(
                                            text = stringResource(R.string.add_phone),
                                            onClick = {
                                                doHapticIfNeed(context, prefs)
                                                phoneRowIds.add(nextRowId++)
                                                phoneDetails.add(blankPhoneDetail)
                                                phoneNumbers.add("")
                                            }
                                        )
                                    }
                                }


                                item {
                                    Column(
                                        modifier = Modifier.animateContentSize(
                                            animationSpec = spring(
                                                stiffness = Spring.StiffnessMediumLow,
                                                dampingRatio = Spring.DampingRatioMediumBouncy
                                            )
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        emails.forEachIndexed { index, email ->
                                            key(emailRowIds.getOrElse(index) { index }) {
                                                EditEmailField(
                                                    value = email.value,
                                                    onValueChange = { emails[index] = ContactEmail(email.type, email.label, it) },
                                                    label = getEmailTypeText(context, email.type, email.label),
                                                    onDelete = if (emails.size > 1) {
                                                        {
                                                            if (index < emails.size) {
                                                                emails.removeAt(index)
                                                                if (index < emailRowIds.size) emailRowIds.removeAt(index)
                                                            }
                                                        }
                                                    } else null,
                                                    onLabelChange = { newLabel, newType ->
                                                        val newTypeValue = newType ?: Email.TYPE_CUSTOM
                                                        emails[index] = ContactEmail(
                                                            type = newTypeValue,
                                                            label = if (newType == null) newLabel else null,
                                                            value = email.value
                                                        )
                                                    },
                                                    cornerDp = cornerLargeDp,
                                                )
                                            }
                                        }
                                        AddButton(
                                            text = stringResource(R.string.add_email),
                                            onClick = {
                                                doHapticIfNeed(context, prefs)
                                                emailRowIds.add(nextRowId++)
                                                emails.add(blankEmail)
                                            }
                                        )
                                    }
                                }


                                item {
                                    Column(
                                        modifier = Modifier.animateContentSize(
                                            animationSpec = spring(
                                                stiffness = Spring.StiffnessMediumLow,
                                                dampingRatio = Spring.DampingRatioMediumBouncy
                                            )
                                        ),verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        events.forEachIndexed { index, event ->
                                            key(eventRowIds.getOrElse(index) { index }) {
                                                EditEventField(
                                                    value = event.date,
                                                    onValueChange = { events[index] = ContactEvent(event.type, event.label, it) },
                                                    label = getEventTypeText(context, event.type, event.label),
                                                    onDelete = if (events.size > 1) {
                                                        {
                                                            if (index < events.size) {
                                                                events.removeAt(index)
                                                                if (index < eventRowIds.size) eventRowIds.removeAt(index)
                                                            }
                                                        }
                                                    } else null,
                                                    onLabelChange = { newLabel, newType ->
                                                        val newTypeValue = newType ?: Event.TYPE_CUSTOM
                                                        events[index] = ContactEvent(
                                                            type = newTypeValue,
                                                            label = if (newType == null) newLabel else null,
                                                            date = event.date
                                                        )
                                                    },
                                                    cornerDp = cornerLargeDp
                                                )
                                            }
                                        }
                                        AddButton(
                                            text = stringResource(R.string.add_event),
                                            onClick = {
                                                doHapticIfNeed(context, prefs)
                                                eventRowIds.add(nextRowId++)
                                                events.add(blankEvent)
                                            }
                                        )
                                    }
                                }


                                item {
                                    Column(
                                        modifier = Modifier.animateContentSize(
                                            animationSpec = spring(
                                                stiffness = Spring.StiffnessMediumLow,
                                                dampingRatio = Spring.DampingRatioMediumBouncy
                                            )
                                        ),verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        addresses.forEachIndexed { index, address ->
                                            key(addressRowIds.getOrElse(index) { index }) {
                                                EditAddressField(
                                                    value = address.formattedAddress,
                                                    onValueChange = { addresses[index] = ContactAddress(address.type, address.label, it) },
                                                    label = getAddressTypeText(context, address.type, address.label),
                                                    onDelete = if (addresses.size > 1) {
                                                        {
                                                            if (index < addresses.size) {
                                                                addresses.removeAt(index)
                                                                if (index < addressRowIds.size) addressRowIds.removeAt(index)
                                                            }
                                                        }
                                                    } else null,
                                                    onLabelChange = { newLabel, newType ->
                                                        val newTypeValue = newType ?: StructuredPostal.TYPE_CUSTOM
                                                        addresses[index] = ContactAddress(
                                                            type = newTypeValue,
                                                            label = if (newType == null) newLabel else null,
                                                            formattedAddress = address.formattedAddress
                                                        )
                                                    },
                                                    cornerDp = cornerLargeDp,
                                                )
                                            }
                                        }
                                        AddButton(
                                            text = stringResource(R.string.add_address),
                                            onClick = {
                                                doHapticIfNeed(context, prefs)
                                                addressRowIds.add(nextRowId++)
                                                addresses.add(blankAddress)
                                            }
                                        )
                                    }
                                }

                                // Notes
                                item {
                                    var appeared by remember { mutableStateOf(false) }
                                    LaunchedEffect(Unit) { appeared = true }
                                    val rowScale by animateFloatAsState(
                                        targetValue = if (appeared) 1f else 0.5f,
                                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                        label = "rowScale"
                                    )
                                    val rowAlpha by animateFloatAsState(
                                        targetValue = if (appeared) 1f else 0f,
                                        animationSpec = tween(150),
                                        label = "rowAlpha"
                                    )
                                    TextField(
                                        value = notes ?: "",
                                        onValueChange = { notes = it },
                                        label = { Text(stringResource(R.string.notes_contact), modifier = Modifier.padding(vertical = 2.dp)) },
                                        modifier = Modifier
                                            .animateContentSize(
                                                animationSpec = spring(
                                                    stiffness = Spring.StiffnessMediumLow,
                                                    dampingRatio = Spring.DampingRatioMediumBouncy
                                                )
                                            )
                                            .scale(rowScale)
                                            .alpha(rowAlpha)
                                            .fillMaxWidth()
                                            .padding(horizontal = paddingHorizontal),
                                        shape = RoundedCornerShape(cornerLargeDp),
                                        colors = TextFieldDefaults.colors(
                                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            focusedIndicatorColor = Color.Transparent,
                                            unfocusedIndicatorColor = Color.Transparent
                                        )
                                    )
                                }

                                item {
                                    val interactionSource = remember { MutableInteractionSource() }
                                    val isPressed by interactionSource.collectIsPressedAsState()

                                    val cornerRadius by animateDpAsState(
                                        targetValue = if (isPressed) 12.dp else 50.dp,
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        label = "ButtonShape"
                                    )
                                    Button(
                                        onClick = { doHapticIfNeed(context, prefs); showFieldsDialog = true },
                                        interactionSource = interactionSource,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = paddingHorizontal),
                                        shape = RoundedCornerShape(cornerRadius),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        contentPadding = PaddingValues(16.dp)
                                    ) {
                                        Icon(Icons.Rounded.PostAdd, null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(stringResource(R.string.add_field))
                                    }
                                }

                                item {
                                    Surface(
                                        modifier = Modifier.padding(horizontal = paddingHorizontal),
                                        enabled = isNewContact,
                                        onClick = { doHapticIfNeed(context, prefs); showPicker = true },
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = ContactUtils.getAccountIcon(selectedAccount, isPrivate),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(Modifier.width(16.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = stringResource(R.string.save_to_account),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = if (selectedAccount != null) ContactUtils.getAccountName(selectedAccount!!)
                                                    else ContactUtils.getFriendlyAccountName(null, isPrivate),
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            if (isNewContact) Icon(Icons.Default.ArrowDropDown, null)
                                        }
                                    }
                                }

                                item { Spacer(modifier = Modifier.height(100.dp)) }
                            }
                        }
                    } else {
                        // Portrait
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .padding(top = innerPadding.calculateTopPadding())
                                .fillMaxSize()
                                .imePadding(),
                            contentPadding = PaddingValues(vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(32.dp)
                        ) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = paddingHorizontal)
                                        .background(
                                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                            shape = RoundedCornerShape(cornerLargeIncreasedDp)
                                        )
                                        .padding(vertical = 24.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(contentAlignment = Alignment.BottomEnd) {
                                        val displayPhotoUri = tempPhotoUri ?: photoUri
                                        RillAvatar(
                                            name = getDisplayName(currentContactForPreview),
                                            photoUri = displayPhotoUri,
                                            modifier = Modifier.size(120.dp),
                                            shape = CircleShape
                                        )

                                        if (displayPhotoUri != null) {
                                            SmallFloatingActionButton(
                                                onClick = {
                                                    doHapticIfNeed(context, prefs)
                                                    photoUri = null
                                                    tempPhotoUri = null
                                                },
                                                containerColor = MaterialTheme.colorScheme.customColors.colorRed,
                                                contentColor = MaterialTheme.colorScheme.customColors.colorDarkRed,
                                                shape = CircleShape,
                                                elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .align(Alignment.BottomStart)
                                                    .offset(x = (-8).dp, y = 0.dp)
                                                    .border(
                                                        border = BorderStroke(
                                                            3.dp,
                                                            MaterialTheme.colorScheme.surfaceContainerLowest
                                                        ),
                                                        shape = CircleShape
                                                    )
                                            ) {
                                                Icon(
                                                    ImageVector.vectorResource(id = R.drawable.ic_delete),
                                                    stringResource(R.string.delete),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }

                                            SmallFloatingActionButton(
                                                onClick = {
                                                    doHapticIfNeed(context, prefs)
                                                    cropTargetUriString = displayPhotoUri
                                                },
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                                shape = CircleShape,
                                                elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .align(Alignment.TopEnd)
                                                    .offset(x = 8.dp, y = 0.dp)
                                                    .border(
                                                        border = BorderStroke(
                                                            3.dp,
                                                            MaterialTheme.colorScheme.surfaceContainerLowest
                                                        ),
                                                        shape = CircleShape
                                                    )
                                            ) {
                                                Icon(
                                                    ImageVector.vectorResource(id = R.drawable.ic_page_info),
                                                    stringResource(R.string.action_crop),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }

                                        SmallFloatingActionButton(
                                            onClick = {
                                                doHapticIfNeed(context, prefs)
                                                photoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            shape = CircleShape,
                                            elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                                            modifier = Modifier
                                                .size(40.dp)
                                                .align(Alignment.BottomEnd)
                                                .offset(x = 8.dp, y = 0.dp)
                                                .border(
                                                    border = BorderStroke(
                                                        3.dp,
                                                        MaterialTheme.colorScheme.surfaceContainerLowest
                                                    ),
                                                    shape = CircleShape
                                                )
                                        ) {
                                            Icon(
                                                if (displayPhotoUri != null) Icons.Outlined.Edit else Icons.Rounded.Add,
                                                if (displayPhotoUri != null) stringResource(R.string.edit) else stringResource(R.string.add_photo),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(32.dp))
                                    Box(contentAlignment = Alignment.BottomEnd) {
                                        // A pending delete removes the background on save, so stop
                                        // showing either the temporary or the stored one right away.
                                        val displayBackground =
                                            if (tempBackgroundDeleted) null else (tempCallBackground ?: callBackground)
                                        val previewCardStyle = if (tempCallingCardStyleCleared) {
                                            CallingCardStyle.ThemeDefault
                                        } else {
                                            tempCallingCardStyle ?: callingCardStyle ?: CallingCardStyle.ThemeDefault
                                        }
                                        if (displayBackground != null) {
                                            CallingCardWallpaperImage(
                                                model = displayBackground,
                                                contentDescription = stringResource(R.string.contact_call_background_preview),
                                                scale = previewCardStyle.bgScale,
                                                offsetX = previewCardStyle.bgOffsetX,
                                                offsetY = previewCardStyle.bgOffsetY,
                                                blurDp = previewCardStyle.blurRadiusDp,
                                                modifier = Modifier
                                                    .size(width = 82.dp, height = 160.dp)
                                                    .clip(RoundedCornerShape(RillShapeDefaults.BaseMedium))
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 82.dp, height = 160.dp)
                                                    .clip(RoundedCornerShape(RillShapeDefaults.BaseMedium))
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Wallpaper,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(40.dp)
                                                )
                                            }
                                        }

                                        if (displayBackground != null) {
                                            SmallFloatingActionButton(
                                                onClick = {
                                                    doHapticIfNeed(context, prefs)
                                                    // If this is a temporary background (not yet saved)
                                                    if (tempCallBackground != null) {
                                                        tempCallBackground = null
                                                        selectedBackgroundUri = null
                                                        tempBackgroundDeleted = true
                                                    } else if (callBackground != null) {
                                                        // If this is a saved background, mark it for deletion when saving
                                                        tempBackgroundDeleted = true
                                                        callBackground = null
                                                    }
                                                },
                                                containerColor = MaterialTheme.colorScheme.customColors.colorRed,
                                                contentColor = MaterialTheme.colorScheme.customColors.colorDarkRed,
                                                shape = CircleShape,
                                                elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .align(Alignment.BottomStart)
                                                    .offset(x = (-16).dp, y = 12.dp)
                                                    .border(
                                                        border = BorderStroke(
                                                            3.dp,
                                                            MaterialTheme.colorScheme.surfaceContainerLowest
                                                        ),
                                                        shape = CircleShape
                                                    )
                                            ) {
                                                Icon(
                                                    ImageVector.vectorResource(id = R.drawable.ic_delete),
                                                    stringResource(R.string.contact_call_background_remove),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }

                                        SmallFloatingActionButton(
                                            onClick = { doHapticIfNeed(context, prefs); onBackgroundClick() },
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            shape = CircleShape,
                                            elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                                            modifier = Modifier
                                                .size(40.dp)
                                                .align(Alignment.BottomEnd)
                                                .offset(x = 16.dp, y = 12.dp)
                                                .border(
                                                    border = BorderStroke(
                                                        3.dp,
                                                        MaterialTheme.colorScheme.surfaceContainerLowest
                                                    ),
                                                    shape = CircleShape
                                                )
                                        ) {
                                            Icon(
                                                if (displayBackground != null) Icons.Outlined.Edit else Icons.Rounded.Add,
                                                if (displayBackground != null) stringResource(R.string.contact_call_background_change)
                                                else stringResource(R.string.contact_call_background_set),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            item {
                                var appeared by remember { mutableStateOf(false) }
                                LaunchedEffect(Unit) { appeared = true }
                                val rowScale by animateFloatAsState(
                                    targetValue = if (appeared) 1f else 0.5f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                    label = "rowScale"
                                )
                                val rowAlpha by animateFloatAsState(
                                    targetValue = if (appeared) 1f else 0f,
                                    animationSpec = tween(150),
                                    label = "rowAlpha"
                                )
                                Column(
                                    modifier = Modifier
                                        .animateContentSize(
                                            animationSpec = spring(
                                                stiffness = Spring.StiffnessMediumLow,
                                                dampingRatio = Spring.DampingRatioMediumBouncy
                                            )
                                        )
                                        .scale(rowScale)
                                        .alpha(rowAlpha),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AnimatedVisibility(
                                        visible = showNamePrefix,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            TextField(
                                                value = namePrefix,
                                                onValueChange = { namePrefix = it },
                                                label = { Text(stringResource(R.string.prefix), modifier = Modifier.padding(vertical = 2.dp)) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxWidth()
                                                    .padding(start = paddingHorizontal),
                                                shape = RoundedCornerShape(cornerLargeDp),
                                                colors = TextFieldDefaults.colors(
                                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                    focusedIndicatorColor = Color.Transparent,
                                                    unfocusedIndicatorColor = Color.Transparent
                                                )
                                            )
                                            IconButton(
                                                modifier = Modifier.padding(top = 8.dp),
                                                onClick = {
                                                    doHapticIfNeed(context, prefs)
                                                    namePrefix = ""
                                                    showNamePrefix = false
                                                }
                                            ) {
                                                Icon(
                                                    Icons.Rounded.RemoveCircleOutline,
                                                    null,
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                    TextField(
                                        value = givenName,
                                        onValueChange = { givenName = it },
                                        label = { Text(stringResource(R.string.first_name), modifier = Modifier.padding(vertical = 2.dp)) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = paddingHorizontal),
                                        shape = RoundedCornerShape(cornerLargeDp),
                                        colors = TextFieldDefaults.colors(
                                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            focusedIndicatorColor = Color.Transparent,
                                            unfocusedIndicatorColor = Color.Transparent
                                        )
                                    )
                                    AnimatedVisibility(
                                        visible = showMiddleName,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            TextField(
                                                value = middleName,
                                                onValueChange = { middleName = it },
                                                label = { Text(stringResource(R.string.middle_name), modifier = Modifier.padding(vertical = 2.dp)) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxWidth()
                                                    .padding(start = paddingHorizontal),
                                                shape = RoundedCornerShape(cornerLargeDp),
                                                colors = TextFieldDefaults.colors(
                                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                    focusedIndicatorColor = Color.Transparent,
                                                    unfocusedIndicatorColor = Color.Transparent
                                                )
                                            )
                                            IconButton(
                                                modifier = Modifier.padding(top = 8.dp),
                                                onClick = {
                                                    doHapticIfNeed(context, prefs)
                                                    middleName = ""
                                                    showMiddleName = false
                                                }
                                            ) {
                                                Icon(
                                                    Icons.Rounded.RemoveCircleOutline,
                                                    null,
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                    TextField(
                                        value = familyName,
                                        onValueChange = { familyName = it },
                                        label = { Text(stringResource(R.string.last_name), modifier = Modifier.padding(vertical = 2.dp)) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = paddingHorizontal),
                                        shape = RoundedCornerShape(cornerLargeDp),
                                        colors = TextFieldDefaults.colors(
                                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            focusedIndicatorColor = Color.Transparent,
                                            unfocusedIndicatorColor = Color.Transparent
                                        )
                                    )
                                    AnimatedVisibility(
                                        visible = showNameSuffix,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            TextField(
                                                value = nameSuffix,
                                                onValueChange = { nameSuffix = it },
                                                label = { Text(stringResource(R.string.suffix), modifier = Modifier.padding(vertical = 2.dp)) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxWidth()
                                                    .padding(start = paddingHorizontal),
                                                shape = RoundedCornerShape(cornerLargeDp),
                                                colors = TextFieldDefaults.colors(
                                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                    focusedIndicatorColor = Color.Transparent,
                                                    unfocusedIndicatorColor = Color.Transparent
                                                )
                                            )
                                            IconButton(
                                                modifier = Modifier.padding(top = 8.dp),
                                                onClick = {
                                                    doHapticIfNeed(context, prefs)
                                                    nameSuffix = ""
                                                    showNameSuffix = false
                                                }
                                            ) {
                                                Icon(
                                                    Icons.Rounded.RemoveCircleOutline,
                                                    null,
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                    AnimatedVisibility(
                                        visible = showNickname,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            TextField(
                                                value = nickname,
                                                onValueChange = { nickname = it },
                                                label = { Text(stringResource(R.string.nickname), modifier = Modifier.padding(vertical = 2.dp)) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxWidth()
                                                    .padding(start = paddingHorizontal),
                                                shape = RoundedCornerShape(cornerLargeDp),
                                                colors = TextFieldDefaults.colors(
                                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                    focusedIndicatorColor = Color.Transparent,
                                                    unfocusedIndicatorColor = Color.Transparent
                                                )
                                            )
                                            IconButton(
                                                modifier = Modifier.padding(top = 8.dp),
                                                onClick = {
                                                    doHapticIfNeed(context, prefs)
                                                    nickname = ""
                                                    showNickname = false
                                                }
                                            ) {
                                                Icon(
                                                    Icons.Rounded.RemoveCircleOutline,
                                                    null,
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Organization
                            item {
                                var appeared by remember { mutableStateOf(false) }
                                LaunchedEffect(Unit) { appeared = true }
                                val rowScale by animateFloatAsState(
                                    targetValue = if (appeared) 1f else 0.5f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                    label = "rowScale"
                                )
                                val rowAlpha by animateFloatAsState(
                                    targetValue = if (appeared) 1f else 0f,
                                    animationSpec = tween(150),
                                    label = "rowAlpha"
                                )
                                Column(
                                    modifier = Modifier
                                        .animateContentSize(
                                            animationSpec = spring(
                                                stiffness = Spring.StiffnessMediumLow,
                                                dampingRatio = Spring.DampingRatioMediumBouncy
                                            )
                                        )
                                        .scale(rowScale)
                                        .alpha(rowAlpha),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TextField(
                                        value = company,
                                        onValueChange = { company = it },
                                        label = { Text(stringResource(R.string.company), modifier = Modifier.padding(vertical = 2.dp)) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = paddingHorizontal),
                                        shape = RoundedCornerShape(cornerLargeDp),
                                        colors = TextFieldDefaults.colors(
                                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            focusedIndicatorColor = Color.Transparent,
                                            unfocusedIndicatorColor = Color.Transparent
                                        )
                                    )
                                    AnimatedVisibility(
                                        visible = showJobTitle,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            TextField(
                                                value = jobTitle,
                                                onValueChange = { jobTitle = it },
                                                label = { Text(stringResource(R.string.job_title), modifier = Modifier.padding(vertical = 2.dp)) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxWidth()
                                                    .padding(start = paddingHorizontal),
                                                shape = RoundedCornerShape(cornerLargeDp),
                                                colors = TextFieldDefaults.colors(
                                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                    focusedIndicatorColor = Color.Transparent,
                                                    unfocusedIndicatorColor = Color.Transparent
                                                )
                                            )
                                            IconButton(
                                                modifier = Modifier.padding(top = 8.dp),
                                                onClick = {
                                                    doHapticIfNeed(context, prefs)
                                                    jobTitle = ""
                                                    showJobTitle = false
                                                }
                                            ) {
                                                Icon(
                                                    Icons.Rounded.RemoveCircleOutline,
                                                    null,
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }


                            item {
                                Column(
                                    modifier = Modifier.animateContentSize(
                                        animationSpec = spring(
                                            stiffness = Spring.StiffnessMediumLow,
                                            dampingRatio = Spring.DampingRatioMediumBouncy
                                        )
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    phoneDetails.forEachIndexed { index, phoneDetail ->
                                        key(phoneRowIds.getOrElse(index) { index }) {
                                            EditPhoneField(
                                                value = phoneDetail.number,
                                                onValueChange = {
                                                    if (index < phoneDetails.size && index < phoneNumbers.size) {
                                                        phoneDetails[index] = ContactPhoneDetail(phoneDetail.type, phoneDetail.label, it)
                                                        phoneNumbers[index] = it
                                                    }
                                                },
                                                label = getPhoneTypeText(context, phoneDetail.type, phoneDetail.label),
                                                onDelete = if (phoneDetails.size > 1) {
                                                    {
                                                        if (index < phoneDetails.size && index < phoneNumbers.size) {
                                                            phoneDetails.removeAt(index)
                                                            phoneNumbers.removeAt(index)
                                                            if (index < phoneRowIds.size) phoneRowIds.removeAt(index)
                                                        }
                                                    }
                                                } else null,
                                                onLabelChange = { newLabel, newType ->
                                                    val newTypeValue = newType ?: Phone.TYPE_CUSTOM
                                                    phoneDetails[index] = ContactPhoneDetail(
                                                        type = newTypeValue,
                                                        label = if (newType == null) newLabel else null,
                                                        number = phoneDetail.number
                                                    )
                                                    phoneNumbers[index] = phoneDetail.number
                                                },
                                                cornerDp = cornerLargeDp,
                                            )
                                        }
                                    }
                                    AddButton(
                                        text = stringResource(R.string.add_phone),
                                        onClick = {
                                            doHapticIfNeed(context, prefs)
                                            phoneRowIds.add(nextRowId++)
                                            phoneDetails.add(blankPhoneDetail)
                                            phoneNumbers.add("")
                                        }
                                    )
                                }
                            }


                            item {
                                Column(
                                    modifier = Modifier.animateContentSize(
                                        animationSpec = spring(
                                            stiffness = Spring.StiffnessMediumLow,
                                            dampingRatio = Spring.DampingRatioMediumBouncy
                                        )
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    emails.forEachIndexed { index, email ->
                                        key(emailRowIds.getOrElse(index) { index }) {
                                            EditEmailField(
                                                value = email.value,
                                                onValueChange = { emails[index] = ContactEmail(email.type, email.label, it) },
                                                label = getEmailTypeText(context, email.type, email.label),
                                                onDelete = if (emails.size > 1) {
                                                    {
                                                        if (index < emails.size) {
                                                            emails.removeAt(index)
                                                            if (index < emailRowIds.size) emailRowIds.removeAt(index)
                                                        }
                                                    }
                                                } else null,
                                                onLabelChange = { newLabel, newType ->
                                                    val newTypeValue = newType ?: Email.TYPE_CUSTOM
                                                    emails[index] = ContactEmail(
                                                        type = newTypeValue,
                                                        label = if (newType == null) newLabel else null,
                                                        value = email.value
                                                    )
                                                },
                                                cornerDp = cornerLargeDp,
                                            )
                                        }
                                    }
                                    AddButton(
                                        text = stringResource(R.string.add_email),
                                        onClick = {
                                            doHapticIfNeed(context, prefs)
                                            emailRowIds.add(nextRowId++)
                                            emails.add(blankEmail)
                                        }
                                    )
                                }
                            }


                            item {
                                Column(
                                    modifier = Modifier.animateContentSize(
                                        animationSpec = spring(
                                            stiffness = Spring.StiffnessMediumLow,
                                            dampingRatio = Spring.DampingRatioMediumBouncy
                                        )
                                    ),verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    events.forEachIndexed { index, event ->
                                        key(eventRowIds.getOrElse(index) { index }) {
                                            EditEventField(
                                                value = event.date,
                                                onValueChange = { events[index] = ContactEvent(event.type, event.label, it) },
                                                label = getEventTypeText(context, event.type, event.label),
                                                onDelete = if (events.size > 1) {
                                                    {
                                                        if (index < events.size) {
                                                            events.removeAt(index)
                                                            if (index < eventRowIds.size) eventRowIds.removeAt(index)
                                                        }
                                                    }
                                                } else null,
                                                onLabelChange = { newLabel, newType ->
                                                    val newTypeValue = newType ?: Event.TYPE_CUSTOM
                                                    events[index] = ContactEvent(
                                                        type = newTypeValue,
                                                        label = if (newType == null) newLabel else null,
                                                        date = event.date
                                                    )
                                                },
                                                cornerDp = cornerLargeDp
                                            )
                                        }
                                    }
                                    AddButton(
                                        text = stringResource(R.string.add_event),
                                        onClick = {
                                            doHapticIfNeed(context, prefs)
                                            eventRowIds.add(nextRowId++)
                                            events.add(blankEvent)
                                        }
                                    )
                                }
                            }


                            item {
                                Column(
                                    modifier = Modifier.animateContentSize(
                                        animationSpec = spring(
                                            stiffness = Spring.StiffnessMediumLow,
                                            dampingRatio = Spring.DampingRatioMediumBouncy
                                        )
                                    ),verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    addresses.forEachIndexed { index, address ->
                                        key(addressRowIds.getOrElse(index) { index }) {
                                            EditAddressField(
                                                value = address.formattedAddress,
                                                onValueChange = { addresses[index] = ContactAddress(address.type, address.label, it) },
                                                label = getAddressTypeText(context, address.type, address.label),
                                                onDelete = if (addresses.size > 1) {
                                                    {
                                                        if (index < addresses.size) {
                                                            addresses.removeAt(index)
                                                            if (index < addressRowIds.size) addressRowIds.removeAt(index)
                                                        }
                                                    }
                                                } else null,
                                                onLabelChange = { newLabel, newType ->
                                                    val newTypeValue = newType ?: StructuredPostal.TYPE_CUSTOM
                                                    addresses[index] = ContactAddress(
                                                        type = newTypeValue,
                                                        label = if (newType == null) newLabel else null,
                                                        formattedAddress = address.formattedAddress
                                                    )
                                                },
                                                cornerDp = cornerLargeDp,
                                            )
                                        }
                                    }
                                    AddButton(
                                        text = stringResource(R.string.add_address),
                                        onClick = {
                                            doHapticIfNeed(context, prefs)
                                            addressRowIds.add(nextRowId++)
                                            addresses.add(blankAddress)
                                        }
                                    )
                                }
                            }

                            // Notes
                            item {
                                var appeared by remember { mutableStateOf(false) }
                                LaunchedEffect(Unit) { appeared = true }
                                val rowScale by animateFloatAsState(
                                    targetValue = if (appeared) 1f else 0.5f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                    label = "rowScale"
                                )
                                val rowAlpha by animateFloatAsState(
                                    targetValue = if (appeared) 1f else 0f,
                                    animationSpec = tween(150),
                                    label = "rowAlpha"
                                )
                                TextField(
                                    value = notes ?: "",
                                    onValueChange = { notes = it },
                                    label = { Text(stringResource(R.string.notes_contact), modifier = Modifier.padding(vertical = 2.dp)) },
                                    modifier = Modifier
                                        .animateContentSize(
                                            animationSpec = spring(
                                                stiffness = Spring.StiffnessMediumLow,
                                                dampingRatio = Spring.DampingRatioMediumBouncy
                                            )
                                        )
                                        .scale(rowScale)
                                        .alpha(rowAlpha)
                                        .fillMaxWidth()
                                        .padding(horizontal = paddingHorizontal),
                                    shape = RoundedCornerShape(cornerLargeDp),
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent
                                    )
                                )
                            }

                            item {
                                val interactionSource = remember { MutableInteractionSource() }
                                val isPressed by interactionSource.collectIsPressedAsState()

                                val cornerRadius by animateDpAsState(
                                    targetValue = if (isPressed) 12.dp else 50.dp,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "ButtonShape"
                                )
                                Button(
                                    onClick = { doHapticIfNeed(context, prefs); showFieldsDialog = true },
                                    interactionSource = interactionSource,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = paddingHorizontal),
                                    shape = RoundedCornerShape(cornerRadius),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    contentPadding = PaddingValues(16.dp)
                                ) {
                                    Icon(Icons.Rounded.PostAdd, null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.add_field))
                                }
                            }

                            item {
                                Surface(
                                    modifier = Modifier.padding(horizontal = paddingHorizontal),
                                    enabled = isNewContact,
                                    onClick = { doHapticIfNeed(context, prefs); showPicker = true },
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = ContactUtils.getAccountIcon(selectedAccount, isPrivate),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.width(16.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.save_to_account),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = if (selectedAccount != null) ContactUtils.getAccountName(selectedAccount!!)
                                                else ContactUtils.getFriendlyAccountName(null, isPrivate),
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        if (isNewContact) Icon(Icons.Default.ArrowDropDown, null)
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
                        onClick = { doHapticIfNeed(context, prefs); scope.launch { listState.animateScrollToItem(0) } }
                    )
                }

                AnimatedVisibility(
                    modifier = Modifier
                        .align(Alignment.BottomCenter),
                    visible = showSnackbarLocalContact,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut()
                ) {
                    Snackbar(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(24.dp),
                        shape = MaterialTheme.shapes.large,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                stringResource(R.string.save_local_blocked_by_system),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            TextButton(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                colors = ButtonDefaults.textButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                                onClick = {
                                    doHapticIfNeed(context, prefs)
                                    showSnackbarLocalContact = false
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        val intent = Intent(ContactsContract.Settings.ACTION_SET_DEFAULT_ACCOUNT)
                                        context.startActivity(intent)
                                    }
                                }
                            ) {
                                Text(stringResource(R.string.system_settings))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EditField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    icon: ImageVector,
    onDelete: (() -> Unit)? = null,
    onLabelChange: ((String, Int?) -> Unit)? = null, // label, type
    availableLabels: List<Pair<Int, String>> = emptyList(), // (type, displayName)
    cornerDp: Dp,
) {
    val context = LocalContext.current
    val prefs: PreferenceManager = koinInject()
    var appeared by remember { mutableStateOf(false) }
    var showLabelEditor by remember { mutableStateOf(false) }
    var currentLabel by remember(label) { mutableStateOf(label) }
    var customLabelText by remember { mutableStateOf("") }
    var showCustomLabelInput by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { appeared = true }

    val rowScale by animateFloatAsState(
        targetValue = if (appeared) 1f else 0.5f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "rowScale"
    )
    val rowAlpha by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = tween(150),
        label = "rowAlpha"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .scale(rowScale)
            .alpha(rowAlpha)
            .animateContentSize()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            // Edit label button
            IconButton(
                onClick = { doHapticIfNeed(context, prefs); showLabelEditor = !showLabelEditor },
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Icon(
                    if (showLabelEditor) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                    stringResource(R.string.change_label),
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            TextField(
                value = value,
                onValueChange = onValueChange,
                label = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(vertical = 2.dp)
                    ) {
                        Icon(icon, null, modifier = Modifier.size(16.dp))
                        Text(currentLabel,
                            maxLines = 1,
                            overflow = TextOverflow.MiddleEllipsis
                        )
                    }
                },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = if (showLabelEditor) RoundedCornerShape(cornerDp, cornerDp, cornerDp, cardCornerExtraSmall)
                    else RoundedCornerShape(cornerDp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                )
            )

            if (onDelete != null) {
                IconButton(
                    modifier = Modifier.padding(top = 8.dp),
                    onClick = { doHapticIfNeed(context, prefs); onDelete() },
                ) {
                    Icon(
                        Icons.Rounded.RemoveCircleOutline,
                        null,
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(paddingHorizontal))
            }
        }

        // Drop-down list for selecting a label
        if (showLabelEditor && availableLabels.isNotEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = paddingHorizontal, end = paddingHorizontal, top = cardSpacedBy),
                shape = RoundedCornerShape(4.dp, cornerDp, cornerDp, cornerDp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            ) {
                Column(
                    modifier = Modifier.animateContentSize()
                ) {
                    availableLabels.forEach { (type, labelText) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    doHapticIfNeed(context, prefs)
                                    currentLabel = labelText
                                    onLabelChange?.invoke(labelText, type)
                                    showLabelEditor = false
                                    showCustomLabelInput = false
                                }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = labelText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (currentLabel == labelText)
                                    MaterialTheme.colorScheme.primary
                                else
                                    MaterialTheme.colorScheme.onSurface
                            )
                            if (currentLabel == labelText) {
                                Icon(
                                    Icons.Default.Check,
                                    null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Option for a custom label
                    if (showCustomLabelInput) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextField(
                                value = customLabelText,
                                onValueChange = { customLabelText = it },
                                placeholder = { Text(stringResource(R.string.custom_label)) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                shape = CircleShape,
                                colors = TextFieldDefaults.colors(
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    unfocusedIndicatorColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent
                                ),
                                trailingIcon = {
                                    IconButton(
                                        modifier = Modifier
                                            .width(72.dp)
                                            .padding(horizontal = 8.dp),
                                        onClick = {
                                            if (customLabelText.isNotBlank()) {
                                                doHapticIfNeed(context, prefs)
                                                currentLabel = customLabelText
                                                onLabelChange?.invoke(customLabelText, null) // null means custom type
                                                showLabelEditor = false
                                                showCustomLabelInput = false
                                                customLabelText = ""
                                            }
                                        },
                                        colors = IconButtonDefaults.iconButtonColors(
                                            containerColor = if (customLabelText.isNotBlank()) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
                                        ),
                                        shape = CircleShape,
                                        enabled = customLabelText.isNotBlank()
                                    ) {
                                        Icon(
                                            Icons.Default.Add,
                                            contentDescription = stringResource(R.string.save),
                                        )
                                    }
                                }
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    doHapticIfNeed(context, prefs)
                                    showCustomLabelInput = true
                                }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.custom_label),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Icon(
                                Icons.Default.Add,
                                stringResource(R.string.custom_label),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EditPhoneField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    onDelete: (() -> Unit)? = null,
    onLabelChange: ((String, Int?) -> Unit)? = null,
    cornerDp: Dp
) {
    val phoneTypes = listOf(
        Phone.TYPE_MOBILE to stringResource(R.string.mobile),
        Phone.TYPE_WORK to stringResource(R.string.work),
        Phone.TYPE_HOME to stringResource(R.string.home),
        Phone.TYPE_MAIN to stringResource(R.string.main_number),
//        Phone.TYPE_FAX_WORK to stringResource(R.string.work_fax),
//        Phone.TYPE_FAX_HOME to stringResource(R.string.home_fax),
//        Phone.TYPE_PAGER to stringResource(R.string.pager),
        Phone.TYPE_OTHER to stringResource(R.string.other)
    ).distinctBy { it.first }

    EditField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        icon = Icons.Rounded.Phone,
        onDelete = onDelete,
        onLabelChange = onLabelChange,
        availableLabels = phoneTypes,
        cornerDp = cornerDp
    )
}

@Composable
fun EditEmailField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    onDelete: (() -> Unit)? = null,
    onLabelChange: ((String, Int?) -> Unit)? = null,
    cornerDp: Dp
) {
    val emailTypes = listOf(
        Email.TYPE_HOME to stringResource(R.string.home),
        Email.TYPE_WORK to stringResource(R.string.work),
        Email.TYPE_MOBILE to stringResource(R.string.mobile),
        Email.TYPE_OTHER to stringResource(R.string.other)
    )

    EditField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        icon = Icons.Default.Email,
        onDelete = onDelete,
        onLabelChange = onLabelChange,
        availableLabels = emailTypes,
        cornerDp = cornerDp
    )
}

@Composable
fun EditAddressField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    onDelete: (() -> Unit)? = null,
    onLabelChange: ((String, Int?) -> Unit)? = null,
    cornerDp: Dp
) {
    val addressTypes = listOf(
        StructuredPostal.TYPE_HOME to stringResource(R.string.home),
        StructuredPostal.TYPE_WORK to stringResource(R.string.work),
        StructuredPostal.TYPE_OTHER to stringResource(R.string.other)
    )

    EditField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        icon = Icons.Default.LocationOn,
        onDelete = onDelete,
        onLabelChange = onLabelChange,
        availableLabels = addressTypes,
        cornerDp = cornerDp
    )
}

@Composable
fun EditFieldDate(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    icon: ImageVector,
    onDelete: (() -> Unit)? = null,
    onLabelChange: ((String, Int?) -> Unit)? = null,
    availableLabels: List<Pair<Int, String>> = emptyList(),
    cornerDp: Dp,
    showYearInDisplay: Boolean = true,
    showAgeInDisplay: Boolean = false,

) {
    val context = LocalContext.current
    val prefs: PreferenceManager = koinInject()
    var appeared by remember { mutableStateOf(false) }
    var showLabelEditor by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var currentLabel by remember(label) { mutableStateOf(label) }
    var customLabelText by remember { mutableStateOf("") }
    var showCustomLabelInput by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { appeared = true }

    val rowScale by animateFloatAsState(
        targetValue = if (appeared) 1f else 0.5f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "rowScale"
    )
    val rowAlpha by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = tween(150),
        label = "rowAlpha"
    )

    // Convert the YYYY-MM-DD string to milliseconds for the DatePicker
    val initialDateMillis = remember(value) { stringToUtcMillis(value) }
    var selectedDateMillis by remember(initialDateMillis) { mutableStateOf(initialDateMillis) }

    // Update the external status in the YYYY-MM-DD format
    LaunchedEffect(selectedDateMillis) {
        val dateString = utcMillisToString(selectedDateMillis, value)
        onValueChange(dateString)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .scale(rowScale)
            .alpha(rowAlpha)
            .animateContentSize()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            // Edit label button
            IconButton(
                onClick = { doHapticIfNeed(context, prefs); showLabelEditor = !showLabelEditor },
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Icon(
                    if (showLabelEditor) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                    stringResource(R.string.change_label),
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            val displayValue = remember(value, showYearInDisplay, showAgeInDisplay) {
                if (value.isBlank()) ""
                else formatContactEventDate(value, showYearInDisplay, showAgeInDisplay)
            }

            TextField(
//                leadingIcon = {
//                    Icon(
//                        icon,
//                        contentDescription = null,
//                        modifier = Modifier
//                            .padding(start = 8.dp)
//                            .clickable(
//                                indication = ripple(bounded = false, radius = 24.dp),
//                                interactionSource = null,
//                            ) { showDatePicker = true }
//                    )
//                },
                trailingIcon = {
                    Icon(
                        Icons.Default.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.select),
                        modifier = Modifier.padding(end = 8.dp)
                    )
                },
                value = displayValue,
                onValueChange = {},
                label = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(vertical = 2.dp)
                    ) {
                        Icon(icon, null, modifier = Modifier.size(16.dp))
                        Text(currentLabel,
                            maxLines = 1,
                            overflow = TextOverflow.MiddleEllipsis
                        )
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) { doHapticIfNeed(context, prefs); showDatePicker = true },
                shape = if (showLabelEditor) RoundedCornerShape(cornerDp, cornerDp, cornerDp, cardCornerExtraSmall)
                    else RoundedCornerShape(cornerDp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    // Active status
//                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
//                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    // We're overriding the disabled colors so the field looks like a regular one
                    disabledTextColor = MaterialTheme.colorScheme.onSurface,
//                    disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    disabledLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    disabledTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    disabledPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                readOnly = true,
                enabled = false,
            )

            if (onDelete != null) {
                IconButton(
                    modifier = Modifier.padding(top = 8.dp),
                    onClick = { doHapticIfNeed(context, prefs); onDelete() },
                ) {
                    Icon(
                        Icons.Rounded.RemoveCircleOutline,
                        null,
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(paddingHorizontal))
            }
        }

        // Drop-down list for selecting a label
        if (showLabelEditor && availableLabels.isNotEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = paddingHorizontal, end = paddingHorizontal, top = cardSpacedBy),
                shape = RoundedCornerShape(4.dp, cornerDp, cornerDp, cornerDp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            ) {
                Column(
                    modifier = Modifier.animateContentSize()
                ) {
                    availableLabels.forEach { (type, labelText) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    doHapticIfNeed(context, prefs)
                                    currentLabel = labelText
                                    onLabelChange?.invoke(labelText, type)
                                    showLabelEditor = false
                                    showCustomLabelInput = false
                                }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = labelText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (currentLabel == labelText)
                                    MaterialTheme.colorScheme.primary
                                else
                                    MaterialTheme.colorScheme.onSurface
                            )
                            if (currentLabel == labelText) {
                                Icon(
                                    Icons.Default.Check,
                                    null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Option for a custom label
                    if (showCustomLabelInput) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextField(
                                value = customLabelText,
                                onValueChange = { customLabelText = it },
                                placeholder = { Text(stringResource(R.string.custom_label)) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                shape = CircleShape,
                                colors = TextFieldDefaults.colors(
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    unfocusedIndicatorColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent
                                ),
                                trailingIcon = {
                                    IconButton(
                                        modifier = Modifier
                                            .width(72.dp)
                                            .padding(horizontal = 8.dp),
                                        onClick = {
                                            if (customLabelText.isNotBlank()) {
                                                doHapticIfNeed(context, prefs)
                                                currentLabel = customLabelText
                                                onLabelChange?.invoke(customLabelText, null)
                                                showLabelEditor = false
                                                showCustomLabelInput = false
                                                customLabelText = ""
                                            }
                                        },
                                        colors = IconButtonDefaults.iconButtonColors(
                                            containerColor = if (customLabelText.isNotBlank()) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
                                        ),
                                        shape = CircleShape,
                                        enabled = customLabelText.isNotBlank()
                                    ) {
                                        Icon(
                                            Icons.Default.Add,
                                            contentDescription = stringResource(R.string.save),
                                        )
                                    }
                                }
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    doHapticIfNeed(context, prefs)
                                    showCustomLabelInput = true
                                }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.custom_label),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Icon(
                                Icons.Default.Add,
                                stringResource(R.string.custom_label),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Date Picker Dialog
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDateMillis ?: System.currentTimeMillis()
        )

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        doHapticIfNeed(context, prefs)
                        datePickerState.selectedDateMillis?.let { dateMillis ->
                            selectedDateMillis = dateMillis
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { doHapticIfNeed(context, prefs); showDatePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
fun EditEventField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    onDelete: (() -> Unit)? = null,
    onLabelChange: ((String, Int?) -> Unit)? = null,
    cornerDp: Dp
) {
    val eventTypes = listOf(
        Event.TYPE_BIRTHDAY to stringResource(R.string.birthday),
        Event.TYPE_ANNIVERSARY to stringResource(R.string.anniversary),
        Event.TYPE_OTHER to stringResource(R.string.other),
    )

    val isBirthday = label == stringResource(R.string.birthday)
    val hasYear = !value.startsWith("--") && value.isNotBlank()

    EditFieldDate(
        value = value,
        onValueChange = onValueChange,
        label = label,
        icon = Icons.Default.Event,
        onDelete = onDelete,
        onLabelChange = onLabelChange,
        availableLabels = eventTypes,
        cornerDp = cornerDp,
        showYearInDisplay = if (isBirthday) hasYear else true,
        showAgeInDisplay = isBirthday && hasYear,
    )
}

@Composable
fun FieldOption(
    title: String,
    description: String,
    icon: ImageVector,
    isSelected: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                lineHeight = MaterialTheme.typography.bodyMedium.fontSize, //14.sp
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Checkbox(
            checked = isSelected,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(
                checkedColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}

@Composable
fun AddButton(
    text: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .padding(horizontal = paddingHorizontal - 12.dp)
            .clip(RoundedCornerShape(50))
            .combinedClickable(
                onClick = onClick,
                interactionSource = null,
                indication = ripple(bounded = true),
            ),
        shape = RoundedCornerShape(50),
        color = Color.Transparent
    ) {
        Text(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.primary
        )
    }
}