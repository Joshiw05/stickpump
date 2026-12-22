package de.gymtracker.data

/** Zwischenspeicher, den mehrere Threads gleichzeitig nutzen dürfen. */
expect class ConcurrentCache<K : Any, V : Any>() {
    fun getOrPut(key: K, create: () -> V): V
}
