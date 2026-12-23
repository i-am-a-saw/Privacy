package com.iamasaw.privacy.core.crypto

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iamasaw.privacy.core.crypto.keys.wrapping.AndroidKeystoreKeyWrapper
import com.iamasaw.privacy.core.crypto.keys.wrapping.KeyWrapper
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore
import java.security.KeyStoreException
import java.util.UUID
import javax.crypto.AEADBadTagException

/** Verifies key wrapping against the Android Keystore provider on a device or emulator. */
@RunWith(AndroidJUnit4::class)
class AndroidKeystoreKeyWrapperTest {
    private val alias = "privacy.test.wrapping.${UUID.randomUUID()}"
    private val privateKey = "test-private-key".encodeToByteArray()
    private val context = "alice:receiving".encodeToByteArray()
    private val wrapper: KeyWrapper = AndroidKeystoreKeyWrapper(alias)

    /** Removes the Keystore entry reserved for this test. */
    @After
    fun deleteTestKey() {
        val keyStore = openKeyStore()
        if (keyStore.containsAlias(alias)) {
            keyStore.deleteEntry(alias)
        }
    }

    /** Verifies IV randomization, reuse of the alias, and the absence of exportable AES key bytes. */
    @Test
    fun newWrapperOpensBothBlobsWithTheSameNonExportableKey() {
        val first = wrapper.wrap(privateKey, context)
        val second = wrapper.wrap(privateKey, context)
        val reopened = AndroidKeystoreKeyWrapper(alias)
        val key = requireNotNull(openKeyStore().getKey(alias, null))

        assertFalse(first.contentEquals(second))
        assertArrayEquals(privateKey, reopened.unwrap(first, context))
        assertArrayEquals(privateKey, reopened.unwrap(second, context))
        assertNull(key.encoded)
    }

    /** Verifies that the Android provider rejects a modified authentication tag. */
    @Test
    fun changedTagFailsAuthentication() {
        val wrapped = wrapper.wrap(privateKey, context)
        wrapped[wrapped.lastIndex] = (wrapped.last().toInt() xor 1).toByte()

        assertThrows(AEADBadTagException::class.java) {
            wrapper.unwrap(wrapped, context)
        }
    }

    /** Verifies that opening a blob with a deleted test key fails without replacing the key. */
    @Test
    fun missingKeyFailsWithoutCreatingAReplacement() {
        val wrapped = wrapper.wrap(privateKey, context)
        openKeyStore().deleteEntry(alias)

        assertThrows(KeyStoreException::class.java) {
            wrapper.unwrap(wrapped, context)
        }
        assertFalse(openKeyStore().containsAlias(alias))
    }

    /** Opens Android Keystore for inspecting and cleaning up the test alias. */
    private fun openKeyStore(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
}
