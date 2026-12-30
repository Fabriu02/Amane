import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Ban, Check, UserMinus, UserPlus, X } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import type { FriendshipFilter } from '../api/types';
import {
  Button,
  ConfirmModal,
  SectionRouteTabs,
  Tabs,
  TextInput,
  useToast,
  type TabOption,
} from '../components/ui';
import { formatMessage, useI18n } from '../i18n/I18nContext';

type FriendsSubTab = FriendshipFilter | 'BLOCKED';

type PendingModalAction =
  | { kind: 'reject'; id: string; username: string }
  | { kind: 'remove'; id: string; username: string }
  | { kind: 'block'; username: string };

export function FriendsPage() {
  const queryClient = useQueryClient();
  const { lang, t } = useI18n();
  const { notify } = useToast();

  const subTabs: Array<TabOption<FriendsSubTab>> = [
    { value: 'ACCEPTED', label: t.friendsTabAccepted },
    { value: 'PENDING_INCOMING', label: t.friendsTabIncoming },
    { value: 'PENDING_OUTGOING', label: t.friendsTabOutgoing },
    { value: 'BLOCKED', label: t.friendsTabBlocked },
  ];

  const [tab, setTab] = useState<FriendsSubTab>('ACCEPTED');
  const [targetUsername, setTargetUsername] = useState('');
  const [sendingReq, setSendingReq] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [busyKey, setBusyKey] = useState<string | null>(null);
  const [modalAction, setModalAction] = useState<PendingModalAction | null>(null);

  const dateLocale = lang === 'en' ? 'en-US' : 'es-AR';

  const { data: friendships } = useQuery({
    queryKey: ['friendships', tab],
    queryFn: () => api.getFriendships(tab as FriendshipFilter),
    enabled: tab !== 'BLOCKED',
  });

  const { data: blocks } = useQuery({
    queryKey: ['blocks'],
    queryFn: () => api.listBlocks(),
    enabled: tab === 'BLOCKED',
  });

  async function refreshAll() {
    await queryClient.invalidateQueries({ queryKey: ['friendships'] });
    await queryClient.invalidateQueries({ queryKey: ['blocks'] });
  }

  async function handleSendRequest(e: FormEvent) {
    e.preventDefault();
    const clean = targetUsername.trim().replace(/^@/, '');
    if (!clean) return;
    setFormError(null);
    setSendingReq(true);
    try {
      await api.sendFriendRequest(clean);
      setTargetUsername('');
      await refreshAll();
      notify(formatMessage(t.friendRequestSentToast, { username: clean }), 'success');
    } catch (err: unknown) {
      setFormError(err instanceof Error ? err.message : t.friendRequestError);
    } finally {
      setSendingReq(false);
    }
  }

  async function executeModalAction() {
    if (!modalAction) return;
    setBusyKey('modal');
    try {
      if (modalAction.kind === 'reject') {
        await api.rejectFriendship(modalAction.id);
        notify(formatMessage(t.friendRejectedToast, { username: modalAction.username }), 'info');
      } else if (modalAction.kind === 'remove') {
        await api.dissolveFriendship(modalAction.id);
        notify(formatMessage(t.friendRemovedToast, { username: modalAction.username }), 'info');
      } else {
        await api.blockUser(modalAction.username);
        notify(formatMessage(t.userBlockedToast, { username: modalAction.username }), 'info');
      }
      await refreshAll();
      setModalAction(null);
    } catch (err: unknown) {
      notify(err instanceof Error ? err.message : t.actionError, 'error');
    } finally {
      setBusyKey(null);
    }
  }

  const trimmedTarget = targetUsername.trim().replace(/^@/, '');
  const usernameInvalid =
    trimmedTarget.length > 0 && !/^[a-zA-Z0-9]{3,20}$/.test(trimmedTarget) ? t.usernameCharsError : null;

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <header className="space-y-4">
        <div>
          <p className="font-mono text-xs uppercase tracking-[0.16em] text-zinc-400">{t.communityNav}</p>
          <h1 className="mt-1 font-display text-2xl font-bold text-white sm:text-3xl">{t.friendsTitle}</h1>
        </div>

        <SectionRouteTabs
          label={t.communitySectionsAria}
          items={[
            { to: '/inbox', label: t.inbox, active: false },
            { to: '/friends', label: t.friends, active: true },
          ]}
        />
      </header>

      <form
        onSubmit={handleSendRequest}
        className="grid gap-3 rounded-[6px] border border-zinc-800 bg-[#111114]/60 p-4 sm:grid-cols-[1fr_auto] sm:items-start"
      >
        <TextInput
          label={t.addFriendLabel}
          autoComplete="off"
          value={targetUsername}
          onChange={(e) => {
            setTargetUsername(e.target.value);
            if (formError) setFormError(null);
          }}
          placeholder={t.addFriendPlaceholder}
          error={usernameInvalid ?? formError}
          hint={t.addFriendHint}
        />
        <div className="sm:pt-7">
          <Button
            type="submit"
            variant="primary"
            loading={sendingReq}
            loadingText={t.sending}
            disabled={!trimmedTarget || Boolean(usernameInvalid)}
            disabledReason={t.sendRequestDisabledReason}
            leftIcon={<UserPlus className="h-4 w-4" />}
          >
            {t.sendRequest}
          </Button>
        </div>
      </form>

      <Tabs label={t.friendsTabsAria} value={tab} options={subTabs} onChange={setTab} />

      {tab === 'BLOCKED' ? (
        !blocks || blocks.length === 0 ? (
          <div className="py-14 text-center">
            <p className="text-base font-medium text-zinc-200">{t.noBlockedUsers}</p>
          </div>
        ) : (
          <div className="divide-y divide-zinc-800/80 border-b border-zinc-800/80">
            {blocks.map((b) => (
              <div key={b.userId} className="flex items-center justify-between gap-4 py-3.5">
                <div>
                  <p className="font-mono text-sm font-semibold text-white">@{b.username}</p>
                  <p className="mt-0.5 text-xs text-zinc-400">
                    {formatMessage(t.blockedOn, {
                      date: new Date(b.blockedAt).toLocaleDateString(dateLocale),
                    })}
                  </p>
                </div>
                <Button
                  variant="secondary"
                  size="sm"
                  loading={busyKey === b.userId}
                  onClick={async () => {
                    setBusyKey(b.userId);
                    try {
                      await api.unblockUser(b.userId);
                      await refreshAll();
                      notify(formatMessage(t.unblockedToast, { username: b.username }), 'success');
                    } catch (err: unknown) {
                      notify(err instanceof Error ? err.message : t.unblockError, 'error');
                    } finally {
                      setBusyKey(null);
                    }
                  }}
                >
                  {t.unblock}
                </Button>
              </div>
            ))}
          </div>
        )
      ) : !friendships || friendships.content.length === 0 ? (
        <div className="space-y-1.5 py-14 text-center">
          <p className="text-base font-medium text-zinc-200">
            {tab === 'ACCEPTED'
              ? t.noFriendsYet
              : tab === 'PENDING_INCOMING'
                ? t.noIncomingRequests
                : t.noOutgoingRequests}
          </p>
          {tab === 'ACCEPTED' && <p className="text-sm text-zinc-400">{t.noFriendsHint}</p>}
        </div>
      ) : (
        <div className="divide-y divide-zinc-800/80 border-b border-zinc-800/80">
          {friendships.content.map((f) => (
            <div key={f.id} className="flex flex-wrap items-center justify-between gap-4 py-3.5">
              <div className="flex items-baseline gap-3">
                <Link
                  to={`/users/${f.friendUsername}`}
                  className="font-mono text-sm font-semibold text-white transition-colors hover:text-[#E11D48]"
                >
                  @{f.friendUsername}
                </Link>
                <span className="font-mono text-xs text-zinc-400">
                  {new Date(f.createdAt).toLocaleDateString(dateLocale)}
                </span>
              </div>

              <div className="flex items-center gap-2">
                {tab === 'PENDING_INCOMING' && (
                  <>
                    <Button
                      variant="primary"
                      size="sm"
                      loading={busyKey === f.id}
                      leftIcon={<Check className="h-3.5 w-3.5" />}
                      onClick={async () => {
                        setBusyKey(f.id);
                        try {
                          await api.acceptFriendship(f.id);
                          await refreshAll();
                          notify(
                            formatMessage(t.friendAcceptedToast, { username: f.friendUsername }),
                            'success',
                          );
                        } catch (err: unknown) {
                          notify(err instanceof Error ? err.message : t.friendAcceptError, 'error');
                        } finally {
                          setBusyKey(null);
                        }
                      }}
                    >
                      {t.accept}
                    </Button>
                    <Button
                      variant="secondary"
                      size="sm"
                      disabled={busyKey === f.id}
                      leftIcon={<X className="h-3.5 w-3.5" />}
                      onClick={() => setModalAction({ kind: 'reject', id: f.id, username: f.friendUsername })}
                    >
                      {t.reject}
                    </Button>
                  </>
                )}

                {tab === 'ACCEPTED' && (
                  <>
                    <Button
                      variant="secondary"
                      size="sm"
                      leftIcon={<UserMinus className="h-3.5 w-3.5" />}
                      onClick={() => setModalAction({ kind: 'remove', id: f.id, username: f.friendUsername })}
                    >
                      {t.removeFriend}
                    </Button>
                    <Button
                      variant="tertiary"
                      tone="danger"
                      size="sm"
                      leftIcon={<Ban className="h-3.5 w-3.5" />}
                      onClick={() => setModalAction({ kind: 'block', username: f.friendUsername })}
                    >
                      {t.block}
                    </Button>
                  </>
                )}

                {tab === 'PENDING_OUTGOING' && (
                  <Button
                    variant="secondary"
                    size="sm"
                    loading={busyKey === f.id}
                    onClick={async () => {
                      setBusyKey(f.id);
                      try {
                        await api.dissolveFriendship(f.id);
                        await refreshAll();
                        notify(
                          formatMessage(t.requestCancelledToast, { username: f.friendUsername }),
                          'info',
                        );
                      } catch (err: unknown) {
                        notify(err instanceof Error ? err.message : t.requestCancelError, 'error');
                      } finally {
                        setBusyKey(null);
                      }
                    }}
                  >
                    {t.cancelRequest}
                  </Button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      <ConfirmModal
        open={modalAction !== null}
        title={
          modalAction?.kind === 'reject'
            ? formatMessage(t.rejectModalTitle, { username: modalAction.username })
            : modalAction?.kind === 'remove'
              ? formatMessage(t.removeModalTitle, { username: modalAction.username })
              : formatMessage(t.blockModalTitle, { username: modalAction?.username ?? '' })
        }
        description={
          modalAction?.kind === 'reject'
            ? formatMessage(t.rejectModalDesc, { username: modalAction.username })
            : modalAction?.kind === 'remove'
              ? formatMessage(t.removeModalDesc, { username: modalAction.username })
              : formatMessage(t.blockModalDesc, { username: modalAction?.username ?? '' })
        }
        confirmLabel={
          modalAction?.kind === 'reject'
            ? t.rejectModalConfirm
            : modalAction?.kind === 'remove'
              ? t.removeModalConfirm
              : t.blockModalConfirm
        }
        loading={busyKey === 'modal'}
        onCancel={() => setModalAction(null)}
        onConfirm={() => void executeModalAction()}
      />
    </div>
  );
}
