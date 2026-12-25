import test from 'node:test';
import assert from 'node:assert/strict';
import { classifyMusicItem } from './musicFilter';

test('confirms real Mahlathini music tracks from iTunes and Deezer', () => {
  const itunesTrack = classifyMusicItem({
    title: 'Awuthule Kancane',
    artist: 'Mahlathini & Mahotella Queens',
    album: 'Paris-Soweto',
    genre: 'Worldwide',
    source: 'itunes',
    durationSec: 265,
    hasExplicitMusicCategory: true,
  });
  assert.equal(itunesTrack.status, 'confirmed_music');

  const deezerTrack = classifyMusicItem({
    title: 'Yebo! (feat. Mahlathini and the Mahotella Queens)',
    artist: 'Art of Noise',
    album: 'Below the Waste',
    source: 'deezer',
    durationSec: 431,
  });
  assert.equal(deezerTrack.status, 'confirmed_music');
});

test('confirms archived Mahlathini music video performance', () => {
  const result = classifyMusicItem({
    title: 'Simon Mahlathini et les Mahotella Queens "Kazet" | INA Arditube',
    artist: 'INA Arditube',
    source: 'archive',
    durationSec: 215,
    mediaKind: 'music_video',
  });
  assert.equal(result.status, 'confirmed_music');
});

test('excludes real-world French interview about Mahlathini from Internet Archive', () => {
  const result = classifyMusicItem({
    title: 'Interview du producteur de Simon Mahlathini et des Mahotella Queens - Archive INA',
    artist: 'INA Arditube',
    source: 'archive',
    durationSec: 180,
    mediaKind: 'music_video',
  });
  assert.equal(result.status, 'excluded_non_music');
});

test('excludes speeches, podcasts, sermons, audiobooks, and news broadcasts', () => {
  const samples = [
    { title: 'Nelson Mandela Inaugural Speech', genre: 'Spoken Word', source: 'archive' as const },
    { title: 'Episode 42: History of Mbaqanga Podcast', genre: 'Podcasts', source: 'itunes' as const },
    { title: 'Sunday Morning Sermon - Walking in Faith', genre: 'Religion & Spirituality', source: 'archive' as const },
    { title: 'The History of Jazz Audiobook Chapter 1', genre: 'Audiobooks', source: 'archive' as const },
    { title: 'Evening News Broadcast - June 12', genre: 'News', source: 'archive' as const },
    { title: 'Panel Discussion & Press Conference', source: 'archive' as const },
  ];

  for (const sample of samples) {
    const res = classifyMusicItem(sample);
    assert.equal(res.status, 'excluded_non_music', `Expected ${sample.title} to be excluded, got ${res.status}`);
  }
});

test('does not false-positive exclude songs with normal music words', () => {
  const songs = [
    { title: 'Speechless', artist: 'Lady Gaga', album: 'The Fame Monster', genre: 'Pop', source: 'itunes' as const, durationSec: 270 },
    { title: 'Good News', artist: 'Mac Miller', album: 'Circles', genre: 'Hip-Hop', source: 'deezer' as const, durationSec: 342 },
    { title: 'Talk to Me', artist: 'Run the Jewels', album: 'RTJ3', genre: 'Hip-Hop', source: 'deezer' as const, durationSec: 195 },
  ];

  for (const song of songs) {
    const res = classifyMusicItem(song);
    assert.equal(res.status, 'confirmed_music', `Expected ${song.title} to remain confirmed music`);
  }
});

test('flags extended uncategorized radio mixes rather than confirming as songs', () => {
  const result = classifyMusicItem({
    title: "Gabz FM 96.2 Botswana - 96 Minute Mix - May' 10",
    artist: 'Deep House Cat',
    source: 'archive',
    durationSec: 5760,
  });
  assert.notEqual(result.status, 'confirmed_music');
});
