package com.sola.lights.data

import android.content.Context
import com.sola.lights.protocol.Tone
import com.sola.lights.scenes.WakePlan
import com.sola.lights.transport.GroupState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class BulbRepository(private val context: Context) {
    private fun <T> watch(select: (SolaData) -> T) =
        context.solaStore.data.map(select).distinctUntilChanged()

    private suspend fun edit(change: (SolaData) -> SolaData) {
        context.solaStore.updateData(change)
    }

    val bulbs = watch { it.bulbs }

    val favorites = watch { it.favorites }

    suspend fun saveFavorites(tones: List<Tone>) = edit { it.copy(favorites = tones) }

    /** Último estado conocido del grupo, para el widget. */
    val group = watch { it.group }

    suspend fun saveGroup(state: GroupState) = edit { it.copy(group = state) }

    val modes = watch { it.modes }

    /** Crea el modo o reemplaza el que tenga el mismo id. */
    suspend fun saveMode(mode: Mode) = edit { data ->
        val exists = data.modes.any { it.id == mode.id }
        data.copy(
            modes = if (exists) data.modes.map { if (it.id == mode.id) mode else it }
            else (data.modes + mode).take(Mode.MAX),
        )
    }

    suspend fun removeMode(id: String) = edit { data ->
        data.copy(modes = data.modes.filterNot { it.id == id })
    }

    /** Devuelve los modos de fábrica que se hayan borrado. */
    suspend fun restoreModes() = edit { data ->
        val ids = data.modes.map { it.id }.toSet()
        data.copy(modes = (data.modes + DEFAULT_MODES.filterNot { it.id in ids }).take(Mode.MAX))
    }

    /** Cuándo se apagará todo (milisegundos), o 0 si no hay temporizador. */
    val sleepAt = watch { it.sleepAt }

    suspend fun saveSleepAt(at: Long) = edit { it.copy(sleepAt = at) }

    /** El amanecer programado, o null si está apagado. */
    val wake = watch { it.wake?.toPlan() }

    val softOff = watch { it.softOff }

    suspend fun saveSoftOff(on: Boolean) = edit { it.copy(softOff = on) }

    suspend fun saveWake(plan: WakePlan?) = edit { it.copy(wake = plan?.toData()) }

    suspend fun moveBulb(mac: String, delta: Int) = update { list ->
        list.moved(list.indexOfFirst { it.mac == mac }, delta)
    }

    suspend fun moveMode(id: String, delta: Int) = edit { data ->
        data.copy(modes = data.modes.moved(data.modes.indexOfFirst { it.id == id }, delta))
    }

    suspend fun reorderBulbs(macs: List<String>) = update { list -> list.inOrder(macs) { it.mac } }

    suspend fun reorderModes(ids: List<String>) = edit { data ->
        data.copy(modes = data.modes.inOrder(ids) { it.id })
    }

    suspend fun add(mac: String) = update { list ->
        if (list.any { it.mac == mac }) list
        else list + BulbConfig(mac, "Bombillo ${list.size + 1}")
    }

    suspend fun save(bulb: BulbConfig) = update { list ->
        list.map { if (it.mac == bulb.mac) bulb else it }
    }

    suspend fun remove(mac: String) = update { list -> list.filterNot { it.mac == mac } }

    private suspend fun update(change: (List<BulbConfig>) -> List<BulbConfig>) =
        edit { it.copy(bulbs = change(it.bulbs)) }

    suspend fun exportBackup(): String = Backup.of(context.solaStore.data.first()).encode()

    /** Reemplaza la configuración. Lanza IllegalArgumentException si el texto no sirve. */
    suspend fun importBackup(text: String) {
        val backup = Backup.decode(text)
        edit(backup::applyTo)
    }
}
