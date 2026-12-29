import { AlertTriangle } from 'lucide-react';
import { useState } from 'react';
import { api } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { Button, useToast } from '../components/ui';

export function PendingDeletionPage() {
  const { user, refreshUser, logout } = useAuth();
  const { notify } = useToast();
  const [busy, setBusy] = useState(false);

  async function handleReactivate() {
    setBusy(true);
    try {
      await api.reactivateAccount();
      await refreshUser();
      notify('Tu cuenta fue reactivada. Tu lista sigue intacta.', 'success');
    } catch (err: unknown) {
      notify(err instanceof Error ? err.message : 'No pudimos reactivar tu cuenta.', 'error');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="mx-auto max-w-md space-y-5 rounded-[6px] border border-amber-500/40 bg-[#111114] p-6">
      <div className="flex items-start gap-3">
        <div className="rounded-[4px] bg-amber-950/50 p-2 text-amber-400">
          <AlertTriangle className="h-5 w-5" aria-hidden="true" />
        </div>
        <div>
          <p className="font-mono text-[11px] uppercase tracking-[0.16em] text-amber-300">Período de gracia · 30 días</p>
          <h1 className="mt-1 font-display text-xl font-bold text-white">Cuenta con baja programada</h1>
        </div>
      </div>

      <p className="text-xs leading-relaxed text-zinc-300">
        La cuenta <span className="font-mono font-semibold text-white">@{user?.username}</span> se eliminará
        definitivamente el{' '}
        <span className="font-mono font-semibold text-amber-200">
          {user?.scheduledDeletionAt ? new Date(user.scheduledDeletionAt).toLocaleString() : '—'}
        </span>
        . Podés cancelar la baja ahora mismo y recuperar tu historial completo.
      </p>

      <div className="flex items-center justify-between gap-3 border-t border-zinc-800 pt-4">
        <Button variant="tertiary" onClick={() => void logout()} disabled={busy}>
          Cerrar sesión
        </Button>
        <Button
          variant="primary"
          loading={busy}
          loadingText="Reactivando..."
          onClick={() => void handleReactivate()}
        >
          Recuperar mi cuenta
        </Button>
      </div>
    </div>
  );
}
