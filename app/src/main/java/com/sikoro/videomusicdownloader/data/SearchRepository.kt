package com.sikoro.videomusicdownloader.data

import com.sikoro.videomusicdownloader.logic.SearchCache
import com.sikoro.videomusicdownloader.logic.SearchEngine
import com.sikoro.videomusicdownloader.logic.SearchQuery
import com.sikoro.videomusicdownloader.model.ProviderId
import com.sikoro.videomusicdownloader.model.SearchResponse
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Runs all enabled free catalogues, filters non-music and merges duplicate tracks. */
class SearchRepository {
    private val cache = SearchCache()

    suspend fun search(query: String, page: Int, enabledSources: List<ProviderId>): SearchResponse {
        val cleanQuery = SearchQuery.clean(query)
        val safePage = SearchQuery.page(page)
        val sources = enabledSources.ifEmpty { ProviderId.entries.toList() }
        val key = SearchQuery.cacheKey(cleanQuery, safePage, sources)
        cache.get<SearchResponse>(key)?.let { return it }

        val results = coroutineScope {
            sources.map { id ->
                async { CatalogSources.search(id, cleanQuery, safePage) }
            }.awaitAll()
        }

        val allTracks = results.flatMap { it.tracks }
        val (deduped, duplicatesRemoved) = SearchEngine.deduplicateByProviderOrder(allTracks, sources)
        val response = SearchResponse(
            query = cleanQuery,
            page = safePage,
            tracks = deduped,
            uncertain = results.flatMap { it.uncertain },
            excluded = results.flatMap { it.excluded },
            statuses = results.map { it.status },
            duplicatesRemoved = duplicatesRemoved
        )
        cache.set(key, response)
        return response
    }

    fun clearCache() = cache.clear()
}
