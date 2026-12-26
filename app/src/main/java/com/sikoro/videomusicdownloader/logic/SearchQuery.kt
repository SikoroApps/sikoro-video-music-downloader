package com.sikoro.videomusicdownloader.logic

import com.sikoro.videomusicdownloader.model.ProviderId

/** Search query handling shared by the UI and the catalogue clients. */
object SearchQuery {
    const val MAX_QUERY_LENGTH = 120
    const val MIN_PAGE = 1
    const val MAX_PAGE = 15

    fun clean(raw: String?): String =
        (raw ?: "").trim().replace(Regex("\\s+"), " ").take(MAX_QUERY_LENGTH)

    fun isValid(raw: String?): Boolean = clean(raw).isNotEmpty()

    fun page(raw: Int?): Int = (raw ?: MIN_PAGE).coerceIn(MIN_PAGE, MAX_PAGE)

    fun cacheKey(query: String, page: Int, sources: List<ProviderId>): String {
        val sourcePart = sources.map { it.name.lowercase() }.sorted().joinToString(",")
        return "${clean(query).lowercase()}::p${page(raw = page)}::$sourcePart"
    }

    fun archiveLuceneQuery(raw: String): String {
        val safe = clean(raw)
            .replace(Regex("[()\\[\\]{}^~*:\\\\\"]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return "(title:($safe) OR creator:($safe) OR subject:($safe)) AND mediatype:(audio OR movies)"
    }
}

/** Small bounded TTL cache for search responses. */
class SearchCache(private val ttlMillis: Long = 5 * 60 * 1000L, private val maxEntries: Int = 20) {
    private data class Entry(val expiresAt: Long, val value: Any)

    private val entries = object : LinkedHashMap<String, Entry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean =
            size > maxEntries
    }

    @Synchronized
    fun <T> get(key: String, now: Long = System.currentTimeMillis()): T? {
        val entry = entries[key] ?: return null
        if (now > entry.expiresAt) {
            entries.remove(key)
            return null
        }
        @Suppress("UNCHECKED_CAST")
        return entry.value as T
    }

    @Synchronized
    fun set(key: String, value: Any, now: Long = System.currentTimeMillis()) {
        entries[key] = Entry(now + ttlMillis, value)
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }

    @Synchronized
    fun size(): Int = entries.size
}
