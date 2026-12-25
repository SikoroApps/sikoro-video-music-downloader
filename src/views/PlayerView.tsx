import React from 'react';
import {
  Heart,
  Pause,
  Play,
  Repeat,
  Repeat1,
  Shuffle,
  SkipBack,
  SkipForward,
  Square,
  Trash2,
  Volume2,
  VolumeX,
} from 'lucide-react';
import type { Track } from '../types/music';
import { PROVIDER_LABELS, formatDuration } from '../lib/searchEngine';
import { Artwork } from '../components/Artwork';

interface PlayerViewProps {
  currentTrack: Track | null;
  queue: Track[];
  isPlaying: boolean;
  isOfflinePlayback: boolean;
  currentTime: number;
  duration: number;
  volume: number;
  shuffle: boolean;
  repeat: 'off' | 'all' | 'one';
  favoriteIds: Set<string>;
  onTogglePlay: () => void;
  onPrev: () => void;
  onNext: () => void;
  onStop: () => void;
  onSeek: (time: number) => void;
  onVolumeChange: (val: number) => void;
  onToggleShuffle: () => void;
  onCycleRepeat: () => void;
  onToggleFavorite: (track: Track) => void;
  onSelectFromQueue: (track: Track) => void;
  onRemoveFromQueue: (trackId: string) => void;
  onClearQueue: () => void;
  onGoSearch: () => void;
}

