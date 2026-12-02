package dev.goodwy.rphone.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.goodwy.rphone.R
import dev.goodwy.rphone.controller.util.BackupEncryptionMode
import dev.goodwy.rphone.view.theme.customColors

@Composable
fun backupEncryptionModeLabel(mode: BackupEncryptionMode): String = when (mode) {
    BackupEncryptionMode.NONE -> stringResource(R.string.backup_encryption_mode_none)
    BackupEncryptionMode.PASSPHRASE -> stringResource(R.string.backup_encryption_mode_passphrase)
    BackupEncryptionMode.KEYSTORE -> stringResource(R.string.backup_encryption_mode_keystore)
}

@Composable
fun backupEncryptionModeSupporting(mode: BackupEncryptionMode): String = when (mode) {
    BackupEncryptionMode.NONE -> stringResource(R.string.backup_encryption_mode_none_supporting)
    BackupEncryptionMode.PASSPHRASE -> stringResource(R.string.backup_encryption_mode_passphrase_supporting)
    BackupEncryptionMode.KEYSTORE -> stringResource(R.string.backup_encryption_mode_keystore_supporting)
}

fun backupEncryptionModeIcon(mode: BackupEncryptionMode): ImageVector = when (mode) {
    BackupEncryptionMode.NONE -> Icons.Rounded.LockOpen
    BackupEncryptionMode.PASSPHRASE -> Icons.Rounded.Key
    BackupEncryptionMode.KEYSTORE -> Icons.Rounded.Fingerprint
}

@Composable
fun BackupEncryptionModeDialog(
    selectedMode: BackupEncryptionMode,
    isDeviceLockAvailable: Boolean,
    onModeSelected: (BackupEncryptionMode) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val noneLabel = stringResource(R.string.backup_encryption_mode_none)
    val noneSupporting = stringResource(R.string.backup_encryption_mode_none_supporting)
    val passLabel = stringResource(R.string.backup_encryption_mode_passphrase)
    val passSupporting = stringResource(R.string.backup_encryption_mode_passphrase_supporting)
    val ksLabel = stringResource(R.string.backup_encryption_mode_keystore)
    val ksSupporting = if (isDeviceLockAvailable) {
        stringResource(R.string.backup_encryption_mode_keystore_supporting)
    } else {
        stringResource(R.string.backup_encryption_mode_keystore_unavailable)
    }

    RillSelectionDialog(
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.backup_encryption_title),
        icon = Icons.Rounded.Lock,
        iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkPurple,
        iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorPurple,
        items = listOf(
            BackupEncryptionMode.NONE,
            BackupEncryptionMode.PASSPHRASE,
            BackupEncryptionMode.KEYSTORE,
        ),
        itemLabel = { mode ->
            when (mode) {
                BackupEncryptionMode.NONE -> noneLabel
                BackupEncryptionMode.PASSPHRASE -> passLabel
                BackupEncryptionMode.KEYSTORE -> ksLabel
            }
        },
        itemSupporting = { mode ->
            when (mode) {
                BackupEncryptionMode.NONE -> noneSupporting
                BackupEncryptionMode.PASSPHRASE -> passSupporting
                BackupEncryptionMode.KEYSTORE -> ksSupporting
            }
        },
        itemIcon = { mode -> backupEncryptionModeIcon(mode) },
        isSelected = { it == selectedMode },
        onItemSelected = onModeSelected,
    )
}

@Composable
fun SetBackupPassphraseDialog(
    title: String = stringResource(R.string.backup_passphrase_set_title),
    supportingText: String = stringResource(R.string.backup_passphrase_set_supporting),
    confirmLabel: String = stringResource(R.string.confirm),
    onConfirm: (CharArray) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var passphrase by remember { mutableStateOf("") }
    var confirmPassphrase by remember { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val shortError = stringResource(R.string.backup_passphrase_error_short)
    val mismatchError = stringResource(R.string.backup_passphrase_error_mismatch)

    RillDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        supportingText = supportingText,
        icon = Icons.Rounded.Key,
        confirmAction = RillDialogAction(
            label = confirmLabel,
            dismissOnClick = false,
            onClick = {
                when {
                    passphrase.length < 6 -> validationError = shortError
                    passphrase != confirmPassphrase -> validationError = mismatchError
                    else -> {
                        validationError = null
                        val chars = passphrase.toCharArray()
                        passphrase = ""
                        confirmPassphrase = ""
                        onConfirm(chars)
                    }
                }
            },
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = passphrase,
                onValueChange = {
                    passphrase = it
                    validationError = null
                },
                label = { Text(stringResource(R.string.backup_passphrase_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showPassphrase = !showPassphrase }) {
                        Icon(
                            imageVector = if (showPassphrase) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = stringResource(
                                if (showPassphrase) R.string.backup_passphrase_hide else R.string.backup_passphrase_show
                            ),
                        )
                    }
                },
            )

            OutlinedTextField(
                value = confirmPassphrase,
                onValueChange = {
                    confirmPassphrase = it
                    validationError = null
                },
                label = { Text(stringResource(R.string.backup_passphrase_confirm_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                visualTransformation = if (showConfirm) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showConfirm = !showConfirm }) {
                        Icon(
                            imageVector = if (showConfirm) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = stringResource(
                                if (showConfirm) R.string.backup_passphrase_hide else R.string.backup_passphrase_show
                            ),
                        )
                    }
                },
            )

            if (validationError != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun EnterBackupPassphraseDialog(
    errorMessage: String?,
    isUnlocking: Boolean,
    onUnlock: (CharArray) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var passphrase by remember { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }

    RillDialog(
        onDismissRequest = { if (!isUnlocking) onDismissRequest() },
        title = stringResource(R.string.backup_passphrase_enter_title),
        supportingText = stringResource(R.string.backup_passphrase_enter_supporting),
        icon = Icons.Rounded.Lock,
        dismissOnBackPress = !isUnlocking,
        dismissOnClickOutside = !isUnlocking,
        showCloseButton = !isUnlocking,
        confirmAction = RillDialogAction(
            label = stringResource(R.string.backup_passphrase_unlock_button),
            enabled = !isUnlocking && passphrase.isNotEmpty(),
            dismissOnClick = false,
            onClick = {
                val chars = passphrase.toCharArray()
                onUnlock(chars)
            },
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = passphrase,
                onValueChange = { passphrase = it },
                label = { Text(stringResource(R.string.backup_passphrase_label)) },
                singleLine = true,
                enabled = !isUnlocking,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showPassphrase = !showPassphrase }, enabled = !isUnlocking) {
                        Icon(
                            imageVector = if (showPassphrase) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = stringResource(
                                if (showPassphrase) R.string.backup_passphrase_hide else R.string.backup_passphrase_show
                            ),
                        )
                    }
                },
            )

            if (isUnlocking) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.backup_unlocking_title),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}
