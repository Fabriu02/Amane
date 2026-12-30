import { AlertTriangle } from 'lucide-react';
import { useEffect, useId, useRef } from 'react';
import { useI18n } from '../../i18n/I18nContext';
import { Button } from './Button';

export interface ConfirmModalProps {
  open: boolean;
  title: string;
  description: string;
  confirmLabel: string;
  cancelLabel?: string;
  tone?: 'default' | 'danger';
  loading?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

/**
 * Feedback Nivel 4 — Modal (DdS Componentes pág. 20-23):
 * Interrupción alta reservada exclusivamente a decisiones críticas o destructivas.
 * Reemplaza todos los window.confirm() nativos con jerarquía clara (Cancelar secundario vs Confirmar explícito).
 */
export function ConfirmModal({
  open,
  title,
  description,
  confirmLabel,
  cancelLabel,
  tone = 'danger',
  loading = false,
  onConfirm,
  onCancel,
}: ConfirmModalProps) {
  const { t } = useI18n();
  const titleId = useId();
  const descId = useId();
  const cancelRef = useRef<HTMLButtonElement | null>(null);

  useEffect(() => {
    if (!open) return;
    cancelRef.current?.focus();

    function handleKeyDown(e: KeyboardEvent) {
      if (e.key === 'Escape' && !loading) {
        onCancel();
      }
    }

    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [open, loading, onCancel]);

  if (!open) return null;

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4 backdrop-blur-xs"
      onClick={() => {
        if (!loading) onCancel();
      }}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        aria-describedby={descId}
        onClick={(e) => e.stopPropagation()}
        className="w-full max-w-md space-y-5 rounded-[6px] border border-zinc-800 bg-[#111114] p-6 shadow-2xl"
      >
        <div className="flex items-start gap-3">
          {tone === 'danger' && (
            <div className="mt-0.5 rounded-[4px] border border-red-500/30 bg-red-950/40 p-2 text-red-400">
              <AlertTriangle className="h-4 w-4" aria-hidden="true" />
            </div>
          )}
          <div className="space-y-1.5">
            <h2 id={titleId} className="font-display text-lg font-bold text-white">
              {title}
            </h2>
            <p id={descId} className="text-sm leading-relaxed text-zinc-300">
              {description}
            </p>
          </div>
        </div>

        <div className="flex items-center justify-end gap-2 border-t border-zinc-800 pt-4">
          <button
            ref={cancelRef}
            type="button"
            disabled={loading}
            onClick={onCancel}
            className="min-h-10 rounded-[4px] border border-zinc-700 bg-transparent px-4 py-2 text-sm font-medium text-zinc-200 transition-all hover:border-zinc-500 hover:bg-zinc-900 hover:text-white active:scale-[0.98] disabled:opacity-50"
          >
            {cancelLabel ?? t.cancel}
          </button>
          <Button
            variant="primary"
            tone={tone}
            loading={loading}
            loadingText={t.processing}
            onClick={onConfirm}
          >
            {confirmLabel}
          </Button>
        </div>
      </div>
    </div>
  );
}
