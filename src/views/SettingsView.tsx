import React, { useEffect, useState } from 'react';
import { Trash2 } from 'lucide-react';
import type {
  AppSettings,
  MisclassificationReport,
  ProviderId,
} from '../types/music';
import { PROVIDER_LABELS, formatBytes } from '../lib/searchEngine';

interface SettingsViewProps {
  settings: AppSettings;
  reports: MisclassificationReport[];
  downloadsCount: number;
  onUpdateSettings: (patch: Partial<AppSettings>) => void;
  onToggleSource: (id: ProviderId) => void;
  onClearDownloads: () => void;
  onClearRecentSearches: () => void;
  onClearReports: () => void;
}

interface SourceInfo {
  id: ProviderId;
  name: string;
  configured: boolean;
  coverage: string;
}

export const SettingsView: React.FC<SettingsViewProps> = ({
  settings,
  reports,
  downloadsCount,
  onUpdateSettings,
  onToggleSource,
  onClearDownloads,
  onClearRecentSearches,
  onClearReports,
}) => {
  const [storageInfo, setStorageInfo] = useState<{ usage: number; quota: number } | null>(null);
  const [serverSources, setServerSources] = useState<SourceInfo[]>([]);

  useEffect(() => {
    if (navigator.storage && typeof navigator.storage.estimate === 'function') {
      navigator.storage
        .estimate()
        .then((est) => {
          setStorageInfo({ usage: est.usage || 0, quota: est.quota || 0 });
        })
        .catch(() => {});
    }
    fetch('/api/sources')
      .then((r) => (r.ok ? r.json() : null))
      .then((j) => {
        if (j?.sources) setServerSources(j.sources);
      })
      .catch(() => {});
  }, [downloadsCount]);

  return (
    <div className="space-y-8 pb-10 max-w-4xl">
      <div>
        <h1 className="font-display text-2xl sm:text-3xl font-semibold text-[#F3F5F7]">
          Settings
        </h1>
        <p className="mt-1 text-sm text-[#8E98AA]">
          Configure connected catalogues, playback preferences, local storage, and music-only filtering.
        </p>
      </div>

      {/* Playback & quality */}
      <section className="rounded-xl border border-white/[0.08] bg-[#11151D] p-5 space-y-4">
        <h2 className="font-display text-base font-semibold text-[#F3F5F7]">
          Playback &amp; download preferences
        </h2>

        <div className="grid gap-4 sm:grid-cols-2">
          <div>
            <label htmlFor="pref-audio" className="block text-xs font-medium text-[#B7C0CF] mb-1.5">
              Preferred audio format
            </label>
            <select
              id="pref-audio"
              value={settings.preferredAudioQuality}
              onChange={(e) =>
                onUpdateSettings({
                  preferredAudioQuality: e.target.value as AppSettings['preferredAudioQuality'],
                })
              }
              className="h-10 w-full rounded-lg border border-white/[0.1] bg-[#0B0D11] px-3 text-sm text-[#F3F5F7]"
            >
              <option value="128kbps_mp3">128kbps MP3 when available</option>
              <option value="source_best">Best authorized source bitrate</option>
            </select>
          </div>
          <div>
            <label htmlFor="pref-video" className="block text-xs font-medium text-[#B7C0CF] mb-1.5">
              Preferred video quality
            </label>
            <select
              id="pref-video"
              value={settings.preferredVideoQuality}
              onChange={(e) =>
                onUpdateSettings({
                  preferredVideoQuality: e.target.value as AppSettings['preferredVideoQuality'],
                })
              }
              className="h-10 w-full rounded-lg border border-white/[0.1] bg-[#0B0D11] px-3 text-sm text-[#F3F5F7]"
            >
              <option value="360p_mp4">360p MP4 when available</option>
              <option value="source_best">Best authorized MP4 quality</option>
            </select>
          </div>
        </div>

        <label className="flex items-center justify-between gap-4 pt-2 border-t border-white/[0.06] cursor-pointer">
          <div>
            <p className="text-sm font-medium text-[#F3F5F7]">Auto-advance previews &amp; queue</p>
            <p className="text-xs text-[#7E8799]">
              Automatically start the next track when a song preview finishes.
            </p>
          </div>
          <input
            type="checkbox"
            checked={settings.autoPlayNextInPreview}
            onChange={(e) => onUpdateSettings({ autoPlayNextInPreview: e.target.checked })}
            className="h-4 w-4 accent-[#F0A500]"
          />
        </label>
      </section>

      {/* Connected sources */}
      <section className="rounded-xl border border-white/[0.08] bg-[#11151D] p-5 space-y-4">
        <div>
          <h2 className="font-display text-base font-semibold text-[#F3F5F7]">
            Connected music catalogues
          </h2>
          <p className="mt-1 text-xs text-[#7E8799]">
            Choose which catalogues Sikoro queries. Unavailable sources are skipped gracefully and reported inside search results.
          </p>
        </div>

        <div className="divide-y divide-white/[0.06]">
          {(Object.keys(PROVIDER_LABELS) as ProviderId[]).map((id) => {
            const info = serverSources.find((s) => s.id === id);
            return (
              <label
                key={id}
                className="flex items-start justify-between gap-4 py-3 cursor-pointer"
              >
                <div className="min-w-0">
                  <p className="text-sm font-medium text-[#F3F5F7]">
                    {info?.name || PROVIDER_LABELS[id]}
                    {info && !info.configured && (
                      <span className="ml-2 text-xs font-normal text-[#E5B85B]">
                        Not configured
                      </span>
                    )}
                  </p>
                  {info?.coverage && (
                    <p className="mt-0.5 text-xs text-[#7E8799] leading-relaxed">
                      {info.coverage}
                    </p>
                  )}
                </div>
                <input
                  type="checkbox"
                  checked={settings.enabledSources[id]}
                  onChange={() => onToggleSource(id)}
                  className="mt-1 h-4 w-4 shrink-0 accent-[#F0A500]"
                />
              </label>
            );
          })}
        </div>
      </section>

      {/* Local storage */}
      <section className="rounded-xl border border-white/[0.08] bg-[#11151D] p-5 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="font-display text-base font-semibold text-[#F3F5F7]">
              Offline storage
            </h2>
            <p className="mt-1 text-xs text-[#7E8799]">
              Downloads are saved both as browser file downloads and inside IndexedDB for offline playback.
            </p>
          </div>
          {storageInfo && (
            <p className="font-mono text-xs tabular-nums text-[#B7C0CF]">
              {formatBytes(storageInfo.usage)} used
              {storageInfo.quota > 0 ? ` of ${formatBytes(storageInfo.quota)}` : ''}
            </p>
          )}
        </div>

        <div className="flex flex-wrap gap-2.5 pt-2 border-t border-white/[0.06]">
          <button
            type="button"
            onClick={onClearDownloads}
            className="inline-flex h-9 items-center gap-1.5 rounded-lg border border-white/[0.1] px-3 text-xs font-medium text-[#FCA5A5] hover:bg-[#EF4444]/10 cursor-pointer"
          >
            <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Clear offline downloads ({downloadsCount})</span>
          </button>
          <button
            type="button"
            onClick={onClearRecentSearches}
            className="inline-flex h-9 items-center gap-1.5 rounded-lg border border-white/[0.1] px-3 text-xs font-medium text-[#C2CAD6] hover:bg-[#1B222E] cursor-pointer"
          >
            Clear search history
          </button>
          {reports.length > 0 && (
            <button
              type="button"
              onClick={onClearReports}
              className="inline-flex h-9 items-center gap-1.5 rounded-lg border border-white/[0.1] px-3 text-xs font-medium text-[#C2CAD6] hover:bg-[#1B222E] cursor-pointer"
            >
              Reset hidden reports ({reports.length})
            </button>
          )}
        </div>
      </section>

      {/* Platform & licensing transparency */}
      <section className="rounded-xl border border-white/[0.08] bg-[#11151D] p-5 space-y-2 text-xs leading-relaxed text-[#9AA3B2]">
        <h2 className="font-display text-base font-semibold text-[#F3F5F7]">
          Coverage &amp; licensing notice
        </h2>
        <p>
          Sikoro is running here as a free, local-first web application connected directly to Deezer, iTunes Audio, iTunes Music Videos, Internet Archive, and MusicBrainz (plus optional Jamendo Creative Commons when configured). It does not require accounts, payments, or subscriptions.
        </p>
        <p>
          All uploaded matching tracks found in these connected catalogues are listed whether commercial or free. Commercial tracks clearly indicate when only an authorized 30-second preview clip is available, while open/public archive items provide direct authorized full MP3 and 360p MP4 downloads. A compiled native Kotlin/Jetpack Compose Android APK cannot be built or hosted inside this web workspace.
        </p>
      </section>
    </div>
  );
};
