import 'dotenv/config';
import express from 'express';
import path from 'path';
import { fileURLToPath } from 'url';
import { Readable } from 'stream';
import type {
  FormatOption,
  ProviderId,
  ProviderStatus,
  SearchResponse,
  Track,
} from './src/types/music.ts';
import { classifyMusicItem } from './src/lib/musicFilter.ts';
import {
  buildCanonicalKey,
  deduplicateTracks,
  extractFeaturedArtists,
  sanitizeFilename,
} from './src/lib/searchEngine.ts';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const PORT = Number(process.env.PORT) || 3000;
const USER_AGENT = 'SikoroVideoMusicDownloader/1.0 (https://sikoro.local)';

const ALLOWED_DOWNLOAD_HOST_SUFFIXES = [
  '.itunes.apple.com',
  'itunes.apple.com',
  '.dzcdn.net',
  'dzcdn.net',
  '.archive.org',
  'archive.org',
  '.jamendo.com',
  'jamendo.com',
  '.jamendo.net',
];

const ALL_PROVIDER_IDS: ProviderId[] = [
  'deezer',
  'itunes',
  'itunes_video',
  'archive',
  'musicbrainz',
  'jamendo',
];

function isAllowedMediaUrl(rawUrl: string): URL | null {
  try {
    const parsed = new URL(rawUrl);
    if (parsed.protocol !== 'https:') return null;
    if (parsed.username || parsed.password) return null;
    if (parsed.port && parsed.port !== '443') return null;
    const host = parsed.hostname.toLowerCase();
    // Block localhost, IP literals, and private hosts
    if (
      host === 'localhost' ||
      host.endsWith('.local') ||
      /^\d{1,3}(\.\d{1,3}){3}$/.test(host) ||
      host.includes(':')
    ) {
      return null;
    }
    const allowed = ALLOWED_DOWNLOAD_HOST_SUFFIXES.some((suffix) =>
      suffix.startsWith('.') ? host.endsWith(suffix) : host === suffix
    );
    return allowed ? parsed : null;
  } catch {
    return null;
  }
}

function isValidArchiveIdentifier(id: string): boolean {
  return /^[A-Za-z0-9._-]{1,180}$/.test(id) && !id.includes('..');
}

function highResArtwork(url: string | undefined): string {
  if (!url) return '';
  return url
    .replace('100x100bb', '600x600bb')
    .replace('60x60bb', '600x600bb')
    .replace('30x30bb', '600x600bb');
}

function safeDurationFromArchiveLength(raw: unknown): number {
  if (typeof raw === 'number' && Number.isFinite(raw)) return Math.round(raw);
  if (typeof raw === 'string') {
    if (raw.includes(':')) {
      const parts = raw.split(':').map((p) => Number(p) || 0);
      if (parts.length === 3) return parts[0] * 3600 + parts[1] * 60 + parts[2];
      if (parts.length === 2) return parts[0] * 60 + parts[1];
    }
    const num = Number(raw);
    if (Number.isFinite(num)) return Math.round(num);
  }
  return 0;
}

// Lightweight TTL cache for search responses (5 minutes, bounded size)
const searchCache = new Map<string, { expiresAt: number; data: SearchResponse }>();
const CACHE_TTL_MS = 5 * 60 * 1000;
const MAX_CACHE_ENTRIES = 80;

function getCached(key: string): SearchResponse | null {
  const entry = searchCache.get(key);
  if (!entry) return null;
  if (Date.now() > entry.expiresAt) {
    searchCache.delete(key);
    return null;
  }
  return entry.data;
}

function setCached(key: string, data: SearchResponse): void {
  if (searchCache.size >= MAX_CACHE_ENTRIES) {
    const oldestKey = searchCache.keys().next().value;
    if (oldestKey) searchCache.delete(oldestKey);
  }
  searchCache.set(key, { expiresAt: Date.now() + CACHE_TTL_MS, data });
}

async function fetchJsonWithTimeout(url: string, timeoutMs = 8000): Promise<any> {
  const res = await fetch(url, {
    headers: { 'User-Agent': USER_AGENT, Accept: 'application/json' },
    signal: AbortSignal.timeout(timeoutMs),
  });
  if (res.status === 429 || res.status === 503) {
    const err = new Error(`Provider rate limited (${res.status})`);
    (err as any).statusCode = res.status;
    throw err;
  }
  if (!res.ok) {
    throw new Error(`HTTP ${res.status}`);
  }
  return res.json();
}

interface ProviderSearchOutput {
  status: ProviderStatus;
  tracks: Track[];
  uncertain: Track[];
  excluded: Track[];
}

function finalizeClassification(
  item: Omit<Track, 'classification' | 'classificationReasons' | 'canonicalKey'>,
  hasExplicitMusicCategory = false
): Track {
  const result = classifyMusicItem({
    title: item.title,
    artist: item.artist,
    album: item.album,
    genre: item.genre,
    description: item.description,
    collection: item.collection,
    source: item.primarySource,
    durationSec: item.durationSec,
    mediaKind: item.kind,
    hasExplicitMusicCategory,
  });
  return {
    ...item,
    canonicalKey: buildCanonicalKey(item),
    classification: result.status,
    classificationReasons: result.reasons,
  };
}

