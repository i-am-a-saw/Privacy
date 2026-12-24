package com.iamasaw.privacy.core.crypto.cipher

import com.iamasaw.privacy.core.model.UndecryptableReason

/**
 * Signals that an incoming payload failed a content check identified by [reason].
 */
class MessageRejectedException(
    val reason: UndecryptableReason,
) : Exception("Incoming message rejected: ${reason.name}")
