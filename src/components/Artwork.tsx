import React, { useState } from 'react';
import { Disc3, Film } from 'lucide-react';

const FALLBACK_COVERS = [
  '/src/assets/images/cover_mbaqanga_vinyl_1798237775386.jpg',
  '/src/assets/images/cover_live_stage_1798237775657.jpg',
  '/src/assets/images/cover_archive_tape_1798237776617.jpg',
];

function pickFallbackIndex(seed: string): number {
  let hash = 0;
  for (let i = 0; i < seed.length; i++) {
    hash = (hash * 31 + seed.charCodeAt(i)) | 0;
  }
  return Math.abs(hash) % FALLBACK_COVERS.length;
}

interface ArtworkProps {
  src?: string;
  alt: string;
  seed?: string;
  kind?: 'song' | 'music_video';
  className?: string;
  showKindBadge?: boolean;
}

export const Artwork: React.FC<ArtworkProps> = ({
  src,
  alt,
  seed = alt,
  kind = 'song',
  className = 'w-12 h-12 rounded-lg',
  showKindBadge = false,
}) => {
  const [errored, setErrored] = useState(false);
  const [fallbackErrored, setFallbackErrored] = useState(false);

  const fallbackSrc = FALLBACK_COVERS[pickFallbackIndex(seed)];
  const activeSrc = src && !errored ? src : !fallbackErrored ? fallbackSrc : '';

  return (
    <div
      className={`relative shrink-0 overflow-hidden bg-[#181D27] border border-white/[0.08] ${className}`}
    >
      {activeSrc ? (
        <img
          src={activeSrc}
          alt={alt}
          referrerPolicy="no-referrer"
          loading="lazy"
          onError={() => {
            if (!errored && src) setErrored(true);
            else setFallbackErrored(true);
          }}
          className="h-full w-full object-cover"
        />
      ) : (
        <div className="flex h-full w-full items-center justify-center bg-gradient-to-br from-[#1C222D] to-[#11151C] text-[#9AA3B2]">
          {kind === 'music_video' ? (
            <Film className="h-5 w-5 opacity-70" aria-hidden="true" />
          ) : (
            <Disc3 className="h-5 w-5 opacity-70" aria-hidden="true" />
          )}
        </div>
      )}
      {showKindBadge && kind === 'music_video' && (
        <span
          className="absolute bottom-1 right-1 inline-flex items-center gap-0.5 rounded bg-black/80 px-1 py-0.5 text-[10px] font-medium font-mono text-[#7DD3FC]"
          aria-label="Music video"
        >
          <Film className="h-2.5 w-2.5" aria-hidden="true" />
          MP4
        </span>
      )}
    </div>
  );
};
