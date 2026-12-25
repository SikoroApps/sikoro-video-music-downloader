import type {
  FilterOptions,
  FormatOption,
  ProviderId,
  SortKey,
  Track,
} from '../types/music';

const DIACRITIC_REGEX = /[\u0300-\u036f]/g;

export function normalizeText(value: string): string {
  return (value || '')
    .toLowerCase()
    .normalize('NFD')
    .replace(DIACRITIC_REGEX, '')
    .replace(/&/g, ' and ')
    .replace(/[^\p{L}\p{N}\s]/gu, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

export function stripVersionDecorators(title: string): string {
  return normalizeText(
    (title || '')
      .replace(/\((?:feat|ft|featuring|remaster(?:ed)?|live|radio\s*edit|single\s*version|album\s*version|mono|stereo|deluxe|bonus\s*track)[^)]*\)/gi, ' ')
      .replace(/\[(?:feat|ft|featuring|remaster(?:ed)?|live|official[^]]*)[^]]*\]/gi, ' ')
      .replace(/\b(?:feat|ft|featuring)\b.*$/i, ' ')
  );
}

export function extractPrimaryArtist(artist: string): string {
  const cleaned = normalizeText(artist || '');
  const parts = cleaned.split(/\b(?:and|feat|ft|featuring|with|vs|x|et|les)\b/);
  return (parts[0] || cleaned).trim();
}

export function extractFeaturedArtists(title: string, artist: string): string[] {
  const found = new Set<string>();
  const combined = `${title || ''} ${artist || ''}`;
  const regex = /(?:feat\.?|ft\.?|featuring)\s+([^()[\]|—–-]+)/gi;
  let match: RegExpExecArray | null;
  while ((match = regex.exec(combined)) !== null) {
    const names = match[1]
      .split(/,|&|\band\b|\bwith\b/i)
      .map((s) => s.trim())
      .filter((s) => s.length >= 2 && s.length <= 60);
    for (const n of names) {
      found.add(n);
    }
  }
  return Array.from(found);
}

export function buildCanonicalKey(track: Pick<Track, 'title' | 'artist' | 'kind'>): string {
  const baseTitle = stripVersionDecorators(track.title) || normalizeText(track.title);
  const baseArtist = extractPrimaryArtist(track.artist) || normalizeText(track.artist);
  return `${track.kind}::${baseTitle}::${baseArtist}`;
}

const SOURCE_PRIORITY: Record<ProviderId, number> = {
  archive: 5,
  jamendo: 4,
  deezer: 3,
  itunes: 2,
  itunes_video: 2,
  musicbrainz: 1,
};

const AVAILABILITY_PRIORITY: Record<Track['availability'], number> = {
  free_full_audio: 4,
  free_full_video: 4,
  authorized_preview: 2,
  metadata_only: 1,
};

function mergeFormatOptions(existing: FormatOption[], incoming: FormatOption[]): FormatOption[] {
  const map = new Map<string, FormatOption>();
  for (const opt of [...existing, ...incoming]) {
    const key = `${opt.kind}:${opt.format}:${opt.qualityLabel}:${opt.isPreviewOnly ? 'prev' : 'full'}`;
    const prev = map.get(key);
    if (!prev || (!prev.authorized && opt.authorized) || (!prev.sizeBytes && opt.sizeBytes)) {
      map.set(key, opt);
    }
  }
  return Array.from(map.values()).sort((a, b) => {
    if (a.isPreviewOnly !== b.isPreviewOnly) return a.isPreviewOnly ? 1 : -1;
    if (a.kind !== b.kind) return a.kind === 'audio' ? -1 : 1;
    return (b.bitrateKbps || b.resolutionHeight || 0) - (a.bitrateKbps || a.resolutionHeight || 0);
  });
}

