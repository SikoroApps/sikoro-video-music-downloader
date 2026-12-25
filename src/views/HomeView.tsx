import React, { useState } from 'react';
import { ArrowRight, Play, Search } from 'lucide-react';
import type { DownloadItem, NavTab, Track } from '../types/music';
import { formatDuration } from '../lib/searchEngine';
import { Artwork } from '../components/Artwork';

interface HomeViewProps {
  recentSearches: string[];
  recentlyPlayed: Track[];
  downloads: DownloadItem[];
  onSearch: (query: string) => void;
  onPlayTrack: (track: Track, list?: Track[]) => void;
  onNavigate: (tab: NavTab) => void;
}

const POPULAR_SEARCHES = [
  'Mahlathini',
  'Ladysmith Black Mambazo',
  'Miriam Makeba',
  'Hugh Masekela',
  'Soul Brothers',
];

const FEATURED_DISCOVERIES = [
  {
    query: 'Mahlathini',
    title: 'Mahlathini & Mahotella Queens',
    subtitle: 'Classic mbaqanga tracks & archived live video',
    image: '/src/assets/images/cover_mbaqanga_vinyl_1798237775386.jpg',
  },
  {
    query: 'Miriam Makeba',
    title: 'Miriam Makeba',
    subtitle: 'Uploaded songs & official MP4 music videos',
    image: '/src/assets/images/cover_live_stage_1798237775657.jpg',
  },
  {
    query: 'Hugh Masekela',
    title: 'Hugh Masekela',
    subtitle: 'Studio discography & archived brass recordings',
    image: '/src/assets/images/cover_archive_tape_1798237776617.jpg',
  },
];

