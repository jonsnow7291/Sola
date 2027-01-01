package com.sola.lights.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sola.lights.data.Mode
import com.sola.lights.data.feel
import com.sola.lights.scenes.ModeIcons
import com.sola.lights.ui.theme.uiColor

private val SHAPE = RoundedCornerShape(24.dp)

/** Los modos, cada uno en una celda, y al final la tarjeta para crear otro. */
fun LazyGridScope.modeCards(
    modes: List<Mode>,
    active: String?,
    suggested: String?,
    reorder: Reorder,
    onApply: (Mode) -> Unit,
    onEdit: (String?) -> Unit,
) {
    val size = Modifier.fillMaxWidth().height(144.dp)
    items(modes, key = { "mode:${it.id}" }) { mode ->
        val key = "mode:${mode.id}"
        // La que se arrastra no se anima: sigue al dedo.
        val placement = if (reorder.dragging == key) Modifier else Modifier.animateItem()
        ModeCard(
            mode,
            active = mode.id == active,
            suggested = mode.id == suggested,
            placement.then(reorder.item(key)).then(size).clip(SHAPE),
            onApply = { onApply(mode) },
            onEdit = { onEdit(mode.id) },
        )
    }
    if (modes.size < Mode.MAX) {
        item(key = "new") { NewModeCard(size.clip(SHAPE)) { onEdit(null) } }
    }
}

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
            .background(swatch(light))
            // El marco fuerte sigue al modo en el que están las luces.
            .border(
                if (active) 3.dp else 1.dp,
                if (active) color else color.copy(alpha = 0.25f),
                SHAPE,
            )
            .clickable { haptics.click(); onApply() },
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
