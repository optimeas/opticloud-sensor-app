package com.optimeas.opticloudsensor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.optimeas.opticloudsensor.core.Favorites
import com.optimeas.opticloudsensor.core.LocalFavorite
import com.optimeas.opticloudsensor.core.LocalFavorite.Kind
import com.optimeas.opticloudsensor.signin.BackArrow
import com.optimeas.opticloudsensor.storage.FavoritesState
import com.optimeas.opticloudsensor.storage.Problem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** What the tab Favorites can do. */
interface FavoritesActions {
    fun refresh()

    fun open(title: String, path: String)

    fun add()

    fun remove(path: String)

    fun move(from: Int, to: Int)

    fun chooseDefaultDashboard()

    fun setDefaultDashboard(id: String, title: String)

    fun removeDefaultDashboard()
}

/** The identifier of the dashboard a path of the web application leads to, or null for another page. */
fun dashboardId(path: String): String? =
    path.takeIf { it.startsWith("/dashboards/") }?.removePrefix("/dashboards/")?.substringBefore('?')?.substringBefore('#')
        ?.substringBefore('/')?.takeIf { it.isNotEmpty() }

/**
 * The tab Favorites (see `docs/spec/favorites.md`, Entries): the default dashboard or the home view, the favorites
 * from optiCLOUD, and the favorites on this phone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(state: FavoritesState, address: String, actions: FavoritesActions, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.favorites_title)) },
                actions = {
                    if (state.signedIn) TextButton(onClick = actions::add) { Text(stringResource(R.string.favorites_add)) }
                },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = actions::refresh,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            LazyColumn(Modifier.fillMaxSize()) {
                state.problem?.let { problem ->
                    item {
                        Text(
                            stringResource(
                                when (problem) {
                                    Problem.REFRESH_FAILED -> R.string.favorites_refresh_failed
                                    Problem.DASHBOARD_NOT_SIGNED_IN -> R.string.favorites_dashboard_not_signed_in
                                    Problem.DASHBOARD_REFUSED -> R.string.favorites_dashboard_refused
                                },
                            ),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                item { FirstEntry(state, actions) }
                if (!state.signedIn) {
                    item { Note(stringResource(R.string.favorites_sign_in)) }
                    return@LazyColumn
                }
                item { Header(stringResource(R.string.favorites_from_opticloud)) }
                val remote = state.remote.orEmpty().filter { Favorites.url(address, it.path) != null }
                if (remote.isEmpty()) {
                    item {
                        Note(stringResource(if (state.remote == null) R.string.favorites_not_read else R.string.favorites_none_in_opticloud))
                    }
                }
                // The web application can hold the same page twice, so the path alone is no key.
                itemsIndexed(remote, key = { index, page -> "remote $index " + page.path }) { _, page ->
                    Entry(page.title, page.path, actions) {
                        dashboardId(page.path)?.let { id -> MenuItem(R.string.favorites_set_default) { actions.setDefaultDashboard(id, page.title) } }
                    }
                }
                item { Header(stringResource(R.string.favorites_on_phone)) }
                if (state.local.entries.isEmpty()) item { Note(stringResource(R.string.favorites_none_on_phone)) }
                itemsIndexed(state.local.entries, key = { _, favorite -> "local " + favorite.path }) { index, favorite ->
                    Entry(favorite.title, favorite.path, actions) {
                        if (index > 0) MenuItem(R.string.favorites_move_up) { actions.move(index, index - 1) }
                        if (index < state.local.entries.lastIndex) MenuItem(R.string.favorites_move_down) { actions.move(index, index + 1) }
                        if (favorite.kind == Kind.DASHBOARD) {
                            dashboardId(favorite.path)?.let { id -> MenuItem(R.string.favorites_set_default) { actions.setDefaultDashboard(id, favorite.title) } }
                        }
                        MenuItem(R.string.favorites_remove) { actions.remove(favorite.path) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FirstEntry(state: FavoritesState, actions: FavoritesActions) {
    val title = when {
        state.dashboard == null -> stringResource(R.string.favorites_home)
        else -> state.dashboardTitle ?: stringResource(R.string.favorites_default_dashboard)
    }
    val detail = when {
        state.dashboard == null -> stringResource(R.string.favorites_home_detail)
        state.dashboardManaged -> stringResource(R.string.favorites_default_managed)
        else -> stringResource(R.string.favorites_default_dashboard)
    }
    Entry(title, Favorites.firstEntryPath(state.dashboard), actions, detail) {
        if (state.signedIn) MenuItem(R.string.favorites_choose_default) { actions.chooseDefaultDashboard() }
        if (state.dashboard != null && !state.dashboardManaged) MenuItem(R.string.favorites_remove_default) { actions.removeDefaultDashboard() }
    }
}

/** An entry of a section, with a menu of what can be done with it. */
@Composable
private fun Entry(
    title: String,
    path: String,
    actions: FavoritesActions,
    detail: String? = null,
    menu: @Composable MenuScope.() -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    ListItem(
        modifier = Modifier.clickable { actions.open(title, path) },
        headlineContent = { Text(title) },
        supportingContent = detail?.let { { Text(it) } },
        trailingContent = {
            Box {
                IconButton(onClick = { open = true }) { Icon(MoreVert, contentDescription = stringResource(R.string.favorites_more)) }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    MenuScope { open = false }.menu()
                }
            }
        },
    )
}

/** Closes the menu after an item was chosen. */
class MenuScope(val close: () -> Unit)

