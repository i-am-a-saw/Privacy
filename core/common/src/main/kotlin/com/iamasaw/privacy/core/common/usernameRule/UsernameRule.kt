package com.iamasaw.privacy.core.common.usernameRule

/** Defines the username format shared by profile setup and contact lookup. */
object UsernameRule {
    private val pattern = Regex("^[a-z0-9_]{3,20}$")

    /**
     * Returns whether [username] consists of 3 to 20 lowercase ASCII letters,
     * digits, or underscores.
     */
    fun isValid(username: String): Boolean = pattern.matches(username)
}
