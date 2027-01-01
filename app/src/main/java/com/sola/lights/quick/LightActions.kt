package com.sola.lights.quick

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.TileService
import androidx.glance.appwidget.updateAll
import com.sola.lights.data.BulbRepository
import com.sola.lights.protocol.Tone
import com.sola.lights.transport.GroupState
import com.sola.lights.transport.LightGroup
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface Command {
    data class Toggle(val fallbackOn: Boolean) : Command
    data object On : Command
    data object Off : Command
    /** Aplica la primera escena de favoritos. */
    data object Scene : Command
    data class Apply(val tone: Tone) : Command
    data object Refresh : Command
}

/** Órdenes a todo el grupo desde fuera de la app: botón rápido, widget y accesos directos. */
object LightActions {
    private val lock = Mutex()

    /** null si no hay bombillos. */
    suspend fun run(context: Context, command: Command): GroupState? = lock.withLock {
        val app = context.applicationContext
        val repository = BulbRepository(app)
        val bulbs = repository.bulbs.first()
        if (bulbs.isEmpty()) return@withLock null
        val group = LightGroup(app, bulbs, repository.softOff.first())
        val state = when (command) {
            is Command.Toggle -> group.toggle(command.fallbackOn)
            Command.On -> group.setAll(true)
            Command.Off -> group.setAll(false)
            Command.Scene -> repository.favorites.first().firstOrNull()
                ?.let { group.apply(it) } ?: group.setAll(true)
            is Command.Apply -> group.apply(command.tone)
            Command.Refresh -> group.read()
        }
        // Si nadie respondió se conserva cuántos estaban encendidos.
        val saved = if (state.reachable == 0) {
            val last = repository.group.first()
            state.copy(on = last?.on ?: 0, lit = last?.lit.orEmpty())
        } else {
            state
        }
        publish(app, saved)
        state
    }

    /** Guarda el estado y refresca el widget y el botón rápido. */
    suspend fun publish(context: Context, state: GroupState) {
        BulbRepository(context).saveGroup(state)
        LightsWidget().updateAll(context)
        TileService.requestListeningState(context, ComponentName(context, LightsTileService::class.java))
    }
}
