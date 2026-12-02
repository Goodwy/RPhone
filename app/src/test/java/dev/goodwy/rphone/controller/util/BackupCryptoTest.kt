package dev.goodwy.rphone.controller.util

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.util.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupCryptoTest {

    private companion object {
        const val TEST_ITERATIONS = 2_000
    }

    private fun generateRsaKeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048)
        return kpg.generateKeyPair()
    }

    private fun encryptWithPassphrase(
        plaintext: ByteArray,
        passphrase: String,
        chunkSize: Int = BackupCrypto.DEFAULT_CHUNK_SIZE,
        iterations: Int = TEST_ITERATIONS,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        BackupCrypto.openPassphraseEncryptingStream(
            rawOut = out,
            passphrase = passphrase.toCharArray(),
            chunkSize = chunkSize,
            iterations = iterations,
        ).use { enc ->
            enc.write(plaintext)
        }
        return out.toByteArray()
    }

    private fun decryptWithPassphrase(ciphertext: ByteArray, passphrase: String): ByteArray {
        val probe = BackupCrypto.probe(ByteArrayInputStream(ciphertext))
        assertTrue("Expected EncryptedPassphrase probe, got $probe", probe is BackupCrypto.BackupProbe.EncryptedPassphrase)
        val header = (probe as BackupCrypto.BackupProbe.EncryptedPassphrase).header
        val dek = BackupCrypto.unwrapDekWithPassphrase(header, passphrase.toCharArray())
        return try {
            BackupCrypto.openDecryptingStream(ByteArrayInputStream(ciphertext), header, dek).use { it.readBytes() }
        } finally {
            dek.fill(0)
        }
    }

    @Test
    fun passphraseRoundTripEmptySmallBoundaryAndMultiChunk() {
        val random = Random(42L)
        val chunkSize = BackupCrypto.MIN_CHUNK_SIZE // 4096 bytes for fast boundary tests
        val sizes = listOf(0, 1, 17, chunkSize - 1, chunkSize, chunkSize + 1, chunkSize * 4 + 123)

        for (size in sizes) {
            val payload = ByteArray(size).also { random.nextBytes(it) }
            val encrypted = encryptWithPassphrase(payload, "correct-horse-battery-staple", chunkSize = chunkSize)
            val decrypted = decryptWithPassphrase(encrypted, "correct-horse-battery-staple")
            assertArrayEquals("Mismatch for payload size $size", payload, decrypted)
        }
    }

    @Test
    fun passphraseRoundTripFullZipStream() {
        val zipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zip ->
                zip.putNextEntry(ZipEntry("backup_version.json"))
                zip.write("""{"version":1,"createdAt":1700000000000}""".toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                zip.putNextEntry(ZipEntry("prefs.json"))
                zip.write("{\"theme\":\"dark\"}".repeat(5_000).toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                zip.putNextEntry(ZipEntry("notes/note1.txt"))
                zip.write("Confidential call note".toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            baos.toByteArray()
        }

        val encrypted = encryptWithPassphrase(zipBytes, "s3cr3t!Pass", chunkSize = BackupCrypto.DEFAULT_CHUNK_SIZE)
        val decrypted = decryptWithPassphrase(encrypted, "s3cr3t!Pass")
        assertArrayEquals(zipBytes, decrypted)

        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(decrypted)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes()
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        assertTrue(entries.containsKey("backup_version.json"))
        assertTrue(entries.containsKey("prefs.json"))
        assertEquals("Confidential call note", entries["notes/note1.txt"]?.toString(Charsets.UTF_8))
    }

    @Test
    fun wrongPassphraseThrowsWrongPassphraseException() {
        val encrypted = encryptWithPassphrase("hello rphone".toByteArray(), "right-passphrase")
        val probe = BackupCrypto.probe(ByteArrayInputStream(encrypted)) as BackupCrypto.BackupProbe.EncryptedPassphrase

        try {
            BackupCrypto.unwrapDekWithPassphrase(probe.header, "wrong-passphrase".toCharArray())
            fail("Expected WrongPassphraseException")
        } catch (_: WrongPassphraseException) {
            // expected
        }
    }

    @Test
    fun headerTamperingIsRejected() {
        val encrypted = encryptWithPassphrase("sensitive data".toByteArray(), "my-passphrase")

        // Flip a byte inside the salt region (offset 30..61) -> fails DEK unwrap AAD/key check
        val mutatedSalt = encrypted.copyOf()
        mutatedSalt[35] = (mutatedSalt[35].toInt() xor 0x01).toByte()
        val probeSalt = BackupCrypto.probe(ByteArrayInputStream(mutatedSalt)) as BackupCrypto.BackupProbe.EncryptedPassphrase
        try {
            BackupCrypto.unwrapDekWithPassphrase(probeSalt.header, "my-passphrase".toCharArray())
            fail("Expected unwrap failure when header salt is tampered")
        } catch (_: IOException) {
            // expected
        }

        // Flip a byte inside baseNonce (offset 14..25) -> fails wrapAad verification
        val mutatedNonce = encrypted.copyOf()
        mutatedNonce[15] = (mutatedNonce[15].toInt() xor 0xFF).toByte()
        val probeNonce = BackupCrypto.probe(ByteArrayInputStream(mutatedNonce)) as BackupCrypto.BackupProbe.EncryptedPassphrase
        try {
            BackupCrypto.unwrapDekWithPassphrase(probeNonce.header, "my-passphrase".toCharArray())
            fail("Expected unwrap failure when header baseNonce is tampered")
        } catch (_: IOException) {
            // expected
        }
    }

    @Test
    fun payloadBitFlipTruncationAndTrailingBytesAreRejected() {
        val chunkSize = BackupCrypto.MIN_CHUNK_SIZE
        val payload = ByteArray(chunkSize * 2 + 500) { (it % 251).toByte() }
        val encrypted = encryptWithPassphrase(payload, "integrity-pass", chunkSize = chunkSize)
        val probe = BackupCrypto.probe(ByteArrayInputStream(encrypted)) as BackupCrypto.BackupProbe.EncryptedPassphrase
        val dek = BackupCrypto.unwrapDekWithPassphrase(probe.header, "integrity-pass".toCharArray())

        // 1. Bit flip in ciphertext payload
        val bitFlipped = encrypted.copyOf()
        bitFlipped[encrypted.size - 10] = (bitFlipped[encrypted.size - 10].toInt() xor 0x04).toByte()
        try {
            BackupCrypto.openDecryptingStream(ByteArrayInputStream(bitFlipped), probe.header, dek).use { it.readBytes() }
            fail("Expected integrity failure on bit-flipped payload")
        } catch (_: BackupCryptoException) {
            // expected
        }

        // 2. Truncated after first chunk (missing final chunk)
        val truncated = encrypted.copyOf(probe.header.payloadOffset.toInt() + 1 + 4 + chunkSize + BackupCrypto.GCM_TAG_BYTES)
        try {
            BackupCrypto.openDecryptingStream(ByteArrayInputStream(truncated), probe.header, dek).use { it.readBytes() }
            fail("Expected failure on truncated stream")
        } catch (_: BackupCryptoException) {
            // expected
        }

        // 3. Trailing garbage bytes appended after final chunk
        val withTrailing = encrypted + byteArrayOf(0x00, 0x01, 0x02)
        try {
            BackupCrypto.openDecryptingStream(ByteArrayInputStream(withTrailing), probe.header, dek).use { it.readBytes() }
            fail("Expected failure on trailing bytes")
        } catch (_: BackupCryptoException) {
            // expected
        }

        // 4. Swapped chunk 0 and chunk 1
        val payloadStart = probe.header.payloadOffset.toInt()
        val frameSize = 1 + 4 + chunkSize + BackupCrypto.GCM_TAG_BYTES
        val swapped = encrypted.copyOf()
        val chunk0 = encrypted.copyOfRange(payloadStart, payloadStart + frameSize)
        val chunk1 = encrypted.copyOfRange(payloadStart + frameSize, payloadStart + frameSize * 2)
        System.arraycopy(chunk1, 0, swapped, payloadStart, frameSize)
        System.arraycopy(chunk0, 0, swapped, payloadStart + frameSize, frameSize)
        try {
            BackupCrypto.openDecryptingStream(ByteArrayInputStream(swapped), probe.header, dek).use { it.readBytes() }
            fail("Expected failure on reordered chunks")
        } catch (_: BackupCryptoException) {
            // expected
        }

        dek.fill(0)
    }

    @Test
    fun keystoreRsaEnvelopeRoundTripAndFingerprintCheck() {
        val keyPairA = generateRsaKeyPair()
        val keyPairB = generateRsaKeyPair()
        val payload = "Keystore protected backup payload".repeat(300).toByteArray(Charsets.UTF_8)

        val out = ByteArrayOutputStream()
        BackupCrypto.openKeystoreEncryptingStream(out, keyPairA.public, chunkSize = BackupCrypto.MIN_CHUNK_SIZE).use {
            it.write(payload)
        }
        val encrypted = out.toByteArray()

        val probe = BackupCrypto.probe(ByteArrayInputStream(encrypted))
        assertTrue("Expected EncryptedKeystore probe, got $probe", probe is BackupCrypto.BackupProbe.EncryptedKeystore)
        val header = (probe as BackupCrypto.BackupProbe.EncryptedKeystore).header

        assertTrue(MessageDigest.isEqual(BackupCrypto.publicKeyFingerprint(keyPairA.public), header.keyFingerprint))
        assertFalse(MessageDigest.isEqual(BackupCrypto.publicKeyFingerprint(keyPairB.public), header.keyFingerprint))

        val dek = BackupCrypto.unwrapDekWithPrivateKey(header, keyPairA.private)
        val decrypted = BackupCrypto.openDecryptingStream(ByteArrayInputStream(encrypted), header, dek).use { it.readBytes() }
        dek.fill(0)
        assertArrayEquals(payload, decrypted)

        // Wrong private key fails cleanly
        try {
            BackupCrypto.unwrapDekWithPrivateKey(header, keyPairB.private)
            fail("Expected failure when decrypting with a different RSA private key")
        } catch (_: BackupCryptoException) {
            // expected
        }
    }

    @Test
    fun probeDetectsPlainZipEncryptedAndInvalidFiles() {
        // Plain ZIP
        val plainZip = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("test.txt"))
                zos.write("ok".toByteArray())
                zos.closeEntry()
            }
            baos.toByteArray()
        }
        assertEquals(BackupCrypto.BackupProbe.Unencrypted, BackupCrypto.probe(ByteArrayInputStream(plainZip)))

        // Empty ZIP magic
        assertEquals(
            BackupCrypto.BackupProbe.Unencrypted,
            BackupCrypto.probe(ByteArrayInputStream(byteArrayOf(0x50, 0x4B, 0x05, 0x06, 0x00, 0x00)))
        )

        // Unsupported future version
        val futureHeader = "RPHENC01".toByteArray(Charsets.US_ASCII) + byteArrayOf(99, 1, 0, 1, 0, 0)
        assertTrue(BackupCrypto.probe(ByteArrayInputStream(futureHeader)) is BackupCrypto.BackupProbe.InvalidOrUnsupported)

        // Garbage bytes and empty stream
        assertTrue(BackupCrypto.probe(ByteArrayInputStream("not a backup".toByteArray())) is BackupCrypto.BackupProbe.InvalidOrUnsupported)
        assertTrue(BackupCrypto.probe(ByteArrayInputStream(ByteArray(0))) is BackupCrypto.BackupProbe.InvalidOrUnsupported)
    }

    @Test
    fun encryptionModePreferenceParsing() {
        assertEquals(BackupEncryptionMode.NONE, BackupEncryptionMode.fromPrefValue(null))
        assertEquals(BackupEncryptionMode.NONE, BackupEncryptionMode.fromPrefValue("unknown"))
        assertEquals(BackupEncryptionMode.NONE, BackupEncryptionMode.fromPrefValue("none"))
        assertEquals(BackupEncryptionMode.PASSPHRASE, BackupEncryptionMode.fromPrefValue("passphrase"))
        assertEquals(BackupEncryptionMode.PASSPHRASE, BackupEncryptionMode.fromPrefValue("PASSPHRASE"))
        assertEquals(BackupEncryptionMode.KEYSTORE, BackupEncryptionMode.fromPrefValue("keystore"))
    }
}