function baseStatus(
  id: ProviderId,
  name: string,
  shortName: string,
  description: string,
  coverageType: ProviderStatus['coverageType']
): ProviderStatus {
  return {
    id,
    name,
    shortName,
    description,
    coverageType,
    status: 'searching',
    totalReported: null,
    collected: 0,
    acceptedMusic: 0,
    excludedCount: 0,
    uncertainCount: 0,
    hasMore: false,
    nextCursor: null,
  };
}

function bucketResults(status: ProviderStatus, items: Track[]): ProviderSearchOutput {
  const tracks: Track[] = [];
  const uncertain: Track[] = [];
  const excluded: Track[] = [];
  for (const item of items) {
    if (item.classification === 'confirmed_music') tracks.push(item);
    else if (item.classification === 'uncertain') uncertain.push(item);
    else excluded.push(item);
  }
  return {
    status: {
      ...status,
      collected: items.length,
      acceptedMusic: tracks.length,
      uncertainCount: uncertain.length,
      excludedCount: excluded.length,
    },
    tracks,
    uncertain,
    excluded,
  };
}

async function searchDeezer(query: string, page: number): Promise<ProviderSearchOutput> {
  const status = baseStatus(
    'deezer',
    'Deezer Catalogue',
    'Deezer',
    'Global uploaded tracks with artwork and 30s MP3 previews (all commercial & independent songs).',
    'full_catalogue_preview'
  );
  const limit = 100;
  const index = (page - 1) * limit;
  try {
    const url = `https://api.deezer.com/search?q=${encodeURIComponent(query)}&limit=${limit}&index=${index}`;
    const json = await fetchJsonWithTimeout(url, 8500);
    if (json?.error) {
      status.status = json.error.code === 4 ? 'rate_limited' : 'error';
      status.message = json.error.message || 'Deezer API error';
      return { status, tracks: [], uncertain: [], excluded: [] };
    }
    const rows: any[] = Array.isArray(json?.data) ? json.data : [];
    const total = typeof json?.total === 'number' ? json.total : null;
    status.status = 'complete';
    status.totalReported = total;
    status.hasMore = Boolean(json?.next) || (total !== null && index + rows.length < total);
    status.nextCursor = status.hasMore ? page + 1 : null;

    const items: Track[] = rows.map((row) => {
      const title = String(row.title || 'Untitled');
      const artist = String(row.artist?.name || 'Unknown Artist');
      const album = String(row.album?.title || 'Single');
      const previewUrl = typeof row.preview === 'string' && row.preview.startsWith('https://')
        ? row.preview
        : undefined;
      const options: FormatOption[] = previewUrl
        ? [
            {
              id: `dz-prev-${row.id}`,
              kind: 'audio',
              format: 'mp3',
              qualityLabel: 'MP3 Preview · 128kbps (30s)',
              bitrateKbps: 128,
              isPreviewOnly: true,
              authorized: true,
              url: previewUrl,
              filename: `${sanitizeFilename(`${artist} - ${title} (Preview)`)}.mp3`,
              licenseNote: 'Authorized 30-second MP3 preview from Deezer',
            },
          ]
        : [];
      return finalizeClassification(
        {
          id: `deezer:${row.id}`,
          title,
          artist,
          featuredArtists: extractFeaturedArtists(title, artist),
          album,
          genre: '',
          releaseDate: '',
          durationSec: Number(row.duration) || 0,
          artworkUrl: row.album?.cover_big || row.album?.cover_medium || row.album?.cover || '',
          kind: 'song',
          primarySource: 'deezer',
          sources: ['deezer'],
          sourceTrackIds: { deezer: String(row.id) },
          sourceUrl: typeof row.link === 'string' ? row.link : undefined,
          previewUrl,
          previewType: previewUrl ? 'audio' : undefined,
          previewDurationSec: previewUrl ? 30 : undefined,
          availability: previewUrl ? 'authorized_preview' : 'metadata_only',
          isCommercial: true,
          downloadOptions: options,
        },
        true
      );
    });

    return bucketResults(status, items);
  } catch (err: any) {
    status.status = err?.statusCode === 429 ? 'rate_limited' : 'error';
    status.message = err?.message || 'Deezer unreachable';
    return { status, tracks: [], uncertain: [], excluded: [] };
  }
}

