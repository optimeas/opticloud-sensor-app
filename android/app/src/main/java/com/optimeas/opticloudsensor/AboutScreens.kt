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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.optimeas.opticloudsensor.core.WhatsNew
import com.optimeas.opticloudsensor.signin.BackArrow
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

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

private enum class AboutPage { ABOUT, WELCOME, HISTORY }

/** The information about the app, with the welcome screen and the version history. */
@Composable
fun AboutScreens(back: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(AboutPage.ABOUT) }
    var historyFromWelcome by rememberSaveable { mutableStateOf(false) }
    when (page) {
        AboutPage.ABOUT -> AboutScreen(
            openWelcome = { page = AboutPage.WELCOME },
            openHistory = {
                historyFromWelcome = false
                page = AboutPage.HISTORY
            },
            back = back,
        )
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
private fun AboutScreen(openWelcome: () -> Unit, openHistory: () -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    Page(stringResource(R.string.about_title), back) { modifier ->
        Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ListItem(
                modifier = Modifier.clickable(onClick = openWelcome),
                headlineContent = { Text(stringResource(R.string.about_welcome)) },
            )
            ListItem(
                modifier = Modifier.clickable(onClick = openHistory),
                headlineContent = { Text(stringResource(R.string.version_history)) },
            )
            ListItem(
                overlineContent = { Text(stringResource(R.string.about_version)) },
                headlineContent = { Text("${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})") },
            )
            ListItem(
                modifier = Modifier.clickable { openInSystemBrowser(context, SOURCE_CODE) },
                headlineContent = { Text(stringResource(R.string.about_source)) },
                supportingContent = { Text(stringResource(R.string.about_open_source)) },
            )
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
            for (release in ReleaseNotes.all) {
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
