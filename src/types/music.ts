export type ProviderId =
  | 'itunes'
  | 'itunes_video'
  | 'deezer'
  | 'archive'
  | 'musicbrainz'
  | 'jamendo';

export type MediaKind = 'song' | 'music_video';

export type ClassificationStatus =
  | 'confirmed_music'
  | 'uncertain'
  | 'excluded_non_music';

export type DownloadAvailability =
  | 'free_full_audio'
  | 'free_full_video'
  | 'authorized_preview'
  | 'metadata_only';

export interface FormatOption {
  id: string;
  kind: 'audio' | 'video';
  format: 'mp3' | 'm4a' | 'mp4' | 'ogg';
  qualityLabel: string;
  bitrateKbps?: number;
  resolutionHeight?: number;
  isPreviewOnly: boolean;
  authorized: boolean;
  url: string;
  filename: string;
  sizeBytes?: number;
  licenseNote: string;
}

export interface Track {
  id: string;
  canonicalKey: string;
  title: string;
  artist: string;
  featuredArtists: string[];
  album: string;
  genre: string;
  releaseDate: string;
  durationSec: number;
  artworkUrl: string;
  kind: MediaKind;
  primarySource: ProviderId;
  sources: ProviderId[];
  sourceTrackIds: Partial<Record<ProviderId, string>>;
  sourceUrl?: string;
  archiveIdentifier?: string;
  previewUrl?: string;
  previewType?: 'audio' | 'video';
  previewDurationSec?: number;
  availability: DownloadAvailability;
  isCommercial: boolean;
  downloadOptions: FormatOption[];
  classification: ClassificationStatus;
  classificationReasons: string[];
  description?: string;
  collection?: string;
}

export interface ProviderStatus {
  id: ProviderId;
  name: string;
  shortName: string;
  description: string;
  coverageType: 'full_catalogue_preview' | 'free_downloadable' | 'metadata_index';
  status: 'idle' | 'searching' | 'complete' | 'rate_limited' | 'unavailable' | 'error';
  totalReported: number | null;
  collected: number;
  acceptedMusic: number;
  excludedCount: number;
  uncertainCount: number;
  hasMore: boolean;
  nextCursor: number | null;
  message?: string;
}

export interface SearchResponse {
  query: string;
  page: number;
  tracks: Track[];
  uncertain: Track[];
  excluded: Track[];
  sources: ProviderStatus[];
  totalReportedAcrossSources: number;
  duplicatesRemoved: number;
  searchedAt: string;
}

export type SortKey =
  | 'relevance'
  | 'title'
  | 'artist'
  | 'album'
  | 'releaseDate'
  | 'duration';

export type DurationBucket = 'all' | 'short' | 'medium' | 'long';

export interface FilterOptions {
  kind: 'all' | 'song' | 'music_video';
  availability: 'all' | 'downloadable_audio' | 'downloadable_video' | 'preview_only' | 'metadata_only';
  source: 'all' | ProviderId;
  genre: string;
  duration: DurationBucket;
  searchWithin: string;
}

export type DownloadStatus =
  | 'queued'
  | 'downloading'
  | 'paused'
  | 'completed'
  | 'failed'
  | 'cancelled';

export interface DownloadItem {
  id: string;
  trackId: string;
  title: string;
  artist: string;
  album: string;
  artworkUrl: string;
  source: ProviderId;
  option: FormatOption;
  status: DownloadStatus;
  progressPct: number;
  bytesDownloaded: number;
  totalBytes: number | null;
  speedBps: number;
  startedAt: number;
  completedAt?: number;
  error?: string;
  storedOffline: boolean;
  mimeType?: string;
  durationSec: number;
}

export interface Playlist {
  id: string;
  name: string;
  description: string;
  createdAt: number;
  updatedAt: number;
  tracks: Track[];
}

export interface MisclassificationReport {
  id: string;
  trackId: string;
  title: string;
  artist: string;
  source: ProviderId;
  reason: string;
  reportedAt: number;
}

export interface AppSettings {
  strictMusicFilter: boolean;
  showUncertainQueue: boolean;
  preferredAudioQuality: '128kbps_mp3' | 'source_best';
  preferredVideoQuality: '360p_mp4' | 'source_best';
  saveLabel: string;
  autoPlayNextInPreview: boolean;
  enabledSources: Record<ProviderId, boolean>;
}

export type NavTab =
  | 'home'
  | 'search'
  | 'downloads'
  | 'library'
  | 'player'
  | 'settings';
