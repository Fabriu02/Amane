import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Ban, Check, UserMinus, X } from 'lucide-react';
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
      setFeedback('Solicitud enviada.');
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
        <p className="font-mono text-[10px] uppercase tracking-[0.18em] text-zinc-500">Círculo cercano</p>
        <h1 className="mt-1 font-display text-2xl font-bold text-white">Amigos</h1>
      </div>

      <form onSubmit={handleSendRequest} className="flex gap-2">
        <input
          type="text"
          required
          aria-label="Agregar amigo por username"
          value={targetUsername}
          onChange={(e) => setTargetUsername(e.target.value)}
          placeholder="Username (ej. Ren01)"
          className="flex-1 rounded-[4px] border border-zinc-800 bg-[#111114] px-3 py-2 text-xs text-white placeholder-zinc-600 focus:border-[#E11D48]"
        />
        <button
          type="submit"
          className="rounded-[4px] bg-[#E11D48] px-4 py-2 text-xs font-semibold text-white hover:bg-rose-500"
        >
          Enviar solicitud
        </button>
      </form>

      {feedback && <p className="border-l-2 border-emerald-500 pl-3 text-xs text-emerald-300">{feedback}</p>}
      {error && <p className="border-l-2 border-[#E11D48] pl-3 text-xs text-rose-300">{error}</p>}

      <div className="flex flex-wrap gap-6 border-b border-zinc-800/90">
        {(
          [
            ['ACCEPTED', 'Amigos'],
            ['PENDING_INCOMING', 'Recibidas'],
            ['PENDING_OUTGOING', 'Enviadas'],
            ['BLOCKED', 'Bloqueados'],
          ] as const
        ).map(([key, label]) => (
          <button
            key={key}
            onClick={() => setTab(key)}
            className={`-mb-px border-b-2 pb-2.5 font-mono text-xs uppercase tracking-wider transition-colors ${
              tab === key
                ? 'border-[#E11D48] font-semibold text-white'
                : 'border-transparent text-zinc-500 hover:text-zinc-200'
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      {tab === 'BLOCKED' ? (
        !blocks || blocks.length === 0 ? (
          <p className="py-14 text-center font-mono text-xs uppercase tracking-widest text-zinc-500">
            Sin usuarios bloqueados
          </p>
        ) : (
          <div className="divide-y divide-zinc-800/80 border-b border-zinc-800/80">
            {blocks.map((b) => (
              <div key={b.userId} className="flex items-center justify-between py-3">
                <div>
                  <p className="font-mono text-xs font-semibold text-white">@{b.username}</p>
                  <p className="font-mono text-[10px] text-zinc-500">{new Date(b.blockedAt).toLocaleDateString()}</p>
                </div>
                <button
                  onClick={async () => {
                    await api.unblockUser(b.userId);
                    await refreshAll();
                  }}
                  className="rounded-[3px] border border-zinc-800 px-3 py-1 font-mono text-[11px] text-zinc-300 hover:border-zinc-600 hover:text-white"
                >
                  Desbloquear
                </button>
              </div>
            ))}
          </div>
        )
      ) : !friendships || friendships.content.length === 0 ? (
        <p className="py-14 text-center font-mono text-xs uppercase tracking-widest text-zinc-500">
          Sin registros
        </p>
      ) : (
        <div className="divide-y divide-zinc-800/80 border-b border-zinc-800/80">
          {friendships.content.map((f) => (
            <div key={f.id} className="flex items-center justify-between py-3">
              <div className="flex items-baseline gap-3">
                <Link
                  to={`/users/${f.friendUsername}`}
                  className="font-mono text-sm font-semibold text-white hover:text-[#E11D48]"
                >
                  @{f.friendUsername}
                </Link>
                <span className="font-mono text-[10px] text-zinc-500">
                  {new Date(f.createdAt).toLocaleDateString()}
                </span>
              </div>

              <div className="flex items-center gap-2">
                {tab === 'PENDING_INCOMING' && (
                  <>
                    <button
                      onClick={async () => {
                        await api.acceptFriendship(f.id);
                        await refreshAll();
                      }}
                      className="inline-flex items-center gap-1 rounded-[3px] bg-[#E11D48] px-2.5 py-1 text-xs font-semibold text-white hover:bg-rose-500"
                    >
                      <Check className="h-3 w-3" />
                      Aceptar
                    </button>
                    <button
                      onClick={() => void handleReject(f.id, f.friendUsername)}
                      className="inline-flex items-center gap-1 rounded-[3px] border border-zinc-800 px-2.5 py-1 text-xs text-zinc-400 hover:border-zinc-600 hover:text-white"
                    >
                      <X className="h-3 w-3" />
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
                      className="inline-flex items-center gap-1 rounded-[3px] border border-zinc-800 px-2.5 py-1 text-xs text-zinc-400 hover:border-zinc-600 hover:text-white"
                      title="Disolver amistad (RN-030)"
                    >
                      <UserMinus className="h-3 w-3" />
                      Quitar
                    </button>
                    <button
                      onClick={() => void handleBlock(f.friendUsername)}
                      aria-label={`Bloquear a ${f.friendUsername}`}
                      className="rounded-[3px] border border-zinc-800 p-1.5 text-zinc-500 hover:border-red-500/60 hover:text-red-400"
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
                    className="rounded-[3px] border border-zinc-800 px-2.5 py-1 text-xs text-zinc-400 hover:text-white"
                  >
                    Cancelar
                  </button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