function mergeTracks(base: Track, extra: Track): Track {
  const baseScore = SOURCE_PRIORITY[base.primarySource] + (base.previewUrl ? 2 : 0) + (base.artworkUrl ? 1 : 0);
  const extraScore = SOURCE_PRIORITY[extra.primarySource] + (extra.previewUrl ? 2 : 0) + (extra.artworkUrl ? 1 : 0);

  const primary = extraScore > baseScore ? extra : base;
  const secondary = extraScore > baseScore ? base : extra;

  const sources = Array.from(new Set([...base.sources, ...extra.sources]));
  const sourceTrackIds = { ...base.sourceTrackIds, ...extra.sourceTrackIds };
  const featuredArtists = Array.from(new Set([...base.featuredArtists, ...extra.featuredArtists]));
  const downloadOptions = mergeFormatOptions(base.downloadOptions, extra.downloadOptions);

  const bestAvailability =
    AVAILABILITY_PRIORITY[extra.availability] > AVAILABILITY_PRIORITY[base.availability]
      ? extra.availability
      : base.availability;

  return {
    ...primary,
    album: primary.album && primary.album !== 'Single' && primary.album !== 'Unknown Album'
      ? primary.album
      : secondary.album || primary.album,
    genre: primary.genre || secondary.genre,
    releaseDate: primary.releaseDate || secondary.releaseDate,
    durationSec: primary.durationSec || secondary.durationSec,
    artworkUrl: primary.artworkUrl || secondary.artworkUrl,
    previewUrl: primary.previewUrl || secondary.previewUrl,
    previewType: primary.previewUrl ? primary.previewType : secondary.previewType,
    previewDurationSec: primary.previewDurationSec || secondary.previewDurationSec,
    archiveIdentifier: primary.archiveIdentifier || secondary.archiveIdentifier,
    sourceUrl: primary.sourceUrl || secondary.sourceUrl,
    availability: bestAvailability,
    isCommercial: base.isCommercial && extra.isCommercial,
    sources,
    sourceTrackIds,
    featuredArtists,
    downloadOptions,
    classificationReasons: Array.from(
      new Set([...base.classificationReasons, ...extra.classificationReasons])
    ),
  };
}

export function deduplicateTracks(tracks: Track[]): { tracks: Track[]; duplicatesRemoved: number } {
  const buckets = new Map<string, Track[]>();
  let duplicatesRemoved = 0;

  for (const raw of tracks) {
    const key = raw.canonicalKey || buildCanonicalKey(raw);
    const track: Track = { ...raw, canonicalKey: key };
    const bucket = buckets.get(key);
    if (!bucket) {
      buckets.set(key, [track]);
      continue;
    }

    // Merge if duration is unknown on either track or within 12 seconds
    const matchIndex = bucket.findIndex((existing) => {
      if (!existing.durationSec || !track.durationSec) return true;
      return Math.abs(existing.durationSec - track.durationSec) <= 12;
    });

    if (matchIndex >= 0) {
      bucket[matchIndex] = mergeTracks(bucket[matchIndex], track);
      duplicatesRemoved += 1;
    } else {
      bucket.push(track);
    }
  }

  const merged: Track[] = [];
  for (const list of buckets.values()) {
    merged.push(...list);
  }

  return { tracks: merged, duplicatesRemoved };
}

export function matchesQueryRelevance(track: Track, query: string): number {
  const q = normalizeText(query);
  if (!q) return 0;
  const qTokens = q.split(' ').filter(Boolean);
  const title = normalizeText(track.title);
  const artist = normalizeText(track.artist);
  const album = normalizeText(track.album);
  const featured = normalizeText(track.featuredArtists.join(' '));
  const haystack = `${title} ${artist} ${album} ${featured}`;

  let score = 0;
  if (artist === q) score += 100;
  else if (artist.includes(q)) score += 70;
  if (title === q) score += 95;
  else if (title.includes(q)) score += 60;
  if (featured.includes(q)) score += 50;
  if (album.includes(q)) score += 35;

  const matchedTokens = qTokens.filter((t) => haystack.includes(t)).length;
  score += matchedTokens * 12;

  // Prefer playable / downloadable items at the same relevance level
  if (track.availability === 'free_full_audio' || track.availability === 'free_full_video') score += 20;
  else if (track.previewUrl) score += 15;
  if (track.artworkUrl) score += 5;
  score += Math.min(track.sources.length * 4, 12);

  return score;
}

