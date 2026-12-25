import React from 'react';
import {
  Check,
  Download,
  ExternalLink,
  Film,
  Flag,
  Heart,
  ListPlus,
  Music2,
  Pause,
  Play,
  Square,
} from 'lucide-react';
import type { DownloadItem, FormatOption, Track } from '../types/music';
import {
  PROVIDER_LABELS,
  formatBytes,
  formatDuration,
  formatYear,
} from '../lib/searchEngine';
import { Artwork } from './Artwork';

interface TrackRowProps {
  track: Track;
  isCurrentTrack: boolean;
  isPlaying: boolean;
  currentTime: number;
  duration: number;
  isFavorite: boolean;
  downloadsForTrack: DownloadItem[];
  onPreview: (track: Track) => void;
  onStop: () => void;
  onSeek: (time: number) => void;
  onDownload: (track: Track, option: FormatOption) => void;
  onToggleFavorite: (track: Track) => void;
  onOpenPlaylistModal: (track: Track) => void;
  onOpenReportModal: (track: Track) => void;
  onOpenVideo: (track: Track, option?: FormatOption) => void;
}

export const TrackRow: React.FC<TrackRowProps> = ({
  track,
  isCurrentTrack,
  isPlaying,
  currentTime,
  duration,
  isFavorite,
  downloadsForTrack,
  onPreview,
  onStop,
  onSeek,
  onDownload,
  onToggleFavorite,
  onOpenPlaylistModal,
  onOpenReportModal,
  onOpenVideo,
}) => {
  const year = formatYear(track.releaseDate);
  const audioOption =
    track.downloadOptions.find((o) => o.kind === 'audio' && !o.isPreviewOnly && o.format === 'mp3') ||
    track.downloadOptions.find((o) => o.kind === 'audio' && !o.isPreviewOnly) ||
    track.downloadOptions.find((o) => o.kind === 'audio' && o.format === 'mp3') ||
    track.downloadOptions.find((o) => o.kind === 'audio');
  const videoOption =
    track.downloadOptions.find((o) => o.kind === 'video' && o.resolutionHeight === 360) ||
    track.downloadOptions.find((o) => o.kind === 'video' && !o.isPreviewOnly) ||
    track.downloadOptions.find((o) => o.kind === 'video');

  const audioDl = audioOption
    ? downloadsForTrack.find((d) => d.option.id === audioOption.id)
    : undefined;
  const videoDl = videoOption
    ? downloadsForTrack.find((d) => d.option.id === videoOption.id)
    : undefined;

  const canPreview = Boolean(track.previewUrl);
  const sourceSummary = track.sources.map((s) => PROVIDER_LABELS[s]).join(', ');

  return (
    <article
      className={`border-b border-white/[0.06] py-3.5 px-3 sm:px-4 transition-colors ${
        isCurrentTrack ? 'bg-[#151B25]' : 'hover:bg-[#11161F]'
      }`}
    >
      <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
        {/* Left: artwork + title + unboxed metadata */}
        <div className="flex min-w-0 flex-1 items-start gap-3.5">
          <Artwork
            src={track.artworkUrl}
            alt={`${track.title} by ${track.artist}`}
            seed={track.id}
            kind={track.kind}
            showKindBadge={true}
            className="h-14 w-14 rounded-lg"
          />
          <div className="min-w-0 flex-1">
            <div className="flex items-baseline gap-2">
              <h3 className="truncate text-[15px] font-medium text-[#F3F5F7]">
                {track.title}
              </h3>
            </div>
            <p className="mt-0.5 truncate text-sm text-[#B7C0CF]">
              {track.artist}
              {track.album && track.album !== 'Unknown Album' && (
                <>
                  <span className="mx-1.5 text-[#5D6778]" aria-hidden="true">·</span>
                  <span className="text-[#8E98AA]">{track.album}</span>
                </>
              )}
            </p>
            <div className="mt-1 flex flex-wrap items-center gap-x-2 gap-y-0.5 text-xs text-[#7E8799]">
              <span className="font-mono tabular-nums text-[#9BA4B5]">
                {formatDuration(track.durationSec)}
              </span>
              {year && (
                <>
                  <span aria-hidden="true">·</span>
                  <span className="font-mono tabular-nums">{year}</span>
                </>
              )}
              {track.genre && (
                <>
                  <span aria-hidden="true">·</span>
                  <span>{track.genre}</span>
                </>
              )}
              <span aria-hidden="true">·</span>
              <span>{sourceSummary}</span>
              <span aria-hidden="true">·</span>
              {track.availability === 'free_full_audio' ? (
                <span className="text-[#34D399]">Authorized full MP3</span>
              ) : track.availability === 'free_full_video' ? (
                <span className="text-[#7DD3FC]">
                  {videoOption?.qualityLabel || 'Authorized MP4'}
                </span>
              ) : track.availability === 'authorized_preview' ? (
                <span className="text-[#E5B85B]">Preview clip available</span>
              ) : (
                <span className="text-[#7E8799]">Catalogue index only</span>
              )}
            </div>
          </div>
        </div>

        {/* Right: action buttons (Preview, 128k MP3 / Audio, 360p MP4, Favorite, Playlist, Report) */}
        <div className="flex flex-wrap items-center gap-2 lg:shrink-0 lg:justify-end">
          {canPreview ? (
            <button
              type="button"
              onClick={() =>
                track.previewType === 'video' ? onOpenVideo(track, videoOption) : onPreview(track)
              }
              aria-label={
                isCurrentTrack && isPlaying
                  ? `Pause preview of ${track.title}`
                  : `Preview ${track.title}`
              }
              className={`inline-flex h-9 min-w-[98px] items-center justify-center gap-1.5 rounded-lg px-3 text-xs font-medium transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                isCurrentTrack && isPlaying
                  ? 'bg-[#F0A500] text-[#0B0D11]'
                  : 'bg-[#1E2532] text-[#F3F5F7] hover:bg-[#283142]'
              }`}
            >
              {isCurrentTrack && isPlaying ? (
                <>
                  <Pause className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>Pause</span>
                </>
              ) : (
                <>
                  <Play className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>Preview</span>
                </>
              )}
            </button>
          ) : (
            <a
              href={track.sourceUrl || '#'}
              target="_blank"
              rel="noreferrer"
              className="inline-flex h-9 items-center justify-center gap-1.5 rounded-lg border border-white/[0.08] px-3 text-xs font-medium text-[#8E98AA] hover:text-[#F3F5F7] hover:bg-[#191F2A] transition-colors whitespace-nowrap shrink-0"
              aria-label={`View ${track.title} on ${PROVIDER_LABELS[track.primarySource]}`}
            >
              <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Source</span>
            </a>
          )}

          {audioOption && (
            <button
              type="button"
              onClick={() => onDownload(track, audioOption)}
              disabled={audioDl?.status === 'downloading'}
              title={`${audioOption.qualityLabel} — ${audioOption.licenseNote}`}
              aria-label={`Download ${audioOption.qualityLabel} for ${track.title}`}
              className={`inline-flex h-9 items-center justify-center gap-1.5 rounded-lg px-3 text-xs font-medium transition-colors whitespace-nowrap shrink-0 cursor-pointer disabled:opacity-60 ${
                audioDl?.status === 'completed'
                  ? 'bg-[#0E2E24] text-[#34D399] border border-[#10B981]/30'
                  : audioOption.isPreviewOnly
                  ? 'border border-white/[0.1] text-[#D1D7E2] hover:bg-[#1B222E]'
                  : 'bg-[#10B981]/15 text-[#34D399] border border-[#10B981]/30 hover:bg-[#10B981]/25'
              }`}
            >
              {audioDl?.status === 'completed' ? (
                <Check className="h-3.5 w-3.5" aria-hidden="true" />
              ) : (
                <Music2 className="h-3.5 w-3.5" aria-hidden="true" />
              )}
              <span>
                {audioDl?.status === 'downloading'
                  ? `${audioDl.progressPct}%`
                  : audioDl?.status === 'completed'
                  ? 'Saved'
                  : audioOption.isPreviewOnly
                  ? `${audioOption.format.toUpperCase()} Clip`
                  : `${audioOption.bitrateKbps || 128}k MP3`}
              </span>
              {!audioOption.isPreviewOnly && audioOption.sizeBytes && !audioDl && (
                <span className="hidden sm:inline font-mono text-[11px] text-[#6EE7B7]">
                  {formatBytes(audioOption.sizeBytes)}
                </span>
              )}
            </button>
          )}

          {videoOption && (
            <button
              type="button"
              onClick={() => onDownload(track, videoOption)}
              disabled={videoDl?.status === 'downloading'}
              title={`${videoOption.qualityLabel} — ${videoOption.licenseNote}`}
              aria-label={`Download ${videoOption.qualityLabel} for ${track.title}`}
              className={`inline-flex h-9 items-center justify-center gap-1.5 rounded-lg px-3 text-xs font-medium transition-colors whitespace-nowrap shrink-0 cursor-pointer disabled:opacity-60 ${
                videoDl?.status === 'completed'
                  ? 'bg-[#0F2A3A] text-[#7DD3FC] border border-[#38BDF8]/30'
                  : videoOption.isPreviewOnly
                  ? 'border border-[#38BDF8]/25 text-[#7DD3FC] hover:bg-[#132534]'
                  : 'bg-[#38BDF8]/15 text-[#7DD3FC] border border-[#38BDF8]/30 hover:bg-[#38BDF8]/25'
              }`}
            >
              {videoDl?.status === 'completed' ? (
                <Check className="h-3.5 w-3.5" aria-hidden="true" />
              ) : (
                <Download className="h-3.5 w-3.5" aria-hidden="true" />
              )}
              <span>
                {videoDl?.status === 'downloading'
                  ? `${videoDl.progressPct}%`
                  : videoDl?.status === 'completed'
                  ? 'Saved MP4'
                  : videoOption.resolutionHeight
                  ? `${videoOption.resolutionHeight}p MP4`
                  : videoOption.isPreviewOnly
                  ? 'MP4 Clip'
                  : 'MP4'}
              </span>
              {!videoOption.isPreviewOnly && videoOption.sizeBytes && !videoDl && (
                <span className="hidden sm:inline font-mono text-[11px] text-[#BAE6FD]">
                  {formatBytes(videoOption.sizeBytes)}
                </span>
              )}
            </button>
          )}

          <div className="flex items-center gap-0.5">
            <button
              type="button"
              onClick={() => onToggleFavorite(track)}
              aria-label={
                isFavorite ? `Remove ${track.title} from favorites` : `Add ${track.title} to favorites`
              }
              aria-pressed={isFavorite}
              className={`inline-flex h-9 w-9 items-center justify-center rounded-lg transition-colors cursor-pointer ${
                isFavorite
                  ? 'text-[#F0A500] bg-[#F0A500]/10'
                  : 'text-[#8B95A7] hover:bg-[#1B222E] hover:text-[#F1F3F5]'
              }`}
            >
              <Heart className="h-4 w-4" fill={isFavorite ? 'currentColor' : 'none'} aria-hidden="true" />
            </button>
            <button
              type="button"
              onClick={() => onOpenPlaylistModal(track)}
              aria-label={`Add ${track.title} to playlist`}
              className="inline-flex h-9 w-9 items-center justify-center rounded-lg text-[#8B95A7] hover:bg-[#1B222E] hover:text-[#F1F3F5] transition-colors cursor-pointer"
            >
              <ListPlus className="h-4 w-4" aria-hidden="true" />
            </button>
            <button
              type="button"
              onClick={() => onOpenReportModal(track)}
              title="Report non-music or misclassified item"
              aria-label={`Report ${track.title} as misclassified`}
              className="inline-flex h-9 w-9 items-center justify-center rounded-lg text-[#687285] hover:bg-[#1B222E] hover:text-[#F87171] transition-colors cursor-pointer"
            >
              <Flag className="h-3.5 w-3.5" aria-hidden="true" />
            </button>
          </div>
        </div>
      </div>

      {/* Inline live preview progress bar when active */}
      {isCurrentTrack && track.previewType !== 'video' && (
        <div className="mt-3 flex items-center gap-3 pt-2.5 border-t border-white/[0.06]">
          <span className="font-mono text-[11px] tabular-nums text-[#F0A500] w-9 text-right">
            {formatDuration(currentTime)}
          </span>
          <input
            type="range"
            min={0}
            max={Math.max(duration || track.previewDurationSec || 30, 1)}
            step={0.1}
            value={Math.min(currentTime, duration || track.previewDurationSec || 30)}
            onChange={(e) => onSeek(Number(e.target.value))}
            aria-label={`Seek position for ${track.title}`}
            className="sikoro-range flex-1"
          />
          <span className="font-mono text-[11px] tabular-nums text-[#8E98AA] w-9">
            {formatDuration(duration || track.previewDurationSec || 30)}
          </span>
          <button
            type="button"
            onClick={onStop}
            aria-label={`Stop preview of ${track.title}`}
            className="inline-flex h-7 items-center gap-1 rounded-md px-2 text-[11px] font-medium text-[#A0A8B8] hover:bg-[#1F2633] hover:text-[#F3F5F7] transition-colors cursor-pointer"
          >
            <Square className="h-3 w-3" aria-hidden="true" />
            <span>Stop</span>
          </button>
        </div>
      )}
    </article>
  );
};
