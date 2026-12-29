export function AnimeGridSkeleton({ count = 6, cols = 'lg:grid-cols-6' }: { count?: number; cols?: string }) {
  return (
    <div className={`grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 ${cols}`} aria-busy="true">
      {Array.from({ length: count }).map((_, idx) => (
        <div
          key={idx}
          className="overflow-hidden rounded-2xl border border-white/[0.06] bg-zinc-900/50"
        >
          <div className="aspect-[3/4] w-full animate-pulse bg-zinc-800/70" />
          <div className="space-y-2 p-3.5">
            <div className="h-3.5 w-4/5 animate-pulse rounded bg-zinc-800" />
            <div className="h-3 w-1/2 animate-pulse rounded bg-zinc-800/60" />
          </div>
        </div>
      ))}
    </div>
  );
}

export function ListRowSkeleton({ count = 4 }: { count?: number }) {
  return (
    <div className="space-y-3" aria-busy="true">
      {Array.from({ length: count }).map((_, idx) => (
        <div
          key={idx}
          className="flex items-center justify-between gap-4 rounded-2xl border border-white/[0.06] bg-zinc-900/50 p-4"
        >
          <div className="flex items-center gap-3.5">
            <div className="h-16 w-12 shrink-0 animate-pulse rounded-lg bg-zinc-800/80" />
            <div className="space-y-2">
              <div className="h-4 w-44 animate-pulse rounded bg-zinc-800" />
              <div className="h-3 w-28 animate-pulse rounded bg-zinc-800/60" />
            </div>
          </div>
          <div className="hidden h-8 w-36 animate-pulse rounded-lg bg-zinc-800/70 sm:block" />
        </div>
      ))}
    </div>
  );
}

export function DetailSkeleton() {
  return (
    <div className="grid gap-8 md:grid-cols-[240px_1fr]" aria-busy="true">
      <div className="aspect-[3/4] animate-pulse rounded-2xl border border-white/[0.06] bg-zinc-900/80" />
      <div className="space-y-5">
        <div className="h-4 w-40 animate-pulse rounded bg-zinc-800/70" />
        <div className="h-9 w-3/4 animate-pulse rounded-lg bg-zinc-800" />
        <div className="flex gap-3">
          <div className="h-16 w-40 animate-pulse rounded-xl bg-zinc-900/80" />
          <div className="h-16 w-48 animate-pulse rounded-xl bg-zinc-900/80" />
        </div>
        <div className="flex gap-2">
          <div className="h-7 w-20 animate-pulse rounded-full bg-zinc-800/70" />
          <div className="h-7 w-24 animate-pulse rounded-full bg-zinc-800/70" />
          <div className="h-7 w-28 animate-pulse rounded-full bg-zinc-800/70" />
        </div>
      </div>
    </div>
  );
}
