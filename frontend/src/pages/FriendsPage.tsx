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
    // RN-029: explicit warning about 24h cooldown before rejecting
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
        <h1 className="font-display text-2xl font-bold text-white">Amigos y Bloqueos</h1>
        <p className="text-xs text-zinc-400">
          Vínculos bilaterales privados para compartir listas y recomendaciones (RN-029..032).
        </p>
      </div>

      <form onSubmit={handleSendRequest} className="flex gap-2">
        <input
          type="text"
          required
          value={targetUsername}
          onChange={(e) => setTargetUsername(e.target.value)}
          placeholder="Agregar amigo por username (ej. Kaito99)..."
          className="flex-1 rounded-xl border border-zinc-800 bg-zinc-900 px-3.5 py-2.5 text-sm text-white placeholder-zinc-500 focus:border-indigo-500 focus:outline-none"
        />
        <button
          type="submit"
          className="inline-flex items-center gap-1.5 rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white hover:bg-indigo-500"
        >
          <UserPlus className="h-4 w-4" />
          Enviar solicitud
        </button>
      </form>

      {feedback && <p className="rounded-lg bg-emerald-500/10 px-3 py-2 text-sm text-emerald-300">{feedback}</p>}
      {error && <p className="rounded-lg bg-rose-500/10 px-3 py-2 text-sm text-rose-300">{error}</p>}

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
            className={`rounded-full px-3.5 py-1.5 text-xs font-medium ${
              tab === key
                ? 'bg-indigo-600 text-white'
                : 'border border-zinc-800 bg-zinc-900 text-zinc-400 hover:text-white'
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      {tab === 'BLOCKED' ? (
        <div className="space-y-2">
          {!blocks || blocks.length === 0 ? (
            <p className="rounded-xl border border-zinc-800 bg-zinc-900/40 p-6 text-center text-sm text-zinc-500">
              No tenés usuarios bloqueados.
            </p>
          ) : (
            blocks.map((b) => (
              <div
                key={b.userId}
                className="flex items-center justify-between rounded-xl border border-zinc-800 bg-zinc-900/60 px-4 py-3"
              >
                <div>
                  <p className="text-sm font-semibold text-white">@{b.username}</p>
                  <p className="text-xs text-zinc-500">Bloqueado el {new Date(b.blockedAt).toLocaleDateString()}</p>
                </div>
                <button
                  onClick={async () => {
                    await api.unblockUser(b.userId);
                    await refreshAll();
                  }}
                  className="rounded-lg border border-zinc-700 px-3 py-1.5 text-xs text-zinc-200 hover:border-indigo-500"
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
            <p className="rounded-xl border border-zinc-800 bg-zinc-900/40 p-6 text-center text-sm text-zinc-500">
              No hay registros en esta sección.
            </p>
          ) : (
            friendships.content.map((f) => (
              <div
                key={f.id}
                className="flex items-center justify-between rounded-xl border border-zinc-800 bg-zinc-900/60 px-4 py-3"
              >
                <div>
                  <Link
                    to={`/users/${f.friendUsername}`}
                    className="text-sm font-semibold text-white hover:text-indigo-300 hover:underline"
                  >
                    @{f.friendUsername}
                  </Link>
                  <p className="text-xs text-zinc-500">{new Date(f.createdAt).toLocaleDateString()}</p>
                </div>
                <div className="flex items-center gap-2">
                  {tab === 'PENDING_INCOMING' && (
                    <>
                      <button
                        onClick={async () => {
                          await api.acceptFriendship(f.id);
                          await refreshAll();
                        }}
                        className="inline-flex items-center gap-1 rounded-lg bg-emerald-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-emerald-500"
                      >
                        <Check className="h-3.5 w-3.5" />
                        Aceptar
                      </button>
                      <button
                        onClick={() => void handleReject(f.id, f.friendUsername)}
                        className="inline-flex items-center gap-1 rounded-lg border border-zinc-700 px-3 py-1.5 text-xs text-zinc-300 hover:border-rose-500 hover:text-rose-300"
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
                        className="inline-flex items-center gap-1 rounded-lg border border-zinc-700 px-2.5 py-1.5 text-xs text-zinc-300 hover:text-rose-300"
                        title="Eliminar amistad (RN-030)"
                      >
                        <UserMinus className="h-3.5 w-3.5" />
                        Quitar
                      </button>
                      <button
                        onClick={() => void handleBlock(f.friendUsername)}
                        className="inline-flex items-center gap-1 rounded-lg border border-zinc-800 px-2.5 py-1.5 text-xs text-zinc-500 hover:border-rose-500/40 hover:text-rose-400"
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
                      className="rounded-lg border border-zinc-700 px-3 py-1.5 text-xs text-zinc-300 hover:text-rose-300"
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
