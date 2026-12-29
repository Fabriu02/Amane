import { AlertCircle } from 'lucide-react';
import { useId, type InputHTMLAttributes, type ReactNode, type SelectHTMLAttributes, type TextareaHTMLAttributes } from 'react';

interface BaseFieldProps {
  label: string;
  hint?: string;
  error?: string | null;
  hideLabel?: boolean;
  rightMeta?: ReactNode;
}

export interface TextInputProps extends BaseFieldProps, InputHTMLAttributes<HTMLInputElement> {
  leftIcon?: ReactNode;
  rightSlot?: ReactNode;
}

export function TextInput({
  label,
  hint,
  error,
  hideLabel = false,
  rightMeta,
  leftIcon,
  rightSlot,
  id,
  className = '',
  ...rest
}: TextInputProps) {
  const autoId = useId();
  const fieldId = id ?? autoId;
  const msgId = `${fieldId}-msg`;

  return (
    <div className="space-y-1.5">
      <div className={hideLabel ? 'sr-only' : 'flex items-baseline justify-between gap-2'}>
        <label htmlFor={fieldId} className="block text-xs font-medium text-zinc-200">
          {label}
          {rest.required && <span className="ml-1 text-[#E11D48]" aria-hidden="true">*</span>}
        </label>
        {rightMeta && <span className="font-mono text-[11px] text-zinc-400">{rightMeta}</span>}
      </div>

      <div className="relative">
        {leftIcon && (
          <span className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-zinc-400">
            {leftIcon}
          </span>
        )}
        <input
          id={fieldId}
          aria-invalid={Boolean(error) || undefined}
          aria-describedby={error || hint ? msgId : undefined}
          className={[
            'min-h-10 w-full rounded-[4px] border bg-[#111114] py-2 text-xs text-white placeholder-zinc-500 transition-colors',
            leftIcon ? 'pl-9' : 'pl-3',
            rightSlot ? 'pr-9' : 'pr-3',
            error
              ? 'border-rose-500 focus:border-rose-400'
              : 'border-zinc-800 hover:border-zinc-700 focus:border-[#E11D48]',
            'disabled:cursor-not-allowed disabled:opacity-50',
            className,
          ].join(' ')}
          {...rest}
        />
        {rightSlot && <div className="absolute right-2.5 top-1/2 -translate-y-1/2">{rightSlot}</div>}
      </div>

      {error ? (
        <p id={msgId} role="alert" className="flex items-start gap-1.5 text-xs text-rose-300">
          <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0 text-rose-400" aria-hidden="true" />
          <span>{error}</span>
        </p>
      ) : hint ? (
        <p id={msgId} className="text-[11px] text-zinc-400">
          {hint}
        </p>
      ) : null}
    </div>
  );
}

export interface TextAreaProps extends BaseFieldProps, TextareaHTMLAttributes<HTMLTextAreaElement> {}

export function TextArea({
  label,
  hint,
  error,
  hideLabel = false,
  rightMeta,
  id,
  maxLength,
  value,
  className = '',
  ...rest
}: TextAreaProps) {
  const autoId = useId();
  const fieldId = id ?? autoId;
  const msgId = `${fieldId}-msg`;
  const currentLength = typeof value === 'string' ? value.length : undefined;

  return (
    <div className="space-y-1.5">
      <div className={hideLabel ? 'sr-only' : 'flex items-baseline justify-between gap-2'}>
        <label htmlFor={fieldId} className="block text-xs font-medium text-zinc-200">
          {label}
          {rest.required && <span className="ml-1 text-[#E11D48]" aria-hidden="true">*</span>}
        </label>
        <div className="flex items-center gap-2 font-mono text-[11px] text-zinc-400">
          {rightMeta}
          {maxLength !== undefined && currentLength !== undefined && (
            <span>
              {currentLength}/{maxLength}
            </span>
          )}
        </div>
      </div>

      <textarea
        id={fieldId}
        value={value}
        maxLength={maxLength}
        aria-invalid={Boolean(error) || undefined}
        aria-describedby={error || hint ? msgId : undefined}
        className={[
          'w-full rounded-[4px] border bg-[#111114] p-3 text-xs text-white placeholder-zinc-500 transition-colors',
          error
            ? 'border-rose-500 focus:border-rose-400'
            : 'border-zinc-800 hover:border-zinc-700 focus:border-[#E11D48]',
          'disabled:cursor-not-allowed disabled:opacity-50',
          className,
        ].join(' ')}
        {...rest}
      />

      {error ? (
        <p id={msgId} role="alert" className="flex items-start gap-1.5 text-xs text-rose-300">
          <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0 text-rose-400" aria-hidden="true" />
          <span>{error}</span>
        </p>
      ) : hint ? (
        <p id={msgId} className="text-[11px] text-zinc-400">
          {hint}
        </p>
      ) : null}
    </div>
  );
}

export interface SelectFieldProps extends BaseFieldProps, SelectHTMLAttributes<HTMLSelectElement> {
  compact?: boolean;
}

/**
 * Regla DdS Componentes de Entrada (pág. 16):
 * Select / Dropdown se utiliza exclusivamente para listas cerradas de entre 5 y 15 opciones.
 * Para menos de 5 opciones mutuamente excluyentes, usar <RadioGroup />.
 */
export function SelectField({
  label,
  hint,
  error,
  hideLabel = false,
  compact = false,
  id,
  className = '',
  children,
  ...rest
}: SelectFieldProps) {
  const autoId = useId();
  const fieldId = id ?? autoId;
  const msgId = `${fieldId}-msg`;

  return (
    <div className={hideLabel ? '' : 'space-y-1.5'}>
      <label htmlFor={fieldId} className={hideLabel ? 'sr-only' : 'block text-xs font-medium text-zinc-200'}>
        {label}
      </label>
      <select
        id={fieldId}
        aria-invalid={Boolean(error) || undefined}
        aria-describedby={error || hint ? msgId : undefined}
        className={[
          'rounded-[4px] border bg-[#111114] text-xs text-zinc-100 transition-colors',
          compact ? 'min-h-8 px-2.5 py-1 font-mono text-[11px]' : 'min-h-10 w-full px-3 py-2',
          error
            ? 'border-rose-500 focus:border-rose-400'
            : 'border-zinc-800 hover:border-zinc-700 focus:border-[#E11D48]',
          'disabled:cursor-not-allowed disabled:opacity-50',
          className,
        ].join(' ')}
        {...rest}
      >
        {children}
      </select>
      {error ? (
        <p id={msgId} role="alert" className="mt-1 flex items-center gap-1.5 text-xs text-rose-300">
          <AlertCircle className="h-3.5 w-3.5 shrink-0 text-rose-400" aria-hidden="true" />
          <span>{error}</span>
        </p>
      ) : hint ? (
        <p id={msgId} className="mt-1 text-[11px] text-zinc-400">
          {hint}
        </p>
      ) : null}
    </div>
  );
}
