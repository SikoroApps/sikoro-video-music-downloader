import type { ClassificationStatus, ProviderId } from '../types/music';

export interface ClassifiableItem {
  title: string;
  artist?: string;
  album?: string;
  genre?: string;
  description?: string;
  collection?: string;
  source: ProviderId;
  durationSec?: number;
  mediaKind?: 'song' | 'music_video';
  hasExplicitMusicCategory?: boolean;
}

export interface ClassificationResult {
  status: ClassificationStatus;
  reasons: string[];
  score: number;
}

const STRONG_NON_MUSIC_PATTERNS: Array<{ regex: RegExp; reason: string }> = [
  { regex: /\b(interview|interviews|entretien|entrevue|q\s*&\s*a|press\s+conference|press\s+briefing)\b/i, reason: 'Interview or press Q&A' },
  { regex: /\b(podcast|podcasts|episode\s*#?\d+|ep\.?\s*\d{1,4}\b|talk\s*show|radio\s+show|call[\s-]*in\s+show)\b/i, reason: 'Podcast or talk show' },
  { regex: /\b(sermon|sermons|homily|bible\s+study|sunday\s+message|devotional|preaching|ministry\s+message|pastor\s+\w+.*message)\b/i, reason: 'Sermon or spoken religious teaching' },
  { regex: /\b(audiobook|audio\s+book|unabridged|chapter\s+\d+|read\s+by\s+[a-z]+|narrated\s+by)\b/i, reason: 'Audiobook or narrated chapter' },
  { regex: /\b(speech|speeches|keynote|lecture|commencement\s+address|inaugural\s+address|discours|conf[ée]rence|ted\s*talk|address\s+to\s+the)\b/i, reason: 'Speech or lecture' },
  { regex: /\b(spoken[\s-]*word|poetry\s+reading|book\s+reading|monologue|commentary\s+track|director'?s?\s+commentary)\b/i, reason: 'Spoken-word or commentary' },
  { regex: /\b(news\s+report|news\s+broadcast|evening\s+news|breaking\s+news|morning\s+edition|newscast|daily\s+briefing|headlines)\b/i, reason: 'News broadcast' },
  { regex: /\b(documentary|panel\s+discussion|roundtable|debate|fireside\s+chat|oral\s+history|town\s+hall|conversation\s+with)\b/i, reason: 'Documentary, debate, or conversation' },
  { regex: /\b(voice\s+memo|voice\s+recording|field\s+recording\s+of\s+conversation|dictation|meeting\s+recording|webinar)\b/i, reason: 'Voice or meeting recording' },
  { regex: /\b(full\s+episode|live\s+qa|behind\s+the\s+scenes\s+talk|making\s+of\s+documentary|trailer\b)\b/i, reason: 'Non-music episode or trailer' },
];

const NON_MUSIC_GENRES = [
  'spoken word',
  'podcast',
  'podcasts',
  'audiobook',
  'audiobooks',
  'comedy',
  'news',
  'politics',
  'religion & spirituality',
  'speech',
  'speeches',
  'lecture',
  'lectures',
  'education',
  'talk',
  'radio',
  'documentary',
  'interview',
  'non-fiction',
  'self-help',
  'business',
  'technology',
  'sports talk',
  'books & spoken',
];

const NON_MUSIC_COLLECTIONS = [
  'librivox',
  'podcasts',
  'oldtimeradio',
  'newsandpublicaffairs',
  'speeches',
  'sermons',
  'opensource_movies',
  'tvnews',
  'cspan',
  'democracy_now',
  'npr',
  'spoken',
  'radio',
  'audiobooks',
];

const MUSIC_COLLECTIONS = [
  'etree',
  'audio_music',
  'opensource_audio',
  'jamendo',
  'netlabels',
  '78rpm',
  'georgeblood',
  'musicvideos',
  'live_music',
  'freemusicarchive',
];

const MUSIC_GENRE_HINTS = [
  'music',
  'pop',
  'rock',
  'jazz',
  'blues',
  'soul',
  'funk',
  'r&b',
  'hip-hop',
  'rap',
  'gospel',
  'afrobeat',
  'afropop',
  'african',
  'world',
  'worldwide',
  'mbaqanga',
  'maskandi',
  'kwaito',
  'amapiano',
  'reggae',
  'folk',
  'classical',
  'electronic',
  'dance',
  'house',
  'country',
  'latin',
  'metal',
  'punk',
  'indie',
  'alternative',
  'singer/songwriter',
  'soundtrack',
  'choral',
  'vocal',
  'instrumental',
  'acoustic',
  'oldies',
  'disco',
  'ska',
  'highlife',
  'kwela',
  'isicathamiya',
  'mbube',
];

function isExplicitlyMusicSource(source: ProviderId): boolean {
  return source === 'itunes' || source === 'itunes_video' || source === 'deezer' || source === 'musicbrainz' || source === 'jamendo';
}

export function classifyMusicItem(item: ClassifiableItem): ClassificationResult {
  const title = (item.title || '').trim();
  const artist = (item.artist || '').trim();
  const album = (item.album || '').trim();
  const genre = (item.genre || '').trim().toLowerCase();
  const collection = (item.collection || '').trim().toLowerCase();
  const description = (item.description || '').trim();

  const reasons: string[] = [];
  let score = 0;

  if (isExplicitlyMusicSource(item.source)) {
    score += 3;
  }

  if (item.hasExplicitMusicCategory) {
    score += 2;
  }

  // Check genre signals
  if (genre) {
    const matchedNonMusicGenre = NON_MUSIC_GENRES.find((g) => genre === g || genre.includes(g));
    if (matchedNonMusicGenre) {
      // Religious/gospel music check: keep if genre says gospel or contemporary christian music
      const isMusicException =
        matchedNonMusicGenre === 'religion & spirituality' &&
        /\b(gospel|music|praise|worship|hymn|choral)\b/i.test(`${genre} ${title} ${album}`);
      if (!isMusicException) {
        score -= 6;
        reasons.push(`Non-music genre: ${matchedNonMusicGenre}`);
      }
    } else if (MUSIC_GENRE_HINTS.some((g) => genre.includes(g))) {
      score += 2;
    }
  }

  // Check Archive.org collections
  if (collection) {
    if (NON_MUSIC_COLLECTIONS.some((c) => collection.includes(c))) {
      score -= 5;
      reasons.push(`Non-music collection: ${collection}`);
    }
    if (MUSIC_COLLECTIONS.some((c) => collection.includes(c))) {
      score += 2;
    }
  }

  // Check title & album against strong non-music indicators
  // Note: avoid false positives like "Speechless", "Talk to Me", or "Good News" using word boundaries & multi-word phrases
  const titleAlbumText = `${title} — ${album}`;
  const isTitleInterviewOrSpeech = STRONG_NON_MUSIC_PATTERNS.filter((p) => p.regex.test(titleAlbumText));
  for (const match of isTitleInterviewOrSpeech) {
    // Allow studio albums explicitly using "Commentary" only to be flagged unless clearly music
    score -= isExplicitlyMusicSource(item.source) ? 4 : 6;
    reasons.push(match.reason);
  }

  // Also check explicit "interview" or "entretien" or "sermon" or "podcast" in artist/uploader for archive items
  if (item.source === 'archive') {
    const archiveText = `${title} ${artist} ${description.slice(0, 300)}`;
    if (/\b(interview|entretien|discours|sermon|podcast|audiobook|news\s+broadcast|documentaire|talk\s+show)\b/i.test(archiveText)) {
      score -= 5;
      if (!reasons.includes('Interview, speech, or spoken recording in archive metadata')) {
        reasons.push('Interview, speech, or spoken recording in archive metadata');
      }
    }
    // Very long DJ radio talk mixes (> 40 min) with "mix" or "radio" or "fm" are ambiguous radio broadcasts, not single songs
    if (item.durationSec && item.durationSec > 2400 && /\b(fm|radio|mix|show|episode|podcast|broadcast)\b/i.test(archiveText)) {
      score -= 3;
      reasons.push('Extended radio broadcast or DJ mix rather than an individual song');
    }
    // Archive items with no explicit music hint in title/genre/collection start slightly cautious
    if (!/\b(song|music|album|live|concert|lp|ep|track|single|band|orchestra|queens|mbaqanga|jazz|blues|rock|pop|soul|folk|gospel|choir|singers|ina\s+arditube|video\s+clip|clip|official)\b/i.test(`${title} ${collection} ${genre} ${description.slice(0, 200)}`)) {
      if (item.durationSec && item.durationSec > 1800) {
        score -= 2;
        reasons.push('Long uncategorized archive recording');
      } else if (score <= 0) {
        score -= 1;
        reasons.push('Unclear whether recording is music');
      }
    }
    // Recognize famous quoted songs in archives, e.g. Artist "Song Title"
    if (/[""«»][^""«»]{2,}[""«»]/.test(title) && !/\b(interview|entretien|discours)\b/i.test(title)) {
      score += 3;
    }
  }

  // Catch generic "Conversation" or "Talk" paired with non-music markers
  if (/\b(ordinary\s+conversation|full\s+interview|audio\s+interview|news\s+clip|sermon\s+part)\b/i.test(`${title} ${description.slice(0, 200)}`)) {
    score -= 6;
    reasons.push('Spoken conversation or non-music clip');
  }

  // Real music tracks on music platforms usually have an artist & reasonable length
  if (isExplicitlyMusicSource(item.source) && item.durationSec && item.durationSec >= 20 && item.durationSec <= 1500) {
    score += 1;
  }

  // Tiny tracks (< 12s) on catalogues are often spoken skits/intros unless music
  if (item.durationSec && item.durationSec > 0 && item.durationSec < 12 && /\b(intro|skit|interlude|message|hello|announcement)\b/i.test(title)) {
    score -= 4;
    reasons.push('Short spoken skit or announcement');
  }

  // Deduplicate reasons
  const uniqueReasons = Array.from(new Set(reasons));

  if (score <= -2) {
    return { status: 'excluded_non_music', reasons: uniqueReasons.length ? uniqueReasons : ['Classified as non-music audio'], score };
  }
  if (score < 2) {
    return { status: 'uncertain', reasons: uniqueReasons.length ? uniqueReasons : ['Insufficient music metadata to confirm'], score };
  }
  return { status: 'confirmed_music', reasons: uniqueReasons.length ? uniqueReasons : ['Verified music metadata'], score };
}
