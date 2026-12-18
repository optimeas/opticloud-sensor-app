package com.optimeas.opticloudsensor

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.optimeas.opticloudsensor.core.DataVolume
import com.optimeas.opticloudsensor.signin.BackArrow
import com.optimeas.opticloudsensor.storage.DataVolumeSummary

/**
 * The app's own data volume (see `docs/spec/connection.md`, Data volume): sent and received data today, this week,
 * and this month, separately for the mobile network and Wi-Fi. It is an estimate, and the screen says so.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataVolumeScreen(summary: DataVolumeSummary, back: () -> Unit) {
    BackHandler(onBack = back)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.data_volume_title)) },
                navigationIcon = {
                    IconButton(onClick = back) { Icon(BackArrow, contentDescription = stringResource(R.string.back)) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Period(R.string.data_volume_today, summary.today)
            HorizontalDivider()
            Period(R.string.data_volume_week, summary.week)
            HorizontalDivider()
            Period(R.string.data_volume_month, summary.month)
            Text(
                stringResource(R.string.data_volume_note),
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun Period(title: Int, totals: DataVolume.Totals) {
    Text(
        stringResource(title),
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
    Network(R.string.data_volume_mobile, totals.mobileSent, totals.mobileReceived)
    Network(R.string.data_volume_wifi, totals.wifiSent, totals.wifiReceived)
}

@Composable
private fun Network(name: Int, sent: Long, received: Long) {
    ListItem(
        headlineContent = { Text(stringResource(name)) },
        supportingContent = { Text(stringResource(R.string.data_volume_sent_received, bytes(sent), bytes(received))) },
        trailingContent = { Text(bytes(sent + received), style = MaterialTheme.typography.bodyLarge) },
    )
}

@Composable
fun bytes(count: Long): String = Formatter.formatShortFileSize(LocalContext.current, count)
