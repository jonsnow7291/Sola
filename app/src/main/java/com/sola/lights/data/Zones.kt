package com.sola.lights.data

/** Las habitaciones que se ofrecen; en este orden salen en el inicio. */
val ROOMS = listOf("Sala", "Cuarto", "Cocina", "Comedor", "Estudio", "Baño", "Pasillo", "Exterior")

private fun roomRank(zone: String) =
    ROOMS.indexOfFirst { it.equals(zone, ignoreCase = true) }.takeIf { it >= 0 } ?: ROOMS.size

/**
 * Las habitaciones en uso, sin repetir por mayúsculas. El orden no depende del de los
 * bombillos, para que las secciones no salten al arrastrar.
 */
fun zones(bulbs: List<BulbConfig>): List<String> =
    bulbs.map { it.zone.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        .sortedBy(::roomRank)

/** Filtrar solo aporta si hay algo que separar. */
fun showZones(bulbs: List<BulbConfig>): Boolean {
    val all = zones(bulbs)
    return all.size > 1 || (all.size == 1 && bulbs.any { it.zone.isBlank() })
}

fun BulbConfig.isIn(zone: String) = this.zone.trim().equals(zone, ignoreCase = true)

/** Una habitación con sus bombillos; [name] null son los que no tienen. */
data class Room<T>(val name: String?, val items: List<T>)

/** Agrupa respetando el orden dentro de cada una; sin habitaciones, un solo grupo. */
fun <T> byRoom(items: List<T>, config: (T) -> BulbConfig): List<Room<T>> {
    val rooms = zones(items.map(config)).map { zone ->
        Room(zone, items.filter { config(it).isIn(zone) })
    }
    val rest = items.filter { config(it).zone.isBlank() }
    return if (rest.isEmpty()) rooms else rooms + Room(null, rest)
}
