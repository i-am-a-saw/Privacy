package com.iamasaw.privacy.core.data.repository

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iamasaw.privacy.core.common.time.Clock
import com.iamasaw.privacy.core.crypto.keys.identity.IDENTITY_KEY_ALGORITHM
import com.iamasaw.privacy.core.database.MessengerDatabase
import com.iamasaw.privacy.core.database.entity.PeerKeyStatus
import com.iamasaw.privacy.core.model.UserId
import com.iamasaw.privacy.core.network.dto.IdentityKeyDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/** Exercises peer key pinning against Room with controlled server responses. */
@RunWith(AndroidJUnit4::class)
class PeerKeyPinsTest {
    private val owner = UserId("alice")
    private val peer = UserId("bob")
    private val firstPair =
        IdentityKeyDto(
            userId = peer.value,
            agreementKey = ByteArray(32) { 1 },
            signingKey = ByteArray(32) { 2 },
            algorithm = IDENTITY_KEY_ALGORITHM,
        )

    private lateinit var database: MessengerDatabase

    /** Opens an isolated database for the current pinning test. */
    @Before
    fun openDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database =
            Room
                .inMemoryDatabaseBuilder<MessengerDatabase>(context)
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
    }

    /** Closes the isolated database and releases its connections. */
    @After
    fun closeDatabase() {
        database.close()
    }

    /** Verifies that the original pin survives a mismatch and remains blocked afterward. */
    @Test
    fun changedSigningKeyPreservesAndBlocksTheOriginalPin() =
        runBlocking {
            var response = firstPair
            var calls = 0
            val subject =
                pins {
                    calls += 1
                    response
                }

            assertTrue(subject.refresh(owner, peer) is PeerKeyResult.Available)
            val first = checkNotNull(database.peerKeyDao().find(owner.value, peer.value))

            assertEquals(PeerKeyStatus.UNVERIFIED, first.status)
            assertNull(first.verifiedAtMicros)

            response =
                firstPair.copy(
                    agreementKey = firstPair.agreementKey.copyOf(),
                    signingKey = firstPair.signingKey.copyOf(),
                )
            assertTrue(subject.refresh(owner, peer) is PeerKeyResult.Available)

            response = firstPair.copy(signingKey = ByteArray(32) { 3 })
            assertEquals(PeerKeyResult.Changed, subject.refresh(owner, peer))

            val blocked = checkNotNull(database.peerKeyDao().find(owner.value, peer.value))
            assertEquals(PeerKeyStatus.CHANGED, blocked.status)
            assertEquals(first.firstSeenAtMicros, blocked.firstSeenAtMicros)
            assertArrayEquals(firstPair.agreementKey, blocked.agreementKey)
            assertArrayEquals(firstPair.signingKey, blocked.signingKey)

            response = firstPair
            assertEquals(PeerKeyResult.Changed, subject.refresh(owner, peer))
            assertEquals(3, calls)
        }

    /** Verifies that a missing server row leaves room for a later first pin. */
    @Test
    fun missingPeerCanPublishLater() =
        runBlocking {
            var response: IdentityKeyDto? = null
            val subject = pins { response }

            assertEquals(PeerKeyResult.Missing, subject.refresh(owner, peer))
            assertNull(database.peerKeyDao().find(owner.value, peer.value))

            response = firstPair
            assertTrue(subject.refresh(owner, peer) is PeerKeyResult.Available)
            assertEquals(PeerKeyStatus.UNVERIFIED, database.peerKeyDao().find(owner.value, peer.value)?.status)
        }

    @Test
    fun acceptingReplacementClearsVerification() =
        runBlocking {
            var response = firstPair
            val subject = pins { response }
            val dao = database.peerKeyDao()
            val verifiedAt = 123L
            assertTrue(subject.refresh(owner, peer) is PeerKeyResult.Available)
            dao.markVerified(owner.value, peer.value, verifiedAt)

            response =
                firstPair.copy(
                    agreementKey = ByteArray(32) { 3 },
                    signingKey = ByteArray(32) { 4 },
                )
            assertEquals(PeerKeyResult.Changed, subject.refresh(owner, peer))
            val blocked = checkNotNull(dao.find(owner.value, peer.value))
            assertArrayEquals(firstPair.agreementKey, blocked.agreementKey)
            assertArrayEquals(firstPair.signingKey, blocked.signingKey)
            assertEquals(verifiedAt, blocked.verifiedAtMicros)

            assertTrue(subject.acknowledgeChange(owner, peer))
            val accepted = checkNotNull(dao.find(owner.value, peer.value))
            assertEquals(PeerKeyStatus.UNVERIFIED, accepted.status)
            assertNull(accepted.verifiedAtMicros)
            assertEquals(response.algorithm, accepted.algorithm)
            assertArrayEquals(response.agreementKey, accepted.agreementKey)
            assertArrayEquals(response.signingKey, accepted.signingKey)
            assertTrue(subject.refresh(owner, peer) is PeerKeyResult.Available)
        }

    @Test
    fun missingReplacementKeepsTheOriginalPinBlocked() =
        runBlocking {
            var response: IdentityKeyDto? = firstPair
            val subject = pins { response }
            assertTrue(subject.refresh(owner, peer) is PeerKeyResult.Available)
            response = firstPair.copy(signingKey = ByteArray(32) { 3 })
            assertEquals(PeerKeyResult.Changed, subject.refresh(owner, peer))

            response = null
            assertFalse(subject.acknowledgeChange(owner, peer))
            val blocked = checkNotNull(database.peerKeyDao().find(owner.value, peer.value))
            assertEquals(PeerKeyStatus.CHANGED, blocked.status)
            assertArrayEquals(firstPair.agreementKey, blocked.agreementKey)
            assertArrayEquals(firstPair.signingKey, blocked.signingKey)
        }

    /** Creates the pinning service using the signed-in Alice fixture and a fixed clock. */
    private suspend fun pins(fetch: suspend (String) -> IdentityKeyDto?): PeerKeyPins =
        PeerKeyPins(
            database = database,
            currentUser = readyChatUser(),
            clock =
                object : Clock {
                    /** Returns the same timestamp for every test lookup. */
                    override fun now(): Instant = Instant.parse("2026-12-21T12:00:00Z")
                },
            fetch = fetch,
        )
}
