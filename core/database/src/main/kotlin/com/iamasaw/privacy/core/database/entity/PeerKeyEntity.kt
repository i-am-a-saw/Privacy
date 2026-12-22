package com.iamasaw.privacy.core.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity

/** Describes how the device has established trust in a pinned key pair. */
enum class PeerKeyStatus {
    /** The device saved the first pair received from the server. */
    UNVERIFIED,

    /** The user verified the pinned pair through a safety-number check. */
    VERIFIED,

    /** The server presented a different pair and the pin requires user action. */
    CHANGED,
}

/**
 * Stores the public key pair pinned by [ownerId] for [userId].
 * [firstSeenAtMicros] records when the device created the pin
 * [verifiedAtMicros] records when the user verified this exact pair, when available.
 */
@Entity(
    tableName = "peer_keys",
    primaryKeys = ["owner_id", "user_id"],
)
data class PeerKeyEntity(
    @ColumnInfo(name = "owner_id") val ownerId: String,
    @ColumnInfo(name = "user_id") val userId: String,
    val algorithm: String,
    @ColumnInfo(name = "agreement_key") val agreementKey: ByteArray,
    @ColumnInfo(name = "signing_key") val signingKey: ByteArray,
    @ColumnInfo(name = "first_seen_at_micros") val firstSeenAtMicros: Long,
    @ColumnInfo(name = "verified_at_micros") val verifiedAtMicros: Long?,
    val status: PeerKeyStatus,
)
