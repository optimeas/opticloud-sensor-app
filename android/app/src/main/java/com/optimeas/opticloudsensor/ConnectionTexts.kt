package com.optimeas.opticloudsensor

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.optimeas.opticloudsensor.core.connection.ConnectionReason
import com.optimeas.opticloudsensor.core.connection.ConnectionState
import kotlinx.coroutines.delay

/** The state in one word or two (see `docs/spec/connection.md`, States). */
@get:StringRes
val ConnectionState.title: Int
    get() = when (this) {
        ConnectionState.Disconnected -> R.string.state_disconnected
        ConnectionState.Connecting -> R.string.state_connecting
        ConnectionState.Connected -> R.string.state_connected
        is ConnectionState.Waiting -> R.string.state_waiting
        is ConnectionState.Refused -> R.string.state_refused
    }

/** Why the app is waiting or refused. */
val ConnectionState.problem: ConnectionReason?
    get() = when (this) {
        is ConnectionState.Waiting -> reason
        is ConnectionState.Refused -> reason
        else -> null
    }

@get:StringRes
val ConnectionReason.explanation: Int
    get() = when (this) {
        ConnectionReason.NO_NETWORK -> R.string.reason_no_network
        ConnectionReason.SERVER_NOT_REACHABLE -> R.string.reason_server_not_reachable
        ConnectionReason.CERTIFICATE_NOT_TRUSTED -> R.string.reason_certificate_not_trusted
        ConnectionReason.CONNECTION_LOST -> R.string.reason_connection_lost
        ConnectionReason.TOKEN_REFUSED -> R.string.reason_token_refused
        ConnectionReason.BOUND_TO_ANOTHER_PHONE -> R.string.reason_bound_to_another_phone
        ConnectionReason.NOT_BOUND -> R.string.reason_not_bound
    }

/** Why the app is not connected and when it tries again; null while there is nothing to explain. */
@Composable
fun connectionProblem(connection: ConnectionState): String? {
    val explanation = stringResource(connection.problem?.explanation ?: return null)
    val retryAt = (connection as? ConnectionState.Waiting)?.retryAt ?: return explanation
    var now by remember(retryAt) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(retryAt) {
        while (now < retryAt) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }
    val seconds = ((retryAt - now + 999) / 1_000).coerceAtLeast(0).toInt()
    return "$explanation " + stringResource(R.string.state_retry, seconds)
}

/** The title of a section of a list. */
@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = 16.dp, top = 24.dp, end = 16.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** An explanation below a section. */
@Composable
fun SectionNote(text: String) {
    Text(
        text,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
