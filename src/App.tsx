import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import type {
  AppSettings,
  DownloadItem,
  FormatOption,
  MisclassificationReport,
  NavTab,
  Playlist,
  ProviderId,
  ProviderStatus,
  SearchResponse,
  Track,
} from './types/music';
import { deduplicateTracks } from './lib/searchEngine';
import {
  loadDownloads,
  loadFavorites,
  loadPlaylists,
  loadRecentSearches,
  loadRecentlyPlayed,
  loadReports,
  loadSettings,
  saveDownloads,
  saveFavorites,
  savePlaylists,
  saveRecentSearches,
  saveRecentlyPlayed,
  saveReports,
  saveSettings,
} from './lib/storage';
import {
  clearAllOfflineBlobs,
  deleteOfflineBlob,
  getOfflineBlob,
} from './lib/offlineDb';
import { runStreamingDownload, triggerBrowserSave } from './lib/downloader';
import { Sidebar } from './components/Sidebar';
import { MiniPlayer } from './components/MiniPlayer';
import { PlaylistModal, ReportModal, VideoModal } from './components/Modals';
import { HomeView } from './views/HomeView';
import { SearchView } from './views/SearchView';
import { DownloadsView } from './views/DownloadsView';
import { LibraryView } from './views/LibraryView';
import { PlayerView } from './views/PlayerView';
import { SettingsView } from './views/SettingsView';

