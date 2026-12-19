package com.optimeas.opticloudsensor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** The tabs of the app. The app opens with the one the user left. */
enum class Tab(val title: Int) {
    LIVE(R.string.tab_live),
    FAVORITES(R.string.tab_favorites),
    DIAGNOSIS(R.string.tab_diagnosis),
    SETTINGS(R.string.tab_settings),
}

@Composable
fun Tabs(selected: Tab, select: (Tab) -> Unit, content: @Composable (Modifier) -> Unit) {
    Scaffold(
        bottomBar = {
            NavigationBar {
                for (tab in Tab.entries) {
                    NavigationBarItem(
                        selected = tab == selected,
                        onClick = { select(tab) },
                        icon = {
                            when (tab) {
                                Tab.LIVE -> Icon(painterResource(R.drawable.ic_status), contentDescription = null)
                                Tab.FAVORITES -> Icon(Star, contentDescription = null)
                                Tab.DIAGNOSIS -> Icon(Curve, contentDescription = null)
                                Tab.SETTINGS -> Icon(Gear, contentDescription = null)
                            }
                        },
                        label = { Text(stringResource(tab.title), maxLines = 1) },
                    )
                }
            }
        },
    ) { padding ->
        content(Modifier.padding(padding).consumeWindowInsets(padding))
    }
}

/** The app without a device: it leads to the sign-in. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoDeviceScreen(signedIn: Boolean, chooseDevice: () -> Unit) {
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Icon(
                painterResource(R.drawable.ic_status),
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(stringResource(R.string.no_device_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.no_device_text),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = chooseDevice) {
                Text(stringResource(if (signedIn) R.string.devices_title else R.string.sign_in_title))
            }
        }
    }
}
