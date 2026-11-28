package dev.goodwy.rphone.controller.util

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.MGF1ParameterSpec
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec

enum class BackupEncryptionMode(val prefValue: String) {
    NONE("none"),
    PASSPHRASE("passphrase"),
    KEYSTORE("keystore");

    companion object {
        fun fromPrefValue(value: String?): BackupEncryptionMode =
            entries.firstOrNull { it.prefValue.equals(value, ignoreCase = true) } ?: NONE
    }
}

class WrongPassphraseException(
    message: String = "Incorrect passphrase",
    cause: Throwable? = null
) : IOException(message, cause)

class BackupCryptoException(
    message: String,
    cause: Throwable? = null
) : IOException(message, cause)

/**
 * Pure JVM authenticated encryption engine for RPhone `.rphone` backup archives.
 *
 * Format (`RPHENC01`, version 1):
 * - Binary self-describing header with magic `"RPHENC01"`, version, mode, chunk size,
 *   random 12-byte base nonce, and a wrapped 32-byte per-file Data Encryption Key (DEK):
 *   - Mode 1 (Passphrase): PBKDF2-HMAC-SHA256 (default 600,000 iterations, 32-byte salt)
 *     derives a 256-bit KEK that AES-256-GCM wraps the DEK (with all preceding header bytes as AAD).
 *   - Mode 2 (Keystore): RSA-OAEP (SHA-256 + MGF1-SHA1) wraps the DEK under the device's
 *     Android Keystore public key, storing a 32-byte SHA-256 public-key fingerprint in the header.
 * - Chunked AES-256-GCM stream: frames of `[isFinal: 1B][cipherLen: 4B BE][ciphertext + 16B tag]`
 *   where each chunk derives its 12-byte nonce by XOR-ing `baseNonce[4..11]` with `chunkIndex`
 *   and binds `SHA-256(fullHeader) || chunkIndex(8B BE) || isFinal(1B)` as GCM AAD.
 */
object BackupCrypto {

    private val MAGIC = "RPHENC01".toByteArray(Charsets.US_ASCII)
    private val ZIP_LOCAL_HEADER_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
    private val ZIP_EMPTY_ARCHIVE_MAGIC = byteArrayOf(0x50, 0x4B, 0x05, 0x06)

    const val FORMAT_VERSION: Int = 1
    const val MODE_PASSPHRASE: Int = 1
    const val MODE_KEYSTORE: Int = 2

    const val DEFAULT_CHUNK_SIZE: Int = 65_536
    const val MIN_CHUNK_SIZE: Int = 4_096
    const val MAX_CHUNK_SIZE: Int = 1_048_576

    const val DEK_LENGTH: Int = 32
    const val NONCE_LENGTH: Int = 12
    const val GCM_TAG_BITS: Int = 128
    const val GCM_TAG_BYTES: Int = 16
    const val SALT_LENGTH: Int = 32
    const val KEY_FINGERPRINT_LENGTH: Int = 32
    const val WRAPPED_DEK_GCM_LENGTH: Int = DEK_LENGTH + GCM_TAG_BYTES
    const val MAX_RSA_WRAPPED_DEK_LENGTH: Int = 1024

    const val DEFAULT_PBKDF2_ITERATIONS: Int = 600_000
    const val MIN_PBKDF2_ITERATIONS: Int = 1_000
    const val MAX_PBKDF2_ITERATIONS: Int = 5_000_000

    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val RSA_OAEP_TRANSFORMATION = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding"
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"

    private val secureRandom = SecureRandom()

    private fun rsaOaepSpec(): OAEPParameterSpec = OAEPParameterSpec(
        "SHA-256",
        "MGF1",
        MGF1ParameterSpec.SHA1,
        PSource.PSpecified.DEFAULT
    )

    sealed class BackupHeader {
        abstract val formatVersion: Int
        abstract val chunkSize: Int
        abstract val baseNonce: ByteArray
        abstract val headerHash: ByteArray
        abstract val payloadOffset: Long

        class Passphrase(
            override val formatVersion: Int,
            override val chunkSize: Int,
            override val baseNonce: ByteArray,
            val iterations: Int,
            val salt: ByteArray,
            val wrapNonce: ByteArray,
            val wrappedDek: ByteArray,
            val wrapAad: ByteArray,
            override val headerHash: ByteArray,
            override val payloadOffset: Long,
        ) : BackupHeader()

