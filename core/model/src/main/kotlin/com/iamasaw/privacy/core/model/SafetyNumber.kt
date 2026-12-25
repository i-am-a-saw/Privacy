package com.iamasaw.privacy.core.model

/**
 * Holds the comparison [digits] and the full hexadecimal [fingerprint] for QR verification.
 */
data class SafetyNumber(
    val digits: String,
    val fingerprint: String,
)
