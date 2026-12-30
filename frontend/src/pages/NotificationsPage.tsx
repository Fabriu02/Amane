import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Check } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import { ListRowSkeleton } from '../components/Skeletons';
import { Button, useToast } from '../components/ui';
import { formatMessage, useI18n } from '../i18n/I18nContext';

export function NotificationsPage() {
  const queryClient = useQueryClient();
  const { lang, t } = useI18n();
  const { notify } = useToast();
  const [busyId, setBusyId] = useState<string | null>(null);

  const { data, isLoading } = useQuery({
    queryKey: ['notifications-all'],
    queryFn: () => api.getNotifications(false),
  });

  async function markRead(id: string) {
    setBusyId(id);
    try {
      await api.markNotificationRead(id);
      await queryClient.invalidateQueries({ queryKey: ['notifications-all'] });
      await queryClient.invalidateQueries({ queryKey: ['notifications-badge'] });
      notify(t.notificationReadToast, 'info');
    } catch (err: unknown) {
      notify(err instanceof Error ? err.message : t.notificationReadError, 'error');
    } finally {
      setBusyId(null);
    }
  }

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4 border-b border-zinc-800/90 pb-4">
        <div>
          <p className="font-mono text-xs uppercase tracking-[0.16em] text-zinc-400">
            {formatMessage(t.activityUnreadLabel, { count: data?.unreadCount ?? 0 })}
          </p>
          <h1 className="mt-1 font-display text-2xl font-bold text-white sm:text-3xl">
            {t.notificationsTitle}
          </h1>
        </div>
        <Link to="/settings" className="text-sm font-medium text-zinc-300 transition-colors hover:text-[#E11D48]">
          {t.configureEmailAlertsLink}
        </Link>
      </div>

      {isLoading ? (
        <ListRowSkeleton count={3} />
      ) : !data || data.content.length === 0 ? (
        <div className="py-16 text-center">
          <p className="text-base font-medium text-zinc-200">{t.noNotifications}</p>
        </div>
      ) : (
        <div className="divide-y divide-zinc-800/80 border-b border-zinc-800/80">
          {data.content.map((n) => (
            <div
              key={n.id}
              className={`flex flex-wrap items-center justify-between gap-4 py-4 ${
                n.read ? 'text-zinc-400' : 'border-l-2 border-[#E11D48] pl-3.5 text-zinc-100'
              }`}
            >
              <Link to={n.actionUrl} className="min-w-0 flex-1">
                <div className="flex items-center gap-2">
                  {!n.read && (
                    <span className="rounded-[3px] bg-[#E11D48]/20 px-2 py-0.5 font-mono text-[11px] font-semibold uppercase text-rose-200">
                      {t.newBadge}
                    </span>
                  )}
                  <p className="text-base font-semibold">{n.title}</p>
                </div>
                <p className="mt-1 text-sm text-zinc-300">{n.message}</p>
                <p className="mt-1 font-mono text-xs text-zinc-400">
                  {new Date(n.createdAt).toLocaleString(lang === 'en' ? 'en-US' : 'es-AR')}
                </p>
              </Link>
              {!n.read && (
                <Button
                  variant="secondary"
                  size="sm"
                  loading={busyId === n.id}
                  leftIcon={<Check className="h-3.5 w-3.5" />}
                  onClick={() => void markRead(n.id)}
                >
                  {t.markRead}
                </Button>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
