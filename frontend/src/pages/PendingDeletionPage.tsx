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
    <div className="mx-auto max-w-md space-y-5 border-t-2 border-amber-500 pt-6">
      <div>
        <p className="font-mono text-[10px] uppercase tracking-[0.18em] text-amber-400">Período de gracia · 30 días</p>
        <h1 className="mt-1 font-display text-2xl font-bold text-white">Cuenta programada para baja</h1>
      </div>

      <p className="text-xs leading-relaxed text-zinc-300">
        La cuenta <span className="font-mono text-white">@{user?.username}</span> se eliminará definitivamente el{' '}
        <span className="font-mono text-amber-300">
          {user?.scheduledDeletionAt ? new Date(user.scheduledDeletionAt).toLocaleString() : '—'}
        </span>{' '}
        (RN-020..021). Podés cancelar la baja ahora y conservar tu historial intacto.
      </p>

      {error && <p className="border-l-2 border-[#E11D48] pl-3 text-xs text-rose-300">{error}</p>}

      <div className="flex items-center justify-between pt-2">
        <button onClick={() => void logout()} className="font-mono text-xs text-zinc-500 hover:text-zinc-200">
          Mantener baja
        </button>
        <button
          onClick={() => void handleReactivate()}
          disabled={busy}
          className="rounded-[4px] bg-[#E11D48] px-4 py-2 text-xs font-semibold text-white hover:bg-rose-500 disabled:opacity-50"
        >
          {busy ? 'Reactivando...' : 'Reactivar cuenta'}
        </button>
      </div>
    </div>
  );
}