export default function App() {
  const [activeTab, setActiveTab] = useState<NavTab>('home');

  // Persisted library & settings
  const [favorites, setFavorites] = useState<Track[]>(() => loadFavorites());
  const [playlists, setPlaylists] = useState<Playlist[]>(() => loadPlaylists());
  const [recentlyPlayed, setRecentlyPlayed] = useState<Track[]>(() => loadRecentlyPlayed());
  const [downloads, setDownloads] = useState<DownloadItem[]>(() => loadDownloads());
  const [recentSearches, setRecentSearches] = useState<string[]>(() => loadRecentSearches());
  const [settings, setSettings] = useState<AppSettings>(() => loadSettings());
  const [reports, setReports] = useState<MisclassificationReport[]>(() => loadReports());

  // Search state
  const [query, setQuery] = useState('');
  const [searchPage, setSearchPage] = useState(1);
  const [isSearching, setIsSearching] = useState(false);
  const [isLoadingMore, setIsLoadingMore] = useState(false);
  const [searchError, setSearchError] = useState<string | null>(null);
  const [searchTracks, setSearchTracks] = useState<Track[]>([]);
  const [uncertainTracks, setUncertainTracks] = useState<Track[]>([]);
  const [excludedTracks, setExcludedTracks] = useState<Track[]>([]);
  const [sources, setSources] = useState<ProviderStatus[]>([]);
  const [totalReported, setTotalReported] = useState(0);
  const [duplicatesRemoved, setDuplicatesRemoved] = useState(0);

  // Audio playback state
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const offlineObjectUrlRef = useRef<string | null>(null);
  const abortControllersRef = useRef<Map<string, AbortController>>(new Map());
  const [currentTrack, setCurrentTrack] = useState<Track | null>(null);
  const [queue, setQueue] = useState<Track[]>([]);
  const [isPlaying, setIsPlaying] = useState(false);
  const [isOfflinePlayback, setIsOfflinePlayback] = useState(false);
  const [currentTime, setCurrentTime] = useState(0);
  const [duration, setDuration] = useState(0);
  const [volume, setVolume] = useState(0.9);
  const [shuffle, setShuffle] = useState(false);
  const [repeat, setRepeat] = useState<'off' | 'all' | 'one'>('off');

  // Modals & toast
  const [videoModal, setVideoModal] = useState<{
    track: Track;
    option?: FormatOption;
    offlineUrl?: string;
  } | null>(null);
  const [playlistModalTrack, setPlaylistModalTrack] = useState<Track | null>(null);
  const [reportModalTrack, setReportModalTrack] = useState<Track | null>(null);
  const [toast, setToast] = useState<string | null>(null);
  const toastTimerRef = useRef<number | null>(null);

  const showToast = useCallback((msg: string) => {
    setToast(msg);
    if (toastTimerRef.current) window.clearTimeout(toastTimerRef.current);
    toastTimerRef.current = window.setTimeout(() => setToast(null), 3200);
  }, []);

  // Sync persistence
  useEffect(() => saveFavorites(favorites), [favorites]);
  useEffect(() => savePlaylists(playlists), [playlists]);
  useEffect(() => saveRecentlyPlayed(recentlyPlayed), [recentlyPlayed]);
  useEffect(() => saveDownloads(downloads), [downloads]);
  useEffect(() => saveRecentSearches(recentSearches), [recentSearches]);
  useEffect(() => saveSettings(settings), [settings]);
  useEffect(() => saveReports(reports), [reports]);

  // Derived sets
  const favoriteIds = useMemo(() => new Set(favorites.map((t) => t.id)), [favorites]);
  const reportedTrackIds = useMemo(() => new Set(reports.map((r) => r.trackId)), [reports]);
  const activeDownloadsCount = useMemo(
    () => downloads.filter((d) => d.status === 'downloading' || d.status === 'queued').length,
    [downloads]
  );
  const hasMoreAnySource = useMemo(() => sources.some((s) => s.hasMore), [sources]);

  // Cleanup object URLs on unmount
  useEffect(() => {
    return () => {
      if (offlineObjectUrlRef.current) URL.revokeObjectURL(offlineObjectUrlRef.current);
      for (const ctrl of abortControllersRef.current.values()) ctrl.abort();
    };
  }, []);

  // Perform multi-source search
  const executeSearch = useCallback(
    async (rawQuery: string, page = 1, append = false) => {
      const q = rawQuery.trim();
      if (!q) return;

      if (!append) {
        setQuery(q);
        setSearchPage(1);
        setIsSearching(true);
        setSearchError(null);
        setActiveTab('search');
        setRecentSearches((prev) =>
          [q, ...prev.filter((item) => item.toLowerCase() !== q.toLowerCase())].slice(0, 12)
        );
      } else {
        setIsLoadingMore(true);
      }

      const enabled = (Object.keys(settings.enabledSources) as ProviderId[]).filter(
        (id) => settings.enabledSources[id]
      );
      if (enabled.length === 0) {
        setSearchError('Enable at least one music catalogue in Settings.');
        setIsSearching(false);
        setIsLoadingMore(false);
        return;
      }

      try {
        const params = new URLSearchParams({
          q,
          page: String(page),
          sources: enabled.join(','),
        });
        const res = await fetch(`/api/search?${params.toString()}`);
        if (!res.ok) {
          let errMsg = `Search failed (HTTP ${res.status})`;
          try {
            const j = await res.json();
            if (j?.error) errMsg = String(j.error);
          } catch {
            // fallback
          }
          throw new Error(errMsg);
        }
        const data = (await res.json()) as SearchResponse;

        if (!append) {
          setSearchTracks(data.tracks);
          setUncertainTracks(data.uncertain);
          setExcludedTracks(data.excluded);
          setSources(data.sources);
          setTotalReported(data.totalReportedAcrossSources);
          setDuplicatesRemoved(data.duplicatesRemoved);
        } else {
          setSearchPage(page);
          setSearchTracks((prev) => {
            const merged = deduplicateTracks([...prev, ...data.tracks]);
            setDuplicatesRemoved((d) => d + merged.duplicatesRemoved + data.duplicatesRemoved);
            return merged.tracks;
          });
          setUncertainTracks((prev) => {
            const seen = new Set(prev.map((t) => t.id));
            return [...prev, ...data.uncertain.filter((t) => !seen.has(t.id))];
          });
          setExcludedTracks((prev) => {
            const seen = new Set(prev.map((t) => t.id));
            return [...prev, ...data.excluded.filter((t) => !seen.has(t.id))];
          });
          setSources((prev) =>
            data.sources.map((nextSrc) => {
              const old = prev.find((s) => s.id === nextSrc.id);
              if (!old) return nextSrc;
              return {
                ...nextSrc,
                collected: old.collected + nextSrc.collected,
                acceptedMusic: old.acceptedMusic + nextSrc.acceptedMusic,
                excludedCount: old.excludedCount + nextSrc.excludedCount,
                uncertainCount: old.uncertainCount + nextSrc.uncertainCount,
                totalReported: nextSrc.totalReported ?? old.totalReported,
              };
            })
          );
          setTotalReported((prev) => Math.max(prev, data.totalReportedAcrossSources));
        }
      } catch (err: any) {
        setSearchError(err?.message || 'Unable to reach the music search server.');
      } finally {
        setIsSearching(false);
        setIsLoadingMore(false);
      }
    },
    [settings.enabledSources]
  );

  // Playback helpers
  const stopPlayback = useCallback(() => {
    const audio = audioRef.current;
    if (audio) {
      audio.pause();
      audio.currentTime = 0;
    }
    setIsPlaying(false);
    setCurrentTime(0);
  }, []);

  const startTrack = useCallback(
    async (track: Track, list?: Track[], offlineBlobUrl?: string) => {
      const audio = audioRef.current;
      if (!audio) return;

      // Release prior offline blob URL if replacing
      if (offlineObjectUrlRef.current && offlineObjectUrlRef.current !== offlineBlobUrl) {
        URL.revokeObjectURL(offlineObjectUrlRef.current);
        offlineObjectUrlRef.current = null;
      }

      // If user clicked the currently active non-offline preview track, toggle pause/resume
      if (!offlineBlobUrl && currentTrack?.id === track.id && !isOfflinePlayback) {
        if (isPlaying) {
          audio.pause();
          setIsPlaying(false);
        } else {
          try {
            await audio.play();
            setIsPlaying(true);
          } catch {
            showToast('Preview could not resume playback.');
          }
        }
        return;
      }

      const targetUrl = offlineBlobUrl || track.previewUrl;
      if (!targetUrl) {
        showToast('No preview audio stream is hosted for this catalogue entry.');
        return;
      }

      // Stop video modal if open
      setVideoModal(null);

      if (offlineBlobUrl) {
        offlineObjectUrlRef.current = offlineBlobUrl;
      }
      setIsOfflinePlayback(Boolean(offlineBlobUrl));
      setCurrentTrack(track);
      if (list && list.length > 0) {
        setQueue(list.filter((t) => Boolean(t.previewUrl) || t.id === track.id));
      } else {
        setQueue((prev) => (prev.some((t) => t.id === track.id) ? prev : [track, ...prev]));
      }
      setCurrentTime(0);
      setDuration(track.previewDurationSec || track.durationSec || 30);

      audio.src = targetUrl;
      audio.volume = volume;
      try {
        await audio.play();
        setIsPlaying(true);
        setRecentlyPlayed((prev) =>
          [track, ...prev.filter((t) => t.id !== track.id)].slice(0, 40)
        );
      } catch {
        setIsPlaying(false);
        showToast('Audio preview could not be played by the browser.');
      }
    },
    [currentTrack?.id, isOfflinePlayback, isPlaying, showToast, volume]
  );

  const togglePlay = useCallback(async () => {
    const audio = audioRef.current;
    if (!audio || !currentTrack) return;
    if (isPlaying) {
      audio.pause();
      setIsPlaying(false);
    } else {
      try {
        await audio.play();
        setIsPlaying(true);
      } catch {
        showToast('Unable to start playback.');
      }
    }
  }, [currentTrack, isPlaying, showToast]);

  const playAdjacent = useCallback(
    (direction: -1 | 1) => {
      if (queue.length === 0 || !currentTrack) return;
      if (shuffle && direction === 1 && queue.length > 1) {
        const candidates = queue.filter((t) => t.id !== currentTrack.id && Boolean(t.previewUrl));
        if (candidates.length > 0) {
          const picked = candidates[Math.floor(Math.random() * candidates.length)];
          void startTrack(picked, queue);
          return;
        }
      }
      const idx = queue.findIndex((t) => t.id === currentTrack.id);
      if (idx < 0) return;
      const nextIdx = (idx + direction + queue.length) % queue.length;
      const nextTrack = queue[nextIdx];
      if (nextTrack) void startTrack(nextTrack, queue);
    },
    [currentTrack, queue, shuffle, startTrack]
  );

  const seekTo = useCallback((time: number) => {
    const audio = audioRef.current;
    if (!audio) return;
    audio.currentTime = time;
    setCurrentTime(time);
  }, []);

  const handleVolumeChange = useCallback((val: number) => {
    const clamped = Math.max(0, Math.min(1, val));
    setVolume(clamped);
    if (audioRef.current) audioRef.current.volume = clamped;
  }, []);

  // Wire audio element events + Media Session API
  useEffect(() => {
    if (!('mediaSession' in navigator) || !currentTrack) return;
    try {
      navigator.mediaSession.metadata = new MediaMetadata({
        title: currentTrack.title,
        artist: currentTrack.artist,
        album: currentTrack.album || '',
        artwork: currentTrack.artworkUrl
          ? [{ src: currentTrack.artworkUrl, sizes: '512x512', type: 'image/jpeg' }]
          : [],
      });
      navigator.mediaSession.setActionHandler('play', () => void togglePlay());
      navigator.mediaSession.setActionHandler('pause', () => void togglePlay());
      navigator.mediaSession.setActionHandler('previoustrack', () => playAdjacent(-1));
      navigator.mediaSession.setActionHandler('nexttrack', () => playAdjacent(1));
      navigator.mediaSession.setActionHandler('stop', () => stopPlayback());
    } catch {
      // Ignore Media Session errors on unsupported browsers
    }
  }, [currentTrack, playAdjacent, stopPlayback, togglePlay]);

  const handleAudioEnded = () => {
    if (repeat === 'one' && audioRef.current) {
      audioRef.current.currentTime = 0;
      void audioRef.current.play();
      return;
    }
    if (repeat === 'all' || settings.autoPlayNextInPreview) {
      if (queue.length > 1) {
        const idx = queue.findIndex((t) => t.id === currentTrack?.id);
        if (repeat === 'all' || idx < queue.length - 1) {
          playAdjacent(1);
          return;
        }
      }
    }
    setIsPlaying(false);
  };

  // Download actions
  const startDownloadItem = useCallback(
    async (item: DownloadItem) => {
      const controller = new AbortController();
      abortControllersRef.current.set(item.id, controller);

      setDownloads((prev) =>
        prev.map((d) =>
          d.id === item.id
            ? { ...d, status: 'downloading', error: undefined, progressPct: 0, bytesDownloaded: 0 }
            : d
        )
      );

      await runStreamingDownload(item, controller.signal, {
        onProgress: (patch) => {
          setDownloads((prev) => prev.map((d) => (d.id === item.id ? { ...d, ...patch } : d)));
        },
        onComplete: (_blob, patch) => {
          abortControllersRef.current.delete(item.id);
          setDownloads((prev) => prev.map((d) => (d.id === item.id ? { ...d, ...patch } : d)));
          showToast(`Verified download saved: ${item.title}`);
        },
        onError: (msg, aborted) => {
          abortControllersRef.current.delete(item.id);
          setDownloads((prev) =>
            prev.map((d) =>
              d.id === item.id
                ? {
                    ...d,
                    status: aborted ? 'cancelled' : 'failed',
                    speedBps: 0,
                    error: msg,
                  }
                : d
            )
          );
          if (!aborted) showToast(`Download failed: ${msg}`);
        },
      });
    },
    [showToast]
  );

  const handleDownload = useCallback(
    (track: Track, option: FormatOption) => {
      const existing = downloads.find(
        (d) =>
          d.trackId === track.id &&
          d.option.id === option.id &&
          (d.status === 'downloading' || d.status === 'completed')
      );
      if (existing?.status === 'downloading') {
        showToast(`Already downloading ${track.title}.`);
        return;
      }
      if (existing?.status === 'completed') {
        setActiveTab('downloads');
        showToast(`${track.title} is already saved in Downloads.`);
        return;
      }

      const item: DownloadItem = {
        id: `${track.id}::${option.id}::${Date.now()}`,
        trackId: track.id,
        title: track.title,
        artist: track.artist,
        album: track.album,
        artworkUrl: track.artworkUrl,
        source: track.primarySource,
        option,
        status: 'downloading',
        progressPct: 0,
        bytesDownloaded: 0,
        totalBytes: option.sizeBytes || null,
        speedBps: 0,
        startedAt: Date.now(),
        storedOffline: false,
        durationSec: track.durationSec,
      };
      setDownloads((prev) => [item, ...prev]);
      showToast(`Started ${option.qualityLabel} download for ${track.title}`);
      void startDownloadItem(item);
    },
    [downloads, showToast, startDownloadItem]
  );

  const handleCancelDownload = (id: string) => {
    const ctrl = abortControllersRef.current.get(id);
    if (ctrl) ctrl.abort();
    setDownloads((prev) =>
      prev.map((d) =>
        d.id === id ? { ...d, status: 'cancelled', speedBps: 0, error: 'Cancelled by user' } : d
      )
    );
  };

  const handleDeleteDownload = async (id: string) => {
    const ctrl = abortControllersRef.current.get(id);
    if (ctrl) ctrl.abort();
    setDownloads((prev) => prev.filter((d) => d.id !== id));
    try {
      await deleteOfflineBlob(id);
    } catch {
      // Ignore IndexedDB miss
    }
  };

  const handleOpenOffline = async (item: DownloadItem) => {
    try {
      const blob = await getOfflineBlob(item.id);
      if (!blob) {
        showToast('Offline copy not found — retry download to save locally.');
        return;
      }
      const objectUrl = URL.createObjectURL(blob);
      const track: Track = {
        id: item.trackId,
        canonicalKey: item.trackId,
        title: item.title,
        artist: item.artist,
        featuredArtists: [],
        album: item.album,
        genre: '',
        releaseDate: '',
        durationSec: item.durationSec,
        artworkUrl: item.artworkUrl,
        kind: item.option.kind === 'video' ? 'music_video' : 'song',
        primarySource: item.source,
        sources: [item.source],
        sourceTrackIds: {},
        availability: item.option.kind === 'video' ? 'free_full_video' : 'free_full_audio',
        isCommercial: item.option.isPreviewOnly,
        downloadOptions: [item.option],
        classification: 'confirmed_music',
        classificationReasons: ['Offline downloaded music file'],
      };

      if (item.option.kind === 'video') {
        stopPlayback();
        setVideoModal({ track, option: item.option, offlineUrl: objectUrl });
      } else {
        await startTrack(track, [track], objectUrl);
        setActiveTab('player');
      }
    } catch {
      showToast('Could not open offline file.');
    }
  };

  const handleSaveToDisk = async (item: DownloadItem) => {
    const blob = await getOfflineBlob(item.id);
    if (blob) {
      triggerBrowserSave(blob, item.option.filename);
      showToast(`Saving ${item.option.filename}`);
    } else {
      showToast('Offline copy missing — retry download first.');
    }
  };

  const handleShareDownload = async (item: DownloadItem) => {
    try {
      if (navigator.share) {
        await navigator.share({
          title: item.title,
          text: `${item.title} by ${item.artist} (${item.option.qualityLabel})`,
          url: item.option.url,
        });
      } else if (navigator.clipboard) {
        await navigator.clipboard.writeText(item.option.url);
        showToast('Authorized source link copied to clipboard.');
      }
    } catch {
      // User dismissed share sheet
    }
  };

  // Favorites & Playlists
  const handleToggleFavorite = (track: Track) => {
    setFavorites((prev) => {
      const exists = prev.some((t) => t.id === track.id);
      if (exists) {
        showToast(`Removed ${track.title} from Favorites.`);
        return prev.filter((t) => t.id !== track.id);
      }
      showToast(`Saved ${track.title} to Favorites.`);
      return [track, ...prev];
    });
  };

  const handleCreatePlaylist = (name: string, initialTrack?: Track) => {
    const pl: Playlist = {
      id: `pl-${Date.now()}`,
      name,
      description: '',
      createdAt: Date.now(),
      updatedAt: Date.now(),
      tracks: initialTrack ? [initialTrack] : [],
    };
    setPlaylists((prev) => [pl, ...prev]);
    showToast(`Created playlist "${name}".`);
  };

  const handleAddToPlaylist = (playlistId: string, track: Track) => {
    setPlaylists((prev) =>
      prev.map((pl) => {
        if (pl.id !== playlistId) return pl;
        if (pl.tracks.some((t) => t.id === track.id)) return pl;
        return { ...pl, updatedAt: Date.now(), tracks: [...pl.tracks, track] };
      })
    );
    showToast(`Added ${track.title} to playlist.`);
  };

  const handleRemoveFromPlaylist = (playlistId: string, trackId: string) => {
    setPlaylists((prev) =>
      prev.map((pl) =>
        pl.id === playlistId
          ? { ...pl, updatedAt: Date.now(), tracks: pl.tracks.filter((t) => t.id !== trackId) }
          : pl
      )
    );
  };

  const handleMovePlaylistTrack = (playlistId: string, index: number, direction: -1 | 1) => {
    setPlaylists((prev) =>
      prev.map((pl) => {
        if (pl.id !== playlistId) return pl;
        const target = index + direction;
        if (target < 0 || target >= pl.tracks.length) return pl;
        const next = [...pl.tracks];
        const [moved] = next.splice(index, 1);
        next.splice(target, 0, moved);
        return { ...pl, updatedAt: Date.now(), tracks: next };
      })
    );
  };

  const handleSubmitReport = (track: Track, reason: string) => {
    const report: MisclassificationReport = {
      id: `rep-${Date.now()}`,
      trackId: track.id,
      title: track.title,
      artist: track.artist,
      source: track.primarySource,
      reason,
      reportedAt: Date.now(),
    };
    setReports((prev) => [report, ...prev]);
    showToast(`Reported and hid "${track.title}".`);
  };

  // Optional initial query param support
  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    const initialQ = params.get('q');
    if (initialQ) void executeSearch(initialQ);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const showMiniPlayer = Boolean(currentTrack) && activeTab !== 'player';

  return (
    <div className="flex min-h-screen bg-[#0B0D11] text-[#F1F3F5]">
      <Sidebar
        activeTab={activeTab}
        onSelect={setActiveTab}
        activeDownloadsCount={activeDownloadsCount}
        favoritesCount={favorites.length}
        hasActiveTrack={Boolean(currentTrack)}
      />

      {/* Mobile compact brand bar (<= 48px) */}
      <div className="flex h-12 items-center justify-between border-b border-white/[0.07] bg-[#0E1117] px-4 md:hidden fixed top-0 left-0 right-0 z-30">
        <button
          type="button"
          onClick={() => setActiveTab('home')}
          className="font-display text-base font-semibold tracking-tight text-[#F3F5F7] cursor-pointer"
        >
          Sikoro
        </button>
        <span className="text-[11px] text-[#7E8799] font-mono">
          {sources.length > 0 ? `${searchTracks.length} songs` : 'Free music'}
        </span>
      </div>

      {/* Main content area */}
      <main
        className={`flex-1 min-w-0 px-4 pt-16 sm:px-6 md:px-8 md:pt-7 ${
          showMiniPlayer ? 'pb-36 md:pb-24' : 'pb-20 md:pb-10'
        }`}
      >
        <div className="mx-auto max-w-6xl">
          {activeTab === 'home' && (
            <HomeView
              recentSearches={recentSearches}
              recentlyPlayed={recentlyPlayed}
              downloads={downloads}
              onSearch={(q) => void executeSearch(q)}
              onPlayTrack={(t, list) => void startTrack(t, list)}
              onNavigate={setActiveTab}
            />
          )}

          {activeTab === 'search' && (
            <SearchView
              query={query}
              isSearching={isSearching}
              isLoadingMore={isLoadingMore}
              error={searchError}
              tracks={searchTracks}
              uncertain={uncertainTracks}
              excluded={excludedTracks}
              sources={sources}
              totalReportedAcrossSources={totalReported}
              duplicatesRemoved={duplicatesRemoved}
              hasMoreAnySource={hasMoreAnySource}
              currentTrackId={currentTrack?.id || null}
              isPlaying={isPlaying}
              currentTime={currentTime}
              duration={duration}
              favoriteIds={favoriteIds}
              downloads={downloads}
              reportedTrackIds={reportedTrackIds}
              onSearch={(q) => void executeSearch(q)}
              onLoadMore={() => void executeSearch(query, searchPage + 1, true)}
              onPreview={(t, list) => void startTrack(t, list)}
              onStop={stopPlayback}
              onSeek={seekTo}
              onDownload={handleDownload}
              onToggleFavorite={handleToggleFavorite}
              onOpenPlaylistModal={(t) => setPlaylistModalTrack(t)}
              onOpenReportModal={(t) => setReportModalTrack(t)}
              onOpenVideo={(track, option) => {
                stopPlayback();
                setVideoModal({ track, option });
              }}
            />
          )}

          {activeTab === 'downloads' && (
            <DownloadsView
              downloads={downloads}
              onCancel={handleCancelDownload}
              onRetry={(item) => void startDownloadItem(item)}
              onDelete={(id) => void handleDeleteDownload(id)}
              onOpenOffline={(item) => void handleOpenOffline(item)}
              onSaveToDisk={(item) => void handleSaveToDisk(item)}
              onShare={(item) => void handleShareDownload(item)}
              onClearHistory={() =>
                setDownloads((prev) =>
                  prev.filter((d) => d.status === 'downloading' || d.status === 'queued')
                )
              }
              onGoSearch={() => setActiveTab('search')}
            />
          )}

          {activeTab === 'library' && (
            <LibraryView
              favorites={favorites}
              playlists={playlists}
              recentlyPlayed={recentlyPlayed}
              downloads={downloads}
              onPlayTrack={(t, list) => void startTrack(t, list)}
              onToggleFavorite={handleToggleFavorite}
              onCreatePlaylist={(name) => handleCreatePlaylist(name)}
              onDeletePlaylist={(id) =>
                setPlaylists((prev) => prev.filter((p) => p.id !== id))
              }
              onRemoveTrackFromPlaylist={handleRemoveFromPlaylist}
              onMovePlaylistTrack={handleMovePlaylistTrack}
              onOpenOfflineDownload={(item) => void handleOpenOffline(item)}
            />
          )}

          {activeTab === 'player' && (
            <PlayerView
              currentTrack={currentTrack}
              queue={queue}
              isPlaying={isPlaying}
              isOfflinePlayback={isOfflinePlayback}
              currentTime={currentTime}
              duration={duration}
              volume={volume}
              shuffle={shuffle}
              repeat={repeat}
              favoriteIds={favoriteIds}
              onTogglePlay={() => void togglePlay()}
              onPrev={() => playAdjacent(-1)}
              onNext={() => playAdjacent(1)}
              onStop={stopPlayback}
              onSeek={seekTo}
              onVolumeChange={handleVolumeChange}
              onToggleShuffle={() => setShuffle((v) => !v)}
              onCycleRepeat={() =>
                setRepeat((prev) => (prev === 'off' ? 'all' : prev === 'all' ? 'one' : 'off'))
              }
              onToggleFavorite={handleToggleFavorite}
              onSelectFromQueue={(t) => void startTrack(t, queue)}
              onRemoveFromQueue={(id) => setQueue((prev) => prev.filter((t) => t.id !== id))}
              onClearQueue={() => setQueue(currentTrack ? [currentTrack] : [])}
              onGoSearch={() => setActiveTab('search')}
            />
          )}

          {activeTab === 'settings' && (
            <SettingsView
              settings={settings}
              reports={reports}
              downloadsCount={downloads.length}
              onUpdateSettings={(patch) => setSettings((prev) => ({ ...prev, ...patch }))}
              onToggleSource={(id) =>
                setSettings((prev) => ({
                  ...prev,
                  enabledSources: {
                    ...prev.enabledSources,
                    [id]: !prev.enabledSources[id],
                  },
                }))
              }
              onClearDownloads={async () => {
                for (const ctrl of abortControllersRef.current.values()) ctrl.abort();
                setDownloads([]);
                try {
                  await clearAllOfflineBlobs();
                } catch {
                  // ignore
                }
                showToast('Cleared offline downloads.');
              }}
              onClearRecentSearches={() => {
                setRecentSearches([]);
                showToast('Search history cleared.');
              }}
              onClearReports={() => {
                setReports([]);
                showToast('Hidden report list reset.');
              }}
            />
          )}
        </div>
      </main>

      {/* Persistent MiniPlayer */}
      {showMiniPlayer && currentTrack && (
        <MiniPlayer
          track={currentTrack}
          isOfflinePlayback={isOfflinePlayback}
          isPlaying={isPlaying}
          currentTime={currentTime}
          duration={duration}
          onTogglePlay={() => void togglePlay()}
          onPrev={() => playAdjacent(-1)}
          onNext={() => playAdjacent(1)}
          onStop={stopPlayback}
          onSeek={seekTo}
          onExpand={() => setActiveTab('player')}
        />
      )}

      {/* Hidden shared audio engine */}
      <audio
        ref={audioRef}
        preload="metadata"
        onTimeUpdate={(e) => setCurrentTime(e.currentTarget.currentTime)}
        onLoadedMetadata={(e) => {
          const d = e.currentTarget.duration;
          if (Number.isFinite(d) && d > 0) setDuration(d);
        }}
        onEnded={handleAudioEnded}
        onPause={() => setIsPlaying(false)}
        onPlay={() => setIsPlaying(true)}
        onError={() => {
          setIsPlaying(false);
          showToast('Stream preview unavailable for this track.');
        }}
      />

      {/* Modals */}
      {videoModal && (
        <VideoModal
          track={videoModal.track}
          option={videoModal.option}
          offlineUrl={videoModal.offlineUrl}
          onClose={() => {
            if (videoModal.offlineUrl) URL.revokeObjectURL(videoModal.offlineUrl);
            setVideoModal(null);
          }}
          onDownload={handleDownload}
        />
      )}

      {playlistModalTrack && (
        <PlaylistModal
          track={playlistModalTrack}
          playlists={playlists}
          onClose={() => setPlaylistModalTrack(null)}
          onAddToPlaylist={handleAddToPlaylist}
          onCreatePlaylistWithTrack={(name, track) => handleCreatePlaylist(name, track)}
        />
      )}

      {reportModalTrack && (
        <ReportModal
          track={reportModalTrack}
          onClose={() => setReportModalTrack(null)}
          onSubmit={handleSubmitReport}
        />
      )}

      {/* Accessible status toast */}
      {toast && (
        <div
          role="status"
          aria-live="polite"
          className="fixed top-4 right-4 z-50 max-w-sm rounded-xl border border-white/[0.12] bg-[#181E28] px-4 py-3 text-xs font-medium text-[#F3F5F7] shadow-xl"
        >
          {toast}
        </div>
      )}
    </div>
  );
}
