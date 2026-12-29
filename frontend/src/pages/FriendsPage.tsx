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
import { useI18n } from '../i18n/I18nContext';

type FriendsSubTab = FriendshipFilter | 'BLOCKED';

const SUB_TABS: Array<TabOption<FriendsSubTab>> = [
  { value: 'ACCEPTED', label: 'Mis amigos' },
  { value: 'PENDING_INCOMING', label: 'Solicitudes recibidas' },
  { value: 'PENDING_OUTGOING', label: 'Solicitudes enviadas' },
  { value: 'BLOCKED', label: 'Bloqueados' },
];

type PendingModalAction =
  | { kind: 'reject'; id: string; username: string }
  | { kind: 'remove'; id: string; username: string }
  | { kind: 'block'; username: string };

export function FriendsPage() {
  const queryClient = useQueryClient();
  const { t } = useI18n();
  const { notify } = useToast();

  const [tab, setTab] = useState<FriendsSubTab>('ACCEPTED');
  const [targetUsername, setTargetUsername] = useState('');
  const [sendingReq, setSendingReq] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [busyKey, setBusyKey] = useState<string | null>(null);
  const [modalAction, setModalAction] = useState<PendingModalAction | null>(null);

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
      notify(`Solicitud de amistad enviada a @${clean}.`, 'success');
    } catch (err: unknown) {
      setFormError(err instanceof Error ? err.message : 'No pudimos enviar la solicitud. Verificá el nombre de usuario.');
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
        notify(`Rechazaste la solicitud de @${modalAction.username}.`, 'info');
      } else if (modalAction.kind === 'remove') {
        await api.dissolveFriendship(modalAction.id);
        notify(`Quitaste a @${modalAction.username} de tu lista de amigos.`, 'info');
      } else {
        await api.blockUser(modalAction.username);
        notify(`Bloqueaste a @${modalAction.username}.`, 'info');
      }
      await refreshAll();
      setModalAction(null);
    } catch (err: unknown) {
      notify(err instanceof Error ? err.message : 'No pudimos completar la acción.', 'error');
    } finally {
      setBusyKey(null);
    }
  }

  const trimmedTarget = targetUsername.trim().replace(/^@/, '');
  const usernameInvalid =
    trimmedTarget.length > 0 && !/^[a-zA-Z0-9]{3,20}$/.test(trimmedTarget)
      ? 'Usá entre 3 y 20 letras o números, sin espacios.'
      : null;

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <header className="space-y-4">
        <div>
          <p className="font-mono text-[11px] uppercase tracking-[0.16em] text-zinc-400">{t.communityNav}</p>
          <h1 className="mt-1 font-display text-2xl font-bold text-white">Círculo de amigos</h1>
        </div>

        <SectionRouteTabs
          label="Secciones de Comunidad"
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
          label="Agregar amigo por nombre de usuario"
          autoComplete="off"
          value={targetUsername}
          onChange={(e) => {
            setTargetUsername(e.target.value);
            if (formError) setFormError(null);
          }}
          placeholder="Ej.: Ren01"
          error={usernameInvalid ?? formError}
          hint="Podés compartir listas privadas y enviarte recomendaciones directas."
        />
        <div className="sm:pt-6">
          <Button
            type="submit"
            variant="primary"
            loading={sendingReq}
            loadingText="Enviando..."
            disabled={!trimmedTarget || Boolean(usernameInvalid)}
            disabledReason="Ingresá un nombre de usuario válido (3 a 20 letras o números)"
            leftIcon={<UserPlus className="h-3.5 w-3.5" />}
          >
            Enviar solicitud
          </Button>
        </div>
      </form>

      <Tabs label="Categorías de amistades" value={tab} options={SUB_TABS} onChange={setTab} />

      {tab === 'BLOCKED' ? (
        !blocks || blocks.length === 0 ? (
          <div className="py-14 text-center">
            <p className="text-sm font-medium text-zinc-200">No tenés usuarios bloqueados.</p>
          </div>
        ) : (
          <div className="divide-y divide-zinc-800/80 border-b border-zinc-800/80">
            {blocks.map((b) => (
              <div key={b.userId} className="flex items-center justify-between gap-4 py-3.5">
                <div>
                  <p className="font-mono text-sm font-semibold text-white">@{b.username}</p>
                  <p className="mt-0.5 text-xs text-zinc-400">
                    Bloqueado el {new Date(b.blockedAt).toLocaleDateString()}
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
                      notify(`Desbloqueaste a @${b.username}.`, 'success');
                    } catch (err: unknown) {
                      notify(err instanceof Error ? err.message : 'No se pudo desbloquear.', 'error');
                    } finally {
                      setBusyKey(null);
                    }
                  }}
                >
                  Desbloquear
                </Button>
              </div>
            ))}
          </div>
        )
      ) : !friendships || friendships.content.length === 0 ? (
        <div className="space-y-1.5 py-14 text-center">
          <p className="text-sm font-medium text-zinc-200">
            {tab === 'ACCEPTED'
              ? 'Todavía no agregaste amigos.'
              : tab === 'PENDING_INCOMING'
                ? 'No tenés solicitudes pendientes por responder.'
                : 'No tenés solicitudes enviadas pendientes.'}
          </p>
          {tab === 'ACCEPTED' && (
            <p className="text-xs text-zinc-400">Enviá una solicitud arriba usando el @usuario de un amigo.</p>
          )}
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
                  {new Date(f.createdAt).toLocaleDateString()}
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
                          notify(`Ahora vos y @${f.friendUsername} son amigos.`, 'success');
                        } catch (err: unknown) {
                          notify(err instanceof Error ? err.message : 'No se pudo aceptar.', 'error');
                        } finally {
                          setBusyKey(null);
                        }
                      }}
                    >
                      Aceptar
                    </Button>
                    <Button
                      variant="secondary"
                      size="sm"
                      disabled={busyKey === f.id}
                      leftIcon={<X className="h-3.5 w-3.5" />}
                      onClick={() => setModalAction({ kind: 'reject', id: f.id, username: f.friendUsername })}
                    >
                      Rechazar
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
                      Quitar amigo
                    </Button>
                    <Button
                      variant="tertiary"
                      tone="danger"
                      size="sm"
                      leftIcon={<Ban className="h-3.5 w-3.5" />}
                      onClick={() => setModalAction({ kind: 'block', username: f.friendUsername })}
                    >
                      Bloquear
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
                        notify(`Cancelaste la solicitud a @${f.friendUsername}.`, 'info');
                      } catch (err: unknown) {
                        notify(err instanceof Error ? err.message : 'No se pudo cancelar.', 'error');
                      } finally {
                        setBusyKey(null);
                      }
                    }}
                  >
                    Cancelar solicitud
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
            ? `¿Rechazar la solicitud de @${modalAction.username}?`
            : modalAction?.kind === 'remove'
              ? `¿Quitar a @${modalAction?.username} de tus amigos?`
              : `¿Bloquear a @${modalAction?.username}?`
        }
        description={
          modalAction?.kind === 'reject'
            ? `@${modalAction.username} no podrá volver a enviarte una nueva solicitud durante las próximas 24 horas.`
            : modalAction?.kind === 'remove'
              ? `Dejarán de ver las listas o notas configuradas como "Solo amigos" y ya no podrán enviarse recomendaciones directas.`
              : `El bloqueo es silencioso: @${modalAction?.username ?? ''} no recibirá ningún aviso, se disolverá el vínculo actual y dejarán de verse mutuamente.`
        }
        confirmLabel={
          modalAction?.kind === 'reject'
            ? 'Rechazar solicitud'
            : modalAction?.kind === 'remove'
              ? 'Quitar de mis amigos'
              : 'Bloquear usuario'
        }
        loading={busyKey === 'modal'}
        onCancel={() => setModalAction(null)}
        onConfirm={() => void executeModalAction()}
      />
    </div>
  );
}
