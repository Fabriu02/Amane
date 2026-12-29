export function AnimeGridSkeleton({ count = 6, cols = 'lg:grid-cols-6' }: { count?: number; cols?: string }) {
  return (
    <div className={`grid grid-cols-2 gap-x-4 gap-y-7 sm:grid-cols-3 md:grid-cols-4 ${cols}`} aria-busy="true">
      {Array.from({ length: count }).map((_, idx) => (
        <div key={idx} className="space-y-2.5">
          <div className="aspect-[2/3] w-full animate-pulse rounded-md bg-zinc-900 ring-1 ring-zinc-800" />
          <div className="h-3.5 w-4/5 animate-pulse rounded-sm bg-zinc-900" />
          <div className="h-2.5 w-1/2 animate-pulse rounded-sm bg-zinc-900/70" />
        </div>
      ))}
    </div>
  );
}

export function ListRowSkeleton({ count = 5 }: { count?: number }) {
  return (
    <div className="divide-y divide-zinc-800/80 border-y border-zinc-800/80" aria-busy="true">
      {Array.from({ length: count }).map((_, idx) => (
        <div key={idx} className="flex items-center justify-between gap-4 py-3.5">
          <div className="flex items-center gap-3.5">
            <div className="h-14 w-10 shrink-0 animate-pulse rounded-sm bg-zinc-900" />
            <div className="space-y-2">
              <div className="h-3.5 w-48 animate-pulse rounded-sm bg-zinc-900" />
              <div className="h-2.5 w-28 animate-pulse rounded-sm bg-zinc-900/70" />
            </div>
          </div>
          <div className="hidden h-7 w-32 animate-pulse rounded-sm bg-zinc-900 sm:block" />
        </div>
      ))}
    </div>
  );
}

export function DetailSkeleton() {
  return (
    <div className="grid gap-10 md:grid-cols-[220px_1fr]" aria-busy="true">
      <div className="aspect-[2/3] animate-pulse rounded-md bg-zinc-900 ring-1 ring-zinc-800" />
      <div className="space-y-5">
        <div className="h-3 w-36 animate-pulse rounded-sm bg-zinc-900" />
        <div className="h-10 w-3/4 animate-pulse rounded-sm bg-zinc-900" />
        <div className="h-16 w-full animate-pulse border-y border-zinc-800 bg-zinc-900/30" />
      </div>
    </div>
  );
}