@Composable
private fun MenuScope.MenuItem(text: Int, action: () -> Unit) {
    DropdownMenuItem(text = { Text(stringResource(text)) }, onClick = {
        close()
        action()
    })
}

@Composable
private fun Header(text: String) {
    HorizontalDivider()
    Text(
        text,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** One choice of a list to pick from. */
data class Choice(val id: String, val title: String)

/**
 * The lists a favorite on this phone is added from (see `docs/spec/favorites.md`, Favorites on this phone). Pages that
 * are already favorites are not offered again.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFavoriteScreen(
    present: (String) -> Boolean,
    ownDevice: Choice?,
    dashboards: suspend (String?) -> List<Choice>,
    devices: suspend (String?) -> List<Choice>,
    add: (LocalFavorite) -> Unit,
    back: () -> Unit,
) {
    var list by rememberSaveable { mutableStateOf<Kind?>(null) }
    val dashboardsTitle = stringResource(R.string.favorites_dashboards)
    val devicesTitle = stringResource(R.string.favorites_devices)
    when (list) {
        Kind.DASHBOARD -> PickScreen(stringResource(R.string.favorites_pick_dashboard), dashboards, { list = null }) {
            add(LocalFavorite(Kind.DASHBOARD, it.title, Favorites.dashboardPath(it.id)))
        }
        Kind.DEVICE -> PickScreen(stringResource(R.string.favorites_pick_device), devices, { list = null }) {
            add(LocalFavorite(Kind.DEVICE, it.title, Favorites.devicePath(it.id)))
        }
        else -> {
            BackHandler(onBack = back)
            Scaffold(topBar = { BackBar(stringResource(R.string.favorites_add_title), back) }) { padding ->
                Column(Modifier.fillMaxSize().padding(padding)) {
                    ownDevice?.let { device ->
                        AddItem(device.title, stringResource(R.string.favorites_own_device), present(Favorites.devicePath(device.id))) {
                            add(LocalFavorite(Kind.DEVICE, device.title, Favorites.devicePath(device.id)))
                        }
                    }
                    AddItem(dashboardsTitle, stringResource(R.string.favorites_dashboard_list), present("/dashboards")) {
                        add(LocalFavorite(Kind.DASHBOARD_LIST, dashboardsTitle, "/dashboards"))
                    }
                    AddItem(devicesTitle, stringResource(R.string.favorites_device_list), present("/devices")) {
                        add(LocalFavorite(Kind.DEVICE_LIST, devicesTitle, "/devices"))
                    }
                    HorizontalDivider()
                    ListItem(
                        modifier = Modifier.clickable { list = Kind.DASHBOARD },
                        headlineContent = { Text(stringResource(R.string.favorites_pick_dashboard)) },
                    )
                    ListItem(
                        modifier = Modifier.clickable { list = Kind.DEVICE },
                        headlineContent = { Text(stringResource(R.string.favorites_pick_device)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AddItem(title: String, detail: String, present: Boolean, add: () -> Unit) {
    ListItem(
        modifier = if (present) Modifier else Modifier.clickable(onClick = add),
        headlineContent = { Text(title) },
        supportingContent = { Text(if (present) stringResource(R.string.favorites_already) else detail) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackBar(title: String, back: () -> Unit) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = { IconButton(onClick = back) { Icon(BackArrow, contentDescription = stringResource(R.string.back)) } },
    )
}

/** A list of the project of the session to pick one from, with a search by the start of the name. */
@Composable
fun PickScreen(title: String, load: suspend (String?) -> List<Choice>, back: () -> Unit, pick: (Choice) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var choices by remember { mutableStateOf<List<Choice>?>(null) }
    var failed by remember { mutableStateOf(false) }
    BackHandler(onBack = back)
    LaunchedEffect(search) {
        delay(300)
        failed = false
        choices = null
        try {
            choices = load(search.trim().ifEmpty { null })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    Scaffold(topBar = { BackBar(title, back) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text(stringResource(R.string.favorites_search)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
            when {
                failed -> Note(stringResource(R.string.favorites_list_failed))
                choices == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                choices!!.isEmpty() -> Note(stringResource(R.string.favorites_list_empty))
            }
            LazyColumn {
                items(choices.orEmpty(), key = { it.id }) { choice ->
                    ListItem(
                        modifier = Modifier.clickable {
                            pick(choice)
                            back()
                        },
                        headlineContent = { Text(choice.title) },
                    )
                }
            }
        }
    }
}

internal val MoreVert: ImageVector = ImageVector.Builder("MoreVert", 24.dp, 24.dp, 24f, 24f).path(fill = SolidColor(Color.Black)) {
    for (y in listOf(6f, 12f, 18f)) {
        moveTo(12f, y - 2f)
        arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 12f, y1 = y + 2f)
        arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 12f, y1 = y - 2f)
        close()
    }
}.build()

internal val Star: ImageVector = ImageVector.Builder("Star", 24.dp, 24.dp, 24f, 24f).path(fill = SolidColor(Color.Black)) {
    moveTo(12f, 17.27f)
    lineTo(18.18f, 21f)
    lineTo(16.54f, 13.97f)
    lineTo(22f, 9.24f)
    lineTo(14.81f, 8.63f)
    lineTo(12f, 2f)
    lineTo(9.19f, 8.63f)
    lineTo(2f, 9.24f)
    lineTo(7.46f, 13.97f)
    lineTo(5.82f, 21f)
    close()
}.build()
