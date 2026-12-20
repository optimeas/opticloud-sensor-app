package com.optimeas.opticloudsensor.core.api

/**
 * The input for creating an account, "Try optiCLOUD" (see `docs/spec/onboarding.md`, Creating an account): without
 * white space at the ends, and the e-mail address in lower case.
 */
class NewAccount private constructor(val email: String, val firstName: String, val lastName: String) {
    /** What the app keeps until the first sign-in. */
    val pending: PendingAccount get() = PendingAccount(email, firstName)

    companion object {
        /** Returns null while something is missing or the e-mail address cannot be one. */
        fun of(email: String, firstName: String, lastName: String): NewAccount? {
            val address = email.trim().lowercase()
            val at = address.indexOf('@')
            if (at < 1 || at == address.lastIndex || address.any(Char::isWhitespace)) return null
            if (firstName.isBlank() || lastName.isBlank()) return null
            return NewAccount(address, firstName.trim(), lastName.trim())
        }
    }
}

/** An account the app created and that has not signed in yet (see `docs/spec/onboarding.md`, Waiting for activation). */
data class PendingAccount(val email: String, val firstName: String) {
    /** Whether the user who signs in with [username] is the one of this account. */
    fun isFor(username: String) = email == username.trim().lowercase()

    /** The name of the first device: the name of the phone, followed by the first name. */
    fun deviceName(phoneName: String) = "$phoneName $firstName".trim()
}

/**
 * The terms of use for free accounts, as the server keeps them. The user accepts this [version] in this [lang];
 * [html] is the text (see `docs/spec/onboarding.md`, Terms of use).
 */
data class FreeAccountTerms(val version: Long, val lang: String, val html: String)

/** What deleting the account removes (see `docs/spec/onboarding.md`, Deleting the account). */
enum class AccountDeletion {
    /** The tenant with everything in it: the user administers a tenant created by "Try optiCLOUD". */
    TENANT,

    /** Only the user's own account in such a tenant. */
    USER,

    /** The app cannot delete the account; an administrator set it up. */
    NOT_OFFERED,
}
