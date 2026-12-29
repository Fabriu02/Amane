import { AlertCircle, Check, Loader2 } from 'lucide-react';
import type { ButtonHTMLAttributes, ReactNode } from 'react';

export type ButtonVariant = 'primary' | 'secondary' | 'tertiary';
export type ButtonSize = 'sm' | 'md' | 'lg';
export type ButtonState = 'idle' | 'error' | 'success';

export interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: ButtonVariant;
  size?: ButtonSize;
  tone?: 'default' | 'danger';
  loading?: boolean;
  loadingText?: string;
  state?: ButtonState;
  /** Explica al usuario por qué el botón está deshabilitado (DdS: "Un botón gris sin explicación genera frustración") */
  disabledReason?: string;
  leftIcon?: ReactNode;
  rightIcon?: ReactNode;
  fullWidth?: boolean;
}

const SIZE_CLASSES: Record<ButtonSize, string> = {
  sm: 'min-h-8 px-3 py-1 text-xs gap-1.5',
  md: 'min-h-10 px-4 py-2 text-xs gap-2',
  lg: 'min-h-11 px-6 py-2.5 text-sm gap-2',
};

export function Button({
  variant = 'primary',
  size = 'md',
  tone = 'default',
  loading = false,
  loadingText,
  state = 'idle',
  disabled,
  disabledReason,
  leftIcon,
  rightIcon,
  fullWidth = false,
  className = '',
  children,
  title,
  ...rest
}: ButtonProps) {
  const isInactive = Boolean(disabled || loading);

  let variantClasses = '';
  if (state === 'success') {
    variantClasses = 'border border-emerald-500/60 bg-emerald-950/60 text-emerald-200';
  } else if (state === 'error') {
    variantClasses = 'border border-rose-500 bg-rose-950/60 text-rose-200';
  } else if (variant === 'primary') {
    variantClasses =
      tone === 'danger'
        ? 'border border-red-600 bg-red-600 text-white hover:bg-red-500 active:bg-red-700'
        : 'border border-[#E11D48] bg-[#E11D48] text-white hover:bg-rose-500 hover:border-rose-500 active:bg-rose-700';
  } else if (variant === 'secondary') {
    variantClasses =
      tone === 'danger'
        ? 'border border-red-500/50 bg-transparent text-red-300 hover:border-red-400 hover:bg-red-950/30 hover:text-red-200 active:bg-red-950/50'
        : 'border border-zinc-700 bg-transparent text-zinc-200 hover:border-zinc-500 hover:bg-zinc-900 hover:text-white active:bg-zinc-800';
  } else {
    variantClasses =
      tone === 'danger'
        ? 'border border-transparent bg-transparent text-zinc-400 hover:bg-red-950/30 hover:text-red-300 active:bg-red-950/50'
        : 'border border-transparent bg-transparent text-zinc-400 hover:bg-zinc-900 hover:text-zinc-100 active:bg-zinc-800';
  }

  const tooltip = disabled && disabledReason ? disabledReason : title;

  const buttonEl = (
    <button
      type="button"
      disabled={isInactive}
      title={tooltip}
      aria-busy={loading || undefined}
      className={[
        'inline-flex select-none items-center justify-center rounded-[4px] font-medium transition-all duration-150',
        'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#E11D48]',
        !isInactive ? 'active:translate-y-[0.5px] active:scale-[0.98]' : 'cursor-not-allowed opacity-45',
        SIZE_CLASSES[size],
        variantClasses,
        fullWidth ? 'w-full' : '',
        className,
      ]
        .filter(Boolean)
        .join(' ')}
      {...rest}
    >
      {loading ? (
        <Loader2 className="h-3.5 w-3.5 shrink-0 animate-spin" aria-hidden="true" />
      ) : state === 'success' ? (
        <Check className="h-3.5 w-3.5 shrink-0 text-emerald-400" aria-hidden="true" />
      ) : state === 'error' ? (
        <AlertCircle className="h-3.5 w-3.5 shrink-0 text-rose-400" aria-hidden="true" />
      ) : (
        leftIcon && <span className="shrink-0">{leftIcon}</span>
      )}
      <span>{loading && loadingText ? loadingText : children}</span>
      {!loading && rightIcon && <span className="shrink-0">{rightIcon}</span>}
    </button>
  );

  // Wrapper mantiene el title accesible en navegadores que silencian eventos sobre <button disabled>
  if (disabled && disabledReason) {
    return (
      <span className={fullWidth ? 'block w-full' : 'inline-flex'} title={disabledReason}>
        {buttonEl}
      </span>
    );
  }

  return buttonEl;
}
