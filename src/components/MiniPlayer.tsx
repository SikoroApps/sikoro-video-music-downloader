import React from 'react';
import {
  Maximize2,
  Pause,
  Play,
  SkipBack,
  SkipForward,
  Square,
} from 'lucide-react';
import type { Track } from '../types/music';
import { formatDuration } from '../lib/searchEngine';
import { Artwork } from './Artwork';

interface MiniPlayerProps {
  track: Track;
  isOfflinePlayback: boolean;
  isPlaying: boolean;
  currentTime: number;
  duration: number;
  onTogglePlay: () => void;
  onPrev: () => void;
  onNext: () => void;
  onStop: () => void;
  onSeek: (time: number) => void;
  onExpand: () => void;
}

export const MiniPlayer: React.FC<MiniPlayerProps> = ({
  track,
  isOfflinePlayback,
  isPlaying,
  currentTime,
  duration,
  onTogglePlay,
  onPrev,
  onNext,
  onStop,
  onSeek,
  onExpand,
}) => {
  const effectiveDuration = Math.max(duration || track.previewDurationSec || 30, 1);
  const progressPct = Math.min(100, Math.round((currentTime / effectiveDuration) * 100));

  return (
    <div
      role="region"
      aria-label="Now playing bar"
      className="fixed bottom-[58px] left-0 right-0 z-30 border-t border-white/[0.08] bg-[#11151D]/95 backdrop-blur-md md:bottom-0 md:left-60"
    >
      {/* Thin scrubbing progress indicator along top edge */}
      <div className="h-[2px] w-full bg-white/[0.06]">
        <div
          className="h-full bg-[#F0A500] transition-[width] duration-150"
          style={{ width: `${progressPct}%` }}
        />
      </div>

      <div className="flex items-center justify-between gap-3 px-3 py-2 sm:px-5 h-[62px]">
        <button
          type="button"
          onClick={onExpand}
          className="flex min-w-0 flex-1 items-center gap-3 text-left cursor-pointer"
          aria-label={`Open full player for ${track.title}`}
        >
          <Artwork
            src={track.artworkUrl}
            alt={track.title}
            seed={track.id}
            kind={track.kind}
            className="h-10 w-10 rounded-md"
          />
          <div className="min-w-0">
            <p className="truncate text-sm font-medium text-[#F3F5F7]">
              {track.title}
            </p>
            <p className="truncate text-xs text-[#8E98AA]">
              {track.artist}
              <span className="mx-1.5" aria-hidden="true">·</span>
              <span>{isOfflinePlayback ? 'Offline file' : 'Preview'}</span>
            </p>
          </div>
        </button>

        {/* Desktop center scrub bar */}
        <div className="hidden lg:flex lg:w-[340px] lg:items-center lg:gap-2.5">
          <span className="font-mono text-[11px] tabular-nums text-[#8E98AA] w-9 text-right">
            {formatDuration(currentTime)}
          </span>
          <input
            type="range"
            min={0}
            max={effectiveDuration}
            step={0.1}
            value={Math.min(currentTime, effectiveDuration)}
            onChange={(e) => onSeek(Number(e.target.value))}
            aria-label="Seek audio position"
            className="sikoro-range flex-1"
          />
          <span className="font-mono text-[11px] tabular-nums text-[#8E98AA] w-9">
            {formatDuration(effectiveDuration)}
          </span>
        </div>

        {/* Transport controls */}
        <div className="flex items-center gap-1 shrink-0">
          <button
            type="button"
            onClick={onPrev}
            aria-label="Previous track"
            className="hidden sm:inline-flex h-9 w-9 items-center justify-center rounded-lg text-[#B7C0CF] hover:bg-[#1E2532] hover:text-[#F3F5F7] cursor-pointer"
          >
            <SkipBack className="h-4 w-4" aria-hidden="true" />
          </button>
          <button
            type="button"
            onClick={onTogglePlay}
            aria-label={isPlaying ? 'Pause playback' : 'Resume playback'}
            className="inline-flex h-10 w-10 items-center justify-center rounded-full bg-[#F0A500] text-[#0B0D11] hover:bg-[#FFB81C] transition-colors cursor-pointer"
          >
            {isPlaying ? (
              <Pause className="h-4 w-4" aria-hidden="true" />
            ) : (
              <Play className="h-4 w-4 ml-0.5" aria-hidden="true" />
            )}
          </button>
          <button
            type="button"
            onClick={onNext}
            aria-label="Next track"
            className="inline-flex h-9 w-9 items-center justify-center rounded-lg text-[#B7C0CF] hover:bg-[#1E2532] hover:text-[#F3F5F7] cursor-pointer"
          >
            <SkipForward className="h-4 w-4" aria-hidden="true" />
          </button>
          <button
            type="button"
            onClick={onStop}
            aria-label="Stop playback"
            className="hidden sm:inline-flex h-9 w-9 items-center justify-center rounded-lg text-[#8E98AA] hover:bg-[#1E2532] hover:text-[#F3F5F7] cursor-pointer"
          >
            <Square className="h-3.5 w-3.5" aria-hidden="true" />
          </button>
          <button
            type="button"
            onClick={onExpand}
            aria-label="Expand full player"
            className="hidden md:inline-flex h-9 w-9 items-center justify-center rounded-lg text-[#8E98AA] hover:bg-[#1E2532] hover:text-[#F3F5F7] cursor-pointer"
          >
            <Maximize2 className="h-4 w-4" aria-hidden="true" />
          </button>
        </div>
      </div>
    </div>
  );
};