export const PlayerView: React.FC<PlayerViewProps> = ({
  currentTrack,
  queue,
  isPlaying,
  isOfflinePlayback,
  currentTime,
  duration,
  volume,
  shuffle,
  repeat,
  favoriteIds,
  onTogglePlay,
  onPrev,
  onNext,
  onStop,
  onSeek,
  onVolumeChange,
  onToggleShuffle,
  onCycleRepeat,
  onToggleFavorite,
  onSelectFromQueue,
  onRemoveFromQueue,
  onClearQueue,
  onGoSearch,
}) => {
  if (!currentTrack) {
    return (
      <div className="rounded-xl border border-white/[0.08] bg-[#11151D] py-20 px-6 text-center">
        <h1 className="font-display text-2xl font-semibold text-[#F3F5F7]">
          No track playing
        </h1>
        <p className="mt-2 text-sm text-[#8E98AA] max-w-md mx-auto">
          Preview a song from Search or play one of your downloaded offline files from Downloads or Library.
        </p>
        <button
          type="button"
          onClick={onGoSearch}
          className="mt-6 h-11 rounded-xl bg-[#F0A500] px-6 text-sm font-semibold text-[#0B0D11] hover:bg-[#FFB81C] cursor-pointer"
        >
          Search music
        </button>
      </div>
    );
  }

  const effectiveDuration = Math.max(duration || currentTrack.previewDurationSec || 30, 1);
  const isFav = favoriteIds.has(currentTrack.id);

  return (
    <div className="grid gap-8 lg:grid-cols-[1fr_360px] items-start pb-10">
      {/* Main Studio Player Surface */}
      <section className="rounded-2xl border border-white/[0.08] bg-[#12161E] p-6 sm:p-8 space-y-6">
        <div className="flex flex-col sm:flex-row items-center sm:items-end gap-6">
          <Artwork
            src={currentTrack.artworkUrl}
            alt={currentTrack.title}
            seed={currentTrack.id}
            kind={currentTrack.kind}
            className="h-52 w-52 sm:h-60 sm:w-60 rounded-2xl shadow-2xl"
          />
          <div className="min-w-0 flex-1 text-center sm:text-left">
            <p className="text-xs font-medium text-[#F0A500]">
              {isOfflinePlayback ? 'Offline library playback' : 'Authorized stream preview'}
              <span className="mx-1.5 text-[#5D6778]">·</span>
              <span className="text-[#9AA3B2]">
                {PROVIDER_LABELS[currentTrack.primarySource]}
              </span>
            </p>
            <h1 className="mt-2 font-display text-2xl sm:text-4xl font-semibold text-[#F3F5F7] leading-tight">
              {currentTrack.title}
            </h1>
            <p className="mt-1.5 text-base text-[#B7C0CF]">{currentTrack.artist}</p>
            {currentTrack.album && currentTrack.album !== 'Unknown Album' && (
              <p className="mt-1 text-sm text-[#7E8799]">{currentTrack.album}</p>
            )}
            <div className="mt-4 flex items-center justify-center sm:justify-start gap-2">
              <button
                type="button"
                onClick={() => onToggleFavorite(currentTrack)}
                aria-label={isFav ? 'Remove from favorites' : 'Add to favorites'}
                className={`inline-flex h-9 items-center gap-1.5 rounded-lg px-3 text-xs font-medium border transition-colors cursor-pointer ${
                  isFav
                    ? 'border-[#F0A500]/40 bg-[#F0A500]/10 text-[#F0A500]'
                    : 'border-white/[0.1] text-[#C2CAD6] hover:bg-[#1B222E]'
                }`}
              >
                <Heart className="h-3.5 w-3.5" fill={isFav ? 'currentColor' : 'none'} aria-hidden="true" />
                <span>{isFav ? 'Favorited' : 'Favorite'}</span>
              </button>
              <button
                type="button"
                onClick={onStop}
                className="inline-flex h-9 items-center gap-1.5 rounded-lg border border-white/[0.1] px-3 text-xs font-medium text-[#9AA3B2] hover:bg-[#1B222E] hover:text-[#F3F5F7] cursor-pointer"
              >
                <Square className="h-3.5 w-3.5" aria-hidden="true" />
                <span>Stop</span>
              </button>
            </div>
          </div>
        </div>

        {/* Seek bar */}
        <div className="space-y-2 pt-2">
          <input
            type="range"
            min={0}
            max={effectiveDuration}
            step={0.1}
            value={Math.min(currentTime, effectiveDuration)}
            onChange={(e) => onSeek(Number(e.target.value))}
            aria-label="Playback seek bar"
            className="sikoro-range w-full"
          />
          <div className="flex items-center justify-between font-mono text-xs tabular-nums text-[#8E98AA]">
            <span>{formatDuration(currentTime)}</span>
            <span>{formatDuration(effectiveDuration)}</span>
          </div>
        </div>

        {/* Transport controls */}
        <div className="flex flex-wrap items-center justify-between gap-4 pt-2">
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={onToggleShuffle}
              aria-label="Toggle shuffle"
              aria-pressed={shuffle}
              className={`inline-flex h-10 w-10 items-center justify-center rounded-lg transition-colors cursor-pointer ${
                shuffle ? 'text-[#F0A500] bg-[#F0A500]/10' : 'text-[#8E98AA] hover:bg-[#1E2532]'
              }`}
            >
              <Shuffle className="h-4 w-4" aria-hidden="true" />
            </button>
            <button
              type="button"
              onClick={onCycleRepeat}
              aria-label={`Repeat mode: ${repeat}`}
              className={`inline-flex h-10 w-10 items-center justify-center rounded-lg transition-colors cursor-pointer ${
                repeat !== 'off' ? 'text-[#F0A500] bg-[#F0A500]/10' : 'text-[#8E98AA] hover:bg-[#1E2532]'
              }`}
            >
              {repeat === 'one' ? (
                <Repeat1 className="h-4 w-4" aria-hidden="true" />
              ) : (
                <Repeat className="h-4 w-4" aria-hidden="true" />
              )}
            </button>
          </div>

          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={onPrev}
              aria-label="Previous song"
              className="inline-flex h-11 w-11 items-center justify-center rounded-full bg-[#1C222E] text-[#F3F5F7] hover:bg-[#273041] cursor-pointer"
            >
              <SkipBack className="h-5 w-5" aria-hidden="true" />
            </button>
            <button
              type="button"
              onClick={onTogglePlay}
              aria-label={isPlaying ? 'Pause' : 'Play'}
              className="inline-flex h-14 w-14 items-center justify-center rounded-full bg-[#F0A500] text-[#0B0D11] hover:bg-[#FFB81C] transition-colors cursor-pointer"
            >
              {isPlaying ? (
                <Pause className="h-6 w-6" aria-hidden="true" />
              ) : (
                <Play className="h-6 w-6 ml-0.5" aria-hidden="true" />
              )}
            </button>
            <button
              type="button"
              onClick={onNext}
              aria-label="Next song"
              className="inline-flex h-11 w-11 items-center justify-center rounded-full bg-[#1C222E] text-[#F3F5F7] hover:bg-[#273041] cursor-pointer"
            >
              <SkipForward className="h-5 w-5" aria-hidden="true" />
            </button>
          </div>

          <div className="flex items-center gap-2 w-36">
            <button
              type="button"
              onClick={() => onVolumeChange(volume > 0 ? 0 : 0.85)}
              aria-label={volume > 0 ? 'Mute' : 'Unmute'}
              className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg text-[#9AA3B2] hover:bg-[#1E2532] cursor-pointer"
            >
              {volume === 0 ? (
                <VolumeX className="h-4 w-4" aria-hidden="true" />
              ) : (
                <Volume2 className="h-4 w-4" aria-hidden="true" />
              )}
            </button>
            <input
              type="range"
              min={0}
              max={1}
              step={0.02}
              value={volume}
              onChange={(e) => onVolumeChange(Number(e.target.value))}
              aria-label="Volume"
              className="sikoro-range flex-1"
            />
          </div>
        </div>
      </section>

      {/* Queue panel */}
      <aside className="rounded-2xl border border-white/[0.08] bg-[#0F131A] overflow-hidden">
        <div className="flex items-center justify-between border-b border-white/[0.06] px-4 py-3.5">
          <div>
            <h2 className="font-display text-base font-semibold text-[#F3F5F7]">
              Playback queue
            </h2>
            <p className="font-mono text-[11px] tabular-nums text-[#7E8799]">
              {queue.length} queued
            </p>
          </div>
          {queue.length > 0 && (
            <button
              type="button"
              onClick={onClearQueue}
              className="text-xs text-[#8E98AA] hover:text-[#FCA5A5] cursor-pointer"
            >
              Clear
            </button>
          )}
        </div>
        <ul className="max-h-[460px] overflow-y-auto divide-y divide-white/[0.05]">
          {queue.map((t) => {
            const active = t.id === currentTrack.id;
            return (
              <li
                key={t.id}
                className={`flex items-center justify-between gap-2 px-3 py-2.5 ${
                  active ? 'bg-[#19202C]' : 'hover:bg-[#141922]'
                }`}
              >
                <button
                  type="button"
                  onClick={() => onSelectFromQueue(t)}
                  className="flex min-w-0 flex-1 items-center gap-2.5 text-left cursor-pointer"
                >
                  <Artwork
                    src={t.artworkUrl}
                    alt={t.title}
                    seed={t.id}
                    kind={t.kind}
                    className="h-9 w-9 rounded-md"
                  />
                  <div className="min-w-0">
                    <p
                      className={`truncate text-xs font-medium ${
                        active ? 'text-[#F0A500]' : 'text-[#F3F5F7]'
                      }`}
                    >
                      {t.title}
                    </p>
                    <p className="truncate text-[11px] text-[#7E8799]">{t.artist}</p>
                  </div>
                </button>
                <button
                  type="button"
                  onClick={() => onRemoveFromQueue(t.id)}
                  aria-label={`Remove ${t.title} from queue`}
                  className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-md text-[#6B7485] hover:text-[#FCA5A5] cursor-pointer"
                >
                  <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
                </button>
              </li>
            );
          })}
        </ul>
      </aside>
    </div>
  );
};
