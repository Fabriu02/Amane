import { AlertTriangle } from 'lucide-react';
import { useState } from 'react';
import { api } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { Button, useToast } from '../components/ui';
import { useI18n } from '../i18n/I18nContext';

export function PendingDeletionPage() {
  const { user, refreshUser, logout } = useAuth();
  const { lang, t } = useI18n();
  const { notify } = useToast();
  const [busy, setBusy] = useState(false);

  async function handleReactivate() {
    setBusy(true);
    try {
      await api.reactivateAccount();
      await refreshUser();
      notify(t.accountReactivatedToast, 'success');
    } catch (err: unknown) {
      notify(err instanceof Error ? err.message : t.accountReactivateError, 'error');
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
          <p className="font-mono text-xs uppercase tracking-[0.16em] text-amber-300">{t.gracePeriodEyebrow}</p>
          <h1 className="mt-1 font-display text-xl font-bold text-white">{t.pendingDeletionTitle}</h1>
        </div>
      </div>

      <p className="text-sm leading-relaxed text-zinc-300">
        {t.pendingDeletionPrefix}{' '}
        <span className="font-mono font-semibold text-white">@{user?.username}</span>{' '}
        {t.pendingDeletionMiddle}{' '}
        <span className="font-mono font-semibold text-amber-200">
          {user?.scheduledDeletionAt
            ? new Date(user.scheduledDeletionAt).toLocaleString(lang === 'en' ? 'en-US' : 'es-AR')
            : '—'}
        </span>
        . {t.pendingDeletionSuffix}
      </p>

      <div className="flex items-center justify-between gap-3 border-t border-zinc-800 pt-4">
        <Button variant="tertiary" onClick={() => void logout()} disabled={busy}>
          {t.signOut}
        </Button>
        <Button
          variant="primary"
          loading={busy}
          loadingText={t.reactivating}
          onClick={() => void handleReactivate()}
        >
          {t.recoverAccount}
        </Button>
      </div>
    </div>
  );
}