async function searchItunesSongs(query: string, page: number): Promise<ProviderSearchOutput> {
  const status = baseStatus(
    'itunes',
    'iTunes Audio Catalogue',
    'iTunes Audio',
    'Comprehensive uploaded song catalogue with high-res artwork, genres, release dates, and 30s M4A previews.',
    'full_catalogue_preview'
  );
  const limit = 200;
  const offset = (page - 1) * limit;
  try {
    const url = `https://itunes.apple.com/search?term=${encodeURIComponent(query)}&entity=song&limit=${limit}&offset=${offset}`;
    const json = await fetchJsonWithTimeout(url, 8500);
    const rows: any[] = Array.isArray(json?.results) ? json.results : [];
    const count = typeof json?.resultCount === 'number' ? json.resultCount : rows.length;
    status.status = 'complete';
    status.totalReported = offset + count < limit + offset ? offset + count : null;
    status.hasMore = count === limit && offset + limit < 1000;
    status.nextCursor = status.hasMore ? page + 1 : null;

    const items: Track[] = rows
      .filter((r) => r.wrapperType === 'track' && (r.kind === 'song' || !r.kind))
      .map((row) => {
        const title = String(row.trackName || 'Untitled');
        const artist = String(row.artistName || 'Unknown Artist');
        const album = String(row.collectionName || 'Single');
        const previewUrl =
          typeof row.previewUrl === 'string' && row.previewUrl.startsWith('https://')
            ? row.previewUrl
            : undefined;
        const options: FormatOption[] = previewUrl
          ? [
              {
                id: `it-prev-${row.trackId}`,
                kind: 'audio',
                format: 'm4a',
                qualityLabel: 'M4A Preview · AAC (30s)',
                bitrateKbps: 256,
                isPreviewOnly: true,
                authorized: true,
                url: previewUrl,
                filename: `${sanitizeFilename(`${artist} - ${title} (Preview)`)}.m4a`,
                licenseNote: 'Authorized 30-second audio preview from iTunes',
              },
            ]
          : [];
        return finalizeClassification(
          {
            id: `itunes:${row.trackId}`,
            title,
            artist,
            featuredArtists: extractFeaturedArtists(title, artist),
            album,
            genre: String(row.primaryGenreName || ''),
            releaseDate: String(row.releaseDate || ''),
            durationSec: row.trackTimeMillis ? Math.round(Number(row.trackTimeMillis) / 1000) : 0,
            artworkUrl: highResArtwork(row.artworkUrl100),
            kind: 'song',
            primarySource: 'itunes',
            sources: ['itunes'],
            sourceTrackIds: { itunes: String(row.trackId) },
            sourceUrl: typeof row.trackViewUrl === 'string' ? row.trackViewUrl : undefined,
            previewUrl,
            previewType: previewUrl ? 'audio' : undefined,
            previewDurationSec: previewUrl ? 30 : undefined,
            availability: previewUrl ? 'authorized_preview' : 'metadata_only',
            isCommercial: true,
            downloadOptions: options,
          },
          true
        );
      });

    return bucketResults(status, items);
  } catch (err: any) {
    status.status = err?.statusCode === 429 ? 'rate_limited' : 'error';
    status.message = err?.message || 'iTunes Audio unreachable';
    return { status, tracks: [], uncertain: [], excluded: [] };
  }
}

async function searchItunesVideos(query: string, page: number): Promise<ProviderSearchOutput> {
  const status = baseStatus(
    'itunes_video',
    'iTunes Music Videos',
    'iTunes Video',
    'Official uploaded music videos with MP4 video previews.',
    'full_catalogue_preview'
  );
  const limit = 50;
  const offset = (page - 1) * limit;
  try {
    const url = `https://itunes.apple.com/search?term=${encodeURIComponent(query)}&entity=musicVideo&limit=${limit}&offset=${offset}`;
    const json = await fetchJsonWithTimeout(url, 8000);
    const rows: any[] = Array.isArray(json?.results) ? json.results : [];
    status.status = 'complete';
    status.totalReported = offset + rows.length < offset + limit ? offset + rows.length : null;
    status.hasMore = rows.length === limit;
    status.nextCursor = status.hasMore ? page + 1 : null;

    const items: Track[] = rows.map((row) => {
      const title = String(row.trackName || 'Untitled Video');
      const artist = String(row.artistName || 'Unknown Artist');
      const previewUrl =
        typeof row.previewUrl === 'string' && row.previewUrl.startsWith('https://')
          ? row.previewUrl
          : undefined;
      const options: FormatOption[] = previewUrl
        ? [
            {
              id: `itv-prev-${row.trackId}`,
              kind: 'video',
              format: 'mp4',
              qualityLabel: 'MP4 Video Preview',
              isPreviewOnly: true,
              authorized: true,
              url: previewUrl,
              filename: `${sanitizeFilename(`${artist} - ${title} (Video Preview)`)}.mp4`,
              licenseNote: 'Authorized video preview clip from iTunes',
            },
          ]
        : [];
      return finalizeClassification(
        {
          id: `itunes_video:${row.trackId}`,
          title,
          artist,
          featuredArtists: extractFeaturedArtists(title, artist),
          album: String(row.collectionName || 'Music Video'),
          genre: String(row.primaryGenreName || ''),
          releaseDate: String(row.releaseDate || ''),
          durationSec: row.trackTimeMillis ? Math.round(Number(row.trackTimeMillis) / 1000) : 0,
          artworkUrl: highResArtwork(row.artworkUrl100),
          kind: 'music_video',
          primarySource: 'itunes_video',
          sources: ['itunes_video'],
          sourceTrackIds: { itunes_video: String(row.trackId) },
          sourceUrl: typeof row.trackViewUrl === 'string' ? row.trackViewUrl : undefined,
          previewUrl,
          previewType: previewUrl ? 'video' : undefined,
          previewDurationSec: previewUrl ? 30 : undefined,
          availability: previewUrl ? 'authorized_preview' : 'metadata_only',
          isCommercial: true,
          downloadOptions: options,
        },
        true
      );
    });

    return bucketResults(status, items);
  } catch (err: any) {
    status.status = err?.statusCode === 429 ? 'rate_limited' : 'error';
    status.message = err?.message || 'iTunes Video unreachable';
    return { status, tracks: [], uncertain: [], excluded: [] };
  }
}

