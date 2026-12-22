package com.optimeas.opticloudsensor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.optimeas.opticloudsensor.core.WhatsNew
import com.optimeas.opticloudsensor.signin.BackArrow
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SOURCE_CODE = "https://github.com/optimeas/opticloud-sensor-app"

/** The screen at the start of the app: the welcome, or what is new. [close] goes on to the app. */
@Composable
fun StartScreens(start: StartScreen, close: () -> Unit) {
    var history by rememberSaveable { mutableStateOf(false) }
    if (history) {
        VersionHistoryScreen { history = false }
    } else {
        HighlightsScreen(start, openHistory = { history = true }, proceed = close, back = null)
    }
}

private enum class AboutPage { ABOUT, WELCOME, HISTORY, LICENSE }

/** The information about the app, with the welcome screen, the version history, and the licenses. */
@Composable
fun AboutScreens(back: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(AboutPage.ABOUT) }
    var historyFromWelcome by rememberSaveable { mutableStateOf(false) }
    // The library whose license is open; null is the license of the app itself.
    var library by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val licenses by produceState<Licenses?>(null) { value = withContext(Dispatchers.IO) { Licenses.read(context) } }
    when (page) {
        AboutPage.ABOUT -> AboutScreen(
            licenses,
            listState,
            openWelcome = { page = AboutPage.WELCOME },
            openHistory = {
                historyFromWelcome = false
                page = AboutPage.HISTORY
            },
            openLicense = {
                library = it
                page = AboutPage.LICENSE
            },
            back = back,
        )
        AboutPage.LICENSE -> LicenseScreen(licenses, library) { page = AboutPage.ABOUT }
        AboutPage.WELCOME -> HighlightsScreen(
            StartScreen(WhatsNew.Screen.WELCOME, emptyList()),
            openHistory = {
                historyFromWelcome = true
                page = AboutPage.HISTORY
            },
            proceed = null,
            back = { page = AboutPage.ABOUT },
        )
        AboutPage.HISTORY -> VersionHistoryScreen { page = if (historyFromWelcome) AboutPage.WELCOME else AboutPage.ABOUT }
    }
}

@Composable
private fun AboutScreen(
    licenses: Licenses?,
    listState: LazyListState,
    openWelcome: () -> Unit,
    openHistory: () -> Unit,
    openLicense: (library: String?) -> Unit,
    back: () -> Unit,
) {
    val context = LocalContext.current
    // The language of the texts on the screen, which is the language of the app and not always the one of the phone.
    val language = LocalConfiguration.current.locales[0].language
    Page(stringResource(R.string.about_title), back) { modifier ->
        LazyColumn(modifier.fillMaxSize(), listState) {
            item { LinkRow(R.string.about_welcome, onClick = openWelcome) }
            item { LinkRow(R.string.version_history, onClick = openHistory) }
            item { LinkRow(R.string.about_manual) { openInSystemBrowser(context, manualUrl(language)) } }
            item { HorizontalDivider() }
            item {
                ListItem(
                    overlineContent = { Text(stringResource(R.string.about_version)) },
                    headlineContent = { Text("${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})") },
                )
            }
            item {
                LinkRow(R.string.about_source, stringResource(R.string.about_open_source)) { openInSystemBrowser(context, SOURCE_CODE) }
            }
            item { LinkRow(R.string.about_license) { openLicense(null) } }
            item { HorizontalDivider() }
            item { SectionTitle(stringResource(R.string.about_licenses)) }
            items(licenses?.libraries.orEmpty(), key = { it.name }) { library ->
                ListItem(
                    modifier = Modifier.clickable { openLicense(library.name) },
                    headlineContent = { Text(library.name) },
                    supportingContent = { Text("${library.version} · ${library.license}") },
                )
            }
        }
    }
}

@Composable
private fun LinkRow(title: Int, detail: String? = null, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(stringResource(title)) },
        supportingContent = detail?.let { { Text(it) } },
    )
}

/** The user manual in the language the app is shown in, as far as the manual has it. */
private fun manualUrl(language: String): String =
    "$SOURCE_CODE/blob/main/docs/manual/${if (language in listOf("de", "en", "es", "fr", "it")) language else "en"}/index.md"

