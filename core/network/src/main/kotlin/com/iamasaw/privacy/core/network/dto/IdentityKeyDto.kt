package com.iamasaw.privacy.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Carries one account's raw public identity keys and their algorithm ID between the app and Supabase. */
@Serializable
data class IdentityKeyDto(
    @SerialName("user_id")
    val userId: String,
    @SerialName("agreement_key")
    @Serializable(with = ByteaSerializer::class)
    val agreementKey: ByteArray,
    @SerialName("signing_key")
    @Serializable(with = ByteaSerializer::class)
    val signingKey: ByteArray,
    val algorithm: String,
)