async function resolveArchiveMediaOptions(identifier: string, title: string, artist: string): Promise<{
  options: FormatOption[];
  previewUrl?: string;
  previewType?: 'audio' | 'video';
  durationSec?: number;
  kindHint?: 'song' | 'music_video';
}> {
  if (!isValidArchiveIdentifier(identifier)) {
    return { options: [] };
  }
  try {
    const meta = await fetchJsonWithTimeout(
      `https://archive.org/metadata/${encodeURIComponent(identifier)}`,
      5500
    );
    const files: any[] = Array.isArray(meta?.files) ? meta.files : [];
    const options: FormatOption[] = [];
    let bestAudioPreview: string | undefined;
    let bestVideoPreview: string | undefined;
    let durationSec = 0;

    // Pick audio files (prefer 128kbps MP3 when present)
    const mp3Files = files.filter((f) => typeof f.name === 'string' && /\.mp3$/i.test(f.name) && f.source !== 'private');
    const mp4Files = files.filter((f) => typeof f.name === 'string' && /\.mp4$/i.test(f.name) && f.source !== 'private');

    // Limit to first 2 mp3 derivatives to keep row metadata crisp (full list available via /api/archive/files)
    const sortedMp3 = [...mp3Files].sort((a, b) => {
      const a128 = Math.abs((Number(a.bitrate) || 0) - 128);
      const b128 = Math.abs((Number(b.bitrate) || 0) - 128);
      return a128 - b128;
    });

    if (sortedMp3[0]) {
      const f = sortedMp3[0];
      const url = `https://archive.org/download/${encodeURIComponent(identifier)}/${encodeURIComponent(f.name).replace(/%2F/g, '/')}`;
      const bitrate = Number(f.bitrate) ? Math.round(Number(f.bitrate)) : 128;
      durationSec = durationSec || safeDurationFromArchiveLength(f.length);
      bestAudioPreview = url;
      options.push({
        id: `ia-mp3-${identifier}`,
        kind: 'audio',
        format: 'mp3',
        qualityLabel: `${bitrate}kbps MP3`,
        bitrateKbps: bitrate,
        isPreviewOnly: false,
        authorized: true,
        url,
        filename: `${sanitizeFilename(`${artist} - ${title}`)}.mp3`,
        sizeBytes: Number(f.size) || undefined,
        licenseNote: 'Public / archived full audio file on Internet Archive',
      });
    }

    // Sort MP4 preferring exact 360p height
    const sortedMp4 = [...mp4Files].sort((a, b) => {
      const aDiff = Math.abs((Number(a.height) || 480) - 360);
      const bDiff = Math.abs((Number(b.height) || 480) - 360);
      return aDiff - bDiff;
    });

    for (const f of sortedMp4.slice(0, 2)) {
      const url = `https://archive.org/download/${encodeURIComponent(identifier)}/${encodeURIComponent(f.name).replace(/%2F/g, '/')}`;
      const height = Number(f.height) || undefined;
      durationSec = durationSec || safeDurationFromArchiveLength(f.length);
      if (!bestVideoPreview) bestVideoPreview = url;
      options.push({
        id: `ia-mp4-${identifier}-${height || 'std'}`,
        kind: 'video',
        format: 'mp4',
        qualityLabel: height ? `${height}p MP4` : 'MP4 Video',
        resolutionHeight: height,
        isPreviewOnly: false,
        authorized: true,
        url,
        filename: `${sanitizeFilename(`${artist} - ${title}${height ? ` (${height}p)` : ''}`)}.mp4`,
        sizeBytes: Number(f.size) || undefined,
        licenseNote: 'Public / archived full video file on Internet Archive',
      });
    }

    if (bestVideoPreview && !bestAudioPreview) {
      return {
        options,
        previewUrl: bestVideoPreview,
        previewType: 'video',
        durationSec,
        kindHint: 'music_video',
      };
    }

    return {
      options,
      previewUrl: bestAudioPreview || bestVideoPreview,
      previewType: bestAudioPreview ? 'audio' : bestVideoPreview ? 'video' : undefined,
      durationSec,
      kindHint: mp4Files.length > 0 && mp3Files.length === 0 ? 'music_video' : 'song',
    };
  } catch {
    return { options: [] };
  }
}

