import React, { useState } from 'react';
import {
  ArrowDown,
  ArrowUp,
  Heart,
  Play,
  Plus,
  Trash2,
} from 'lucide-react';
import type { DownloadItem, Playlist, Track } from '../types/music';
import { formatDuration } from '../lib/searchEngine';
import { Artwork } from '../components/Artwork';

interface LibraryViewProps {
  favorites: Track[];
  playlists: Playlist[];
  recentlyPlayed: Track[];
  downloads: DownloadItem[];
  onPlayTrack: (track: Track, queue: Track[]) => void;
  onToggleFavorite: (track: Track) => void;
  onCreatePlaylist: (name: string) => void;
  onDeletePlaylist: (playlistId: string) => void;
  onRemoveTrackFromPlaylist: (playlistId: string, trackId: string) => void;
  onMovePlaylistTrack: (playlistId: string, index: number, direction: -1 | 1) => void;
  onOpenOfflineDownload: (item: DownloadItem) => void;
}

export const LibraryView: React.FC<LibraryViewProps> = ({
  favorites,
  playlists,
  recentlyPlayed,
  downloads,
  onPlayTrack,
  onToggleFavorite,
  onCreatePlaylist,
  onDeletePlaylist,
  onRemoveTrackFromPlaylist,
  onMovePlaylistTrack,
  onOpenOfflineDownload,
}) => {
  const [tab, setTab] = useState<'favorites' | 'playlists' | 'recent' | 'downloaded'>('favorites');
  const [selectedPlaylistId, setSelectedPlaylistId] = useState<string | null>(null);
  const [newPlaylistName, setNewPlaylistName] = useState('');
  const [nameError, setNameError] = useState('');

  const completedDownloads = downloads.filter((d) => d.status === 'completed');
  const activePlaylist =
    playlists.find((p) => p.id === selectedPlaylistId) || playlists[0] || null;

  const handleCreate = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = newPlaylistName.trim();
    if (!trimmed) {
      setNameError('Enter a name for the playlist.');
      return;
    }
    onCreatePlaylist(trimmed);
    setNewPlaylistName('');
    setNameError('');
  };

  return (
    <div className="space-y-6 pb-10">
      <div>
        <h1 className="font-display text-2xl sm:text-3xl font-semibold text-[#F3F5F7]">
          Library
        </h1>
        <p className="mt-1 text-sm text-[#8E98AA]">
          Your favorites, custom playlists, listening history, and saved downloads stay stored locally on this device.
        </p>
      </div>

      {/* Tabs */}
      <div
        role="tablist"
        aria-label="Library sections"
        className="inline-flex flex-wrap rounded-lg bg-[#12161E] p-1 border border-white/[0.06]"
      >
        {(
          [
            { id: 'favorites', label: `Favorites (${favorites.length})` },
            { id: 'playlists', label: `Playlists (${playlists.length})` },
            { id: 'recent', label: `Recently played (${recentlyPlayed.length})` },
            { id: 'downloaded', label: `Downloaded (${completedDownloads.length})` },
          ] as const
        ).map((item) => (
          <button
            key={item.id}
            type="button"
            role="tab"
            aria-selected={tab === item.id}
            onClick={() => setTab(item.id)}
            className={`rounded-md px-3.5 py-2 text-xs font-medium transition-colors whitespace-nowrap cursor-pointer ${
              tab === item.id ? 'bg-[#222A38] text-[#F0A500]' : 'text-[#9AA3B2] hover:text-[#F3F5F7]'
            }`}
          >
            {item.label}
          </button>
        ))}
      </div>

      {/* Favorites */}
      {tab === 'favorites' && (
        favorites.length === 0 ? (
          <div className="rounded-xl border border-white/[0.08] bg-[#11151D] py-14 px-6 text-center text-sm text-[#8E98AA]">
            Tap the heart icon on any song in Search to save it to Favorites.
          </div>
        ) : (
          <div className="space-y-3">
            <button
              type="button"
              onClick={() => onPlayTrack(favorites[0], favorites)}
              className="inline-flex h-10 items-center gap-2 rounded-xl bg-[#F0A500] px-4 text-xs font-semibold text-[#0B0D11] hover:bg-[#FFB81C] cursor-pointer"
            >
              <Play className="h-4 w-4" aria-hidden="true" />
              <span>Play all favorites</span>
            </button>
            <ul className="divide-y divide-white/[0.06] overflow-hidden rounded-xl border border-white/[0.08] bg-[#0F131A]">
              {favorites.map((track) => (
                <li key={track.id} className="flex items-center justify-between gap-3 px-4 py-3">
                  <button
                    type="button"
                    onClick={() => onPlayTrack(track, favorites)}
                    className="flex min-w-0 flex-1 items-center gap-3 text-left group cursor-pointer"
                  >
                    <Artwork
                      src={track.artworkUrl}
                      alt={track.title}
                      seed={track.id}
                      kind={track.kind}
                      className="h-11 w-11 rounded-lg"
                    />
                    <div className="min-w-0">
                      <p className="truncate text-sm font-medium text-[#F3F5F7] group-hover:text-[#F0A500]">
                        {track.title}
                      </p>
                      <p className="truncate text-xs text-[#8E98AA]">
                        {track.artist} · {formatDuration(track.durationSec)}
                      </p>
                    </div>
                  </button>
                  <button
                    type="button"
                    onClick={() => onToggleFavorite(track)}
                    aria-label={`Remove ${track.title} from favorites`}
                    className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg text-[#F0A500] hover:bg-[#1B222E] cursor-pointer"
                  >
                    <Heart className="h-4 w-4" fill="currentColor" aria-hidden="true" />
                  </button>
                </li>
              ))}
            </ul>
          </div>
        )
      )}

      {/* Playlists */}
      {tab === 'playlists' && (
        <div className="grid gap-6 lg:grid-cols-[280px_1fr]">
          <div className="space-y-4">
            <form onSubmit={handleCreate} className="space-y-2">
              <label htmlFor="create-playlist-input" className="block text-xs font-medium text-[#B7C0CF]">
                Create playlist
              </label>
              <div className="flex gap-2">
                <input
                  id="create-playlist-input"
                  type="text"
                  value={newPlaylistName}
                  onChange={(e) => {
                    setNewPlaylistName(e.target.value);
                    if (nameError) setNameError('');
                  }}
                  placeholder="Weekend Mbaqanga"
                  className="h-10 flex-1 min-w-0 rounded-lg border border-white/[0.1] bg-[#12161E] px-3 text-xs text-[#F3F5F7] placeholder:text-[#6B7485]"
                />
                <button
                  type="submit"
                  aria-label="Create playlist"
                  className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-[#F0A500] text-[#0B0D11] hover:bg-[#FFB81C] cursor-pointer"
                >
                  <Plus className="h-4 w-4" aria-hidden="true" />
                </button>
              </div>
              {nameError && <p className="text-xs text-[#FCA5A5]">{nameError}</p>}
            </form>

            <div className="divide-y divide-white/[0.06] overflow-hidden rounded-xl border border-white/[0.08] bg-[#0F131A]">
              {playlists.length === 0 ? (
                <p className="p-4 text-xs text-[#7E8799]">
                  No playlists yet. Create your first playlist above.
                </p>
              ) : (
                playlists.map((pl) => {
                  const selected = activePlaylist?.id === pl.id;
                  return (
                    <button
                      key={pl.id}
                      type="button"
                      onClick={() => setSelectedPlaylistId(pl.id)}
                      className={`flex w-full items-center justify-between gap-2 px-4 py-3 text-left transition-colors cursor-pointer ${
                        selected ? 'bg-[#19202C] text-[#F0A500]' : 'hover:bg-[#141922] text-[#F3F5F7]'
                      }`}
                    >
                      <div className="min-w-0">
                        <p className="truncate text-sm font-medium">{pl.name}</p>
                        <p className="font-mono text-[11px] tabular-nums text-[#7E8799]">
                          {pl.tracks.length} {pl.tracks.length === 1 ? 'track' : 'tracks'}
                        </p>
                      </div>
                    </button>
                  );
                })
              )}
            </div>
          </div>

          <div>
            {!activePlaylist ? (
              <div className="rounded-xl border border-white/[0.08] bg-[#11151D] py-14 px-6 text-center text-sm text-[#8E98AA]">
                Select or create a playlist to organize and reorder songs.
              </div>
            ) : (
              <div className="rounded-xl border border-white/[0.08] bg-[#0F131A] overflow-hidden">
                <div className="flex flex-wrap items-center justify-between gap-3 border-b border-white/[0.06] px-5 py-4">
                  <div>
                    <h2 className="font-display text-lg font-semibold text-[#F3F5F7]">
                      {activePlaylist.name}
                    </h2>
                    <p className="font-mono text-xs tabular-nums text-[#7E8799]">
                      {activePlaylist.tracks.length} tracks
                    </p>
                  </div>
                  <div className="flex items-center gap-2">
                    {activePlaylist.tracks.length > 0 && (
                      <button
                        type="button"
                        onClick={() => onPlayTrack(activePlaylist.tracks[0], activePlaylist.tracks)}
                        className="inline-flex h-9 items-center gap-1.5 rounded-lg bg-[#F0A500] px-3.5 text-xs font-semibold text-[#0B0D11] hover:bg-[#FFB81C] cursor-pointer"
                      >
                        <Play className="h-3.5 w-3.5" aria-hidden="true" />
                        <span>Play all</span>
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => onDeletePlaylist(activePlaylist.id)}
                      aria-label={`Delete playlist ${activePlaylist.name}`}
                      className="inline-flex h-9 items-center gap-1.5 rounded-lg border border-white/[0.1] px-3 text-xs font-medium text-[#FCA5A5] hover:bg-[#EF4444]/10 cursor-pointer"
                    >
                      <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>Delete</span>
                    </button>
                  </div>
                </div>

                {activePlaylist.tracks.length === 0 ? (
                  <p className="py-12 px-5 text-center text-sm text-[#7E8799]">
                    Add songs from Search using the playlist icon on any track.
                  </p>
                ) : (
                  <ul className="divide-y divide-white/[0.06]">
                    {activePlaylist.tracks.map((track, idx) => (
                      <li key={`${track.id}-${idx}`} className="flex items-center justify-between gap-3 px-4 py-3">
                        <button
                          type="button"
                          onClick={() => onPlayTrack(track, activePlaylist.tracks)}
                          className="flex min-w-0 flex-1 items-center gap-3 text-left group cursor-pointer"
                        >
                          <span className="font-mono text-xs tabular-nums text-[#6B7485] w-5">
                            {idx + 1}
                          </span>
                          <Artwork
                            src={track.artworkUrl}
                            alt={track.title}
                            seed={track.id}
                            kind={track.kind}
                            className="h-10 w-10 rounded-md"
                          />
                          <div className="min-w-0">
                            <p className="truncate text-sm font-medium text-[#F3F5F7] group-hover:text-[#F0A500]">
                              {track.title}
                            </p>
                            <p className="truncate text-xs text-[#8E98AA]">
                              {track.artist}
                            </p>
                          </div>
                        </button>
                        <div className="flex items-center gap-0.5 shrink-0">
                          <button
                            type="button"
                            disabled={idx === 0}
                            onClick={() => onMovePlaylistTrack(activePlaylist.id, idx, -1)}
                            aria-label={`Move ${track.title} up`}
                            className="inline-flex h-8 w-8 items-center justify-center rounded-lg text-[#9AA3B2] hover:bg-[#1B222E] disabled:opacity-30 cursor-pointer"
                          >
                            <ArrowUp className="h-3.5 w-3.5" aria-hidden="true" />
                          </button>
                          <button
                            type="button"
                            disabled={idx === activePlaylist.tracks.length - 1}
                            onClick={() => onMovePlaylistTrack(activePlaylist.id, idx, 1)}
                            aria-label={`Move ${track.title} down`}
                            className="inline-flex h-8 w-8 items-center justify-center rounded-lg text-[#9AA3B2] hover:bg-[#1B222E] disabled:opacity-30 cursor-pointer"
                          >
                            <ArrowDown className="h-3.5 w-3.5" aria-hidden="true" />
                          </button>
                          <button
                            type="button"
                            onClick={() => onRemoveTrackFromPlaylist(activePlaylist.id, track.id)}
                            aria-label={`Remove ${track.title} from ${activePlaylist.name}`}
                            className="inline-flex h-8 w-8 items-center justify-center rounded-lg text-[#7E8799] hover:bg-[#1B222E] hover:text-[#FCA5A5] cursor-pointer"
                          >
                            <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
                          </button>
                        </div>
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            )}
          </div>
        </div>
      )}

      {/* Recently Played */}
      {tab === 'recent' && (
        recentlyPlayed.length === 0 ? (
          <div className="rounded-xl border border-white/[0.08] bg-[#11151D] py-14 px-6 text-center text-sm text-[#8E98AA]">
            No recently played tracks yet.
          </div>
        ) : (
          <ul className="divide-y divide-white/[0.06] overflow-hidden rounded-xl border border-white/[0.08] bg-[#0F131A]">
            {recentlyPlayed.map((track) => (
              <li key={track.id} className="flex items-center justify-between gap-3 px-4 py-3">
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
                  <div className="min-w-0">
                    <p className="truncate text-sm font-medium text-[#F3F5F7] group-hover:text-[#F0A500]">
                      {track.title}
                    </p>
                    <p className="truncate text-xs text-[#8E98AA]">
                      {track.artist} · {formatDuration(track.durationSec)}
                    </p>
                  </div>
                </button>
              </li>
            ))}
          </ul>
        )
      )}

      {/* Recently Downloaded */}
      {tab === 'downloaded' && (
        completedDownloads.length === 0 ? (
          <div className="rounded-xl border border-white/[0.08] bg-[#11151D] py-14 px-6 text-center text-sm text-[#8E98AA]">
            Downloaded MP3, M4A, and MP4 files appear here for offline playback.
          </div>
        ) : (
          <ul className="divide-y divide-white/[0.06] overflow-hidden rounded-xl border border-white/[0.08] bg-[#0F131A]">
            {completedDownloads.map((item) => (
              <li key={item.id} className="flex items-center justify-between gap-3 px-4 py-3">
                <div className="flex min-w-0 flex-1 items-center gap-3">
                  <Artwork
                    src={item.artworkUrl}
                    alt={item.title}
                    seed={item.trackId}
                    kind={item.option.kind === 'video' ? 'music_video' : 'song'}
                    className="h-11 w-11 rounded-lg"
                  />
                  <div className="min-w-0">
                    <p className="truncate text-sm font-medium text-[#F3F5F7]">
                      {item.title}
                    </p>
                    <p className="truncate text-xs text-[#8E98AA]">
                      {item.artist} · {item.option.qualityLabel}
                    </p>
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => onOpenOfflineDownload(item)}
                  className="inline-flex h-9 items-center gap-1.5 rounded-lg bg-[#1E2532] px-3 text-xs font-medium text-[#F3F5F7] hover:bg-[#283142] cursor-pointer"
                >
                  <Play className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>Play offline</span>
                </button>
              </li>
            ))}
          </ul>
        )
      )}
    </div>
  );
};
