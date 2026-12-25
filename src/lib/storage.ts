import type {
  AppSettings,
  DownloadItem,
  MisclassificationReport,
  Playlist,
  Track,
} from '../types/music';

const KEYS = {
  favorites: 'sikoro_favorites_v1',
  playlists: 'sikoro_playlists_v1',
  recentlyPlayed: 'sikoro_recent_played_v1',
  downloads: 'sikoro_downloads_v1',
  recentSearches: 'sikoro_recent_searches_v1',
  settings: 'sikoro_settings_v1',
  reports: 'sikoro_misclassification_reports_v1',
};

export const DEFAULT_SETTINGS: AppSettings = {
  strictMusicFilter: true,
  showUncertainQueue: false,
  preferredAudioQuality: '128kbps_mp3',
  preferredVideoQuality: '360p_mp4',
  saveLabel: 'Music / Sikoro (Browser Offline Library)',
  autoPlayNextInPreview: true,
  enabledSources: {
    deezer: true,
    itunes: true,
    itunes_video: true,
    archive: true,
    musicbrainz: true,
    jamendo: true,
  },
};

function readJson<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return fallback;
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

function writeJson<T>(key: string, value: T): void {
  try {
    localStorage.setItem(key, JSON.stringify(value));
  } catch {
    // Ignore storage quota exceptions gracefully
  }
}

export function loadFavorites(): Track[] {
  return readJson<Track[]>(KEYS.favorites, []);
}

export function saveFavorites(items: Track[]): void {
  writeJson(KEYS.favorites, items);
}

export function loadPlaylists(): Playlist[] {
  return readJson<Playlist[]>(KEYS.playlists, []);
}

export function savePlaylists(items: Playlist[]): void {
  writeJson(KEYS.playlists, items);
}

export function loadRecentlyPlayed(): Track[] {
  return readJson<Track[]>(KEYS.recentlyPlayed, []);
}

export function saveRecentlyPlayed(items: Track[]): void {
  writeJson(KEYS.recentlyPlayed, items.slice(0, 40));
}

export function loadDownloads(): DownloadItem[] {
  const list = readJson<DownloadItem[]>(KEYS.downloads, []);
  // Any item stuck as "downloading" from a previous closed tab should show paused/interrupted
  return list.map((item) =>
    item.status === 'downloading' || item.status === 'queued'
      ? { ...item, status: 'paused', speedBps: 0, error: 'Interrupted when app closed — tap Retry to restart.' }
      : item
  );
}

export function saveDownloads(items: DownloadItem[]): void {
  writeJson(KEYS.downloads, items.slice(0, 200));
}

export function loadRecentSearches(): string[] {
  return readJson<string[]>(KEYS.recentSearches, []);
}

export function saveRecentSearches(items: string[]): void {
  writeJson(KEYS.recentSearches, items.slice(0, 12));
}

export function loadSettings(): AppSettings {
  const saved = readJson<Partial<AppSettings>>(KEYS.settings, {});
  return {
    ...DEFAULT_SETTINGS,
    ...saved,
    enabledSources: {
      ...DEFAULT_SETTINGS.enabledSources,
      ...(saved.enabledSources || {}),
    },
  };
}

export function saveSettings(settings: AppSettings): void {
  writeJson(KEYS.settings, settings);
}

export function loadReports(): MisclassificationReport[] {
  return readJson<MisclassificationReport[]>(KEYS.reports, []);
}

export function saveReports(reports: MisclassificationReport[]): void {
  writeJson(KEYS.reports, reports.slice(0, 100));
}