        class Keystore(
            override val formatVersion: Int,
            override val chunkSize: Int,
            override val baseNonce: ByteArray,
            val keyFingerprint: ByteArray,
            val wrappedDek: ByteArray,
            override val headerHash: ByteArray,
            override val payloadOffset: Long,
        ) : BackupHeader()
    }

    sealed class BackupProbe {
        data object Unencrypted : BackupProbe()
        data class EncryptedPassphrase(val header: BackupHeader.Passphrase) : BackupProbe()
        data class EncryptedKeystore(val header: BackupHeader.Keystore) : BackupProbe()
        data class InvalidOrUnsupported(val reason: String) : BackupProbe()
    }

    fun publicKeyFingerprint(publicKey: PublicKey): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(publicKey.encoded)

    fun probe(file: File): BackupProbe {
        if (!file.exists() || !file.isFile) {
            return BackupProbe.InvalidOrUnsupported("File does not exist")
        }
        return try {
            FileInputStream(file).use { probe(it) }
        } catch (e: Exception) {
            BackupProbe.InvalidOrUnsupported(e.message ?: "Failed to read backup header")
        }
    }

    fun probe(input: InputStream): BackupProbe {
        val magic = ByteArray(MAGIC.size)
        val firstRead = readUpTo(input, magic)
        if (firstRead < ZIP_LOCAL_HEADER_MAGIC.size) {
            return BackupProbe.InvalidOrUnsupported("File is too small to be a valid backup")
        }
        if (startsWith(magic, ZIP_LOCAL_HEADER_MAGIC) || startsWith(magic, ZIP_EMPTY_ARCHIVE_MAGIC)) {
            return BackupProbe.Unencrypted
        }
        if (firstRead < MAGIC.size || !magic.contentEquals(MAGIC)) {
            return BackupProbe.InvalidOrUnsupported("Unrecognized backup file format")
        }

        return try {
            val rawHeaderBuf = ByteArrayOutputStream()
            rawHeaderBuf.write(magic)

            val dataIn = DataInputStream(input)
            val version = dataIn.readUnsignedByte()
            rawHeaderBuf.write(version)
            if (version != FORMAT_VERSION) {
                return BackupProbe.InvalidOrUnsupported("Unsupported encrypted backup version: $version")
            }

            val mode = dataIn.readUnsignedByte()
            rawHeaderBuf.write(mode)

            val chunkSize = dataIn.readInt()
            writeIntBE(rawHeaderBuf, chunkSize)
            if (chunkSize !in MIN_CHUNK_SIZE..MAX_CHUNK_SIZE) {
                return BackupProbe.InvalidOrUnsupported("Invalid encrypted chunk size: $chunkSize")
            }

            val baseNonce = ByteArray(NONCE_LENGTH)
            dataIn.readFully(baseNonce)
            rawHeaderBuf.write(baseNonce)

            when (mode) {
                MODE_PASSPHRASE -> {
                    val iterations = dataIn.readInt()
                    writeIntBE(rawHeaderBuf, iterations)
                    if (iterations !in MIN_PBKDF2_ITERATIONS..MAX_PBKDF2_ITERATIONS) {
                        return BackupProbe.InvalidOrUnsupported("Invalid KDF iteration count: $iterations")
                    }

                    val salt = ByteArray(SALT_LENGTH)
                    dataIn.readFully(salt)
                    rawHeaderBuf.write(salt)

                    val wrapNonce = ByteArray(NONCE_LENGTH)
                    dataIn.readFully(wrapNonce)
                    rawHeaderBuf.write(wrapNonce)

                    val wrapAad = rawHeaderBuf.toByteArray()

                    val wrappedDek = ByteArray(WRAPPED_DEK_GCM_LENGTH)
                    dataIn.readFully(wrappedDek)
                    rawHeaderBuf.write(wrappedDek)

                    val fullHeaderBytes = rawHeaderBuf.toByteArray()
                    val headerHash = sha256(fullHeaderBytes)

                    BackupProbe.EncryptedPassphrase(
                        BackupHeader.Passphrase(
                            formatVersion = version,
                            chunkSize = chunkSize,
                            baseNonce = baseNonce,
                            iterations = iterations,
                            salt = salt,
                            wrapNonce = wrapNonce,
                            wrappedDek = wrappedDek,
                            wrapAad = wrapAad,
                            headerHash = headerHash,
                            payloadOffset = fullHeaderBytes.size.toLong(),
                        )
                    )
                }

                MODE_KEYSTORE -> {
                    val keyFingerprint = ByteArray(KEY_FINGERPRINT_LENGTH)
                    dataIn.readFully(keyFingerprint)
                    rawHeaderBuf.write(keyFingerprint)

                    val wrappedLen = dataIn.readUnsignedShort()
                    writeShortBE(rawHeaderBuf, wrappedLen)
                    if (wrappedLen <= 0 || wrappedLen > MAX_RSA_WRAPPED_DEK_LENGTH) {
                        return BackupProbe.InvalidOrUnsupported("Invalid Keystore wrapped key length: $wrappedLen")
                    }

                    val wrappedDek = ByteArray(wrappedLen)
                    dataIn.readFully(wrappedDek)
                    rawHeaderBuf.write(wrappedDek)

                    val fullHeaderBytes = rawHeaderBuf.toByteArray()
                    val headerHash = sha256(fullHeaderBytes)

                    BackupProbe.EncryptedKeystore(
                        BackupHeader.Keystore(
                            formatVersion = version,
                            chunkSize = chunkSize,
                            baseNonce = baseNonce,
                            keyFingerprint = keyFingerprint,
                            wrappedDek = wrappedDek,
                            headerHash = headerHash,
                            payloadOffset = fullHeaderBytes.size.toLong(),
                        )
                    )
                }

                else -> BackupProbe.InvalidOrUnsupported("Unsupported encryption mode: $mode")
            }
        } catch (e: EOFException) {
            BackupProbe.InvalidOrUnsupported("Truncated encrypted backup header")
        } catch (e: Exception) {
            BackupProbe.InvalidOrUnsupported(e.message ?: "Malformed encrypted backup header")
        }
    }

