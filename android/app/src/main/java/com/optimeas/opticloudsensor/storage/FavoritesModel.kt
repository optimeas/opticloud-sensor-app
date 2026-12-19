package com.optimeas.opticloudsensor.storage

import android.content.Context
import androidx.core.content.edit
import com.optimeas.opticloudsensor.core.Favorites
import com.optimeas.opticloudsensor.core.LocalFavorite
import com.optimeas.opticloudsensor.core.LocalFavorites
import com.optimeas.opticloudsensor.core.api.Dashboard
import com.optimeas.opticloudsensor.core.api.Device
import com.optimeas.opticloudsensor.core.api.FavoritePage
import com.optimeas.opticloudsensor.core.api.OptiCloudClient
import com.optimeas.opticloudsensor.core.connection.ConnectionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** What the tab Favorites shows (see `docs/spec/favorites.md`, Entries). */
data class FavoritesState(
    /** The default dashboard, or null for the home view. */
    val dashboard: String? = null,
    /** The title of the default dashboard, null while it cannot be read. */
    val dashboardTitle: String? = null,
    /** Whether optiCLOUD manages the default dashboard through the shared attribute `dashboard`. */
    val dashboardManaged: Boolean = false,
    val signedIn: Boolean = false,
    /** The favorites from optiCLOUD, the last list read; null before the first one. */
    val remote: List<FavoritePage>? = null,
    val local: LocalFavorites = LocalFavorites(),
    val refreshing: Boolean = false,
    /** Why the last action failed, for the user. */
    val problem: Problem? = null,
)

enum class Problem { REFRESH_FAILED, DASHBOARD_NOT_SIGNED_IN, DASHBOARD_REFUSED }

/**
 * The favorites of the user (see `docs/spec/favorites.md`): reads those of optiCLOUD, keeps those on this phone per
 * address of the web application and tenant, and sets the default dashboard on the phone or, when optiCLOUD manages
 * it, in optiCLOUD.
 */
class FavoritesModel(
    context: Context,
    private val scope: CoroutineScope,
    private val client: () -> OptiCloudClient,
    private val connection: ConnectionService,
    private val choice: () -> DeviceChoice?,
) {
    private val preferences = context.getSharedPreferences("favorites", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(FavoritesState())
    val state: StateFlow<FavoritesState> = _state.asStateFlow()

    /** The key of the address and the tenant, or null without a device choice. */
    private val key: String?
        get() {
            val tenant = choice()?.tenant?.id ?: return null
            return LocalFavorites.key(client().address.text, tenant)
        }

    /** Reads what is kept on the phone, then what optiCLOUD has. Called when the tab appears and on pull to refresh. */
    fun refresh() {
        val settings = connection.settings.value
        val key = key
        _state.update {
            it.copy(
                dashboard = settings.dashboard,
                dashboardTitle = settings.dashboard?.let { id -> preferences.getString("$TITLE$id", null) },
                dashboardManaged = "dashboard" in settings.managed,
                signedIn = client().isSignedIn,
                local = key?.let(::storedLocal) ?: LocalFavorites(),
                remote = key?.let(::storedRemote),
                problem = null,
            )
        }
        if (!client().isSignedIn) return
        _state.update { it.copy(refreshing = true) }
        scope.launch {
            val dashboard = settings.dashboard
            val title = dashboard?.let { runCatching { client().dashboardTitle(it) }.getOrNull() }
            if (dashboard != null && title != null) preferences.edit { putString("$TITLE$dashboard", title) }
            val remote = runCatching { client().favoritePages() }
            remote.getOrNull()?.let { list ->
                key?.let { k -> preferences.edit { putString("$REMOTE$k", encodePages(list)) } }
            }
            _state.update {
                it.copy(
                    dashboardTitle = title ?: it.dashboardTitle,
                    remote = remote.getOrNull() ?: it.remote,
                    refreshing = false,
                    problem = if (remote.isFailure) Problem.REFRESH_FAILED else null,
                )
            }
        }
    }

    private fun storedRemote(key: String): List<FavoritePage>? = preferences.getString("$REMOTE$key", null)?.let { text ->
        runCatching {
            Json.parseToJsonElement(text).jsonArray.map {
                val page = it.jsonObject
                FavoritePage(page.getValue("title").jsonPrimitive.content, page.getValue("path").jsonPrimitive.content)
            }
        }.getOrNull()
    }

    private fun encodePages(list: List<FavoritePage>) =
        JsonArray(list.map { JsonObject(mapOf("title" to JsonPrimitive(it.title), "path" to JsonPrimitive(it.path))) }).toString()

    fun add(favorite: LocalFavorite) = changeLocal { it.add(favorite) }

    fun remove(path: String) = changeLocal { it.remove(path) }

    fun move(from: Int, to: Int) = changeLocal { it.move(from, to) }

    /** Changes the stored list, not the one shown: after Android has ended the app, the state can still be empty. */
    private fun changeLocal(change: (LocalFavorites) -> LocalFavorites) {
        val key = key ?: return
        val local = change(storedLocal(key))
        preferences.edit { putString("$LOCAL$key", local.encode()) }
        _state.update { it.copy(local = local) }
    }

    private fun storedLocal(key: String) = LocalFavorites.decode(preferences.getString("$LOCAL$key", null))

    /**
     * Sets the default dashboard. Kept on the phone, or, when optiCLOUD manages it, changed in optiCLOUD and applied only
     * when optiCLOUD has accepted it (see `docs/spec/favorites.md`, Default dashboard).
     */
    fun setDefaultDashboard(id: String, title: String?) {
        title?.let { preferences.edit { putString("$TITLE$id", it) } }
        if (connection.setDashboard(id)) {
            refresh()
            return
        }
        val device = choice()?.device ?: return
        if (!client().isSignedIn) {
            _state.update { it.copy(problem = Problem.DASHBOARD_NOT_SIGNED_IN) }
            return
        }
        scope.launch {
            val accepted = runCatching { client().setSharedAttributes(device.id, JsonObject(mapOf("dashboard" to JsonPrimitive(id)))) }
            if (accepted.isSuccess) {
                connection.dashboardAccepted(id)
                refresh()
            } else {
                _state.update { it.copy(problem = Problem.DASHBOARD_REFUSED) }
            }
        }
    }

    /** Removes the default dashboard kept on the phone; a managed one stays. */
    fun removeDefaultDashboard() {
        if (connection.setDashboard(null)) refresh()
    }

    // Lists to add from

    suspend fun dashboards(textSearch: String?): List<Dashboard> {
        val project = client().claims?.projectId ?: return emptyList()
        return client().dashboards(project, textSearch)
    }

    suspend fun devices(textSearch: String?): List<Device> {
        val project = client().claims?.projectId ?: return emptyList()
        return client().devices(project, textSearch)
    }

    /** A second session of the user for the browser view, as entries of its local storage; null without one. */
    suspend fun webSession(): Map<String, String>? {
        if (!client().isSignedIn) return null
        return runCatching { Favorites.webSession(client().secondSession(), System.currentTimeMillis()) }.getOrNull()
    }

    /** The path the first entry opens. */
    fun firstEntryPath() = Favorites.firstEntryPath(_state.value.dashboard)

    private companion object {
        const val LOCAL = "local|"
        const val REMOTE = "remote|"
        const val TITLE = "title|"
    }
}
