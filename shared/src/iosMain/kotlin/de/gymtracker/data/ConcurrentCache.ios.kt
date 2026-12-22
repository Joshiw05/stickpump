package de.gymtracker.data

import platform.Foundation.NSRecursiveLock

actual class ConcurrentCache<K : Any, V : Any> {
    private val lock = NSRecursiveLock()
    private val map = HashMap<K, V>()

    actual fun getOrPut(key: K, create: () -> V): V {
        lock.lock()
        try {
            return map.getOrPut(key, create)
        } finally {
            lock.unlock()
        }
    }
}
