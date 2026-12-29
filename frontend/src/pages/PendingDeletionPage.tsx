import { AlertTriangle } from 'lucide-react';
import { useState } from 'react';
import { api } from '../api/client';
import { useAuth } from '../auth/AuthContext';

export function PendingDeletionPage() {
  const { user, refreshUser, logout } = useAuth();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function handleReactivate() {
    setBusy(true);
    setError(null);
    try {
      await api.reactivateAccount();
      await refreshUser();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'No se pudo reactivar la cuenta.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="mx-auto max-w-lg rounded-3xl border border-amber-500/30 bg-zinc-900/90 p-8 shadow-2xl">
      <div className="flex items-center gap-3 text-amber-400">
        <AlertTriangle className="h-6 w-6" />
        <h1 className="font-display text-xl font-extrabold">Cuenta en proceso de eliminación</h1>
      </div>
      <p className="mt-3 text-sm text-zinc-300">
        Tu cuenta <span className="font-semibold text-white">@{user?.username}</span> está programada para purga
        definitiva el{' '}
        <span className="font-mono font-semibold text-amber-300">
          {user?.scheduledDeletionAt ? new Date(user.scheduledDeletionAt).toLocaleString() : '—'}
        </span>{' '}
        (período de gracia de 30 días, RN-020..021).
      </p>
      <p className="mt-2 text-xs text-zinc-400">
        Mientras permanezca en este estado tu perfil está oculto para la comunidad. Podés cancelar la baja ahora y
        recuperar todos tus datos intactos.
      </p>

      {error && (
        <p className="mt-4 rounded-xl border border-red-500/30 bg-red-500/10 px-3.5 py-2.5 text-sm text-red-300">
          {error}
        </p>
      )}

      <div className="mt-6 flex items-center justify-end gap-3">
        <button
          onClick={() => void logout()}
          className="rounded-xl border border-white/10 px-4 py-2 text-sm font-medium text-zinc-300 hover:bg-zinc-800"
        >
          Mantener eliminación
        </button>
        <button
          onClick={() => void handleReactivate()}
          disabled={busy}
          className="rounded-xl bg-rose-600 px-4 py-2 text-sm font-semibold text-white shadow-md shadow-rose-600/25 hover:bg-rose-500 disabled:opacity-50"
        >
          {busy ? 'Reactivando...' : 'Reactivar mi cuenta'}
        </button>
      </div>
    </div>
  );
}