    fun openPassphraseEncryptingStream(
        rawOut: OutputStream,
        passphrase: CharArray,
        chunkSize: Int = DEFAULT_CHUNK_SIZE,
        iterations: Int = DEFAULT_PBKDF2_ITERATIONS,
    ): OutputStream {
        require(passphrase.isNotEmpty()) { "Passphrase must not be empty" }
        require(chunkSize in MIN_CHUNK_SIZE..MAX_CHUNK_SIZE) { "Chunk size out of range" }
        require(iterations in MIN_PBKDF2_ITERATIONS..MAX_PBKDF2_ITERATIONS) { "Iterations out of range" }

        val dek = randomBytes(DEK_LENGTH)
        val baseNonce = randomBytes(NONCE_LENGTH)
        val salt = randomBytes(SALT_LENGTH)
        val wrapNonce = randomBytes(NONCE_LENGTH)
        var kek: ByteArray? = null

        return try {
            val prefixBuf = ByteArrayOutputStream()
            prefixBuf.write(MAGIC)
            prefixBuf.write(FORMAT_VERSION)
            prefixBuf.write(MODE_PASSPHRASE)
            writeIntBE(prefixBuf, chunkSize)
            prefixBuf.write(baseNonce)
            writeIntBE(prefixBuf, iterations)
            prefixBuf.write(salt)
            prefixBuf.write(wrapNonce)
            val wrapAad = prefixBuf.toByteArray()

            kek = deriveKek(passphrase, salt, iterations)
            val wrappedDek = aesGcmEncrypt(kek, wrapNonce, dek, wrapAad)

            val fullHeader = ByteArray(wrapAad.size + wrappedDek.size)
            System.arraycopy(wrapAad, 0, fullHeader, 0, wrapAad.size)
            System.arraycopy(wrappedDek, 0, fullHeader, wrapAad.size, wrappedDek.size)
            val headerHash = sha256(fullHeader)

            rawOut.write(fullHeader)
            ChunkedAesGcmOutputStream(rawOut, dek, baseNonce, headerHash, chunkSize)
        } catch (e: Exception) {
            dek.fill(0)
            throw BackupCryptoException("Failed to initialize passphrase encryption stream", e)
        } finally {
            kek?.fill(0)
        }
    }

