package com.optimeas.opticloudsensor.core

import com.optimeas.opticloudsensor.core.api.AccessTokenClaims
import com.optimeas.opticloudsensor.core.api.TokenPair
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Favorites of the user (see `docs/spec/favorites.md`). */
object Favorites {
    /** The page of the first entry without a default dashboard. */
    const val HOME_PATH = "/home"

    /**
     * The address the app opens for a favorite with [path], given the [address] of the web application (see
     * `docs/spec/favorites.md`, Address of a page), or null if the favorite is left out.
     */
    fun url(address: String, path: String): String? = when {
        path.startsWith("/") -> address.trimEnd('/') + path
        path.startsWith("https://", ignoreCase = true) || path.startsWith("http://", ignoreCase = true) -> path
        else -> null
    }

    /** Whether [path] is a page of the web application, which opens signed in in the browser view of the app. */
    fun isWebApplicationPage(path: String): Boolean = path.startsWith("/")

    fun dashboardPath(id: String) = "/dashboards/$id"

    fun devicePath(id: String) = "/devices/$id"

    /** The path of the first entry: the default dashboard, or the home view without one. */
    fun firstEntryPath(dashboard: String?): String = dashboard?.let(::dashboardPath) ?: HOME_PATH

    /**
     * The entries of the local storage that hand a session to the web application (see `docs/spec/favorites.md`,
     * Opening a page): the tokens and the moments they expire, in milliseconds by the clock of the phone. A token
     * that says when it was issued expires after its lifetime from [now]; otherwise at its `exp`.
     */
    fun webSession(tokens: TokenPair, now: Long): Map<String, String> = mapOf(
        "jwt_token" to tokens.token,
        "jwt_token_expiration" to expiration(tokens.token, now).toString(),
        "refresh_token" to tokens.refreshToken,
        "refresh_token_expiration" to expiration(tokens.refreshToken, now).toString(),
    )

    private fun expiration(jwt: String, now: Long): Long {
        val claims = runCatching { AccessTokenClaims.parse(jwt) }.getOrNull()
        val exp = claims?.exp ?: return now
        val iat = claims.iat ?: return exp * 1000
        return now + (exp - iat) * 1000
    }
}

/** A favorite on this phone (see `docs/spec/favorites.md`, Favorites on this phone). */
@Serializable
data class LocalFavorite(val kind: Kind, val title: String, val path: String) {
    enum class Kind { DASHBOARD, DEVICE, DASHBOARD_LIST, DEVICE_LIST }
}

/**
 * The favorites on this phone of one address of the web application and one tenant. A page that is already a
 * favorite is not added a second time.
 */
data class LocalFavorites(val entries: List<LocalFavorite> = emptyList()) {
    fun contains(path: String) = entries.any { it.path == path }

    fun add(favorite: LocalFavorite) = if (contains(favorite.path)) this else LocalFavorites(entries + favorite)

    fun remove(path: String) = LocalFavorites(entries.filterNot { it.path == path })

    /** Moves the entry at [from] to the position [to]. */
    fun move(from: Int, to: Int): LocalFavorites {
        if (from !in entries.indices || to !in entries.indices) return this
        val list = entries.toMutableList()
        list.add(to, list.removeAt(from))
        return LocalFavorites(list)
    }

    fun encode(): String = json.encodeToString(serializer, entries)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val serializer = ListSerializer(LocalFavorite.serializer())

        /** Reads the stored favorites; entries the app cannot read are dropped as a whole. */
        fun decode(text: String?): LocalFavorites =
            LocalFavorites(text?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }.orEmpty())

        /** The key the favorites are kept under: the address of the web application and the tenant. */
        fun key(address: String, tenantId: String) = "${address.trimEnd('/')}|$tenantId"
    }
}
