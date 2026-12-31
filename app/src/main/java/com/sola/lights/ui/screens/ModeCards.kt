package com.sola.lights.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sola.lights.data.Mode
import com.sola.lights.data.feel
import com.sola.lights.scenes.ModeIcons
import com.sola.lights.ui.theme.uiColor

private val SHAPE = RoundedCornerShape(24.dp)

/** Los modos en dos columnas, y al final la tarjeta para crear otro. */
fun LazyListScope.modeCards(
    modes: List<Mode>,
    active: String?,
    suggested: String?,
    onApply: (Mode) -> Unit,
    onEdit: (String?) -> Unit,
) {
    // null es la tarjeta de "Nuevo modo".
    val cells: List<Mode?> = if (modes.size < Mode.MAX) modes + null else modes
    items(cells.chunked(2)) { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            pair.forEach { mode ->
                val modifier = Modifier.weight(1f).height(144.dp).clip(SHAPE)
                if (mode == null) NewModeCard(modifier) { onEdit(null) }
                else ModeCard(
                    mode,
                    active = mode.id == active,
                    suggested = mode.id == suggested,
                    modifier,
                    onApply = { onApply(mode) },
                    onEdit = { onEdit(mode.id) },
                )
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ModeCard(
    mode: Mode,
    active: Boolean,
    suggested: Boolean,
    modifier: Modifier,
    onApply: () -> Unit,
    onEdit: () -> Unit,
) {
    val haptics = rememberHaptics()
    val light = mode.light()
    val color = light.uiColor()
    val surface = MaterialTheme.colorScheme.surfaceContainer
    Box(
        modifier
            .background(surface)
            .background(Brush.linearGradient(listOf(color.copy(alpha = 0.30f), surface.copy(alpha = 0f))))
            // El marco fuerte sigue al modo en el que están las luces.
            .border(
                if (active) 3.dp else 1.dp,
                if (active) color else color.copy(alpha = 0.25f),
                SHAPE,
            )
            .combinedClickable(onClick = { haptics.click(); onApply() }, onLongClick = onEdit),
    ) {
        // Imagen grande de fondo, del color de la luz.
        Icon(
            painterResource(ModeIcons.drawable(mode.icon)),
            contentDescription = null,
            Modifier.align(Alignment.TopStart).padding(16.dp).size(52.dp),
            tint = color,
        )
        IconButton(onClick = onEdit, Modifier.align(Alignment.TopEnd)) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "Editar ${mode.name}")
        }
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            if (active || suggested) {
                Text(
                    if (active) "Activo" else "Para ahora",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                mode.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                feel(mode.light()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun NewModeCard(modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, SHAPE)
            .clickable(onClick = onClick)
            .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.Add, contentDescription = null, Modifier.size(32.dp))
        Text("Nuevo modo", style = MaterialTheme.typography.labelLarge)
    }
}
