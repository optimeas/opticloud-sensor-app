package com.optimeas.opticloudsensor

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.optimeas.opticloudsensor.core.WhatsNew
import com.optimeas.opticloudsensor.core.api.ServerAddress
import com.optimeas.opticloudsensor.signin.Trial
import java.time.LocalDate

/** A feature on the welcome screen or a highlight of a version. */
data class Highlight(val icon: ImageVector, @param:StringRes val title: Int, @param:StringRes val text: Int)

/** A change in the version history. */
data class Change(val kind: Kind, @param:StringRes val text: Int) {
    enum class Kind { NEW, IMPROVED, FIXED }
}

/** A version of the app. [build] is given when a version had more than one build, [date] is null before the release. */
data class Release(
    val version: String,
    val build: String? = null,
    val date: LocalDate? = null,
    val highlights: List<Highlight> = emptyList(),
    val changes: List<Change>,
)

/** The screen at the start of the app, with the versions "What's new" shows, newest first. */
data class StartScreen(val screen: WhatsNew.Screen, val releases: List<Release>)

/** The versions of the app with their highlights and changes, newest first (see `docs/spec/whats-new.md`). */
object ReleaseNotes {
    /** The features on the welcome screen. */
    val welcome = listOf(
        Highlight(Gauge, R.string.welcome_measure_title, R.string.welcome_measure_text),
        Highlight(CloudUpload, R.string.welcome_live_title, R.string.welcome_live_text),
        Highlight(Pencil, R.string.welcome_notes_title, R.string.welcome_notes_text),
        Highlight(Lock, R.string.welcome_private_title, R.string.welcome_private_text),
    )

    val all = listOf(
        Release(
            version = "1.0.2",
            date = LocalDate.of(2026, 12, 22),
            changes = listOfNotNull(
                // Only in the builds that offer "Try optiCLOUD".
                Change(Change.Kind.NEW, R.string.change_1_0_2_resend_activation).takeIf { Trial.isOffered(ServerAddress.OFFICIAL) },
            ),
        ),
        Release(
            version = "1.0.1",
            date = LocalDate.of(2026, 12, 20),
            changes = listOf(
                Change(Change.Kind.NEW, R.string.change_1_0_1_delete_account),
                Change(Change.Kind.FIXED, R.string.change_1_0_1_speed),
            ),
        ),
        Release(
            version = "1.0.0",
            date = LocalDate.of(2026, 12, 19),
            changes = listOfNotNull(
                Change(Change.Kind.NEW, R.string.change_1_0_0_sign_in),
                // Only in the builds that offer it.
                Change(Change.Kind.NEW, R.string.change_1_0_0_trial).takeIf { Trial.isOffered(ServerAddress.OFFICIAL) },
                Change(Change.Kind.NEW, R.string.change_1_0_0_sensors),
                Change(Change.Kind.NEW, R.string.change_1_0_0_background),
                Change(Change.Kind.NEW, R.string.change_1_0_0_status),
                Change(Change.Kind.NEW, R.string.change_1_0_0_commands),
                Change(Change.Kind.NEW, R.string.change_1_0_0_notes),
                Change(Change.Kind.NEW, R.string.change_1_0_0_favorites),
                Change(Change.Kind.NEW, R.string.change_1_0_0_dashboard),
                Change(Change.Kind.NEW, R.string.change_1_0_0_live),
                Change(Change.Kind.NEW, R.string.change_1_0_0_diagnosis),
                Change(Change.Kind.NEW, R.string.change_1_0_0_data_volume),
                Change(Change.Kind.NEW, R.string.change_1_0_0_languages),
                Change(Change.Kind.NEW, R.string.change_1_0_0_about),
            ),
        ),
    )

    /** The screen to show at start, or null for none (see `docs/spec/whats-new.md`, When a screen appears). */
    fun startScreen(lastSeen: String?, version: String, hasDevice: Boolean): StartScreen? {
        val withHighlights = all.filter { it.highlights.isNotEmpty() }.associateBy { it.version }
        val releases = WhatsNew.versions(lastSeen, version, withHighlights.keys).map(withHighlights::getValue)
        return WhatsNew.startScreen(lastSeen, version, hasDevice, releases.isNotEmpty())?.let { StartScreen(it, releases) }
    }
}

private val Gauge = icon(
    "Gauge",
    "M20.38,8.57l-1.23,1.85a8,8 0,0 1,-0.22 7.58H5.07A8,8 0,0 1,15.58 6.85l1.85,-1.23A10,10 0,0 0,3.35 19a2,2 0,0 0,1.72 1h13.85" +
        "a2,2 0,0 0,1.74 -1a10,10 0,0 0,-0.27 -10.44zM10.59,15.41a2,2 0,0 0,2.83 0l5.66,-8.49l-8.49,5.66a2,2 0,0 0,0 2.83z",
)

private val CloudUpload = icon(
    "CloudUpload",
    "M19.35,10.04C18.67,6.59 15.64,4 12,4C9.11,4 6.6,5.64 5.35,8.04C2.34,8.36 0,10.91 0,14c0,3.31 2.69,6 6,6h13c2.76,0 5,-2.24 5,-5" +
        "c0,-2.64 -2.05,-4.78 -4.65,-4.96zM14,13v4h-4v-4H7l5,-5l5,5h-3z",
)

private val Lock = icon(
    "Lock",
    "M18,8h-1V6c0,-2.76 -2.24,-5 -5,-5S7,3.24 7,6v2H6c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V10c0,-1.1 -0.9,-2 -2,-2z" +
        "M12,17c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2s2,0.9 2,2s-0.9,2 -2,2zM15.1,8H8.9V6c0,-1.71 1.39,-3.1 3.1,-3.1s3.1,1.39 3.1,3.1v2z",
)

internal val Plus = icon("Plus", "M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z")

internal val ArrowUp = icon("ArrowUp", "M4,12l1.41,1.41L11,7.83V20h2V7.83l5.58,5.59L20,12l-8,-8z")

internal val Check = icon("Check", "M9,16.17L4.83,12l-1.42,1.41L9,19L21,7l-1.41,-1.41z")
