import React, { useState } from 'react';
import {
  CheckCircle2,
  Download,
  Film,
  Music2,
  Play,
  RotateCcw,
  Share2,
  Trash2,
  X,
} from 'lucide-react';
import type { DownloadItem } from '../types/music';
import { PROVIDER_LABELS, formatBytes } from '../lib/searchEngine';
import { Artwork } from '../components/Artwork';

interface DownloadsViewProps {
  downloads: DownloadItem[];
  onCancel: (id: string) => void;
  onRetry: (item: DownloadItem) => void;
  onDelete: (id: string) => void;
  onOpenOffline: (item: DownloadItem) => void;
  onSaveToDisk: (item: DownloadItem) => void;
  onShare: (item: DownloadItem) => void;
  onClearHistory: () => void;
  onGoSearch: () => void;
}

export const DownloadsView: React.FC<DownloadsViewProps> = ({
  downloads,
  onCancel,
  onRetry,
  onDelete,
  onOpenOffline,
  onSaveToDisk,
  onShare,
  onClearHistory,
  onGoSearch,
}) => {
  const [tab, setTab] = useState<'music' | 'videos' | 'history'>('music');

  const musicItems = downloads.filter((d) => d.option.kind === 'audio');
  const videoItems = downloads.filter((d) => d.option.kind === 'video');
  const visible =
    tab === 'music' ? musicItems : tab === 'videos' ? videoItems : downloads;

  return (
    <div className="space-y-6 pb-10">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl sm:text-3xl font-semibold text-[#F3F5F7]">
            Downloads
          </h1>
          <p className="mt-1 text-sm text-[#8E98AA]">
            Completed audio and MP4 video files are verified and stored locally for offline playback and saving to your device.
          </p>
        </div>
        {downloads.length > 0 && (
          <button
            type="button"
            onClick={onClearHistory}
            className="h-9 rounded-lg border border-white/[0.1] px-3 text-xs font-medium text-[#9AA3B2] hover:text-[#FCA5A5] hover:border-[#EF4444]/30 cursor-pointer whitespace-nowrap"
          >
            Clear finished &amp; failed
          </button>
        )}
      </div>

      {/* Category tabs */}
      <div
        role="tablist"
        aria-label="Download categories"
        className="inline-flex rounded-lg bg-[#12161E] p-1 border border-white/[0.06]"
      >
        {(
          [
            { id: 'music', label: `Music (${musicItems.length})`, icon: Music2 },
            { id: 'videos', label: `Videos (${videoItems.length})`, icon: Film },
            { id: 'history', label: `History (${downloads.length})`, icon: Download },
          ] as const
        ).map((item) => {
          const Icon = item.icon;
          const active = tab === item.id;
          return (
            <button
              key={item.id}
              type="button"
              role="tab"
              aria-selected={active}
              onClick={() => setTab(item.id)}
              className={`inline-flex items-center gap-1.5 rounded-md px-3.5 py-2 text-xs font-medium transition-colors whitespace-nowrap cursor-pointer ${
                active ? 'bg-[#222A38] text-[#F0A500]' : 'text-[#9AA3B2] hover:text-[#F3F5F7]'
              }`}
            >
              <Icon className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{item.label}</span>
            </button>
          );
        })}
      </div>

      {visible.length === 0 ? (
        <div className="rounded-xl border border-white/[0.08] bg-[#11151D] py-16 px-6 text-center">
          <h2 className="font-display text-lg font-semibold text-[#F3F5F7]">
            No {tab === 'videos' ? 'MP4 video' : tab === 'music' ? 'audio' : ''} downloads yet
          </h2>
          <p className="mt-2 text-sm text-[#8E98AA] max-w-md mx-auto">
            Search for a song or music video and press its MP3, M4A, or 360p MP4 button to start a real verified download.
          </p>
          <button
            type="button"
            onClick={onGoSearch}
            className="mt-5 h-10 rounded-xl bg-[#F0A500] px-5 text-sm font-semibold text-[#0B0D11] hover:bg-[#FFB81C] cursor-pointer"
          >
            Search music
          </button>
        </div>
      ) : (
        <div className="divide-y divide-white/[0.06] overflow-hidden rounded-xl border border-white/[0.08] bg-[#0F131A]">
          {visible.map((item) => {
            const isActive = item.status === 'downloading' || item.status === 'queued';
            const isDone = item.status === 'completed';
            const isVideo = item.option.kind === 'video';

            return (
              <div key={item.id} className="p-4 space-y-3">
                <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                  <div className="flex min-w-0 flex-1 items-center gap-3.5">
                    <Artwork
                      src={item.artworkUrl}
                      alt={item.title}
                      seed={item.trackId}
                      kind={isVideo ? 'music_video' : 'song'}
                      showKindBadge={true}
                      className="h-12 w-12 rounded-lg"
                    />
                    <div className="min-w-0 flex-1">
                      <h3 className="truncate text-sm font-medium text-[#F3F5F7]">
                        {item.title}
                      </h3>
                      <p className="mt-0.5 truncate text-xs text-[#8E98AA]">
                        {item.artist}
                        <span className="mx-1.5" aria-hidden="true">·</span>
                        <span>{item.option.qualityLabel}</span>
                        <span className="mx-1.5" aria-hidden="true">·</span>
                        <span>{PROVIDER_LABELS[item.source]}</span>
                      </p>
                      <div className="mt-1 flex flex-wrap items-center gap-x-2 gap-y-0.5 font-mono text-[11px] tabular-nums text-[#7E8799]">
                        {isDone ? (
                          <span className="inline-flex items-center gap-1 text-[#34D399]">
                            <CheckCircle2 className="h-3 w-3" aria-hidden="true" />
                            Verified · {formatBytes(item.bytesDownloaded || item.totalBytes)}
                          </span>
                        ) : item.status === 'downloading' ? (
                          <span className="text-[#F0A500]">
                            Downloading {item.progressPct}% · {formatBytes(item.bytesDownloaded)}
                            {item.totalBytes ? ` / ${formatBytes(item.totalBytes)}` : ''}
                            {item.speedBps > 0 ? ` · ${formatBytes(item.speedBps)}/s` : ''}
                          </span>
                        ) : item.status === 'failed' ? (
                          <span className="text-[#FCA5A5]">Failed — {item.error || 'Unknown error'}</span>
                        ) : item.status === 'cancelled' ? (
                          <span className="text-[#9AA3B2]">Cancelled</span>
                        ) : (
                          <span className="text-[#E5B85B]">Paused / Interrupted</span>
                        )}
                      </div>
                    </div>
                  </div>

                  {/* Action controls */}
                  <div className="flex flex-wrap items-center gap-1.5 shrink-0">
                    {isDone && (
                      <>
                        <button
                          type="button"
                          onClick={() => onOpenOffline(item)}
                          aria-label={`Play ${item.title} offline`}
                          className="inline-flex h-9 items-center gap-1.5 rounded-lg bg-[#F0A500] px-3 text-xs font-semibold text-[#0B0D11] hover:bg-[#FFB81C] cursor-pointer whitespace-nowrap"
                        >
                          <Play className="h-3.5 w-3.5" aria-hidden="true" />
                          <span>Play offline</span>
                        </button>
                        <button
                          type="button"
                          onClick={() => onSaveToDisk(item)}
                          aria-label={`Save ${item.title} to device again`}
                          className="inline-flex h-9 items-center gap-1.5 rounded-lg border border-white/[0.1] px-2.5 text-xs font-medium text-[#D1D7E2] hover:bg-[#1B222E] cursor-pointer"
                        >
                          <Download className="h-3.5 w-3.5" aria-hidden="true" />
                          <span>Save file</span>
                        </button>
                        <button
                          type="button"
                          onClick={() => onShare(item)}
                          aria-label={`Share ${item.title}`}
                          className="inline-flex h-9 w-9 items-center justify-center rounded-lg border border-white/[0.1] text-[#B7C0CF] hover:bg-[#1B222E] cursor-pointer"
                        >
                          <Share2 className="h-3.5 w-3.5" aria-hidden="true" />
                        </button>
                      </>
                    )}

                    {isActive && (
                      <button
                        type="button"
                        onClick={() => onCancel(item.id)}
                        className="inline-flex h-9 items-center gap-1.5 rounded-lg border border-white/[0.12] px-3 text-xs font-medium text-[#FCA5A5] hover:bg-[#EF4444]/10 cursor-pointer"
                      >
                        <X className="h-3.5 w-3.5" aria-hidden="true" />
                        <span>Cancel</span>
                      </button>
                    )}

                    {(item.status === 'failed' ||
                      item.status === 'cancelled' ||
                      item.status === 'paused') && (
                      <button
                        type="button"
                        onClick={() => onRetry(item)}
                        className="inline-flex h-9 items-center gap-1.5 rounded-lg bg-[#1E2532] px-3 text-xs font-medium text-[#F3F5F7] hover:bg-[#283142] cursor-pointer"
                      >
                        <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
                        <span>Retry</span>
                      </button>
                    )}

                    <button
                      type="button"
                      onClick={() => onDelete(item.id)}
                      aria-label={`Delete download ${item.title}`}
                      className="inline-flex h-9 w-9 items-center justify-center rounded-lg text-[#7E8799] hover:bg-[#1B222E] hover:text-[#FCA5A5] cursor-pointer"
                    >
                      <Trash2 className="h-4 w-4" aria-hidden="true" />
                    </button>
                  </div>
                </div>

                {/* Progress bar during active download */}
                {isActive && (
                  <div className="h-1.5 w-full overflow-hidden rounded-full bg-white/[0.08]">
                    <div
                      className={`h-full transition-[width] duration-150 ${
                        isVideo ? 'bg-[#38BDF8]' : 'bg-[#10B981]'
                      }`}
                      style={{ width: `${Math.max(item.progressPct, 4)}%` }}
                    />
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
};
