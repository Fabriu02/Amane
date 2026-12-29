interface CoverImageProps {
  src: string | null | undefined;
  title: string;
  className?: string;
  compact?: boolean;
}

import { useEffect, useState } from 'react';

export function CoverImage({ src, title, className = 'h-full w-full object-cover', compact = false }: CoverImageProps) {
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    setFailed(false);
  }, [src]);

  if (!src || failed) {
    return (
      <div className="flex h-full w-full flex-col justify-between bg-[#111114] p-2.5 text-left select-none">
        <span className="font-mono text-[9px] uppercase tracking-[0.18em] text-zinc-600">AMANE</span>
        {!compact && (
          <span className="line-clamp-3 font-display text-xs font-semibold leading-tight text-zinc-300">{title}</span>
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