async function searchInternetArchive(query: string, page: number): Promise<ProviderSearchOutput> {
  const status = baseStatus(
    'archive',
    'Internet Archive',
    'Archive.org',
    'Open archival audio & concert videos offering real authorized full MP3 and 360p MP4 downloads.',
    'free_downloadable'
  );
  const rowsPerPage = 24;
  const safeQ = query.replace(/[()[\]{}^~*:\\"]/g, ' ').trim();
  const luceneQuery = `(title:(${safeQ}) OR creator:(${safeQ}) OR subject:(${safeQ})) AND mediatype:(audio OR movies)`;
  try {
    const params = new URLSearchParams({
      q: luceneQuery,
      output: 'json',
      rows: String(rowsPerPage),
      page: String(page),
      sort: 'downloads desc',
    });
    params.append('fl[]', 'identifier');
    params.append('fl[]', 'title');
    params.append('fl[]', 'creator');
    params.append('fl[]', 'mediatype');
    params.append('fl[]', 'date');
    params.append('fl[]', 'subject');
    params.append('fl[]', 'collection');
    params.append('fl[]', 'description');

    const json = await fetchJsonWithTimeout(
      `https://archive.org/advancedsearch.php?${params.toString()}`,
      9000
    );
    const docs: any[] = Array.isArray(json?.response?.docs) ? json.response.docs : [];
    const total = typeof json?.response?.numFound === 'number' ? json.response.numFound : null;

    status.status = 'complete';
    status.totalReported = total;
    status.hasMore = total !== null && page * rowsPerPage < total && page < 10;
    status.nextCursor = status.hasMore ? page + 1 : null;

    // Pre-classify before expensive metadata file resolution so we skip resolving interviews/podcasts!
    const preEvaluated = docs.map((doc) => {
      const title = Array.isArray(doc.title) ? doc.title[0] : String(doc.title || doc.identifier);
      const artist = Array.isArray(doc.creator)
        ? doc.creator.join(', ')
        : String(doc.creator || 'Internet Archive Contributor');
      const collection = Array.isArray(doc.collection)
        ? doc.collection.join(', ')
        : String(doc.collection || '');
      const subject = Array.isArray(doc.subject)
        ? doc.subject.join(', ')
        : String(doc.subject || '');
      const description = Array.isArray(doc.description)
        ? doc.description.join(' ')
        : String(doc.description || '');
      const kind: 'song' | 'music_video' = doc.mediatype === 'movies' ? 'music_video' : 'song';

      const preClass = classifyMusicItem({
        title,
        artist,
        genre: subject,
        collection,
        description,
        source: 'archive',
        mediaKind: kind,
      });

      return { doc, title, artist, collection, subject, description, kind, preClass };
    });

    // Resolve actual downloadable MP3/MP4 files for confirmed & uncertain items (up to 10 parallel fetches)
    const itemsToResolve = preEvaluated
      .filter((p) => p.preClass.status !== 'excluded_non_music')
      .slice(0, 10);
    const resolvedMap = new Map<string, Awaited<ReturnType<typeof resolveArchiveMediaOptions>>>();
    await Promise.all(
      itemsToResolve.map(async (entry) => {
        const media = await resolveArchiveMediaOptions(
          String(entry.doc.identifier),
          entry.title,
          entry.artist
        );
        resolvedMap.set(String(entry.doc.identifier), media);
      })
    );

    const items: Track[] = preEvaluated.map((entry) => {
      const id = String(entry.doc.identifier);
      const resolved = resolvedMap.get(id);
      const options = resolved?.options || [];
      const hasFullVideo = options.some((o) => o.kind === 'video' && !o.isPreviewOnly);
      const hasFullAudio = options.some((o) => o.kind === 'audio' && !o.isPreviewOnly);
      const kind = resolved?.kindHint || entry.kind;

      return finalizeClassification({
        id: `archive:${id}`,
        title: entry.title,
        artist: entry.artist,
        featuredArtists: extractFeaturedArtists(entry.title, entry.artist),
        album: entry.collection.split(',')[0] || 'Internet Archive',
        genre: entry.subject.split(',')[0] || '',
        releaseDate: String(entry.doc.date || ''),
        durationSec: resolved?.durationSec || 0,
        artworkUrl: `https://archive.org/services/img/${encodeURIComponent(id)}`,
        kind,
        primarySource: 'archive',
        sources: ['archive'],
        sourceTrackIds: { archive: id },
        archiveIdentifier: id,
        sourceUrl: `https://archive.org/details/${encodeURIComponent(id)}`,
        previewUrl: resolved?.previewUrl,
        previewType: resolved?.previewType,
        availability: hasFullAudio
          ? 'free_full_audio'
          : hasFullVideo
          ? 'free_full_video'
          : 'metadata_only',
        isCommercial: false,
        downloadOptions: options,
        description: entry.description.slice(0, 400),
        collection: entry.collection,
      });
    });

    return bucketResults(status, items);
  } catch (err: any) {
    status.status = err?.statusCode === 429 ? 'rate_limited' : 'error';
    status.message = err?.message || 'Internet Archive unreachable';
    return { status, tracks: [], uncertain: [], excluded: [] };
  }
}

async function searchMusicBrainz(query: string, page: number): Promise<ProviderSearchOutput> {
  const status = baseStatus(
    'musicbrainz',
    'MusicBrainz',
    'MusicBrainz',
    'Open community music encyclopedia listing complete studio recordings & credits (metadata index only).',
    'metadata_index'
  );
  const limit = 100;
  const offset = (page - 1) * limit;
  try {
    const url = `https://musicbrainz.org/ws/2/recording/?query=${encodeURIComponent(query)}&fmt=json&limit=${limit}&offset=${offset}`;
    let json: any;
    try {
      json = await fetchJsonWithTimeout(url, 8000);
    } catch (firstErr: any) {
      if (firstErr?.statusCode === 503) {
        await new Promise((r) => setTimeout(r, 750));
        json = await fetchJsonWithTimeout(url, 8000);
      } else {
        throw firstErr;
      }
    }
    const recordings: any[] = Array.isArray(json?.recordings) ? json.recordings : [];
    const total = typeof json?.count === 'number' ? json.count : null;
    status.status = 'complete';
    status.totalReported = total;
    status.hasMore = total !== null && offset + recordings.length < total;
    status.nextCursor = status.hasMore ? page + 1 : null;

    const items: Track[] = recordings.map((rec) => {
      const title = String(rec.title || 'Untitled');
      const credits: any[] = Array.isArray(rec['artist-credit']) ? rec['artist-credit'] : [];
      const artist =
        credits.map((c) => `${c.name || c.artist?.name || ''}${c.joinphrase || ''}`).join('').trim() ||
        'Unknown Artist';
      const firstRelease = Array.isArray(rec.releases) && rec.releases[0] ? rec.releases[0] : null;
      const tags: any[] = Array.isArray(rec.tags) ? rec.tags : [];
      const topTag = tags.sort((a, b) => (b.count || 0) - (a.count || 0))[0]?.name || '';
      return finalizeClassification(
        {
          id: `musicbrainz:${rec.id}`,
          title,
          artist,
          featuredArtists: extractFeaturedArtists(title, artist),
          album: String(firstRelease?.title || 'Unknown Album'),
          genre: String(topTag),
          releaseDate: String(rec['first-release-date'] || firstRelease?.date || ''),
          durationSec: rec.length ? Math.round(Number(rec.length) / 1000) : 0,
          artworkUrl: '',
          kind: 'song',
          primarySource: 'musicbrainz',
          sources: ['musicbrainz'],
          sourceTrackIds: { musicbrainz: String(rec.id) },
          sourceUrl: `https://musicbrainz.org/recording/${encodeURIComponent(String(rec.id))}`,
          availability: 'metadata_only',
          isCommercial: true,
          downloadOptions: [],
        },
        true
      );
    });

    return bucketResults(status, items);
  } catch (err: any) {
    status.status = err?.statusCode === 503 || err?.statusCode === 429 ? 'rate_limited' : 'error';
    status.message = err?.message || 'MusicBrainz unreachable';
    return { status, tracks: [], uncertain: [], excluded: [] };
  }
}

async function searchJamendo(query: string, page: number): Promise<ProviderSearchOutput> {
  const status = baseStatus(
    'jamendo',
    'Jamendo Creative Commons',
    'Jamendo CC',
    'Independent Creative Commons artists offering free authorized full-length MP3 downloads.',
    'free_downloadable'
  );
  const clientId = (process.env.JAMENDO_CLIENT_ID || '').trim();
  if (!clientId) {
    status.status = 'unavailable';
    status.message = 'Optional server key JAMENDO_CLIENT_ID is not configured.';
    return { status, tracks: [], uncertain: [], excluded: [] };
  }
  const limit = 50;
  const offset = (page - 1) * limit;
  try {
    const url = `https://api.jamendo.com/v3.0/tracks/?client_id=${encodeURIComponent(
      clientId
    )}&format=json&limit=${limit}&offset=${offset}&search=${encodeURIComponent(query)}&audioformat=mp32`;
    const json = await fetchJsonWithTimeout(url, 8000);
    const rows: any[] = Array.isArray(json?.results) ? json.results : [];
    const total =
      typeof json?.headers?.results_fullcount === 'number'
        ? json.headers.results_fullcount
        : null;
    status.status = 'complete';
    status.totalReported = total;
    status.hasMore = total !== null ? offset + rows.length < total : rows.length === limit;
    status.nextCursor = status.hasMore ? page + 1 : null;

    const items: Track[] = rows.map((row) => {
      const title = String(row.name || 'Untitled');
      const artist = String(row.artist_name || 'Unknown Artist');
      const audioUrl = typeof row.audio === 'string' && row.audio.startsWith('https://') ? row.audio : undefined;
      const downloadUrl =
        row.audiodownload_allowed && typeof row.audiodownload === 'string' && row.audiodownload.startsWith('https://')
          ? row.audiodownload
          : undefined;
      const options: FormatOption[] = downloadUrl
        ? [
            {
              id: `jm-mp3-${row.id}`,
              kind: 'audio',
              format: 'mp3',
              qualityLabel: 'MP3 Download (Full)',
              bitrateKbps: 128,
              isPreviewOnly: false,
              authorized: true,
              url: downloadUrl,
              filename: `${sanitizeFilename(`${artist} - ${title}`)}.mp3`,
              licenseNote: String(row.license_ccurl || 'Creative Commons licensed'),
            },
          ]
        : [];
      return finalizeClassification(
        {
          id: `jamendo:${row.id}`,
          title,
          artist,
          featuredArtists: extractFeaturedArtists(title, artist),
          album: String(row.album_name || 'Single'),
          genre: '',
          releaseDate: String(row.releasedate || ''),
          durationSec: Number(row.duration) || 0,
          artworkUrl: String(row.album_image || row.image || ''),
          kind: 'song',
          primarySource: 'jamendo',
          sources: ['jamendo'],
          sourceTrackIds: { jamendo: String(row.id) },
          sourceUrl: typeof row.shareurl === 'string' ? row.shareurl : undefined,
          previewUrl: audioUrl,
          previewType: audioUrl ? 'audio' : undefined,
          availability: downloadUrl ? 'free_full_audio' : audioUrl ? 'authorized_preview' : 'metadata_only',
          isCommercial: false,
          downloadOptions: options,
        },
        true
      );
    });

    return bucketResults(status, items);
  } catch (err: any) {
    status.status = 'error';
    status.message = err?.message || 'Jamendo unreachable';
    return { status, tracks: [], uncertain: [], excluded: [] };
  }
}

async function startServer() {
  const app = express();
  app.disable('x-powered-by');
  app.use(express.json({ limit: '1mb' }));

  app.get('/api/sources', (_req, res) => {
    const jamendoConfigured = Boolean((process.env.JAMENDO_CLIENT_ID || '').trim());
    res.json({
      sources: [
        {
          id: 'deezer',
          name: 'Deezer Catalogue',
          configured: true,
          coverage: 'All uploaded tracks (commercial & independent) with 30s MP3 previews and pagination.',
        },
        {
          id: 'itunes',
          name: 'iTunes Audio Catalogue',
          configured: true,
          coverage: 'All uploaded songs with genres, release dates, high-res artwork, and 30s M4A previews.',
        },
        {
          id: 'itunes_video',
          name: 'iTunes Music Videos',
          configured: true,
          coverage: 'Official uploaded music videos with authorized MP4 preview clips.',
        },
        {
          id: 'archive',
          name: 'Internet Archive',
          configured: true,
          coverage: 'Public & archived music tracks and concert videos with authorized full MP3 and 360p MP4 downloads.',
        },
        {
          id: 'musicbrainz',
          name: 'MusicBrainz',
          configured: true,
          coverage: 'Open music encyclopedia covering complete studio recordings and performer credits (metadata only).',
        },
        {
          id: 'jamendo',
          name: 'Jamendo Creative Commons',
          configured: jamendoConfigured,
          coverage: jamendoConfigured
            ? 'Creative Commons artists with authorized full MP3 downloads.'
            : 'Unavailable until JAMENDO_CLIENT_ID is configured in server environment.',
        },
      ],
    });
  });

  app.get('/api/search', async (req, res) => {
    const query = String(req.query.q || '').trim().slice(0, 120);
    if (!query) {
      res.status(400).json({ error: 'Search query is required.' });
      return;
    }
    const pageRaw = Number(req.query.page || 1);
    const page = Number.isFinite(pageRaw) ? Math.min(Math.max(Math.floor(pageRaw), 1), 15) : 1;

    const requestedSourcesRaw = String(req.query.sources || '').trim();
    const enabledSources: ProviderId[] = requestedSourcesRaw
      ? requestedSourcesRaw
          .split(',')
          .map((s) => s.trim() as ProviderId)
          .filter((s) => ALL_PROVIDER_IDS.includes(s))
      : ALL_PROVIDER_IDS;

    const cacheKey = `${query.toLowerCase()}::p${page}::${enabledSources.slice().sort().join(',')}`;
    const cached = getCached(cacheKey);
    if (cached) {
      res.json(cached);
      return;
    }

    const tasks: Promise<ProviderSearchOutput>[] = enabledSources.map((id) => {
      switch (id) {
        case 'deezer':
          return searchDeezer(query, page);
        case 'itunes':
          return searchItunesSongs(query, page);
        case 'itunes_video':
          return searchItunesVideos(query, page);
        case 'archive':
          return searchInternetArchive(query, page);
        case 'musicbrainz':
          return searchMusicBrainz(query, page);
        case 'jamendo':
          return searchJamendo(query, page);
      }
    });

    const results = await Promise.all(tasks);
    const allTracks = results.flatMap((r) => r.tracks);
    const allUncertain = results.flatMap((r) => r.uncertain);
    const allExcluded = results.flatMap((r) => r.excluded);
    const sources = results.map((r) => r.status);

    const { tracks: dedupedTracks, duplicatesRemoved } = deduplicateTracks(allTracks);
    const totalReportedAcrossSources = sources.reduce(
      (sum, s) => sum + (s.totalReported ?? s.acceptedMusic),
      0
    );

    const payload: SearchResponse = {
      query,
      page,
      tracks: dedupedTracks,
      uncertain: allUncertain,
      excluded: allExcluded,
      sources,
      totalReportedAcrossSources,
      duplicatesRemoved,
      searchedAt: new Date().toISOString(),
    };

    setCached(cacheKey, payload);
    res.json(payload);
  });

  app.get('/api/archive/files', async (req, res) => {
    const id = String(req.query.id || '').trim();
    const title = String(req.query.title || 'Track').trim().slice(0, 120);
    const artist = String(req.query.artist || 'Artist').trim().slice(0, 120);
    if (!isValidArchiveIdentifier(id)) {
      res.status(400).json({ error: 'Invalid archive identifier.' });
      return;
    }
    try {
      const meta = await fetchJsonWithTimeout(
        `https://archive.org/metadata/${encodeURIComponent(id)}`,
        8000
      );
      const files: any[] = Array.isArray(meta?.files) ? meta.files : [];
      const options: FormatOption[] = files
        .filter((f) => typeof f.name === 'string' && /\.(mp3|m4a|mp4|ogg)$/i.test(f.name) && f.source !== 'private')
        .slice(0, 30)
        .map((f, idx) => {
          const isVideo = /\.mp4$/i.test(f.name);
          const ext = (f.name.split('.').pop() || 'mp3').toLowerCase() as FormatOption['format'];
          const height = Number(f.height) || undefined;
          const bitrate = Number(f.bitrate) ? Math.round(Number(f.bitrate)) : undefined;
          const qualityLabel = isVideo
            ? height
              ? `${height}p MP4`
              : 'MP4 Video'
            : `${bitrate ? `${bitrate}kbps ` : ''}${ext.toUpperCase()}`;
          return {
            id: `ia-file-${id}-${idx}`,
            kind: isVideo ? 'video' : 'audio',
            format: ext,
            qualityLabel,
            bitrateKbps: bitrate,
            resolutionHeight: height,
            isPreviewOnly: false,
            authorized: true,
            url: `https://archive.org/download/${encodeURIComponent(id)}/${encodeURIComponent(f.name).replace(/%2F/g, '/')}`,
            filename: `${sanitizeFilename(`${artist} - ${title} (${qualityLabel})`)}.${ext}`,
            sizeBytes: Number(f.size) || undefined,
            licenseNote: 'Archived file on Internet Archive',
          };
        });
      res.json({ identifier: id, options });
    } catch (err: any) {
      res.status(502).json({ error: err?.message || 'Unable to load archive file list.' });
    }
  });

  // Safe streaming download proxy strictly restricted to authorized provider HTTPS hosts
  app.get('/api/download', async (req, res) => {
    const rawUrl = String(req.query.url || '').trim();
    const rawFilename = String(req.query.filename || 'sikoro-media').trim();
    const parsed = isAllowedMediaUrl(rawUrl);
    if (!parsed) {
      res.status(400).json({ error: 'Only authorized HTTPS music catalogue media URLs are permitted.' });
      return;
    }

    const extMatch = parsed.pathname.toLowerCase().match(/\.(mp3|m4a|mp4|ogg)$/);
    const fallbackExt = extMatch ? extMatch[1] : 'mp3';
    const cleanBase = sanitizeFilename(rawFilename.replace(/\.(mp3|m4a|mp4|ogg)$/i, '')) || 'sikoro-track';
    const safeFilename = `${cleanBase}.${fallbackExt}`;

    const upstreamHeaders: Record<string, string> = {
      'User-Agent': USER_AGENT,
    };
    if (typeof req.headers.range === 'string' && /^bytes=\d*-\d*$/.test(req.headers.range)) {
      upstreamHeaders.Range = req.headers.range;
    }

    try {
      // Handle redirects manually to ensure every redirect hop stays inside allowlist
      let targetUrl = parsed.toString();
      let upstream: Response | null = null;
      for (let hop = 0; hop < 4; hop++) {
        upstream = await fetch(targetUrl, {
          headers: upstreamHeaders,
          redirect: 'manual',
          signal: AbortSignal.timeout(25000),
        });
        if (upstream.status >= 300 && upstream.status < 400) {
          const location = upstream.headers.get('location');
          if (!location) break;
          const next = new URL(location, targetUrl).toString();
          const checked = isAllowedMediaUrl(next);
          if (!checked) {
            res.status(403).json({ error: 'Redirect target is not in the authorized media host list.' });
            return;
          }
          targetUrl = checked.toString();
          continue;
        }
        break;
      }

      if (!upstream || (!upstream.ok && upstream.status !== 206)) {
        res.status(upstream?.status || 502).json({
          error: `Upstream provider returned HTTP ${upstream?.status || 502}.`,
        });
        return;
      }

      const contentType = upstream.headers.get('content-type') || 'application/octet-stream';
      // Guard against HTML error pages masquerading as media downloads
      if (contentType.includes('text/html')) {
        res.status(502).json({ error: 'Upstream returned an unexpected web page instead of a media file.' });
        return;
      }

      res.status(upstream.status);
      res.setHeader('Content-Type', contentType);
      const contentLength = upstream.headers.get('content-length');
      if (contentLength) res.setHeader('Content-Length', contentLength);
      const acceptRanges = upstream.headers.get('accept-ranges');
      if (acceptRanges) res.setHeader('Accept-Ranges', acceptRanges);
      const contentRange = upstream.headers.get('content-range');
      if (contentRange) res.setHeader('Content-Range', contentRange);
      res.setHeader('Content-Disposition', `attachment; filename="${safeFilename}"`);
      res.setHeader('X-Content-Type-Options', 'nosniff');

      if (!upstream.body) {
        res.end();
        return;
      }
      const nodeStream = Readable.fromWeb(upstream.body as any);
      req.on('close', () => {
        nodeStream.destroy();
      });
      nodeStream.on('error', () => {
        if (!res.headersSent) res.status(502).end();
        else res.end();
      });
      nodeStream.pipe(res);
    } catch (err: any) {
      if (!res.headersSent) {
        res.status(502).json({ error: err?.message || 'Failed to stream authorized media file.' });
      }
    }
  });

  // Dev Vite middleware vs production static serve
  const isProd = process.env.NODE_ENV === 'production';
  if (!isProd) {
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distPath = path.resolve(__dirname, 'dist');
    app.use(express.static(distPath));
    app.get('*', (_req, res) => {
      res.sendFile(path.join(distPath, 'index.html'));
    });
  }

  app.listen(PORT, '0.0.0.0', () => {
    console.log(`Sikoro server listening on http://localhost:${PORT}`);
  });
}

startServer().catch((err) => {
  console.error('Failed to start Sikoro server:', err);
  process.exit(1);
});
