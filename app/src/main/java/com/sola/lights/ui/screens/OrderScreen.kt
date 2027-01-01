package com.sola.lights.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.sola.lights.scenes.ModeIcons
import com.sola.lights.ui.UiState
import com.sola.lights.ui.theme.uiColor

/** Orden de bombillos y modos; el inicio y el widget lo siguen. */
@Composable
fun OrderScreen(
    state: UiState,
    onBack: () -> Unit,
    onMoveBulb: (String, Int) -> Unit,
    onMoveMode: (String, Int) -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopRow("Ordenar", onBack)
        Heading("Bombillos")
        state.bulbs.forEachIndexed { index, bulb ->
            Movable(
                bulb.config.name,
                icon = { Icon(Icons.Rounded.Lightbulb, contentDescription = null) },
                first = index == 0,
                last = index == state.bulbs.lastIndex,
                onMove = { onMoveBulb(bulb.config.mac, it) },
            )
        }
        Heading("Modos")
        state.modes.forEachIndexed { index, mode ->
            Movable(
                mode.name,
                icon = {
                    Icon(
                        painterResource(ModeIcons.drawable(mode.icon)),
                        contentDescription = null,
                        tint = mode.light().uiColor(),
                    )
                },
                first = index == 0,
                last = index == state.modes.lastIndex,
                onMove = { onMoveMode(mode.id, it) },
            )
        }
    }
}

@Composable
private fun Heading(title: String) {
    Text(
        title,
        Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun Movable(
    name: String,
    icon: @Composable () -> Unit,
    first: Boolean,
    last: Boolean,
    onMove: (Int) -> Unit,
) {
    val haptics = rememberHaptics()
    ListItem(
        headlineContent = { Text(name) },
        leadingContent = icon,
        trailingContent = {
            Row {
                IconButton(onClick = { haptics.click(); onMove(-1) }, enabled = !first) {
                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Subir $name")
                }
                IconButton(onClick = { haptics.click(); onMove(1) }, enabled = !last) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Bajar $name")
                }
            }
        },
    )
}
