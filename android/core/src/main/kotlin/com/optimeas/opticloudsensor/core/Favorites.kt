package com.optimeas.opticloudsensor.core

/** Favorites of the user (see `docs/spec/favorites.md`). */
object Favorites {
    /**
     * The address the app opens for a favorite with [path], given the [address] of the web application (see
     * `docs/spec/favorites.md`, Address of a page), or null if the favorite is left out.
     */
    fun url(address: String, path: String): String? = when {
        path.startsWith("/") -> address.trimEnd('/') + path
        path.startsWith("https://", ignoreCase = true) || path.startsWith("http://", ignoreCase = true) -> path
        else -> null
    }
}