import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Ban, Check, UserMinus, UserPlus, X } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import type { FriendshipFilter } from '../api/types';

export function FriendsPage() {
  const queryClient = useQueryClient();
  const [tab, setTab] = useState<FriendshipFilter | 'BLOCKED'>('ACCEPTED');
  const [targetUsername, setTargetUsername] = useState('');
  const [feedback, setFeedback] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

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
    setError(null);
    setFeedback(null);
    try {
      await api.sendFriendRequest(targetUsername.trim());
      setTargetUsername('');
      setFeedback('Solicitud de amistad enviada.');
      await refreshAll();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'No se pudo enviar la solicitud.');
    }
  }

  async function handleReject(id: string, username: string) {
    const confirmed = window.confirm(
      `¿Rechazar la solicitud de @${username}?\n\nAdvertencia (RN-029): @${username} quedará inhabilitado para enviarte una nueva solicitud durante 24 horas.`,
    );
    if (!confirmed) return;
    await api.rejectFriendship(id);
    await refreshAll();
  }

  async function handleBlock(username: string) {
    if (!window.confirm(`¿Bloquear silenciosamente a @${username}? Esto disolverá la amistad y limpiará pendientes (RN-031).`)) {
      return;
    }
    await api.blockUser(username);
    await refreshAll();
  }

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <div>
        <h1 className="font-display text-2xl font-extrabold text-white">Amigos y Bloqueos</h1>
        <p className="mt-0.5 text-xs text-zinc-400">
          Vínculos bilaterales privados para compartir listas y recomendaciones (RN-029..032).
        </p>
      </div>

      <form onSubmit={handleSendRequest} className="flex flex-col gap-2 sm:flex-row">
        <input
          type="text"
          required
          aria-label="Agregar amigo por username"
          value={targetUsername}
          onChange={(e) => setTargetUsername(e.target.value)}
          placeholder="Agregar amigo por username (ej. Ren01)..."
          className="flex-1 rounded-xl border border-white/10 bg-zinc-900/80 px-3.5 py-2.5 text-sm text-white placeholder-zinc-500 focus:border-rose-500/70"
        />
        <button
          type="submit"
          className="inline-flex items-center justify-center gap-1.5 rounded-xl bg-rose-600 px-4 py-2.5 text-sm font-semibold text-white shadow-md shadow-rose-600/25 transition-colors hover:bg-rose-500"
        >
          <UserPlus className="h-4 w-4" />
          Enviar solicitud
        </button>
      </form>

      {feedback && (
        <p className="rounded-xl border border-emerald-500/30 bg-emerald-500/10 px-3.5 py-2.5 text-sm text-emerald-300">
          {feedback}
        </p>
      )}
      {error && (
        <p className="rounded-xl border border-red-500/30 bg-red-500/10 px-3.5 py-2.5 text-sm text-red-300">{error}</p>
      )}

      <div className="flex flex-wrap gap-2">
        {(
          [
            ['ACCEPTED', 'Amigos'],
            ['PENDING_INCOMING', 'Solicitudes recibidas'],
            ['PENDING_OUTGOING', 'Enviadas'],
            ['BLOCKED', 'Bloqueados'],
          ] as const
        ).map(([key, label]) => (
          <button
            key={key}
            onClick={() => setTab(key)}
            className={`rounded-full px-3.5 py-1.5 text-xs font-semibold transition-colors ${
              tab === key
                ? 'bg-rose-600 text-white shadow-sm shadow-rose-600/25'
                : 'border border-white/[0.07] bg-zinc-900/70 text-zinc-400 hover:border-white/15 hover:text-white'
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      {tab === 'BLOCKED' ? (
        <div className="space-y-2">
          {!blocks || blocks.length === 0 ? (
            <p className="rounded-2xl border border-white/[0.07] bg-zinc-900/40 p-8 text-center text-sm text-zinc-400">
              No tenés usuarios bloqueados.
            </p>
          ) : (
            blocks.map((b) => (
              <div
                key={b.userId}
                className="flex items-center justify-between rounded-2xl border border-white/[0.07] bg-zinc-900/60 px-4 py-3"
              >
                <div>
                  <p className="text-sm font-semibold text-white">@{b.username}</p>
                  <p className="text-xs text-zinc-400">Bloqueado el {new Date(b.blockedAt).toLocaleDateString()}</p>
                </div>
                <button
                  onClick={async () => {
                    await api.unblockUser(b.userId);
                    await refreshAll();
                  }}
                  className="rounded-xl border border-white/10 px-3 py-1.5 text-xs font-medium text-zinc-200 hover:border-rose-500/50"
                >
                  Desbloquear
                </button>
              </div>
            ))
          )}
        </div>
      ) : (
        <div className="space-y-2">
          {!friendships || friendships.content.length === 0 ? (
            <p className="rounded-2xl border border-white/[0.07] bg-zinc-900/40 p-8 text-center text-sm text-zinc-400">
              No hay registros en esta sección.
            </p>
          ) : (
            friendships.content.map((f) => (
              <div
                key={f.id}
                className="flex items-center justify-between rounded-2xl border border-white/[0.07] bg-zinc-900/60 px-4 py-3 transition-colors hover:border-rose-500/30"
              >
                <div>
                  <Link
                    to={`/users/${f.friendUsername}`}
                    className="text-sm font-semibold text-white transition-colors hover:text-rose-300 hover:underline"
                  >
                    @{f.friendUsername}
                  </Link>
                  <p className="text-xs text-zinc-400">{new Date(f.createdAt).toLocaleDateString()}</p>
                </div>
                <div className="flex items-center gap-2">
                  {tab === 'PENDING_INCOMING' && (
                    <>
                      <button
                        onClick={async () => {
                          await api.acceptFriendship(f.id);
                          await refreshAll();
                        }}
                        className="inline-flex items-center gap-1 rounded-xl bg-emerald-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-emerald-500"
                      >
                        <Check className="h-3.5 w-3.5" />
                        Aceptar
                      </button>
                      <button
                        onClick={() => void handleReject(f.id, f.friendUsername)}
                        className="inline-flex items-center gap-1 rounded-xl border border-white/10 px-3 py-1.5 text-xs text-zinc-300 hover:border-red-500/50 hover:text-red-300"
                      >
                        <X className="h-3.5 w-3.5" />
                        Rechazar
                      </button>
                    </>
                  )}
                  {tab === 'ACCEPTED' && (
                    <>
                      <button
                        onClick={async () => {
                          await api.dissolveFriendship(f.id);
                          await refreshAll();
                        }}
                        className="inline-flex items-center gap-1 rounded-xl border border-white/10 px-2.5 py-1.5 text-xs text-zinc-300 hover:text-red-300"
                        title="Eliminar amistad (RN-030)"
                      >
                        <UserMinus className="h-3.5 w-3.5" />
                        Quitar
                      </button>
                      <button
                        onClick={() => void handleBlock(f.friendUsername)}
                        aria-label={`Bloquear a ${f.friendUsername}`}
                        className="inline-flex items-center gap-1 rounded-xl border border-white/[0.08] px-2.5 py-1.5 text-xs text-zinc-400 hover:border-red-500/40 hover:text-red-400"
                        title="Bloquear silenciosamente (RN-031)"
                      >
                        <Ban className="h-3.5 w-3.5" />
                      </button>
                    </>
                  )}
                  {tab === 'PENDING_OUTGOING' && (
                    <button
                      onClick={async () => {
                        await api.dissolveFriendship(f.id);
                        await refreshAll();
                      }}
                      className="rounded-xl border border-white/10 px-3 py-1.5 text-xs text-zinc-300 hover:text-red-300"
                    >
                      Cancelar
                    </button>
                  )}
                </div>
              </div>
            ))
          )}
        </div>
      )}
    </div>
  );
}
