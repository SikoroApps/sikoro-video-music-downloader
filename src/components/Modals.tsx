import React, { useState } from 'react';
import { Download, Flag, Plus, X } from 'lucide-react';
import type { FormatOption, Playlist, Track } from '../types/music';
import { formatBytes } from '../lib/searchEngine';

interface VideoModalProps {
  track: Track;
  option?: FormatOption;
  offlineUrl?: string;
  onClose: () => void;
  onDownload: (track: Track, option: FormatOption) => void;
}

export const VideoModal: React.FC<VideoModalProps> = ({
  track,
  option,
  offlineUrl,
  onClose,
  onDownload,
}) => {
  const videoSrc = offlineUrl || option?.url || track.previewUrl;
  const videoOptions = track.downloadOptions.filter((o) => o.kind === 'video');

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label={`Video player for ${track.title}`}
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/80 backdrop-blur-sm p-4"
    >
      <div className="w-full max-w-3xl overflow-hidden rounded-xl border border-white/[0.1] bg-[#12161E]">
        <div className="flex items-center justify-between gap-4 border-b border-white/[0.08] px-5 py-3.5">
          <div className="min-w-0">
            <h2 className="truncate font-display text-lg font-semibold text-[#F3F5F7]">
              {track.title}
            </h2>
            <p className="truncate text-xs text-[#8E98AA]">
              {track.artist}
              {offlineUrl ? ' · Playing offline file' : option?.isPreviewOnly ? ' · Authorized preview clip' : ' · Full archived video'}
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close video player"
            className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg text-[#9AA3B2] hover:bg-[#1E2532] hover:text-[#F3F5F7] cursor-pointer"
          >
            <X className="h-5 w-5" aria-hidden="true" />
          </button>
        </div>

        <div className="bg-black aspect-video w-full">
          {videoSrc ? (
            <video
              src={videoSrc}
              controls
              autoPlay
              playsInline
              poster={track.artworkUrl || undefined}
              className="h-full w-full"
            />
          ) : (
            <div className="flex h-full items-center justify-center text-sm text-[#8E98AA]">
              No playable MP4 stream is available from this source.
            </div>
          )}
        </div>

        <div className="flex flex-wrap items-center justify-between gap-3 px-5 py-3.5 border-t border-white/[0.08]">
          <p className="text-xs text-[#8E98AA]">
            {option?.licenseNote || 'Verify available compatible video formats below.'}
          </p>
          <div className="flex flex-wrap items-center gap-2">
            {videoOptions.map((opt) => (
              <button
                key={opt.id}
                type="button"
                onClick={() => onDownload(track, opt)}
                className="inline-flex h-9 items-center gap-1.5 rounded-lg bg-[#38BDF8]/15 border border-[#38BDF8]/30 px-3 text-xs font-medium text-[#7DD3FC] hover:bg-[#38BDF8]/25 cursor-pointer whitespace-nowrap"
              >
                <Download className="h-3.5 w-3.5" aria-hidden="true" />
                <span>Download {opt.qualityLabel}</span>
                {opt.sizeBytes && (
                  <span className="font-mono text-[11px] opacity-80">
                    {formatBytes(opt.sizeBytes)}
                  </span>
                )}
              </button>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
};

interface PlaylistModalProps {
  track: Track;
  playlists: Playlist[];
  onClose: () => void;
  onAddToPlaylist: (playlistId: string, track: Track) => void;
  onCreatePlaylistWithTrack: (name: string, track: Track) => void;
}

export const PlaylistModal: React.FC<PlaylistModalProps> = ({
  track,
  playlists,
  onClose,
  onAddToPlaylist,
  onCreatePlaylistWithTrack,
}) => {
  const [newName, setNewName] = useState('');
  const [error, setError] = useState('');

  const handleCreate = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = newName.trim();
    if (!trimmed) {
      setError('Enter a playlist name first.');
      return;
    }
    onCreatePlaylistWithTrack(trimmed, track);
    setNewName('');
    onClose();
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Add to playlist"
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 backdrop-blur-sm p-4"
    >
      <div className="w-full max-w-md rounded-xl border border-white/[0.1] bg-[#12161E] p-5">
        <div className="flex items-start justify-between gap-3">
          <div className="min-w-0">
            <h2 className="font-display text-lg font-semibold text-[#F3F5F7]">
              Add to playlist
            </h2>
            <p className="mt-0.5 truncate text-xs text-[#8E98AA]">
              {track.title} · {track.artist}
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close playlist dialog"
            className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-lg text-[#8E98AA] hover:bg-[#1E2532] hover:text-[#F3F5F7] cursor-pointer"
          >
            <X className="h-4 w-4" aria-hidden="true" />
          </button>
        </div>

        <form onSubmit={handleCreate} className="mt-4 flex items-center gap-2">
          <label htmlFor="new-playlist-name" className="sr-only">
            New playlist name
          </label>
          <input
            id="new-playlist-name"
            type="text"
            value={newName}
            onChange={(e) => {
              setNewName(e.target.value);
              if (error) setError('');
            }}
            placeholder="New playlist name"
            className="h-10 flex-1 rounded-lg border border-white/[0.1] bg-[#0B0D11] px-3 text-sm text-[#F3F5F7] placeholder:text-[#667085]"
          />
          <button
            type="submit"
            className="inline-flex h-10 items-center gap-1.5 rounded-lg bg-[#F0A500] px-3.5 text-xs font-semibold text-[#0B0D11] hover:bg-[#FFB81C] cursor-pointer whitespace-nowrap"
          >
            <Plus className="h-4 w-4" aria-hidden="true" />
            <span>Create</span>
          </button>
        </form>
        {error && <p className="mt-1.5 text-xs text-[#F87171]">{error}</p>}

        <div className="mt-4 max-h-60 overflow-y-auto divide-y divide-white/[0.06]">
          {playlists.length === 0 ? (
            <p className="py-6 text-center text-xs text-[#7E8799]">
              No playlists yet. Create one above to save this song.
            </p>
          ) : (
            playlists.map((pl) => {
              const alreadyIn = pl.tracks.some((t) => t.id === track.id);
              return (
                <button
                  key={pl.id}
                  type="button"
                  onClick={() => {
                    onAddToPlaylist(pl.id, track);
                    onClose();
                  }}
                  className="flex w-full items-center justify-between py-3 px-1 text-left hover:bg-[#19202B] rounded-lg transition-colors cursor-pointer"
                >
                  <div className="min-w-0">
                    <p className="truncate text-sm font-medium text-[#F3F5F7]">
                      {pl.name}
                    </p>
                    <p className="font-mono text-xs tabular-nums text-[#7E8799]">
                      {pl.tracks.length} {pl.tracks.length === 1 ? 'track' : 'tracks'}
                    </p>
                  </div>
                  <span className="text-xs font-medium text-[#F0A500] shrink-0">
                    {alreadyIn ? 'Added' : 'Add'}
                  </span>
                </button>
              );
            })
          )}
        </div>
      </div>
    </div>
  );
};

interface ReportModalProps {
  track: Track;
  onClose: () => void;
  onSubmit: (track: Track, reason: string) => void;
}

const REPORT_REASONS = [
  'Speech or lecture',
  'Interview or press Q&A',
  'Podcast or radio talk show',
  'Sermon or spoken teaching',
  'Audiobook or narration',
  'News broadcast',
  'Ordinary voice recording',
];

export const ReportModal: React.FC<ReportModalProps> = ({
  track,
  onClose,
  onSubmit,
}) => {
  const [reason, setReason] = useState(REPORT_REASONS[0]);

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Report misclassified item"
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 backdrop-blur-sm p-4"
    >
      <div className="w-full max-w-md rounded-xl border border-white/[0.1] bg-[#12161E] p-5">
        <div className="flex items-start justify-between gap-3">
          <div>
            <h2 className="font-display text-lg font-semibold text-[#F3F5F7]">
              Report non-music result
            </h2>
            <p className="mt-1 text-xs text-[#8E98AA]">
              Hide “{track.title}” from your confirmed music results and save the classification report locally.
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close report dialog"
            className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-lg text-[#8E98AA] hover:bg-[#1E2532] cursor-pointer"
          >
            <X className="h-4 w-4" aria-hidden="true" />
          </button>
        </div>

        <div className="mt-4 space-y-2">
          <label htmlFor="report-reason" className="block text-xs font-medium text-[#B7C0CF]">
            Classification issue
          </label>
          <select
            id="report-reason"
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            className="h-10 w-full rounded-lg border border-white/[0.1] bg-[#0B0D11] px-3 text-sm text-[#F3F5F7]"
          >
            {REPORT_REASONS.map((r) => (
              <option key={r} value={r}>
                {r}
              </option>
            ))}
          </select>
        </div>

        <div className="mt-5 flex items-center justify-end gap-2">
          <button
            type="button"
            onClick={onClose}
            className="h-9 rounded-lg border border-white/[0.1] px-3.5 text-xs font-medium text-[#B7C0CF] hover:bg-[#1B222E] cursor-pointer"
          >
            Cancel
          </button>
          <button
            type="button"
            onClick={() => {
              onSubmit(track, reason);
              onClose();
            }}
            className="inline-flex h-9 items-center gap-1.5 rounded-lg bg-[#EF4444] px-3.5 text-xs font-semibold text-white hover:bg-[#DC2626] cursor-pointer"
          >
            <Flag className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Report &amp; Hide</span>
          </button>
        </div>
      </div>
    </div>
  );
};