    fun openKeystoreEncryptingStream(
        rawOut: OutputStream,
        publicKey: PublicKey,
        chunkSize: Int = DEFAULT_CHUNK_SIZE,
    ): OutputStream {
        require(chunkSize in MIN_CHUNK_SIZE..MAX_CHUNK_SIZE) { "Chunk size out of range" }

        val dek = randomBytes(DEK_LENGTH)
        val baseNonce = randomBytes(NONCE_LENGTH)
        return try {
            val fingerprint = publicKeyFingerprint(publicKey)
            val wrappedDek = wrapDekWithPublicKey(dek, publicKey)
            require(wrappedDek.size in 1..MAX_RSA_WRAPPED_DEK_LENGTH) {
                "Unexpected wrapped DEK size: ${wrappedDek.size}"
            }

            val headerBuf = ByteArrayOutputStream()
            headerBuf.write(MAGIC)
            headerBuf.write(FORMAT_VERSION)
            headerBuf.write(MODE_KEYSTORE)
            writeIntBE(headerBuf, chunkSize)
            headerBuf.write(baseNonce)
            headerBuf.write(fingerprint)
            writeShortBE(headerBuf, wrappedDek.size)
            headerBuf.write(wrappedDek)

            val fullHeader = headerBuf.toByteArray()
            val headerHash = sha256(fullHeader)

            rawOut.write(fullHeader)
            ChunkedAesGcmOutputStream(rawOut, dek, baseNonce, headerHash, chunkSize)
        } catch (e: Exception) {
            dek.fill(0)
            throw BackupCryptoException("Failed to initialize Keystore encryption stream", e)
        }
    }

    fun unwrapDekWithPassphrase(header: BackupHeader.Passphrase, passphrase: CharArray): ByteArray {
        val kek = deriveKek(passphrase, header.salt, header.iterations)
        return try {
            val dek = aesGcmDecrypt(kek, header.wrapNonce, header.wrappedDek, header.wrapAad)
            if (dek.size != DEK_LENGTH) {
                dek.fill(0)
                throw BackupCryptoException("Unexpected unwrapped DEK length: ${dek.size}")
            }
            dek
        } catch (e: AEADBadTagException) {
            throw WrongPassphraseException("Incorrect backup passphrase", e)
        } catch (e: GeneralSecurityException) {
            throw BackupCryptoException("Failed to unwrap backup key", e)
        } finally {
            kek.fill(0)
        }
    }

    fun wrapDekWithPublicKey(dek: ByteArray, publicKey: PublicKey): ByteArray {
        return try {
            val cipher = Cipher.getInstance(RSA_OAEP_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, publicKey, rsaOaepSpec())
            cipher.doFinal(dek)
        } catch (e: GeneralSecurityException) {
            throw BackupCryptoException("Failed to wrap backup key with public key", e)
        }
    }

    fun unwrapDekWithPrivateKey(header: BackupHeader.Keystore, privateKey: PrivateKey): ByteArray {
        return try {
            val cipher = Cipher.getInstance(RSA_OAEP_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, privateKey, rsaOaepSpec())
            val dek = cipher.doFinal(header.wrappedDek)
            if (dek.size != DEK_LENGTH) {
                dek.fill(0)
                throw BackupCryptoException("Unexpected unwrapped DEK length: ${dek.size}")
            }
            dek
        } catch (e: GeneralSecurityException) {
            throw BackupCryptoException("Failed to unwrap backup key with device key", e)
        }
    }

    fun openDecryptingStream(file: File, header: BackupHeader, dek: ByteArray): InputStream {
        val fis = FileInputStream(file)
        return try {
            openDecryptingStream(fis, header, dek)
        } catch (e: Exception) {
            runCatching { fis.close() }
            throw e
        }
    }

    fun openDecryptingStream(rawIn: InputStream, header: BackupHeader, dek: ByteArray): InputStream {
        require(dek.size == DEK_LENGTH) { "DEK must be $DEK_LENGTH bytes" }
        skipFully(rawIn, header.payloadOffset)
        return ChunkedAesGcmInputStream(
            rawIn = rawIn,
            dek = dek.copyOf(),
            baseNonce = header.baseNonce.copyOf(),
            headerHash = header.headerHash.copyOf(),
            chunkSize = header.chunkSize,
        )
    }

