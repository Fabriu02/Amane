import { useQuery, useQueryClient } from '@tanstack/react-query';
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
      <div className="flex items-end justify-between border-b border-zinc-800/90 pb-4">
        <div>
          <p className="font-mono text-[10px] uppercase tracking-[0.18em] text-zinc-500">
            Actividad · {data?.unreadCount ?? 0} sin leer
          </p>
          <h1 className="mt-1 font-display text-2xl font-bold text-white">Notificaciones</h1>
        </div>
        <Link to="/settings" className="font-mono text-xs text-zinc-400 hover:text-[#E11D48]">
          Preferencias →
        </Link>
      </div>

      {isLoading ? (
        <ListRowSkeleton count={3} />
      ) : !data || data.content.length === 0 ? (
        <p className="py-16 text-center font-mono text-xs uppercase tracking-widest text-zinc-500">
          Sin notificaciones
        </p>
      ) : (
        <div className="divide-y divide-zinc-800/80 border-b border-zinc-800/80">
          {data.content.map((n) => (
            <div
              key={n.id}
              className={`flex items-center justify-between gap-4 py-3.5 ${
                n.read ? 'text-zinc-500' : 'border-l-2 border-[#E11D48] pl-3 text-zinc-100'
              }`}
            >
              <Link to={n.actionUrl} className="flex-1">
                <p className="text-sm font-medium">{n.title}</p>
                <p className="mt-0.5 text-xs text-zinc-400">{n.message}</p>
                <p className="mt-1 font-mono text-[10px] text-zinc-600">{new Date(n.createdAt).toLocaleString()}</p>
              </Link>
              {!n.read && (
                <button
                  onClick={() => void markRead(n.id)}
                  className="font-mono text-[11px] uppercase tracking-wider text-zinc-300 hover:text-[#E11D48]"
                >
                  Marcar leída
                </button>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
