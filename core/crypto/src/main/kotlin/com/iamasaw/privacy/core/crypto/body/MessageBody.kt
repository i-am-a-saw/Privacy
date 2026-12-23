package com.iamasaw.privacy.core.crypto.body

import android.annotation.SuppressLint
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

/** The serializable message body containing its [type], [text], and client creation time [clientTime]. */
@SuppressLint("UnsafeOptInUsageError")
@Serializable
data class MessageBody(
    val type: MessageBodyType,
    val text: String,
    @SerialName("client_time")
    @Serializable(with = InstantSerializer::class)
    val clientTime: Instant,
)
