import { useId } from 'react';

export interface RadioOption<T extends string> {
  value: T;
  label: string;
  description?: string;
  disabled?: boolean;
  disabledReason?: string;
}

export interface RadioGroupProps<T extends string> {
  label: string;
  hint?: string;
  value: T;
  options: Array<RadioOption<T>>;
  onChange: (next: T) => void;
  columns?: 1 | 2 | 3;
}

/**
 * Regla DdS Componentes de Entrada (pág. 16):
 * Menos de 5 opciones mutuamente excluyentes -> usar Radio buttons visibles en vez de ocultarlas en un Select.
 */
export function RadioGroup<T extends string>({
  label,
  hint,
  value,
  options,
  onChange,
  columns = 3,
}: RadioGroupProps<T>) {
  const groupName = useId();
  const colClass =
    columns === 3 ? 'sm:grid-cols-3' : columns === 2 ? 'sm:grid-cols-2' : 'grid-cols-1';

  return (
    <fieldset className="space-y-2">
      <legend className="text-xs font-medium text-zinc-200">{label}</legend>
      {hint && <p className="text-[11px] text-zinc-400">{hint}</p>}

      <div className={`grid gap-2 ${colClass}`}>
        {options.map((opt) => {
          const checked = value === opt.value;
          return (
            <label
              key={opt.value}
              title={opt.disabled ? opt.disabledReason : undefined}
              className={[
                'flex min-h-11 items-start gap-2.5 rounded-[4px] border p-3 transition-colors',
                opt.disabled
                  ? 'cursor-not-allowed border-zinc-800/70 bg-[#111114]/50 opacity-45'
                  : 'cursor-pointer',
                checked
                  ? 'border-[#E11D48] bg-[#E11D48]/10 text-white'
                  : 'border-zinc-800 bg-[#111114] text-zinc-300 hover:border-zinc-700',
              ].join(' ')}
            >
              <input
                type="radio"
                name={groupName}
                value={opt.value}
                checked={checked}
                disabled={opt.disabled}
                onChange={() => onChange(opt.value)}
                className="mt-0.5 h-4 w-4 shrink-0 accent-[#E11D48]"
              />
              <span className="min-w-0">
                <span className="block text-xs font-semibold leading-tight">{opt.label}</span>
                {opt.description && (
                  <span className="mt-1 block text-[11px] leading-snug text-zinc-400">{opt.description}</span>
                )}
              </span>
            </label>
          );
        })}
      </div>
    </fieldset>
  );
}