    internal fun deriveKek(passphrase: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, DEK_LENGTH * 8)
        return try {
            SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun aesGcmEncrypt(
        key: ByteArray,
        nonce: ByteArray,
        plaintext: ByteArray,
        aad: ByteArray,
        offset: Int = 0,
        length: Int = plaintext.size,
    ): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, nonce))
        cipher.updateAAD(aad)
        return cipher.doFinal(plaintext, offset, length)
    }

    private fun aesGcmDecrypt(
        key: ByteArray,
        nonce: ByteArray,
        ciphertextAndTag: ByteArray,
        aad: ByteArray,
    ): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, nonce))
        cipher.updateAAD(aad)
        return cipher.doFinal(ciphertextAndTag)
    }

    private fun chunkNonce(baseNonce: ByteArray, chunkIndex: Long): ByteArray {
        val out = baseNonce.copyOf()
        for (i in 0 until 8) {
            val shift = (7 - i) * 8
            val idxByte = ((chunkIndex ushr shift) and 0xFFL).toByte()
            out[4 + i] = (out[4 + i].toInt() xor idxByte.toInt()).toByte()
        }
        return out
    }

    private fun chunkAad(headerHash: ByteArray, chunkIndex: Long, isFinal: Boolean): ByteArray {
        val buf = ByteBuffer.allocate(headerHash.size + 8 + 1)
        buf.put(headerHash)
        buf.putLong(chunkIndex)
        buf.put(if (isFinal) 1.toByte() else 0.toByte())
        return buf.array()
    }

    private fun sha256(data: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(data)

    private fun randomBytes(size: Int): ByteArray = ByteArray(size).also { secureRandom.nextBytes(it) }

    private fun writeIntBE(out: OutputStream, value: Int) {
        out.write((value ushr 24) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun writeShortBE(out: OutputStream, value: Int) {
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun startsWith(haystack: ByteArray, prefix: ByteArray): Boolean {
        if (haystack.size < prefix.size) return false
        for (i in prefix.indices) {
            if (haystack[i] != prefix[i]) return false
        }
        return true
    }

    private fun readUpTo(input: InputStream, dest: ByteArray): Int {
        var total = 0
        while (total < dest.size) {
            val read = input.read(dest, total, dest.size - total)
            if (read == -1) break
            total += read
        }
        return total
    }

    private fun skipFully(input: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val discard = ByteArray(1024)
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val read = input.read(discard, 0, minOf(remaining, discard.size.toLong()).toInt())
                if (read == -1) {
                    throw EOFException("Unexpected EOF while skipping encrypted backup header")
                }
                remaining -= read
            }
        }
    }

    private class ChunkedAesGcmOutputStream(
        rawOut: OutputStream,
        private val dek: ByteArray,
        private val baseNonce: ByteArray,
        private val headerHash: ByteArray,
        private val chunkSize: Int,
    ) : OutputStream() {

        private val dataOut = DataOutputStream(rawOut)
        private val plainBuf = ByteArray(chunkSize)
        private var buffered = 0
        private var chunkIndex = 0L
        private var closed = false

        override fun write(b: Int) {
            ensureOpen()
            if (buffered == chunkSize) {
                emitChunk(isFinal = false)
            }
            plainBuf[buffered++] = b.toByte()
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            ensureOpen()
            if (off < 0 || len < 0 || off + len > b.size) {
                throw IndexOutOfBoundsException()
            }
            if (len == 0) return

            var pos = off
            var remaining = len
            while (remaining > 0) {
                if (buffered == chunkSize) {
                    emitChunk(isFinal = false)
                }
                val toCopy = minOf(remaining, chunkSize - buffered)
                System.arraycopy(b, pos, plainBuf, buffered, toCopy)
                buffered += toCopy
                pos += toCopy
                remaining -= toCopy
            }
        }

        override fun flush() {
            if (!closed) {
                dataOut.flush()
            }
        }

        override fun close() {
            if (closed) return
            closed = true
            try {
                emitChunk(isFinal = true)
                dataOut.flush()
            } finally {
                dek.fill(0)
                plainBuf.fill(0)
                runCatching { dataOut.close() }
            }
        }

        private fun ensureOpen() {
            if (closed) throw IOException("Encrypted output stream already closed")
        }

        private fun emitChunk(isFinal: Boolean) {
            val nonce = chunkNonce(baseNonce, chunkIndex)
            val aad = chunkAad(headerHash, chunkIndex, isFinal)
            val ciphertext = try {
                aesGcmEncrypt(dek, nonce, plainBuf, aad, offset = 0, length = buffered)
            } catch (e: GeneralSecurityException) {
                throw BackupCryptoException("Failed to encrypt backup chunk $chunkIndex", e)
            }
            dataOut.writeByte(if (isFinal) 1 else 0)
            dataOut.writeInt(ciphertext.size)
            dataOut.write(ciphertext)
            buffered = 0
            chunkIndex++
        }
    }

    private class ChunkedAesGcmInputStream(
        private val rawIn: InputStream,
        private val dek: ByteArray,
        private val baseNonce: ByteArray,
        private val headerHash: ByteArray,
        private val chunkSize: Int,
    ) : InputStream() {

        private val dataIn = DataInputStream(rawIn)
        private var plainBuf = ByteArray(0)
        private var pos = 0
        private var chunkIndex = 0L
        private var seenFinal = false
        private var closed = false

        override fun read(): Int {
            val single = ByteArray(1)
            val count = read(single, 0, 1)
            return if (count == -1) -1 else single[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (closed) throw IOException("Encrypted input stream already closed")
            if (off < 0 || len < 0 || off + len > b.size) {
                throw IndexOutOfBoundsException()
            }
            if (len == 0) return 0

            while (pos >= plainBuf.size) {
                if (seenFinal) return -1
                if (!readNextChunk()) return -1
            }

            val available = plainBuf.size - pos
            val toCopy = minOf(len, available)
            System.arraycopy(plainBuf, pos, b, off, toCopy)
            pos += toCopy
            return toCopy
        }

        override fun close() {
            if (closed) return
            closed = true
            dek.fill(0)
            plainBuf.fill(0)
            runCatching { dataIn.close() }
        }

        private fun readNextChunk(): Boolean {
            val flagByte = rawIn.read()
            if (flagByte == -1) {
                throw BackupCryptoException("Truncated encrypted backup stream (missing final chunk)")
            }
            val isFinal = when (flagByte) {
                0 -> false
                1 -> true
                else -> throw BackupCryptoException("Invalid encrypted chunk flag: $flagByte")
            }

            val cipherLen = try {
                dataIn.readInt()
            } catch (e: EOFException) {
                throw BackupCryptoException("Truncated encrypted backup chunk header", e)
            }

            if (cipherLen < GCM_TAG_BYTES || cipherLen > chunkSize + GCM_TAG_BYTES) {
                throw BackupCryptoException("Invalid encrypted chunk length: $cipherLen")
            }

            val ciphertext = ByteArray(cipherLen)
            try {
                dataIn.readFully(ciphertext)
            } catch (e: EOFException) {
                throw BackupCryptoException("Truncated encrypted backup chunk payload", e)
            }

            val nonce = chunkNonce(baseNonce, chunkIndex)
            val aad = chunkAad(headerHash, chunkIndex, isFinal)
            val decrypted = try {
                aesGcmDecrypt(dek, nonce, ciphertext, aad)
            } catch (e: AEADBadTagException) {
                throw BackupCryptoException("Encrypted backup integrity check failed at chunk $chunkIndex", e)
            } catch (e: GeneralSecurityException) {
                throw BackupCryptoException("Failed to decrypt backup chunk $chunkIndex", e)
            }

            plainBuf.fill(0)
            plainBuf = decrypted
            pos = 0
            chunkIndex++
            seenFinal = isFinal

            if (isFinal) {
                val trailing = rawIn.read()
                if (trailing != -1) {
                    plainBuf.fill(0)
                    plainBuf = ByteArray(0)
                    throw BackupCryptoException("Unexpected trailing data after final encrypted chunk")
                }
            }

            return plainBuf.isNotEmpty() || !isFinal
        }
    }
}
