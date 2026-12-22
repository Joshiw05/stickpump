package de.gymtracker.data

import java.util.concurrent.ConcurrentHashMap

actual class ConcurrentCache<K : Any, V : Any> {
    private val map = ConcurrentHashMap<K, V>()
    actual fun getOrPut(key: K, create: () -> V): V = map.getOrPut(key, create)
}
