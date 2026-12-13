package com.seeker_advisor.core

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

// Serialize requests per key. A cached hit never spends a signed device request.
class MarketCache<T : Any>(private val clock: () -> Long = System::currentTimeMillis) {
    private val locks = Array(32) { Mutex() }
    private val values = ConcurrentHashMap<String, Pair<Long, T>>()
    @Volatile private var generation = 0
    fun clear() { generation++; values.clear() }
    fun peek(key: String) = values[key]?.second
    suspend fun get(key: String, ttl: Long, load: suspend () -> T): T =
        locks[key.hashCode() and 31].withLock {
            values[key]?.let { if (clock() - it.first in 0 until ttl) return@withLock it.second }
            val version = generation
            val data = load()
            if (version == generation) {
                if (values.size >= 96) values.minByOrNull { it.value.first }?.let { values.remove(it.key) }
                values[key] = clock() to data
            }
            data
        }
}
