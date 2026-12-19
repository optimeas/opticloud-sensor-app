package com.optimeas.opticloudsensor.core

import com.optimeas.opticloudsensor.core.LocalFavorite.Kind
import com.optimeas.opticloudsensor.core.api.TokenPair
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals

class FavoritesTest {
    private val dashboard = LocalFavorite(Kind.DASHBOARD, "Overview", "/dashboards/d1")
    private val device = LocalFavorite(Kind.DEVICE, "Pump", "/devices/x")
    private val devices = LocalFavorite(Kind.DEVICE_LIST, "Devices", "/devices")

    @Test
    fun aPageIsAddedOnlyOnce() {
        val favorites = LocalFavorites().add(dashboard).add(device).add(dashboard.copy(title = "Again"))
        assertEquals(listOf(dashboard, device), favorites.entries)
    }

    @Test
    fun favoritesAreRemovedAndMoved() {
        val favorites = LocalFavorites(listOf(dashboard, device, devices))
        assertEquals(listOf(devices, dashboard, device), favorites.move(2, 0).entries)
        assertEquals(listOf(device, dashboard, devices), favorites.move(0, 1).entries)
        assertEquals(favorites, favorites.move(0, 3))
        assertEquals(listOf(dashboard, devices), favorites.remove("/devices/x").entries)
    }

    @Test
    fun favoritesAreStoredAndRead() {
        val favorites = LocalFavorites(listOf(dashboard, device, devices))
        assertEquals(favorites, LocalFavorites.decode(favorites.encode()))
        assertEquals(LocalFavorites(), LocalFavorites.decode("not json"))
        assertEquals(LocalFavorites(), LocalFavorites.decode(null))
    }

    @Test
    fun theFirstEntryOpensTheDefaultDashboardOrTheHomeView() {
        assertEquals("/dashboards/d1", Favorites.firstEntryPath("d1"))
        assertEquals("/home", Favorites.firstEntryPath(null))
    }

    @Test
    fun theWebSessionExpiresAfterTheLifetimeOfEachTokenByTheClockOfThePhone() {
        val now = 2_000_000_000_000L
        val access = jwt("""{"iat":1000,"exp":10000}""")
        val refresh = jwt("""{"iat":1000,"exp":605800}""")
        assertEquals(
            mapOf(
                "jwt_token" to access,
                "jwt_token_expiration" to (now + 9_000_000).toString(),
                "refresh_token" to refresh,
                "refresh_token_expiration" to (now + 604_800_000).toString(),
            ),
            Favorites.webSession(TokenPair(access, refresh), now),
        )
        // Without the moment of issue the token expires at its exp.
        assertEquals("10000000", Favorites.webSession(TokenPair(jwt("""{"exp":10000}"""), refresh), now)["jwt_token_expiration"])
    }

    private fun jwt(payload: String): String {
        val encoder = Base64.getUrlEncoder().withoutPadding()
        return encoder.encodeToString("{}".toByteArray()) + "." + encoder.encodeToString(payload.toByteArray()) + ".sig"
    }
}
