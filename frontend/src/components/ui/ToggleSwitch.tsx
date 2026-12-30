import { Loader2 } from 'lucide-react';
import { useId } from 'react';
import { useI18n } from '../../i18n/I18nContext';

export interface ToggleSwitchProps {
  label: string;
  description?: string;
  checked: boolean;
  onChange: (next: boolean) => void;
  disabled?: boolean;
  loading?: boolean;
}

/**
 * Regla DdS Componentes de Entrada (pág. 16):
 * Toggle / Switch: Para activar o desactivar algo binario e inmediato (ej. Notificaciones).
 */
export function ToggleSwitch({
  label,
  description,
  checked,
  onChange,
  disabled = false,
  loading = false,
}: ToggleSwitchProps) {
  const { t } = useI18n();
  const id = useId();
  const descId = `${id}-desc`;
  const isInactive = disabled || loading;

  return (
    <div className="flex min-h-12 items-center justify-between gap-4 py-2">
      <div className="min-w-0">
        <label htmlFor={id} className="block cursor-pointer text-sm font-medium text-zinc-100">
          {label}
        </label>
        {description && (
          <p id={descId} className="mt-0.5 text-xs text-zinc-400">
            {description}
          </p>
        )}
      </div>

      <div className="flex shrink-0 items-center gap-2">
        {loading && <Loader2 className="h-4 w-4 animate-spin text-zinc-400" aria-hidden="true" />}
        <button
          id={id}
          type="button"
          role="switch"
          aria-checked={checked}
          aria-describedby={description ? descId : undefined}
          disabled={isInactive}
          onClick={() => onChange(!checked)}
          className={[
            'relative inline-flex h-6 w-11 shrink-0 items-center rounded-full border transition-colors duration-150',
            'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#E11D48]',
            checked ? 'border-[#E11D48] bg-[#E11D48]' : 'border-zinc-700 bg-zinc-900 hover:border-zinc-500',
            isInactive ? 'cursor-not-allowed opacity-50' : 'active:scale-[0.97]',
          ].join(' ')}
        >
          <span className="sr-only">{checked ? t.switchEnabled : t.switchDisabled}</span>
          <span
            aria-hidden="true"
            className={[
              'inline-block h-4 w-4 transform rounded-full bg-white transition-transform duration-150',
              checked ? 'translate-x-5' : 'translate-x-1',
            ].join(' ')}
          />
        </button>
      </div>
    </div>
  );
}