/** The license of the library [name], or of the app without a name. */
@Composable
private fun LicenseScreen(licenses: Licenses?, name: String?, back: () -> Unit) {
    val context = LocalContext.current
    val library = licenses?.libraries?.find { it.name == name }
    val url = library?.url ?: SOURCE_CODE
    val texts = when {
        licenses == null -> emptyList()
        library == null -> listOf(licenses.app)
        else -> listOfNotNull(library.notice) + library.texts.map(licenses.texts::get)
    }
    Page(name ?: stringResource(R.string.app_name), back) { modifier ->
        SelectionContainer {
            LazyColumn(modifier.fillMaxSize()) {
                item {
                    TextButton(onClick = { openInSystemBrowser(context, url) }, modifier = Modifier.padding(horizontal = 4.dp)) { Text(url) }
                }
                items(texts) { text ->
                    Text(
                        text,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

/**
 * The welcome screen, or the highlights of the new versions (see `docs/spec/whats-new.md`, Screens). At the start of the
 * app, [proceed] closes it; from the information about the app, [back] leads there.
 */
@Composable
private fun HighlightsScreen(start: StartScreen, openHistory: () -> Unit, proceed: (() -> Unit)?, back: (() -> Unit)?) {
    val welcome = start.screen == WhatsNew.Screen.WELCOME
    val releases = start.releases
    Page(title = "", back = back, bottomBar = {
        if (proceed != null) {
            Surface(tonalElevation = 2.dp) {
                Button(onClick = proceed, modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
                    Text(stringResource(if (welcome) R.string.welcome_start else R.string.whats_new_continue))
                }
            }
        }
    }) { modifier ->
        Column(
            modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                    Image(
                        painterResource(R.drawable.app_logo),
                        contentDescription = null,
                        modifier = Modifier.size(88.dp).clip(RoundedCornerShape(20.dp)),
                    )
                    Text(
                        stringResource(if (welcome) R.string.welcome_title else R.string.whats_new_title),
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        when {
                            welcome -> stringResource(R.string.welcome_subtitle)
                            releases.size > 1 -> stringResource(R.string.whats_new_versions, releases.last().version, releases.first().version)
                            else -> stringResource(R.string.version_title, releases.first().version)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                if (welcome) {
                    ReleaseNotes.welcome.forEach { HighlightRow(it) }
                } else {
                    for (release in releases) {
                        if (releases.size > 1) {
                            Text(
                                stringResource(R.string.version_title, release.version),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                        release.highlights.forEach { HighlightRow(it) }
                    }
                }
                TextButton(onClick = openHistory, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(stringResource(R.string.version_history))
                }
                if (welcome) {
                    Text(
                        stringResource(R.string.about_open_source),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun HighlightRow(highlight: Highlight) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.spacedBy(16.dp)) {
        Icon(highlight.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(highlight.title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(highlight.text), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Every version of the app with its changes, newest first. */
@Composable
private fun VersionHistoryScreen(back: () -> Unit) {
    Page(stringResource(R.string.version_history), back) { modifier ->
        LazyColumn(modifier.fillMaxSize()) {
            // A version whose changes are all in builds that offer "Try optiCLOUD" has none in the others.
            for (release in ReleaseNotes.all.filter { it.changes.isNotEmpty() }) {
                item {
                    Text(
                        releaseTitle(release),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp).semantics { heading() },
                    )
                }
                items(release.changes) { change ->
                    val (icon, kind) = when (change.kind) {
                        Change.Kind.NEW -> Plus to R.string.change_new
                        Change.Kind.IMPROVED -> ArrowUp to R.string.change_improved
                        Change.Kind.FIXED -> Check to R.string.change_fixed
                    }
                    ListItem(
                        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        overlineContent = { Text(stringResource(kind)) },
                        headlineContent = { Text(stringResource(change.text)) },
                    )
                }
            }
        }
    }
}

/** The version, the build when there was more than one, and the date of the release. */
@Composable
private fun releaseTitle(release: Release): String {
    val version = stringResource(R.string.version_title, release.version) + release.build?.let { " ($it)" }.orEmpty()
    val date = release.date?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) ?: return version
    return "$version · $date"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Page(title: String, back: (() -> Unit)?, bottomBar: @Composable () -> Unit = {}, content: @Composable (Modifier) -> Unit) {
    if (back != null) BackHandler(onBack = back)
    Scaffold(
        topBar = {
            if (back != null) {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = { IconButton(onClick = back) { Icon(BackArrow, contentDescription = stringResource(R.string.back)) } },
                )
            }
        },
        bottomBar = bottomBar,
    ) { padding -> content(Modifier.padding(padding)) }
}
