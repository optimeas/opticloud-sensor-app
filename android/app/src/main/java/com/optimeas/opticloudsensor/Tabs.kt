package com.optimeas.opticloudsensor

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource

/** The two tabs of the app: the sensor with the connection, and the favorites. */
@Composable
fun Tabs(favoritesTab: Boolean, select: (favorites: Boolean) -> Unit, content: @Composable (Modifier) -> Unit) {
    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = !favoritesTab,
                    onClick = { select(false) },
                    icon = { Icon(painterResource(R.drawable.ic_status), contentDescription = null) },
                    label = { Text(stringResource(R.string.tab_sensor)) },
                )
                NavigationBarItem(
                    selected = favoritesTab,
                    onClick = { select(true) },
                    icon = { Icon(Star, contentDescription = null) },
                    label = { Text(stringResource(R.string.tab_favorites)) },
                )
            }
        },
    ) { padding ->
        content(Modifier.padding(padding).consumeWindowInsets(padding))
    }
}
