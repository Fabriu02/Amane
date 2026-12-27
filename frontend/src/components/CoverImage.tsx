import { Film } from 'lucide-react';
import { useEffect, useState } from 'react';

const GRADIENTS = [
  'from-indigo-900 via-violet-900 to-zinc-900',
  'from-sky-900 via-indigo-950 to-zinc-900',
  'from-emerald-900 via-teal-950 to-zinc-900',
  'from-rose-900 via-purple-950 to-zinc-900',
  'from-amber-900 via-orange-950 to-zinc-900',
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
        <Film className={`${compact ? 'h-4 w-4' : 'h-7 w-7'} text-white/40`} />
        {!compact && (
          <span className="mt-2 line-clamp-3 text-xs font-semibold leading-snug text-white/85">{title}</span>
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
