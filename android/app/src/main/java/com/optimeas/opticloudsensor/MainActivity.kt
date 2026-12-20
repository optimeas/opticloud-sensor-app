package com.optimeas.opticloudsensor

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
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
import com.optimeas.opticloudsensor.core.SendMode
import com.optimeas.opticloudsensor.core.TelemetryValue
import com.optimeas.opticloudsensor.core.connection.ConnectionState
import kotlinx.coroutines.async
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

/** The screens above the tabs. */
private enum class Screen { SENSORS, DATA_VOLUME, NOTE, JOURNAL, ADD_FAVORITE, PICK_DASHBOARD, BROWSER, ABOUT }

/** A page to show in the browser view, with the second session for it. */
private data class BrowserTarget(val title: String, val url: String, val session: Map<String, String>?)

class MainActivity : ComponentActivity() {
    private val app: AppModel get() = (application as SensorApplication).appModel

    private val permissionRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        app.sensors.permissionsChanged()
    }

    /** The notification is the status of transmission; without the permission Android hides it. */
    private val notificationRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /** Sending without a connection would only fill the queue, so switching it on also connects. */
    private fun setTransmitting(on: Boolean) {
        if (on && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        app.connection.setTransmitting(on)
        val connected = app.connection.settings.value.connected && app.connection.state.value !is ConnectionState.Refused
        if (on && !connected) app.connection.connect()
    }

    /** Lets the user choose an app that takes the text of the diagnosis. */
    private fun share(report: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "optiCLOUD Sensor – " + getString(R.string.tab_diagnosis))
            .putExtra(Intent.EXTRA_TEXT, report)
        startActivity(Intent.createChooser(send, null))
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
                var screen by rememberSaveable { mutableStateOf<Screen?>(null) }
                var tab by rememberSaveable { mutableStateOf(app.selectedTab) }
                var browser by remember { mutableStateOf<BrowserTarget?>(null) }
                val request by requested.collectAsStateWithLifecycle()
                LaunchedEffect(request) {
                    request?.let {
                        screen = it
                        requested.value = null
                    }
                }
                val startScreen by app.startScreen.collectAsStateWithLifecycle()
                val offered = app.connection.offered
                val live by app.connection.live.collectAsStateWithLifecycle()
                when {
                    startScreen != null -> StartScreens(startScreen!!) {
                        app.closeStartScreen()
                        if (appState.device == null) signIn.start()
                    }
                    signInState.active -> SignInFlow(signInState, app.phoneName, signIn)
                    appState.device == null -> NoDeviceScreen(appState.signedIn, signIn::start)
                    screen == Screen.ABOUT -> AboutScreens { screen = null }
                    screen == Screen.DATA_VOLUME -> DataVolumeScreen(dataVolume) { screen = null }
                    screen == Screen.NOTE -> NoteScreen(app.journal::save) { screen = null }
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
                                screen = null
                            }
                        },
                    )
                    screen == Screen.SENSORS -> SensorsScreen(
                        SensorsState(settings, app.sensors.offered, permitted),
                        object : SensorsActions {
                            override fun setSelection(selected: Set<String>) {
                                app.connection.setSelection(selected)
                            }

                            override fun requestPermissions(items: Set<String>) = askFor(items)

                            override fun back() {
                                screen = null
                            }
                        },
                    )
                    screen == Screen.BROWSER && browser != null -> browser!!.let { target ->
                        BrowserScreen(target.title, target.url, appState.address.text, target.session) {
                            browser = null
                            screen = null
                        }
                    }
                    screen == Screen.ADD_FAVORITE -> AddFavoriteScreen(
                        present = { path -> favorites.local.contains(path) },
                        ownDevice = appState.device?.device?.let { Choice(it.id, it.name) },
                        dashboards = { search -> app.favorites.dashboards(search).map { Choice(it.id, it.title) } },
                        devices = { search -> app.favorites.devices(search).map { Choice(it.id, it.name) } },
                        add = app.favorites::add,
                        back = { screen = null },
                    )
                    screen == Screen.PICK_DASHBOARD -> PickScreen(
                        stringResource(R.string.favorites_choose_default),
                        { search -> app.favorites.dashboards(search).map { Choice(it.id, it.title) } },
                        { screen = null },
                    ) { app.favorites.setDefaultDashboard(it.id, it.title) }
                    // The page of the browser view is not kept when Android ends the app; its tab is shown again.
                    else -> Tabs(tab, select = {
                        tab = it
                        app.selectedTab = it
                    }) { modifier ->
                        BackHandler(enabled = tab != Tab.LIVE) { tab = Tab.LIVE }
                        val missing = missingPermissions(settings, offered, permitted)
                        when (tab) {
                            Tab.LIVE -> LiveScreen(
                                LiveScreenState(appState.device, connection, settings, live, queue, offered, missing, journal),
                                object : LiveActions {
                                    override fun setTransmitting(on: Boolean) = this@MainActivity.setTransmitting(on)

                                    override fun requestPermissions(items: Set<String>) = askFor(items)

                                    override fun newNote() {
                                        screen = Screen.NOTE
                                    }

                                    override fun openJournal() {
                                        screen = Screen.JOURNAL
                                    }
                                },
                                modifier,
                            )
                            Tab.DIAGNOSIS -> {
                                val log by app.log.entries.collectAsStateWithLifecycle()
                                DiagnosisScreen(
                                    DiagnosisState(appState, connection, settings, app.connection.reportedSensors(settings), queue, journal, log),
                                    object : DiagnosisActions {
                                        override fun sendTelemetry(key: String, value: TelemetryValue) =
                                            app.connection.sendTestTelemetry(key, value)

                                        override fun sendAttribute(key: String, value: TelemetryValue) {
                                            lifecycleScope.launch { app.connection.sendTestAttribute(key, value) }
                                        }

                                        override fun resetDiscarded() = app.queue.resetDiscarded()

                                        override fun openJournal() {
                                            screen = Screen.JOURNAL
                                        }

                                        override fun clearLog() = app.log.clear()

                                        override fun share(report: String) = this@MainActivity.share(report)
                                    },
                                    modifier,
                                )
                            }
                            Tab.SETTINGS -> SettingsScreen(
                                SettingsScreenState(appState, connection, settings, offered, missing, queue.count, dataVolume),
                                object : SettingsActions {
                                    override fun connect() = app.connection.connect()

                                    override fun disconnect() = app.connection.disconnect()

                                    override fun setSendRate(seconds: Int) {
                                        app.connection.setSendRate(seconds)
                                    }

                                    override fun setSendMode(mode: SendMode) = app.connection.setSendMode(mode)

                                    override fun openSensors() {
                                        screen = Screen.SENSORS
                                    }

                                    override fun requestPermissions(items: Set<String>) = askFor(items)

                                    override fun openDataVolume() {
                                        app.dataVolume.refresh()
                                        screen = Screen.DATA_VOLUME
                                    }

                                    override fun chooseDevice() = signIn.start()

                                    override fun signOut() = app.signOut()

                                    override suspend fun accountDeletion() = app.client.accountDeletion()

                                    // The screen goes away with the account, so the message needs a longer life.
                                    override suspend fun deleteAccount(password: String) = lifecycleScope.async {
                                        app.deleteAccount(password)
                                        Toast.makeText(this@MainActivity, R.string.delete_account_done, Toast.LENGTH_LONG).show()
                                    }.await()

                                    override fun openAbout() {
                                        screen = Screen.ABOUT
                                    }
                                },
                                modifier,
                            )
                            Tab.FAVORITES -> {
                                LaunchedEffect(Unit) { app.favorites.refresh() }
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
                                                if (tab == Tab.FAVORITES && (screen == null || screen == Screen.BROWSER)) {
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
                            }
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