export const HomeView: React.FC<HomeViewProps> = ({
  recentSearches,
  recentlyPlayed,
  downloads,
  onSearch,
  onPlayTrack,
  onNavigate,
}) => {
  const [input, setInput] = useState('');

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const q = input.trim();
    if (!q) return;
    onSearch(q);
  };

  const recentCompleted = downloads.filter((d) => d.status === 'completed').slice(0, 4);

  return (
    <div className="space-y-10 pb-8">
      {/* Studio editorial hero with prominent search bar */}
      <section className="relative overflow-hidden rounded-2xl border border-white/[0.08] bg-[#12161E]">
        <img
          src="/src/assets/images/sikoro_studio_hero_1798237774614.jpg"
          alt="Studio vinyl turntable and brass microphone"
          className="absolute inset-0 h-full w-full object-cover opacity-55"
        />
        <div
          aria-hidden="true"
          className="absolute inset-0 bg-gradient-to-r from-[#0B0D11]/95 via-[#0B0D11]/80 to-[#0B0D11]/30"
        />

        <div className="relative z-10 px-6 py-10 sm:px-10 sm:py-14 max-w-3xl">
          <h1 className="font-display text-3xl sm:text-5xl font-semibold tracking-tight text-[#F7F8FA] leading-[1.08]">
            Find every uploaded song across five live catalogues
          </h1>
          <p className="mt-4 text-sm sm:text-base text-[#C2CAD6] leading-relaxed max-w-xl">
            Search by artist, song title, album, or music group. Non-music audio such as interviews, speeches, sermons, and podcasts is filtered automatically. Preview tracks before downloading authorized MP3 and 360p MP4 files.
          </p>

          <form onSubmit={handleSubmit} className="mt-7 flex flex-col sm:flex-row gap-2.5">
            <div className="relative flex-1">
              <label htmlFor="home-search-input" className="sr-only">
                Search artist, song title, album, or music group
              </label>
              <Search
                className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-[#8E98AA]"
                aria-hidden="true"
              />
              <input
                id="home-search-input"
                type="search"
                value={input}
                onChange={(e) => setInput(e.target.value)}
                placeholder="Search Mahlathini, song title, album, or group..."
                className="h-12 w-full rounded-xl border border-white/[0.14] bg-[#0B0D11]/90 pl-10 pr-4 text-sm text-[#F3F5F7] placeholder:text-[#7E8799]"
              />
            </div>
            <button
              type="submit"
              className="inline-flex h-12 items-center justify-center gap-2 rounded-xl bg-[#F0A500] px-6 text-sm font-semibold text-[#0B0D11] hover:bg-[#FFB81C] transition-colors whitespace-nowrap shrink-0 cursor-pointer"
            >
              <span>Search Music</span>
              <ArrowRight className="h-4 w-4" aria-hidden="true" />
            </button>
          </form>

          <div className="mt-5 flex flex-wrap items-center gap-x-2 gap-y-2">
            <span className="text-xs text-[#8E98AA] mr-1">Popular:</span>
            {POPULAR_SEARCHES.map((term) => (
              <button
                key={term}
                type="button"
                onClick={() => onSearch(term)}
                className="rounded-lg border border-white/[0.1] bg-[#141922]/85 px-2.5 py-1.5 text-xs font-medium text-[#D1D7E2] hover:border-[#F0A500]/50 hover:text-[#F0A500] transition-colors whitespace-nowrap cursor-pointer"
              >
                {term}
              </button>
            ))}
          </div>
        </div>
      </section>

      {/* Featured catalogues row */}
      <section aria-labelledby="featured-heading">
        <div className="flex items-end justify-between gap-4 mb-4">
          <h2 id="featured-heading" className="font-display text-xl font-semibold text-[#F3F5F7]">
            Featured catalogues
          </h2>
          <button
            type="button"
            onClick={() => onSearch('Mahlathini')}
            className="text-xs font-medium text-[#F0A500] hover:underline whitespace-nowrap shrink-0 cursor-pointer"
          >
            Browse Mahlathini
          </button>
        </div>

        <div className="grid gap-4 md:grid-cols-3">
          {FEATURED_DISCOVERIES.map((item) => (
            <button
              key={item.query}
              type="button"
              onClick={() => onSearch(item.query)}
              className="group flex flex-col overflow-hidden rounded-xl border border-white/[0.08] bg-[#12161E] text-left hover:border-white/[0.18] transition-colors cursor-pointer"
            >
              <div className="aspect-[16/10] w-full overflow-hidden bg-[#181D27]">
                <img
                  src={item.image}
                  alt={item.title}
                  className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-[1.03]"
                />
              </div>
              <div className="p-4">
                <h3 className="font-display text-base font-semibold text-[#F3F5F7]">
                  {item.title}
                </h3>
                <p className="mt-1 text-xs leading-relaxed text-[#8E98AA]">
                  {item.subtitle}
                </p>
              </div>
            </button>
          ))}
        </div>
      </section>

      {/* Recent activity split */}
      <div className="grid gap-8 lg:grid-cols-2">
        {/* Recently played */}
        <section aria-labelledby="recent-played-heading">
          <div className="flex items-center justify-between border-b border-white/[0.07] pb-3">
            <h2 id="recent-played-heading" className="font-display text-lg font-semibold text-[#F3F5F7]">
              Recently played
            </h2>
            {recentlyPlayed.length > 0 && (
              <button
                type="button"
                onClick={() => onNavigate('library')}
                className="text-xs font-medium text-[#9AA3B2] hover:text-[#F0A500] cursor-pointer"
              >
                View library
              </button>
            )}
          </div>
          {recentlyPlayed.length === 0 ? (
            <p className="py-8 text-sm text-[#7E8799]">
              Songs you preview or play offline will appear here for quick replay.
            </p>
          ) : (
            <ul className="divide-y divide-white/[0.06]">
              {recentlyPlayed.slice(0, 5).map((track) => (
                <li key={track.id} className="flex items-center justify-between gap-3 py-3">
                  <button
                    type="button"
                    onClick={() => onPlayTrack(track, recentlyPlayed)}
                    className="flex min-w-0 flex-1 items-center gap-3 text-left group cursor-pointer"
                  >
                    <Artwork
                      src={track.artworkUrl}
                      alt={track.title}
                      seed={track.id}
                      kind={track.kind}
                      className="h-11 w-11 rounded-lg"
                    />
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-sm font-medium text-[#F3F5F7] group-hover:text-[#F0A500] transition-colors">
                        {track.title}
                      </p>
                      <p className="truncate text-xs text-[#8E98AA]">
                        {track.artist} · {formatDuration(track.durationSec)}
                      </p>
                    </div>
                  </button>
                  <button
                    type="button"
                    onClick={() => onPlayTrack(track, recentlyPlayed)}
                    aria-label={`Play ${track.title}`}
                    className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg text-[#9AA3B2] hover:bg-[#1A202C] hover:text-[#F0A500] cursor-pointer"
                  >
                    <Play className="h-4 w-4" aria-hidden="true" />
                  </button>
                </li>
              ))}
            </ul>
          )}
        </section>

        {/* Recent searches & downloads */}
        <section aria-labelledby="recent-downloads-heading">
          <div className="flex items-center justify-between border-b border-white/[0.07] pb-3">
            <h2 id="recent-downloads-heading" className="font-display text-lg font-semibold text-[#F3F5F7]">
              Recent downloads
            </h2>
            <button
              type="button"
              onClick={() => onNavigate('downloads')}
              className="text-xs font-medium text-[#9AA3B2] hover:text-[#F0A500] cursor-pointer"
            >
              Open downloads
            </button>
          </div>
          {recentCompleted.length === 0 ? (
            <div className="py-8 space-y-4">
              <p className="text-sm text-[#7E8799]">
                No downloaded files saved yet. Start a search to preview and save authorized MP3 or 360p MP4 tracks locally.
              </p>
              {recentSearches.length > 0 && (
                <div>
                  <p className="text-xs font-medium text-[#8E98AA] mb-2">Recent searches</p>
                  <div className="flex flex-wrap gap-2">
                    {recentSearches.map((q) => (
                      <button
                        key={q}
                        type="button"
                        onClick={() => onSearch(q)}
                        className="rounded-lg border border-white/[0.08] px-2.5 py-1 text-xs text-[#C2CAD6] hover:border-[#F0A500]/40 hover:text-[#F0A500] cursor-pointer"
                      >
                        {q}
                      </button>
                    ))}
                  </div>
                </div>
              )}
            </div>
          ) : (
            <ul className="divide-y divide-white/[0.06]">
              {recentCompleted.map((dl) => (
                <li key={dl.id} className="flex items-center gap-3 py-3">
                  <Artwork
                    src={dl.artworkUrl}
                    alt={dl.title}
                    seed={dl.trackId}
                    kind={dl.option.kind === 'video' ? 'music_video' : 'song'}
                    className="h-11 w-11 rounded-lg"
                  />
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm font-medium text-[#F3F5F7]">
                      {dl.title}
                    </p>
                    <p className="truncate text-xs text-[#8E98AA]">
                      {dl.artist} · {dl.option.qualityLabel}
                    </p>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </div>
  );
};
