import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Check, X } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import type { RecommendationDirection, RecommendationStatus } from '../api/types';
import { CoverImage } from '../components/CoverImage';
import { ListRowSkeleton } from '../components/Skeletons';
import { Button, SectionRouteTabs, Tabs, useToast, type TabOption } from '../components/ui';
import { formatMessage, useI18n } from '../i18n/I18nContext';

export function InboxPage() {
  const queryClient = useQueryClient();
  const { formatTitle, lang, t } = useI18n();
  const { notify } = useToast();
  const [direction, setDirection] = useState<RecommendationDirection>('RECEIVED');
  const [busyId, setBusyId] = useState<string | null>(null);

  const directionTabs: Array<TabOption<RecommendationDirection>> = [
    { value: 'RECEIVED', label: t.recTabReceived },
    { value: 'SENT', label: t.recTabSent },
  ];

  const recStatusLabels: Record<RecommendationStatus, string> = {
    PENDING: t.recStatusPending,
    ACCEPTED: t.recStatusAccepted,
    DISMISSED: t.recStatusDismissed,
  };

  const { data, isLoading } = useQuery({
    queryKey: ['recommendations', direction],
    queryFn: () => api.getRecommendations(direction),
  });

  async function refresh() {
    await queryClient.invalidateQueries({ queryKey: ['recommendations'] });
    await queryClient.invalidateQueries({ queryKey: ['my-list'] });
    await queryClient.invalidateQueries({ queryKey: ['user-profile'] });
  }

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <header className="space-y-4">
        <div>
          <p className="font-mono text-xs uppercase tracking-[0.16em] text-zinc-400">{t.communityNav}</p>
          <h1 className="mt-1 font-display text-2xl font-bold text-white sm:text-3xl">{t.inboxTitle}</h1>
        </div>

        <SectionRouteTabs
          label={t.communitySectionsAria}
          items={[
            { to: '/inbox', label: t.inbox, active: true },
            { to: '/friends', label: t.friends, active: false },
          ]}
        />
      </header>

      <Tabs
        label={t.recDirectionAria}
        value={direction}
        options={directionTabs}
        onChange={setDirection}
      />

      {isLoading ? (
        <ListRowSkeleton count={3} />
      ) : !data || data.content.length === 0 ? (
        <div className="space-y-2 py-16 text-center">
          <p className="text-base font-medium text-zinc-200">
            {direction === 'RECEIVED' ? t.inboxEmptyReceived : t.inboxEmptySent}
          </p>
          <p className="text-sm text-zinc-400">{t.inboxEmptyHint}</p>
        </div>
      ) : (
        <div className="divide-y divide-zinc-800/80 border-b border-zinc-800/80">
          {data.content.map((rec) => {
            const shownTitle = formatTitle(rec.anime);
            const isBusy = busyId === rec.id;

            return (
              <div
                key={rec.id}
                className="flex flex-col gap-4 py-4 sm:flex-row sm:items-center sm:justify-between"
              >
                <div className="flex items-start gap-4">
                  <Link
                    to={`/anime/${rec.anime.id}`}
                    className="h-20 w-14 shrink-0 overflow-hidden rounded-[4px] bg-[#111114] ring-1 ring-white/10"
                  >
                    <CoverImage src={rec.anime.coverImageUrl} title={shownTitle} compact />
                  </Link>
                  <div className="space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <Link
                        to={`/anime/${rec.anime.id}`}
                        className="text-base font-semibold text-white transition-colors hover:text-[#E11D48]"
                      >
                        {shownTitle}
                      </Link>
                      <span className="rounded-[3px] border border-zinc-800 bg-[#111114] px-2 py-0.5 font-mono text-[11px] uppercase text-zinc-300">
                        {recStatusLabels[rec.status]}
                      </span>
                    </div>

                    <p className="font-mono text-xs text-zinc-400">
                      {direction === 'RECEIVED' ? (
                        rec.senderUsername ? (
                          <>
                            {t.sentBy}{' '}
                            <Link
                              to={`/users/${rec.senderUsername}`}
                              className="font-semibold text-zinc-200 hover:text-[#E11D48]"
                            >
                              @{rec.senderUsername}
                            </Link>
                          </>
                        ) : (
                          t.sentByDeletedAccount
                        )
                      ) : (
                        <>
                          {t.sentTo}{' '}
                          <Link
                            to={`/users/${rec.recipientUsername}`}
                            className="font-semibold text-zinc-200 hover:text-[#E11D48]"
                          >
                            @{rec.recipientUsername}
                          </Link>
                        </>
                      )}{' '}
                      · {new Date(rec.sentAt).toLocaleDateString(lang === 'en' ? 'en-US' : 'es-AR')}
                    </p>

                    <p className="mt-2 border-l-2 border-zinc-700 pl-3 text-sm leading-relaxed text-zinc-200">
                      “{rec.reason}”
                    </p>
                  </div>
                </div>

                {direction === 'RECEIVED' && rec.status === 'PENDING' && (
                  <div className="flex shrink-0 items-center gap-2">
                    <Button
                      variant="primary"
                      size="sm"
                      loading={isBusy}
                      loadingText={t.saving}
                      leftIcon={<Check className="h-3.5 w-3.5" />}
                      onClick={async () => {
                        setBusyId(rec.id);
                        try {
                          await api.acceptRecommendation(rec.id, 'PLANNING');
                          await refresh();
                          notify(formatMessage(t.recAcceptedToast, { title: shownTitle }), 'success');
                        } catch (err: unknown) {
                          notify(err instanceof Error ? err.message : t.recAcceptError, 'error');
                        } finally {
                          setBusyId(null);
                        }
                      }}
                    >
                      {t.addToMyList}
                    </Button>
                    <Button
                      variant="secondary"
                      size="sm"
                      disabled={isBusy}
                      leftIcon={<X className="h-3.5 w-3.5" />}
                      onClick={async () => {
                        setBusyId(rec.id);
                        try {
                          await api.dismissRecommendation(rec.id);
                          await refresh();
                          notify(t.recDismissedToast, 'info');
                        } catch (err: unknown) {
                          notify(err instanceof Error ? err.message : t.recDismissError, 'error');
                        } finally {
                          setBusyId(null);
                        }
                      }}
                    >
                      {t.dismiss}
                    </Button>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
