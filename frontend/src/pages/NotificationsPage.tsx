import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Bell, Check } from 'lucide-react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';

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
          <h1 className="font-display text-2xl font-bold text-white">Notificaciones</h1>
          <p className="text-xs text-zinc-400">
            Centro In-App prioritario (RN-017). Sin leer: {data?.unreadCount ?? 0}.
          </p>
        </div>
        <Link to="/settings" className="text-xs text-indigo-400 hover:underline">
          Preferencias de Email →
        </Link>
      </div>

      {isLoading ? (
        <p className="text-sm text-zinc-400">Cargando notificaciones...</p>
      ) : !data || data.content.length === 0 ? (
        <div className="rounded-2xl border border-zinc-800 bg-zinc-900/40 p-10 text-center">
          <Bell className="mx-auto h-8 w-8 text-zinc-600" />
          <p className="mt-2 text-sm text-zinc-400">No tenés notificaciones todavía.</p>
        </div>
      ) : (
        <div className="space-y-2">
          {data.content.map((n) => (
            <div
              key={n.id}
              className={`flex items-center justify-between gap-4 rounded-xl border px-4 py-3 ${
                n.read
                  ? 'border-zinc-800/70 bg-zinc-900/30 text-zinc-400'
                  : 'border-indigo-500/40 bg-indigo-500/10 text-zinc-100'
              }`}
            >
              <Link to={n.actionUrl} className="flex-1">
                <p className="text-sm font-semibold">{n.title}</p>
                <p className="text-xs text-zinc-300">{n.message}</p>
                <p className="mt-1 text-[11px] text-zinc-500">{new Date(n.createdAt).toLocaleString()}</p>
              </Link>
              {!n.read && (
                <button
                  onClick={() => void markRead(n.id)}
                  className="inline-flex items-center gap-1 rounded-lg border border-indigo-500/40 px-2.5 py-1 text-xs text-indigo-200 hover:bg-indigo-600 hover:text-white"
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
