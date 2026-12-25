import React, { useMemo, useState } from 'react';
import {
  AlertCircle,
  ChevronDown,
  ChevronUp,
  Loader2,
  Search,
  ShieldCheck,
  SlidersHorizontal,
} from 'lucide-react';
import type {
  DownloadItem,
  DurationBucket,
  FilterOptions,
  FormatOption,
  ProviderId,
  ProviderStatus,
  SortKey,
  Track,
} from '../types/music';
import {
  PROVIDER_LABELS,
  filterTracks,
  sortTracks,
} from '../lib/searchEngine';
import { TrackRow } from '../components/TrackRow';

interface SearchViewProps {
  query: string;
  isSearching: boolean;
  isLoadingMore: boolean;
  error: string | null;
  tracks: Track[];
  uncertain: Track[];
  excluded: Track[];
  sources: ProviderStatus[];
  totalReportedAcrossSources: number;
  duplicatesRemoved: number;
  hasMoreAnySource: boolean;
  currentTrackId: string | null;
  isPlaying: boolean;
  currentTime: number;
  duration: number;
  favoriteIds: Set<string>;
  downloads: DownloadItem[];
  reportedTrackIds: Set<string>;
  onSearch: (query: string) => void;
  onLoadMore: () => void;
  onPreview: (track: Track, list: Track[]) => void;
  onStop: () => void;
  onSeek: (time: number) => void;
  onDownload: (track: Track, option: FormatOption) => void;
  onToggleFavorite: (track: Track) => void;
  onOpenPlaylistModal: (track: Track) => void;
  onOpenReportModal: (track: Track) => void;
  onOpenVideo: (track: Track, option?: FormatOption) => void;
}

const DEFAULT_FILTERS: FilterOptions = {
  kind: 'all',
  availability: 'all',
  source: 'all',
  genre: 'all',
  duration: 'all',
  searchWithin: '',
};

