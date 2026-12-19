package com.optimeas.opticloudsensor

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import com.optimeas.opticloudsensor.core.Favorites
import kotlinx.coroutines.launch
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.optimeas.opticloudsensor.sensors.Permissions
import com.optimeas.opticloudsensor.signin.SignInFlow
import com.optimeas.opticloudsensor.signin.SignInViewModel
import com.optimeas.opticloudsensor.storage.AppModel
import kotlinx.coroutines.flow.MutableStateFlow

/** The screens after sign-in. */
private enum class Screen { HOME, SENSORS, DATA_VOLUME, NOTE, JOURNAL, FAVORITES, ADD_FAVORITE, PICK_DASHBOARD, BROWSER, ABOUT }

/** A page to show in the browser view, with the second session for it. */
private data class BrowserTarget(val title: String, val url: String, val session: Map<String, String>?)

class MainActivity : ComponentActivity() {
    private val app: AppModel get() = (application as SensorApplication).appModel

    private val permissionRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        app.sensors.permissionsChanged()
    }

    /** The notification is the status of transmission; without the permission Android hides it. */
    private val notificationRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private fun setTransmitting(on: Boolean) {
        if (on && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        app.connection.setTransmitting(on)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** A screen asked for from outside the app, such as the form of a note from the app shortcut. */
    private val requested = MutableStateFlow<Screen?>(null)

    /**
     * The tile in Quick Settings opens the app to switch transmission on; the app shortcut opens it with the form of
     * a new note.
     */
    private fun handle(intent: Intent?) {
        when (intent?.action) {
            ACTION_START_TRANSMISSION -> if (app.state.value.device != null) setTransmitting(true)
            ACTION_NEW_NOTE -> requested.value = Screen.NOTE
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handle(intent)
        val app = app
        setContent {
            val context = LocalContext.current
            val colorScheme =
                if (isSystemInDarkTheme()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            MaterialTheme(colorScheme = colorScheme) {
                val signIn: SignInViewModel = viewModel(factory = viewModelFactory { initializer { SignInViewModel(app) } })
                val appState by app.state.collectAsStateWithLifecycle()
                val signInState by signIn.state.collectAsStateWithLifecycle()
                val connection by app.connection.state.collectAsStateWithLifecycle()
                val settings by app.connection.settings.collectAsStateWithLifecycle()
                val queue by app.queue.status.collectAsStateWithLifecycle()
                val permitted by app.sensors.permitted.collectAsStateWithLifecycle()
                val dataVolume by app.dataVolume.summary.collectAsStateWithLifecycle()
                val journal by app.journal.queue.status.collectAsStateWithLifecycle()
                val favorites by app.favorites.state.collectAsStateWithLifecycle()
                var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
                var browser by remember { mutableStateOf<BrowserTarget?>(null) }
                val request by requested.collectAsStateWithLifecycle()
                LaunchedEffect(request) {
                    request?.let {
                        screen = it
                        requested.value = null
                    }
                }
                val startScreen by app.startScreen.collectAsStateWithLifecycle()
                val offered = app.sensors.offered
                when {
                    startScreen != null -> StartScreens(startScreen!!, app::closeStartScreen)
                    signInState.active || appState.device == null ->
                        SignInFlow(signInState, appState.address.text, signIn, canLeave = appState.device != null)
                    screen == Screen.ABOUT -> AboutScreens { screen = Screen.HOME }
                    screen == Screen.DATA_VOLUME -> DataVolumeScreen(dataVolume) { screen = Screen.HOME }
                    screen == Screen.NOTE -> NoteScreen(app.journal::save) { screen = Screen.HOME }
                    screen == Screen.JOURNAL -> JournalScreen(
                        journal,
                        remember(journal) { app.journal.queue.entries() },
                        object : JournalActions {
                            override fun sendAgain(id: Long) {
                                app.journal.queue.sendAgain(id)
                                app.journal.deliver()
                            }

                            override fun delete(id: Long) = app.journal.queue.delete(id)

                            override fun deliver() = app.journal.deliver()

                            override fun back() {
                                screen = Screen.HOME
                            }
                        },
                    )
                    screen == Screen.SENSORS -> SensorsScreen(
                        SensorsState(settings, offered, permitted),
                        object : SensorsActions {
                            override fun setSelection(selected: Set<String>) {
                                app.connection.setSelection(selected)
                            }

                            override fun requestPermissions(items: Set<String>) = askFor(items)

                            override fun back() {
                                screen = Screen.HOME
                            }
                        },
                    )
                    screen == Screen.BROWSER && browser != null -> browser!!.let { target ->
                        BrowserScreen(target.title, target.url, appState.address.text, target.session) {
                            browser = null
                            screen = Screen.FAVORITES
                        }
                    }
                    screen == Screen.ADD_FAVORITE -> AddFavoriteScreen(
                        present = { path -> favorites.local.contains(path) },
                        ownDevice = appState.device?.device?.let { Choice(it.id, it.name) },
                        dashboards = { search -> app.favorites.dashboards(search).map { Choice(it.id, it.title) } },
                        devices = { search -> app.favorites.devices(search).map { Choice(it.id, it.name) } },
                        add = app.favorites::add,
                        back = { screen = Screen.FAVORITES },
                    )
                    screen == Screen.PICK_DASHBOARD -> PickScreen(
                        stringResource(R.string.favorites_choose_default),
                        { search -> app.favorites.dashboards(search).map { Choice(it.id, it.title) } },
                        { screen = Screen.FAVORITES },
                    ) { app.favorites.setDefaultDashboard(it.id, it.title) }
                    // The page of the browser view is not kept when Android ends the app; its tab is shown again.
                    else -> Tabs(favoritesTab = screen == Screen.FAVORITES || screen == Screen.BROWSER, select = { screen = if (it) Screen.FAVORITES else Screen.HOME }) { modifier ->
                        if (screen == Screen.FAVORITES || screen == Screen.BROWSER) {
                            LaunchedEffect(Unit) { app.favorites.refresh() }
                            androidx.activity.compose.BackHandler { screen = Screen.HOME }
                            FavoritesScreen(
                                favorites,
                                appState.address.text,
                                object : FavoritesActions {
                                    override fun refresh() = app.favorites.refresh()

                                    override fun open(title: String, path: String) {
                                        val url = Favorites.url(appState.address.text, path) ?: return
                                        if (!Favorites.isWebApplicationPage(path)) {
                                            openInSystemBrowser(this@MainActivity, url)
                                            return
                                        }
                                        lifecycleScope.launch {
                                            val target = BrowserTarget(title, url, app.favorites.webSession())
                                            // The user may have gone elsewhere while the session was requested.
                                            if (screen == Screen.FAVORITES || screen == Screen.BROWSER) {
                                                browser = target
                                                screen = Screen.BROWSER
                                            }
                                        }
                                    }

                                    override fun add() {
                                        screen = Screen.ADD_FAVORITE
                                    }

                                    override fun remove(path: String) = app.favorites.remove(path)

                                    override fun move(from: Int, to: Int) = app.favorites.move(from, to)

                                    override fun chooseDefaultDashboard() {
                                        screen = Screen.PICK_DASHBOARD
                                    }

                                    override fun setDefaultDashboard(id: String, title: String) =
                                        app.favorites.setDefaultDashboard(id, title)

                                    override fun removeDefaultDashboard() = app.favorites.removeDefaultDashboard()
                                },
                                modifier,
                            )
                        } else {
                            HomeScreen(
                        HomeState(
                            appState,
                            connection,
                            settings,
                            queue,
                            app.connection.reportedSensors(settings),
                            missingPermissions(settings, offered, permitted),
                            dataVolume,
                            journal,
                        ),
                        object : HomeActions {
                            override fun connect() = app.connection.connect()

                            override fun disconnect() = app.connection.disconnect()

                            override fun setTransmitting(on: Boolean) = this@MainActivity.setTransmitting(on)

                            override fun openSensors() {
                                screen = Screen.SENSORS
                            }

                            override fun openDataVolume() {
                                app.dataVolume.refresh()
                                screen = Screen.DATA_VOLUME
                            }

                            override fun newNote() {
                                screen = Screen.NOTE
                            }

                            override fun openJournal() {
                                screen = Screen.JOURNAL
                            }

                            override fun requestPermissions(items: Set<String>) = askFor(items)

                            override fun chooseDevice() = signIn.start()

                            override fun signOut() = app.signOut()

                            override fun openAbout() {
                                screen = Screen.ABOUT
                            }
                        },
                        modifier,
                    )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // The user may have changed a permission in the system settings.
        app.sensors.permissionsChanged()
    }

    /**
     * Asks for the permissions of [items]. Android stops asking after the user declined twice; the app then opens its
     * page in the system settings, where the user can allow it.
     */
    private fun askFor(items: Set<String>) {
        val permissions = items.flatMap(Permissions::of).distinct()
        if (permissions.isEmpty()) return
        val asked = getSharedPreferences("permissions", MODE_PRIVATE)
        val refused = permissions.all { asked.getBoolean(it, false) && !shouldShowRequestPermissionRationale(it) }
        if (refused) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        } else {
            asked.edit { permissions.forEach { putBoolean(it, true) } }
            permissionRequest.launch(permissions.toTypedArray())
        }
    }

    companion object {
        const val ACTION_START_TRANSMISSION = "com.optimeas.opticloudsensor.START_TRANSMISSION"
        const val ACTION_NEW_NOTE = "com.optimeas.opticloudsensor.NEW_NOTE"
    }
}
