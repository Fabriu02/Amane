import { Film } from 'lucide-react';
import { useEffect, useState } from 'react';

const GRADIENTS = [
  'from-rose-950 via-zinc-900 to-zinc-950',
  'from-red-950 via-rose-950/60 to-zinc-950',
  'from-zinc-800 via-rose-950/40 to-zinc-950',
  'from-amber-950/80 via-zinc-900 to-zinc-950',
  'from-fuchsia-950/70 via-zinc-900 to-zinc-950',
];

function pickGradient(title: string): string {
  let hash = 0;
  for (let i = 0; i < title.length; i++) {
    hash = (hash * 31 + title.charCodeAt(i)) | 0;
  }
  return GRADIENTS[Math.abs(hash) % GRADIENTS.length];
}

interface CoverImageProps {
  src: string | null | undefined;
  title: string;
  className?: string;
  compact?: boolean;
}

export function CoverImage({ src, title, className = 'h-full w-full object-cover', compact = false }: CoverImageProps) {
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    setFailed(false);
  }, [src]);

  if (!src || failed) {
    return (
      <div
        className={`flex h-full w-full flex-col items-center justify-center bg-gradient-to-br ${pickGradient(
          title,
        )} p-2 text-center select-none`}
      >
        <Film className={`${compact ? 'h-4 w-4' : 'h-7 w-7'} text-rose-300/45`} />
        {!compact && (
          <span className="mt-2 line-clamp-3 text-xs font-semibold leading-snug text-zinc-100/90">{title}</span>
        )}
      </div>
    );
  }

  return (
    <img
      src={src}
      alt={title}
      loading="lazy"
      referrerPolicy="no-referrer"
      onError={() => setFailed(true)}
      className={className}
    />
  );
}