export const SearchView: React.FC<SearchViewProps> = ({
  query,
  isSearching,
  isLoadingMore,
  error,
  tracks,
  uncertain,
  excluded,
  sources,
  totalReportedAcrossSources,
  duplicatesRemoved,
  hasMoreAnySource,
  currentTrackId,
  isPlaying,
  currentTime,
  duration,
  favoriteIds,
  downloads,
  reportedTrackIds,
  onSearch,
  onLoadMore,
  onPreview,
  onStop,
  onSeek,
  onDownload,
  onToggleFavorite,
  onOpenPlaylistModal,
  onOpenReportModal,
  onOpenVideo,
}) => {
  const [input, setInput] = useState(query);
  const [filters, setFilters] = useState<FilterOptions>(DEFAULT_FILTERS);
  const [sortKey, setSortKey] = useState<SortKey>('relevance');
  const [showCoverageDetails, setShowCoverageDetails] = useState(false);
  const [showFilteredOut, setShowFilteredOut] = useState(false);
  const [showMobileFilters, setShowMobileFilters] = useState(false);

  // Sync input when external quick-search triggers
  React.useEffect(() => {
    setInput(query);
  }, [query]);

  const genres = useMemo(() => {
    const set = new Set<string>();
    for (const t of tracks) {
      if (t.genre && t.genre.length <= 36) set.add(t.genre);
    }
    return Array.from(set).sort((a, b) => a.localeCompare(b));
  }, [tracks]);

  const visibleTracks = useMemo(() => {
    const notReported = tracks.filter((t) => !reportedTrackIds.has(t.id));
    const filtered = filterTracks(notReported, filters);
    return sortTracks(filtered, sortKey, query);
  }, [tracks, reportedTrackIds, filters, sortKey, query]);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const q = input.trim();
    if (!q) return;
    setFilters(DEFAULT_FILTERS);
    onSearch(q);
  };

  const completedCount = sources.filter((s) => s.status === 'complete').length;
  const unavailableSources = sources.filter(
    (s) => s.status === 'unavailable' || s.status === 'error' || s.status === 'rate_limited'
  );

  return (
    <div className="space-y-4 sm:space-y-6 pb-10">
      {/* Header & search input */}
      <div className="space-y-3 sm:space-y-4">
        <div>
          <h1 className="font-display text-2xl sm:text-3xl font-semibold text-[#F3F5F7]">
            Music search
          </h1>
          <p className="hidden sm:block mt-1 text-sm text-[#8E98AA]">
            Searches connected public music catalogues with pagination, cross-source deduplication, and music-only filtering.
          </p>
        </div>

        <form onSubmit={handleSubmit} className="flex flex-row gap-2">
          <div className="relative flex-1 min-w-0">
            <label htmlFor="search-view-input" className="sr-only">
              Search artist, song title, album, or keywords
            </label>
            <Search
              className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[#8E98AA]"
              aria-hidden="true"
            />
            <input
              id="search-view-input"
              type="search"
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder="Search artist, song, album, or group..."
              className="h-11 w-full rounded-xl border border-white/[0.12] bg-[#12161E] pl-9 pr-3 text-sm text-[#F3F5F7] placeholder:text-[#7E8799]"
            />
          </div>
          <button
            type="submit"
            disabled={isSearching}
            className="inline-flex h-11 items-center justify-center gap-1.5 rounded-xl bg-[#F0A500] px-4 sm:px-5 text-sm font-semibold text-[#0B0D11] hover:bg-[#FFB81C] disabled:opacity-60 transition-colors whitespace-nowrap shrink-0 cursor-pointer"
          >
            {isSearching && <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />}
            <span>{isSearching ? 'Searching' : 'Search'}</span>
          </button>
        </form>
      </div>

      {/* Error banner */}
      {error && (
        <div
          role="alert"
          className="flex items-start gap-3 rounded-xl border border-[#EF4444]/30 bg-[#EF4444]/10 p-4 text-sm text-[#FCA5A5]"
        >
          <AlertCircle className="h-5 w-5 shrink-0 mt-0.5" aria-hidden="true" />
          <div>
            <p className="font-medium text-[#FEE2E2]">Search request failed</p>
            <p className="mt-0.5 text-xs">{error}</p>
          </div>
        </div>
      )}

      {/* Source coverage summary bar */}
      {sources.length > 0 && (
        <section
          aria-label="Catalogue coverage"
          className="rounded-xl border border-white/[0.08] bg-[#11151D]"
        >
          <div className="flex flex-wrap items-center justify-between gap-2 px-3.5 py-2.5 sm:px-4 sm:py-3">
            <div className="flex flex-wrap items-center gap-x-2.5 gap-y-1 text-xs text-[#9BA4B5]">
              <span className="font-mono tabular-nums text-[#F3F5F7] font-medium">
                {tracks.length} songs
              </span>
              <span aria-hidden="true">·</span>
              <span className="font-mono tabular-nums">
                {duplicatesRemoved} merged
              </span>
              <span aria-hidden="true">·</span>
              <span className="inline-flex items-center gap-1 text-[#34D399]">
                <ShieldCheck className="h-3.5 w-3.5" aria-hidden="true" />
                {excluded.length} excluded
              </span>
              <span className="hidden sm:inline" aria-hidden="true">·</span>
              <span className="hidden sm:inline font-mono tabular-nums">
                {totalReportedAcrossSources.toLocaleString()} reported
              </span>
              <span className="hidden sm:inline" aria-hidden="true">·</span>
              <span className="hidden sm:inline">
                {completedCount}/{sources.length} sources done
              </span>
            </div>
            <div className="flex items-center gap-2.5">
              {excluded.length + uncertain.length > 0 && (
                <button
                  type="button"
                  onClick={() => setShowFilteredOut((v) => !v)}
                  className="text-xs font-medium text-[#9AA3B2] hover:text-[#F3F5F7] cursor-pointer whitespace-nowrap"
                >
                  {showFilteredOut
                    ? 'Hide filtered'
                    : `Filtered (${excluded.length + uncertain.length})`}
                </button>
              )}
              <button
                type="button"
                onClick={() => setShowCoverageDetails((v) => !v)}
                aria-expanded={showCoverageDetails}
                className="inline-flex items-center gap-1 text-xs font-medium text-[#F0A500] hover:underline cursor-pointer whitespace-nowrap"
              >
                <span>{showCoverageDetails ? 'Hide sources' : 'Sources'}</span>
                {showCoverageDetails ? (
                  <ChevronUp className="h-3.5 w-3.5" aria-hidden="true" />
                ) : (
                  <ChevronDown className="h-3.5 w-3.5" aria-hidden="true" />
                )}
              </button>
            </div>
          </div>

          {unavailableSources.length > 0 && !showCoverageDetails && (
            <div className="hidden sm:block border-t border-white/[0.06] px-4 py-2 text-xs text-[#9AA3B2]">
              Unavailable or limited:{' '}
              {unavailableSources
                .map((s) => `${s.shortName}${s.message ? ` (${s.message})` : ''}`)
                .join(' · ')}
            </div>
          )}

          {showCoverageDetails && (
            <div className="border-t border-white/[0.06] px-4 py-3 grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
              {sources.map((src) => (
                <div
                  key={src.id}
                  className="rounded-lg border border-white/[0.06] bg-[#0D1016] p-3 text-xs"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-medium text-[#F3F5F7]">{src.name}</span>
                    <span
                      className={`font-mono text-[11px] ${
                        src.status === 'complete'
                          ? 'text-[#34D399]'
                          : src.status === 'searching'
                          ? 'text-[#F0A500]'
                          : 'text-[#F59E0B]'
                      }`}
                    >
                      {src.status === 'complete'
                        ? 'Done'
                        : src.status === 'searching'
                        ? 'Searching'
                        : src.status === 'rate_limited'
                        ? 'Rate limited'
                        : src.status === 'unavailable'
                        ? 'Unavailable'
                        : 'Error'}
                    </span>
                  </div>
                  <p className="mt-1 text-[#7E8799] leading-relaxed">{src.description}</p>
                  <div className="mt-2 font-mono tabular-nums text-[#B7C0CF]">
                    {src.acceptedMusic} music
                    {src.totalReported !== null ? ` / ${src.totalReported.toLocaleString()} total` : ''}
                    {src.excludedCount > 0 ? ` · ${src.excludedCount} excluded` : ''}
                    {src.uncertainCount > 0 ? ` · ${src.uncertainCount} uncertain` : ''}
                  </div>
                  {src.message && (
                    <p className="mt-1 text-[11px] text-[#E5B85B]">{src.message}</p>
                  )}
                </div>
              ))}
              <p className="sm:col-span-2 lg:col-span-3 text-[11px] text-[#7E8799]">
                Coverage honesty: Sikoro searches the connected catalogues listed above, not the entire internet. Commercial catalogue entries list preview clips or metadata only and never pretend to offer unauthorized full downloads.
              </p>
            </div>
          )}

          {showFilteredOut && excluded.length + uncertain.length > 0 && (
            <div className="border-t border-white/[0.06] px-4 py-3 max-h-60 overflow-y-auto">
              <p className="text-xs font-medium text-[#B7C0CF] mb-2">
                Items automatically held back from confirmed songs
              </p>
              <ul className="divide-y divide-white/[0.05] text-xs">
                {[...excluded, ...uncertain].map((item) => (
                  <li key={item.id} className="py-2 flex flex-wrap items-baseline justify-between gap-2">
                    <span className="text-[#D1D7E2]">
                      {item.title}
                      <span className="mx-1.5 text-[#5D6778]">·</span>
                      <span className="text-[#8E98AA]">{PROVIDER_LABELS[item.primarySource]}</span>
                    </span>
                    <span
                      className={
                        item.classification === 'excluded_non_music'
                          ? 'text-[#FCA5A5]'
                          : 'text-[#FCD34D]'
                      }
                    >
                      {item.classificationReasons[0] || item.classification}
                    </span>
                  </li>
                ))}
              </ul>
            </div>
          )}
        </section>
      )}

      {/* Filter & Sort toolbar */}
      {tracks.length > 0 && (
        <div className="space-y-3 border-b border-white/[0.07] pb-3.5 sm:pb-4">
          <div className="flex items-center justify-between gap-2">
            {/* Kind segmented control */}
            <div className="inline-flex rounded-lg bg-[#12161E] p-1 border border-white/[0.06]" role="group" aria-label="Media type filter">
              {(
                [
                  { id: 'all', label: 'All' },
                  { id: 'song', label: 'Songs' },
                  { id: 'music_video', label: 'Videos' },
                ] as const
              ).map((tab) => (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => setFilters((f) => ({ ...f, kind: tab.id }))}
                  aria-pressed={filters.kind === tab.id}
                  className={`rounded-md px-3 py-1.5 text-xs font-medium transition-colors whitespace-nowrap cursor-pointer ${
                    filters.kind === tab.id
                      ? 'bg-[#222A38] text-[#F0A500]'
                      : 'text-[#9AA3B2] hover:text-[#F3F5F7]'
                  }`}
                >
                  {tab.label}
                </button>
              ))}
            </div>

            <button
              type="button"
              onClick={() => setShowMobileFilters((v) => !v)}
              aria-expanded={showMobileFilters}
              className="sm:hidden inline-flex h-9 items-center gap-1.5 rounded-lg border border-white/[0.1] bg-[#12161E] px-3 text-xs font-medium text-[#D1D7E2] cursor-pointer whitespace-nowrap"
            >
              <SlidersHorizontal className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{showMobileFilters ? 'Hide filters' : 'Filters'}</span>
            </button>

            <div className="hidden sm:flex sm:items-center sm:gap-2">
              <label className="sr-only" htmlFor="sort-select-desktop">
                Sort results
              </label>
              <select
                id="sort-select-desktop"
                value={sortKey}
                onChange={(e) => setSortKey(e.target.value as SortKey)}
                className="h-9 rounded-lg border border-white/[0.08] bg-[#12161E] px-2.5 text-xs text-[#F3F5F7]"
              >
                <option value="relevance">Sort: Relevance</option>
                <option value="title">Sort: Song title</option>
                <option value="artist">Sort: Artist</option>
                <option value="album">Sort: Album</option>
                <option value="releaseDate">Sort: Release date</option>
                <option value="duration">Sort: Duration</option>
              </select>
            </div>
          </div>

          <div
            className={`${
              showMobileFilters ? 'flex' : 'hidden'
            } sm:flex flex-wrap items-center gap-2`}
          >
            <label className="sr-only" htmlFor="filter-availability">
              Availability filter
            </label>
            <select
              id="filter-availability"
              value={filters.availability}
              onChange={(e) =>
                setFilters((f) => ({
                  ...f,
                  availability: e.target.value as FilterOptions['availability'],
                }))
              }
              className="h-9 rounded-lg border border-white/[0.08] bg-[#12161E] px-2.5 text-xs text-[#D1D7E2]"
            >
              <option value="all">All availability</option>
              <option value="downloadable_audio">Downloadable audio</option>
              <option value="downloadable_video">Downloadable MP4 video</option>
              <option value="preview_only">Has playable preview</option>
              <option value="metadata_only">Metadata index only</option>
            </select>

            <label className="sr-only" htmlFor="filter-source">
              Source filter
            </label>
            <select
              id="filter-source"
              value={filters.source}
              onChange={(e) =>
                setFilters((f) => ({ ...f, source: e.target.value as 'all' | ProviderId }))
              }
              className="h-9 rounded-lg border border-white/[0.08] bg-[#12161E] px-2.5 text-xs text-[#D1D7E2]"
            >
              <option value="all">All sources</option>
              {(Object.keys(PROVIDER_LABELS) as ProviderId[]).map((id) => (
                <option key={id} value={id}>
                  {PROVIDER_LABELS[id]}
                </option>
              ))}
            </select>

            {genres.length > 0 && (
              <>
                <label className="sr-only" htmlFor="filter-genre">
                  Genre filter
                </label>
                <select
                  id="filter-genre"
                  value={filters.genre}
                  onChange={(e) => setFilters((f) => ({ ...f, genre: e.target.value }))}
                  className="h-9 rounded-lg border border-white/[0.08] bg-[#12161E] px-2.5 text-xs text-[#D1D7E2] max-w-[160px]"
                >
                  <option value="all">All genres</option>
                  {genres.map((g) => (
                    <option key={g} value={g}>
                      {g}
                    </option>
                  ))}
                </select>
              </>
            )}

            <label className="sr-only" htmlFor="filter-duration">
              Duration filter
            </label>
            <select
              id="filter-duration"
              value={filters.duration}
              onChange={(e) =>
                setFilters((f) => ({ ...f, duration: e.target.value as DurationBucket }))
              }
              className="h-9 rounded-lg border border-white/[0.08] bg-[#12161E] px-2.5 text-xs text-[#D1D7E2]"
            >
              <option value="all">Any length</option>
              <option value="short">Short (&lt; 2m)</option>
              <option value="medium">Standard (2–5m)</option>
              <option value="long">Long (&gt; 5m)</option>
            </select>

            <label className="sr-only" htmlFor="sort-select-mobile">
              Sort results
            </label>
            <select
              id="sort-select-mobile"
              value={sortKey}
              onChange={(e) => setSortKey(e.target.value as SortKey)}
              className="sm:hidden h-9 rounded-lg border border-white/[0.08] bg-[#12161E] px-2.5 text-xs text-[#F3F5F7]"
            >
              <option value="relevance">Sort: Relevance</option>
              <option value="title">Sort: Song title</option>
              <option value="artist">Sort: Artist</option>
              <option value="album">Sort: Album</option>
              <option value="releaseDate">Sort: Release date</option>
              <option value="duration">Sort: Duration</option>
            </select>

            <input
              type="search"
              value={filters.searchWithin}
              onChange={(e) => setFilters((f) => ({ ...f, searchWithin: e.target.value }))}
              placeholder="Filter within results..."
              aria-label="Filter within current search results"
              className="h-9 w-full sm:w-56 sm:ml-auto rounded-lg border border-white/[0.08] bg-[#0D1016] px-3 text-xs text-[#F3F5F7] placeholder:text-[#6B7485]"
            />
          </div>
        </div>
      )}

      {/* Results list / Loading / Empty states */}
      {isSearching && tracks.length === 0 ? (
        <div className="space-y-3" aria-label="Loading search results">
          {Array.from({ length: 6 }).map((_, i) => (
            <div
              key={i}
              className="h-[84px] rounded-lg border border-white/[0.05] bg-[#12161E] animate-pulse"
            />
          ))}
        </div>
      ) : !query ? (
        <div className="rounded-xl border border-white/[0.08] bg-[#11151D] py-16 px-6 text-center">
          <h2 className="font-display text-lg font-semibold text-[#F3F5F7]">
            Search connected music catalogues
          </h2>
          <p className="mt-2 text-sm text-[#8E98AA] max-w-md mx-auto">
            Enter an artist name, song title, album, or music group above. Try searching for Mahlathini to see all matching tracks, featured credits, and music videos.
          </p>
          <div className="mt-5 flex flex-wrap justify-center gap-2">
            {['Mahlathini', 'Miriam Makeba', 'Hugh Masekela', 'Soul Brothers'].map((term) => (
              <button
                key={term}
                type="button"
                onClick={() => onSearch(term)}
                className="rounded-lg bg-[#1C222E] px-3.5 py-2 text-xs font-medium text-[#F3F5F7] hover:bg-[#262F40] cursor-pointer"
              >
                Search {term}
              </button>
            ))}
          </div>
        </div>
      ) : visibleTracks.length === 0 ? (
        <div className="rounded-xl border border-white/[0.08] bg-[#11151D] py-12 px-6 text-center">
          <h2 className="font-display text-base font-semibold text-[#F3F5F7]">
            No matching music tracks found
          </h2>
          <p className="mt-1.5 text-sm text-[#8E98AA]">
            Try clearing your active filters or searching with a broader artist or song title.
          </p>
          <button
            type="button"
            onClick={() => setFilters(DEFAULT_FILTERS)}
            className="mt-4 h-9 rounded-lg border border-white/[0.12] px-4 text-xs font-medium text-[#F3F5F7] hover:bg-[#1B222E] cursor-pointer"
          >
            Reset filters
          </button>
        </div>
      ) : (
        <div className="overflow-hidden rounded-xl border border-white/[0.08] bg-[#0F131A]">
          {visibleTracks.map((track) => (
            <TrackRow
              key={track.id}
              track={track}
              isCurrentTrack={currentTrackId === track.id}
              isPlaying={isPlaying}
              currentTime={currentTime}
              duration={duration}
              isFavorite={favoriteIds.has(track.id)}
              downloadsForTrack={downloads.filter((d) => d.trackId === track.id)}
              onPreview={(t) => onPreview(t, visibleTracks)}
              onStop={onStop}
              onSeek={onSeek}
              onDownload={onDownload}
              onToggleFavorite={onToggleFavorite}
              onOpenPlaylistModal={onOpenPlaylistModal}
              onOpenReportModal={onOpenReportModal}
              onOpenVideo={onOpenVideo}
            />
          ))}
        </div>
      )}

      {/* Load more pages button */}
      {hasMoreAnySource && tracks.length > 0 && (
        <div className="flex flex-col items-center gap-2 pt-2">
          <button
            type="button"
            onClick={onLoadMore}
            disabled={isLoadingMore}
            className="inline-flex h-11 items-center gap-2 rounded-xl border border-white/[0.12] bg-[#141922] px-6 text-sm font-medium text-[#F3F5F7] hover:border-[#F0A500]/50 hover:text-[#F0A500] disabled:opacity-60 transition-colors cursor-pointer"
          >
            {isLoadingMore && <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />}
            <span>{isLoadingMore ? 'Loading next page...' : 'Load more results from connected sources'}</span>
          </button>
          <p className="text-xs text-[#7E8799]">
            Retrieves additional paginated batches from sources with remaining results.
          </p>
        </div>
      )}
    </div>
  );
};
