package com.sola.lights.data

/** La lista con el elemento [index] movido [delta] puestos, sin salirse. */
fun <T> List<T>.moved(index: Int, delta: Int): List<T> {
    if (index !in indices) return this
    val to = (index + delta).coerceIn(0, lastIndex)
    return toMutableList().apply { add(to, removeAt(index)) }
}

/** La lista en el orden de [keys]; lo que no esté en ellas queda al final. */
fun <T> List<T>.inOrder(keys: List<String>, key: (T) -> String): List<T> {
    val place = keys.withIndex().associate { it.value to it.index }
    return sortedBy { place[key(it)] ?: keys.size }
}