export function filterTracks(tracks: Track[], filters: FilterOptions): Track[] {
  const innerQuery = normalizeText(filters.searchWithin || '');
  return tracks.filter((track) => {
    if (filters.kind !== 'all' && track.kind !== filters.kind) return false;

    if (filters.availability === 'downloadable_audio') {
      const hasAudio = track.downloadOptions.some((o) => o.kind === 'audio' && o.authorized);
      if (!hasAudio) return false;
    } else if (filters.availability === 'downloadable_video') {
      const hasVideo = track.downloadOptions.some((o) => o.kind === 'video' && o.authorized);
      if (!hasVideo) return false;
    } else if (filters.availability === 'preview_only') {
      if (!track.previewUrl) return false;
    } else if (filters.availability === 'metadata_only') {
      if (track.availability !== 'metadata_only') return false;
    }

    if (filters.source !== 'all' && !track.sources.includes(filters.source)) return false;

    if (filters.genre && filters.genre !== 'all') {
      if ((track.genre || '').toLowerCase() !== filters.genre.toLowerCase()) return false;
    }

    if (filters.duration === 'short') {
      if (!track.durationSec || track.durationSec >= 120) return false;
    } else if (filters.duration === 'medium') {
      if (!track.durationSec || track.durationSec < 120 || track.durationSec > 300) return false;
    } else if (filters.duration === 'long') {
      if (!track.durationSec || track.durationSec <= 300) return false;
    }

    if (innerQuery) {
      const text = normalizeText(`${track.title} ${track.artist} ${track.album} ${track.genre} ${track.featuredArtists.join(' ')}`);
      if (!text.includes(innerQuery)) return false;
    }

    return true;
  });
}

export function sortTracks(tracks: Track[], sortKey: SortKey, query = ''): Track[] {
  const copy = [...tracks];
  copy.sort((a, b) => {
    switch (sortKey) {
      case 'title':
        return a.title.localeCompare(b.title);
      case 'artist':
        return a.artist.localeCompare(b.artist) || a.title.localeCompare(b.title);
      case 'album':
        return (a.album || 'zzz').localeCompare(b.album || 'zzz') || a.title.localeCompare(b.title);
      case 'releaseDate': {
        const da = a.releaseDate ? Date.parse(a.releaseDate) || 0 : 0;
        const db = b.releaseDate ? Date.parse(b.releaseDate) || 0 : 0;
        return db - da || a.title.localeCompare(b.title);
      }
      case 'duration':
        return (b.durationSec || 0) - (a.durationSec || 0);
      case 'relevance':
      default: {
        const diff = matchesQueryRelevance(b, query) - matchesQueryRelevance(a, query);
        return diff !== 0 ? diff : a.title.localeCompare(b.title);
      }
    }
  });
  return copy;
}

export function formatDuration(seconds: number | undefined | null): string {
  if (!seconds || !Number.isFinite(seconds) || seconds <= 0) return '--:--';
  const total = Math.floor(seconds);
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  if (h > 0) {
    return `${h}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
  }
  return `${m}:${String(s).padStart(2, '0')}`;
}

export function formatBytes(bytes: number | undefined | null): string {
  if (!bytes || !Number.isFinite(bytes) || bytes <= 0) return '—';
  const units = ['B', 'KB', 'MB', 'GB'];
  let val = bytes;
  let idx = 0;
  while (val >= 1024 && idx < units.length - 1) {
    val /= 1024;
    idx += 1;
  }
  return `${val >= 100 || idx === 0 ? Math.round(val) : val.toFixed(1)} ${units[idx]}`;
}

export function formatYear(dateStr: string | undefined): string {
  if (!dateStr) return '';
  const match = dateStr.match(/\b(19|20)\d{2}\b/);
  return match ? match[0] : '';
}

export function sanitizeFilename(raw: string): string {
  return (raw || 'sikoro-track')
    .replace(/[<>:"/\\|?*\u0000-\u001f]/g, '')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, 110);
}

export const PROVIDER_LABELS: Record<ProviderId, string> = {
  itunes: 'iTunes Audio',
  itunes_video: 'iTunes Video',
  deezer: 'Deezer',
  archive: 'Internet Archive',
  musicbrainz: 'MusicBrainz',
  jamendo: 'Jamendo CC',
};
