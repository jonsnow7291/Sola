package com.sola.lights.quick

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.sola.lights.data.BulbRepository
import com.sola.lights.transport.GroupState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Botón de Ajustes rápidos para todas las luces. No pide desbloquear: es a
 * propósito, para apagar la luz sin abrir nada.
 */
class LightsTileService : TileService() {

    override fun onStartListening() {
        scope.launch {
            val repository = BulbRepository(applicationContext)
            show(repository.group.first())
            // Solo por Wi-Fi; publica y vuelve a llamar aquí si algo cambió.
            if (System.currentTimeMillis() - lastRefresh > REFRESH_EVERY_MS) {
                lastRefresh = System.currentTimeMillis()
                LightActions.run(applicationContext, Command.Refresh)
            }
        }
    }

    override fun onClick() {
        val wasOn = qsTile?.state == Tile.STATE_ACTIVE
        // Respuesta inmediata; después se corrige con lo que pase de verdad.
        paint(if (wasOn) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE, "Enviando…")
        scope.launch {
            show(LightActions.run(applicationContext, Command.Toggle(fallbackOn = !wasOn)))
        }
    }

    private fun show(state: GroupState?) {
        if (state == null) {
            paint(Tile.STATE_INACTIVE, "Todas las luces")
        } else {
            val tileState = if (state.on > 0) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            paint(tileState, describe(state))
        }
    }

    private fun paint(tileState: Int, subtitle: String) {
        val tile = qsTile ?: return
        tile.state = tileState
        tile.subtitle = subtitle
        tile.updateTile()
    }

    private companion object {
        const val REFRESH_EVERY_MS = 5_000L
        var lastRefresh = 0L
        // Sobrevive al servicio: la orden termina aunque se cierre el panel.
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    }
}

internal fun describe(state: GroupState) =
    if (state.reachable == 0) "Sin conexión" else "${state.on} de ${state.total} encendidas"
