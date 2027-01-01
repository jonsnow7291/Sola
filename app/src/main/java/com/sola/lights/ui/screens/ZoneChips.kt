package com.sola.lights.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Todo · Cuarto · Sala. [selected] null es "Todo". */
@Composable
fun ZoneChips(zones: List<String>, selected: String?, onSelect: (String?) -> Unit) {
    val haptics = rememberHaptics()
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        (listOf<String?>(null) + zones).forEach { zone ->
            FilterChip(
                selected = zone == selected,
                onClick = { haptics.click(); onSelect(zone) },
                label = { Text(zone ?: "Todo") },
            )
        }
    }
}
