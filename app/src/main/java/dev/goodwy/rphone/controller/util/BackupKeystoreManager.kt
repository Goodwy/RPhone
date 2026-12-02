package dev.goodwy.rphone.controller.util

import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.io.File
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Manages hardware-backed Android Keystore keys for encrypted backups:
 * - [BACKUP_KEY_ALIAS]: RSA-2048 OAEP-SHA256 key pair whose public key can wrap per-file
 *   backup DEKs at any time (including background Auto-Backups while the device is locked),
 *   while its private key strictly requires biometric or device-credential authentication
 *   to unwrap backups on restore.
 * - [AUTOBACKUP_WRAP_ALIAS]: AES-256-GCM key used solely to protect the user's portable
 *   Auto-Backup passphrase inside `context.noBackupFilesDir`, keeping it out of `prefs.json`
 *   and Android cloud backups.
 */
object BackupKeystoreManager {

    private const val TAG = "BackupKeystoreManager"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val BACKUP_KEY_ALIAS = "rphone_backup_keystore_v1"
    private const val AUTOBACKUP_WRAP_ALIAS = "rphone_autobackup_wrap_v1"
    private const val AUTOBACKUP_SECRET_FILENAME = "rphone_autobackup_passphrase.bin"
    private const val AUTH_VALIDITY_SECONDS = 10
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_BITS = 128

    fun isDeviceLockAvailable(context: Context): Boolean {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return keyguard?.isDeviceSecure == true
    }

    fun getCurrentBackupKeyFingerprint(): ByteArray? {
        return try {
            val ks = loadKeyStore()
            val cert = ks.getCertificate(BACKUP_KEY_ALIAS) ?: return null
            BackupCrypto.publicKeyFingerprint(cert.publicKey)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read backup Keystore fingerprint", e)
            null
        }
    }

    fun matchesCurrentDeviceKey(headerFingerprint: ByteArray): Boolean {
        val current = getCurrentBackupKeyFingerprint() ?: return false
        return MessageDigest.isEqual(current, headerFingerprint)
    }

    fun getOrCreateBackupPublicKey(context: Context): PublicKey {
        val ks = loadKeyStore()
        ks.getCertificate(BACKUP_KEY_ALIAS)?.publicKey?.let { return it }

        check(isDeviceLockAvailable(context)) {
            "A secure device lock screen (PIN, pattern, password, or biometric) is required for Device Lock encryption."
        }

        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, KEYSTORE_PROVIDER)
        val specBuilder = KeyGenParameterSpec.Builder(
            BACKUP_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setKeySize(2048)
            .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA512)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
            .setUserAuthenticationRequired(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            specBuilder.setUserAuthenticationParameters(
                AUTH_VALIDITY_SECONDS,
                KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL
            )
        } else {
            @Suppress("DEPRECATION")
            specBuilder.setUserAuthenticationValidityDurationSeconds(AUTH_VALIDITY_SECONDS)
        }

        generator.initialize(specBuilder.build())
        return generator.generateKeyPair().public
    }

    fun unwrapDekWithDeviceKey(header: BackupCrypto.BackupHeader.Keystore): ByteArray {
        val ks = loadKeyStore()
        val privateKey = ks.getKey(BACKUP_KEY_ALIAS, null) as? PrivateKey
            ?: throw BackupCryptoException("Device Lock backup key is not available on this device")
        return BackupCrypto.unwrapDekWithPrivateKey(header, privateKey)
    }

    fun authenticateForBackupRestore(
        activity: FragmentActivity,
        title: String,
        subtitle: String? = null,
        onSuccess: () -> Unit,
        onError: (Int, String) -> Unit = { _, _ -> },
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                onError(errorCode, errString.toString())
            }
        }

        val authenticators = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .apply { if (!subtitle.isNullOrBlank()) setSubtitle(subtitle) }
            .setAllowedAuthenticators(authenticators)
            .build()

        try {
            BiometricPrompt(activity, executor, callback).authenticate(promptInfo)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch BiometricPrompt for backup restore", e)
            onError(-1, e.message ?: "Authentication failed")
        }
    }

    // ── Auto-Backup Passphrase Vault (stored in noBackupFilesDir) ───────────

    private fun autoBackupSecretFile(context: Context): File =
        File(context.noBackupFilesDir, AUTOBACKUP_SECRET_FILENAME)

    fun hasAutoBackupPassphrase(context: Context): Boolean {
        val f = autoBackupSecretFile(context)
        return f.exists() && f.isFile && f.length() > GCM_IV_LENGTH
    }

    fun clearAutoBackupPassphrase(context: Context) {
        runCatching { autoBackupSecretFile(context).delete() }
    }

    fun saveAutoBackupPassphrase(context: Context, passphrase: CharArray): Boolean {
        if (passphrase.isEmpty()) return false
        val plainBytes = charsToUtf8Bytes(passphrase)
        return try {
            val secretKey = getOrCreateAutoBackupWrapKey()
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainBytes)

            val out = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, out, 0, iv.size)
            System.arraycopy(encrypted, 0, out, iv.size, encrypted.size)

            val target = autoBackupSecretFile(context)
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "$AUTOBACKUP_SECRET_FILENAME.tmp")
            tmp.writeBytes(out)
            if (!tmp.renameTo(target)) {
                target.writeBytes(out)
                tmp.delete()
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save Auto-Backup passphrase", e)
            false
        } finally {
            plainBytes.fill(0)
        }
    }

    fun loadAutoBackupPassphrase(context: Context): CharArray? {
        val file = autoBackupSecretFile(context)
        if (!file.exists() || !file.isFile) return null
        var plainBytes: ByteArray? = null
        return try {
            val blob = file.readBytes()
            if (blob.size <= GCM_IV_LENGTH + 16) return null
            val iv = blob.copyOfRange(0, GCM_IV_LENGTH)
            val ciphertext = blob.copyOfRange(GCM_IV_LENGTH, blob.size)
            val secretKey = getAutoBackupWrapKey() ?: return null
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            plainBytes = cipher.doFinal(ciphertext)
            utf8BytesToChars(plainBytes)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load Auto-Backup passphrase", e)
            null
        } finally {
            plainBytes?.fill(0)
        }
    }

    private fun loadKeyStore(): KeyStore =
        KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }

    private fun getAutoBackupWrapKey(): SecretKey? {
        val ks = loadKeyStore()
        return ks.getKey(AUTOBACKUP_WRAP_ALIAS, null) as? SecretKey
    }

    private fun getOrCreateAutoBackupWrapKey(): SecretKey {
        getAutoBackupWrapKey()?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            AUTOBACKUP_WRAP_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun charsToUtf8Bytes(chars: CharArray): ByteArray {
        val byteBuf: ByteBuffer = Charsets.UTF_8.encode(CharBuffer.wrap(chars))
        val bytes = ByteArray(byteBuf.remaining())
        byteBuf.get(bytes)
        if (byteBuf.hasArray()) {
            byteBuf.array().fill(0)
        }
        return bytes
    }

    private fun utf8BytesToChars(bytes: ByteArray): CharArray {
        val charBuf = Charsets.UTF_8.decode(ByteBuffer.wrap(bytes))
        val chars = CharArray(charBuf.remaining())
        charBuf.get(chars)
        if (charBuf.hasArray()) {
            charBuf.array().fill('\u0000')
        }
        return chars
    }
}

tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
