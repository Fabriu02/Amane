import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Bell, Check } from 'lucide-react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import { ListRowSkeleton } from '../components/Skeletons';

export function NotificationsPage() {
  const queryClient = useQueryClient();

  const { data, isLoading } = useQuery({
    queryKey: ['notifications-all'],
    queryFn: () => api.getNotifications(false),
  });

  async function markRead(id: string) {
    await api.markNotificationRead(id);
    await queryClient.invalidateQueries({ queryKey: ['notifications-all'] });
    await queryClient.invalidateQueries({ queryKey: ['notifications-badge'] });
  }

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="font-display text-2xl font-extrabold text-white">Notificaciones</h1>
          <p className="mt-0.5 text-xs text-zinc-400">
            Centro In-App prioritario (RN-017). Sin leer:{' '}
            <span className="font-mono font-semibold text-rose-300">{data?.unreadCount ?? 0}</span>.
          </p>
        </div>
        <Link to="/settings" className="text-xs font-semibold text-rose-400 hover:underline">
          Preferencias de Email →
        </Link>
      </div>

      {isLoading ? (
        <ListRowSkeleton count={3} />
      ) : !data || data.content.length === 0 ? (
        <div className="rounded-2xl border border-white/[0.07] bg-zinc-900/40 p-12 text-center">
          <Bell className="mx-auto h-8 w-8 text-zinc-600" />
          <p className="mt-2.5 text-sm text-zinc-400">No tenés notificaciones todavía.</p>
        </div>
      ) : (
        <div className="space-y-2.5">
          {data.content.map((n) => (
            <div
              key={n.id}
              className={`flex items-center justify-between gap-4 rounded-2xl border px-4 py-3.5 transition-colors ${
                n.read
                  ? 'border-white/[0.06] bg-zinc-900/35 text-zinc-400'
                  : 'border-rose-500/40 bg-rose-500/10 text-zinc-100'
              }`}
            >
              <Link to={n.actionUrl} className="flex-1">
                <p className="text-sm font-semibold">{n.title}</p>
                <p className="mt-0.5 text-xs text-zinc-300">{n.message}</p>
                <p className="mt-1 font-mono text-[11px] text-zinc-500">{new Date(n.createdAt).toLocaleString()}</p>
              </Link>
              {!n.read && (
                <button
                  onClick={() => void markRead(n.id)}
                  className="inline-flex items-center gap-1 rounded-xl border border-rose-500/40 px-3 py-1.5 text-xs font-semibold text-rose-200 transition-colors hover:bg-rose-600 hover:text-white"
                >
                  <Check className="h-3.5 w-3.5" />
                  Leída
                </button>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
