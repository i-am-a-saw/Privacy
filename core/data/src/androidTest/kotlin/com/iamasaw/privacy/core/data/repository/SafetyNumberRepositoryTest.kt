package com.iamasaw.privacy.core.data.repository

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iamasaw.privacy.core.common.result.AppResult
import com.iamasaw.privacy.core.common.time.Clock
import com.iamasaw.privacy.core.crypto.keys.identity.IDENTITY_KEY_ALGORITHM
import com.iamasaw.privacy.core.crypto.keys.identity.IdentityPublicKeys
import com.iamasaw.privacy.core.data.mapper.toEpochMicros
import com.iamasaw.privacy.core.database.MessengerDatabase
import com.iamasaw.privacy.core.database.entity.ConversationEntity
import com.iamasaw.privacy.core.database.entity.PeerKeyStatus
import com.iamasaw.privacy.core.model.ConversationId
import com.iamasaw.privacy.core.model.User
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.dto.IdentityKeyDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/** Exercises safety-number verification against Room with controlled public identities. */
@RunWith(AndroidJUnit4::class)
class SafetyNumberRepositoryTest {
    private val owner = UserId("00000000-0000-0000-0000-000000000001")
    private val peer = UserId("00000000-0000-0000-0000-000000000002")
    private val chat = ConversationId("conversation-1")
    private val profile = User(owner, "alice", "Alice", avatarPath = null)
    private val localKeys = IdentityPublicKeys(ByteArray(32) { 1 }, ByteArray(32) { 2 })
    private val firstPeerIdentity =
        IdentityKeyDto(peer.value, ByteArray(32) { 3 }, ByteArray(32) { 4 }, IDENTITY_KEY_ALGORITHM)
    private var publishedPeer = firstPeerIdentity
    private var now = Instant.parse("2026-12-25T10:00:00Z")
    private val clock =
        object : Clock {
            /** Returns the current fixture time. */
            override fun now(): Instant = now
        }

    private lateinit var database: MessengerDatabase
    private lateinit var repository: SafetyNumberRepository

    /** Creates a fresh Room database and prepares a signed-in chat with a published peer identity. */
    @Before
    fun openDatabase() =
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            database =
                Room
                    .inMemoryDatabaseBuilder<MessengerDatabase>(context)
                    .setDriver(BundledSQLiteDriver())
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .build()

            database.conversationDao().upsert(
                ConversationEntity(chat.value, peer.value, "bob", "Bob", now.toEpochMicros()),
            )
            val currentUser = readyChatUser(owner)
            val peerPins =
                PeerKeyPins(database, currentUser, clock) { peerId ->
                    check(peerId == peer.value)
                    publishedPeer
                }
            repository =
                SafetyNumberRepository(
                    database = database,
                    currentUser = currentUser,
                    loadLocalKeys = { userId -> localKeys.takeIf { userId == owner.value } },
                    keys = keyRepository(peerPins),
                    profiles = profileRepository(),
                    clock = clock,
                )
        }

    /** Closes the isolated fixture database. */
    @After
    fun closeDatabase() {
        database.close()
    }

    /** Persists the verified state and records scan time when the peer's full fingerprint matches. */
    @Test
    fun matchingPeerCodePersistsVerification() =
        runBlocking {
            val before = ready()
            assertFalse(before.verified)
            now = now.plusSeconds(60)

            assertEquals(AppResult.Success(true), repository.verify(chat, "bob", before.number.fingerprint))

            val pin = checkNotNull(database.peerKeyDao().find(owner.value, peer.value))
            assertEquals(PeerKeyStatus.VERIFIED, pin.status)
            assertEquals(now.toEpochMicros(), pin.verifiedAtMicros)
            assertTrue(ready().verified)
        }

    /** Keeps the pin unverified when a code has a different fingerprint. */
    @Test
    fun differentFingerprintDoesNotVerifyPeer() =
        runBlocking {
            val fingerprint = ready().number.fingerprint
            val otherFirstDigit = if (fingerprint.first() == '0') "1" else "0"
            val different = otherFirstDigit + fingerprint.drop(1)

            assertEquals(AppResult.Success(false), repository.verify(chat, "bob", different))
            assertNotVerified(PeerKeyStatus.UNVERIFIED)
        }

    /** Rejects the owner's own QR code even though both phones display the same fingerprint. */
    @Test
    fun ownCodeDoesNotVerifyPeer() =
        runBlocking {
            val number = ready()

            assertEquals(
                AppResult.Success(false),
                repository.verify(chat, number.ownerUsername, number.number.fingerprint),
            )
            assertNotVerified(PeerKeyStatus.UNVERIFIED)
        }

    /** Blocks verification if the peer's key changes after the comparison screen has loaded. */
    @Test
    fun changedPeerKeyCannotBeVerifiedByThePreviousCode() =
        runBlocking {
            val number = ready()
            publishedPeer = firstPeerIdentity.copy(signingKey = ByteArray(32) { 5 })

            assertEquals(AppResult.Success(false), repository.verify(chat, "bob", number.number.fingerprint))
            assertNotVerified(PeerKeyStatus.CHANGED)
            assertEquals(AppResult.Success(SafetyNumberLookup.Changed), repository.load(chat))
        }

    /** Loads the usable comparison shown for the fixture chat. */
    private suspend fun ready(): SafetyNumberLookup.Ready {
        val result = repository.load(chat)
        check(result is AppResult.Success)
        return result.value as SafetyNumberLookup.Ready
    }

    /** Checks that the pin has [expectedStatus] and has never been verified. */
    private suspend fun assertNotVerified(expectedStatus: PeerKeyStatus) {
        val pin = checkNotNull(database.peerKeyDao().find(owner.value, peer.value))
        assertEquals(expectedStatus, pin.status)
        assertNull(pin.verifiedAtMicros)
    }

    /** Connects repository lookups to the real pinning logic and the fixture's public key response. */
    private fun keyRepository(peerPins: PeerKeyPins): KeyRepository =
        object : KeyRepository {
            override fun observePeerKeyChanged(
                ownerId: UserId,
                peerId: UserId,
            ) = flowOf(false)

            override suspend fun acknowledgePeerKeyChange(
                ownerId: UserId,
                peerId: UserId,
            ): AppResult<Boolean> = AppResult.Success(false)

            /** Rejects unexpected identity publication from the verification screen. */
            override suspend fun ensurePublished(userId: UserId): AppResult<Unit> =
                error("Safety-number verification must not publish a key")

            /** Applies the normal pin comparison for the supplied identities. */
            override suspend fun refreshPeerKey(
                ownerId: UserId,
                peerId: UserId,
            ): AppResult<PeerKeyResult> = AppResult.Success(peerPins.refresh(ownerId, peerId))
        }

    /** Provides the signed-in account's existing profile for the QR username. */
    private fun profileRepository(): ProfileRepository =
        object : ProfileRepository {
            /** Rejects unexpected profile creation in the verification flow. */
            override suspend fun createProfile(
                username: String,
                displayName: String?,
            ): AppResult<User> = error("Safety-number verification must not create a profile")

            /** Rejects unrelated contact searches in this fixture. */
            override suspend fun findByUsername(username: String): AppResult<User?> =
                error("Safety-number verification must not search for a profile")

            /** Returns the profile of the synthetic signed-in account. */
            override suspend fun fetchOwnProfile(): AppResult<User?> = AppResult.Success(profile)
        }
}
