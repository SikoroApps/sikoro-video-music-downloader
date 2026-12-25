import test from 'node:test';
import assert from 'node:assert/strict';
import {
  buildCanonicalKey,
  deduplicateTracks,
  extractFeaturedArtists,
  filterTracks,
  formatBytes,
  formatDuration,
  sanitizeFilename,
  sortTracks,
} from './searchEngine';
import type { Track } from '../types/music';

function makeTrack(overrides: Partial<Track>): Track {
  const base: Track = {
    id: overrides.id || 't1',
    canonicalKey: '',
    title: overrides.title || 'Kazet',
    artist: overrides.artist || 'Mahlathini & The Mahotella Queens',
    featuredArtists: [],
    album: overrides.album || 'Paris-Soweto',
    genre: overrides.genre || 'Mbaqanga',
    releaseDate: overrides.releaseDate || '1989-01-01',
    durationSec: overrides.durationSec ?? 338,
    artworkUrl: overrides.artworkUrl || '',
    kind: overrides.kind || 'song',
    primarySource: overrides.primarySource || 'deezer',
    sources: overrides.sources || [overrides.primarySource || 'deezer'],
    sourceTrackIds: overrides.sourceTrackIds || {},
    availability: overrides.availability || 'authorized_preview',
    isCommercial: overrides.isCommercial ?? true,
    downloadOptions: overrides.downloadOptions || [],
    classification: 'confirmed_music',
    classificationReasons: ['Verified music metadata'],
  };
  return {
    ...base,
    ...overrides,
    canonicalKey: overrides.canonicalKey || buildCanonicalKey(base),
  };
}

test('extracts featured artists from title and artist fields', () => {
  const featured = extractFeaturedArtists(
    'Yebo! (feat. Mahlathini and the Mahotella Queens)',
    'Art of Noise'
  );
  assert.ok(featured.some((n) => n.includes('Mahlathini')));
});

test('deduplicates identical tracks across Deezer, iTunes, and MusicBrainz while merging metadata', () => {
  const deezer = makeTrack({
    id: 'dz-1',
    title: 'Kazet',
    artist: 'Mahlathini & The Mahotella Queens',
    album: 'Paris – Soweto',
    durationSec: 338,
    artworkUrl: 'https://example.com/art.jpg',
    previewUrl: 'https://cdns-preview.dzcdn.net/kazet.mp3',
    primarySource: 'deezer',
    sources: ['deezer'],
  });
  const mb = makeTrack({
    id: 'mb-1',
    title: 'Kazet (Remastered)',
    artist: 'Mahlathini and the Mahotella Queens',
    album: 'Unknown Album',
    durationSec: 340,
    primarySource: 'musicbrainz',
    sources: ['musicbrainz'],
    availability: 'metadata_only',
  });
  const distinct = makeTrack({
    id: 'dz-2',
    title: 'Awuthule Kancane',
    artist: 'Mahlathini & The Mahotella Queens',
    durationSec: 265,
    primarySource: 'itunes',
    sources: ['itunes'],
  });

  const result = deduplicateTracks([deezer, mb, distinct]);
  assert.equal(result.tracks.length, 2);
  assert.equal(result.duplicatesRemoved, 1);

  const merged = result.tracks.find((t) => t.title.includes('Kazet'));
  assert.ok(merged);
  assert.ok(merged.sources.includes('deezer'));
  assert.ok(merged.sources.includes('musicbrainz'));
  assert.equal(merged.artworkUrl, 'https://example.com/art.jpg');
});

test('filters and sorts tracks accurately', () => {
  const tracks = [
    makeTrack({ id: '1', title: 'Sihambile', artist: 'Mahlathini', album: 'Rhythm Riot', releaseDate: '1999-08-26', durationSec: 305, kind: 'song' }),
    makeTrack({ id: '2', title: 'Awuthule Kancane', artist: 'Mahlathini', album: 'Paris-Soweto', releaseDate: '1989-01-01', durationSec: 265, kind: 'song' }),
    makeTrack({
      id: '3',
      title: 'Kazet (Live Video)',
      artist: 'Mahlathini',
      album: 'INA Archive',
      releaseDate: '2014-06-23',
      durationSec: 215,
      kind: 'music_video',
      availability: 'free_full_video',
      downloadOptions: [
        {
          id: 'vid-360',
          kind: 'video',
          format: 'mp4',
          qualityLabel: '360p MP4',
          resolutionHeight: 360,
          isPreviewOnly: false,
          authorized: true,
          url: 'https://archive.org/download/youtube-g2TZdD83nk0/g2TZdD83nk0.mp4',
          filename: 'Kazet.mp4',
          licenseNote: 'Internet Archive stream',
        },
      ],
    }),
  ];

  const byTitle = sortTracks(tracks, 'title');
  assert.equal(byTitle[0].title, 'Awuthule Kancane');

  const byDate = sortTracks(tracks, 'releaseDate');
  assert.equal(byDate[0].id, '3');

  const videosOnly = filterTracks(tracks, {
    kind: 'music_video',
    availability: 'downloadable_video',
    source: 'all',
    genre: 'all',
    duration: 'all',
    searchWithin: '',
  });
  assert.equal(videosOnly.length, 1);
  assert.equal(videosOnly[0].id, '3');
});

test('formats durations, bytes, and sanitizes filenames safely', () => {
  assert.equal(formatDuration(215), '3:35');
  assert.equal(formatDuration(3661), '1:01:01');
  assert.equal(formatDuration(0), '--:--');
  assert.equal(formatBytes(21257466), '20.3 MB');
  assert.equal(sanitizeFilename('Mahlathini: "Kazet" / Live?'), 'Mahlathini Kazet Live');
});
