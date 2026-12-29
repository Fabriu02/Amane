import { CheckCircle2, ChevronRight, Clock, PauseCircle, PlayCircle, XCircle } from 'lucide-react';
import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import type { WatchStatus } from '../../api/types';

export interface BreadcrumbItem {
  label: string;
  to?: string;
}

/**
 * Componente de Navegación — Breadcrumb (DdS Componentes pág. 12-13):
 * "La navegación no se diseña para que el usuario llegue a algún lado. Se diseña para que sepa dónde está en todo momento."
 */
export function Breadcrumb({ items }: { items: BreadcrumbItem[] }) {
  return (
    <nav aria-label="Ruta de navegación">
      <ol className="flex flex-wrap items-center gap-1.5 font-mono text-xs text-zinc-400">
        {items.map((item, idx) => {
          const isLast = idx === items.length - 1;
          return (
            <li key={`${item.label}-${idx}`} className="inline-flex items-center gap-1.5">
              {idx > 0 && <ChevronRight className="h-3.5 w-3.5 text-zinc-500" aria-hidden="true" />}
              {item.to && !isLast ? (
                <Link to={item.to} className="transition-colors hover:text-white">
                  {item.label}
                </Link>
              ) : (
                <span aria-current={isLast ? 'page' : undefined} className={isLast ? 'font-medium text-zinc-100' : ''}>
                  {item.label}
                </span>
              )}
            </li>
          );
        })}
      </ol>
    </nav>
  );
}

export interface TabOption<T extends string> {
  value: T;
  label: string;
  count?: number;
}

/**
 * Componente de Navegación — Tabs (DdS Componentes pág. 12-13):
 * Pestañas para alternar vistas relacionadas del mismo nivel y contexto.
 */
export function Tabs<T extends string>({
  label,
  value,
  options,
  onChange,
}: {
  label: string;
  value: T;
  options: Array<TabOption<T>>;
  onChange: (next: T) => void;
}) {
  return (
    <div role="tablist" aria-label={label} className="flex flex-wrap gap-2 border-b border-zinc-800/90 sm:gap-6">
      {options.map((opt) => {
        const active = value === opt.value;
        return (
          <button
            key={opt.value}
            type="button"
            role="tab"
            aria-selected={active}
            onClick={() => onChange(opt.value)}
            className={[
              '-mb-px inline-flex min-h-10 items-center gap-2 border-b-2 px-1 pb-2.5 pt-1 text-xs font-medium transition-colors',
              active
                ? 'border-[#E11D48] font-semibold text-white'
                : 'border-transparent text-zinc-400 hover:text-zinc-100',
            ].join(' ')}
          >
            <span>{opt.label}</span>
            {opt.count !== undefined && (
              <span
                className={[
                  'rounded-[3px] px-1.5 py-0.5 font-mono text-[10px]',
                  active ? 'bg-[#E11D48]/20 text-rose-200' : 'bg-zinc-900 text-zinc-400',
                ].join(' ')}
              >
                {opt.count}
              </span>
            )}
          </button>
        );
      })}
    </div>
  );
}

export interface RouteTabItem {
  to: string;
  label: string;
  active: boolean;
  badge?: number;
}

/**
 * Tabs enlazadas a rutas hermanas del mismo contexto (ej. Descubrir: Para vos | Secuelas; Comunidad: Recomendaciones | Amigos).
 */
export function SectionRouteTabs({ label, items }: { label: string; items: RouteTabItem[] }) {
  return (
    <nav aria-label={label} className="flex flex-wrap gap-4 border-b border-zinc-800/90 sm:gap-6">
      {items.map((item) => (
        <Link
          key={item.to}
          to={item.to}
          aria-current={item.active ? 'page' : undefined}
          className={[
            '-mb-px inline-flex min-h-10 items-center gap-2 border-b-2 px-1 pb-2.5 pt-1 text-xs font-medium transition-colors',
            item.active
              ? 'border-[#E11D48] font-semibold text-white'
              : 'border-transparent text-zinc-400 hover:text-zinc-100',
          ].join(' ')}
        >
          <span>{item.label}</span>
          {item.badge !== undefined && item.badge > 0 && (
            <span className="rounded-[3px] bg-[#E11D48] px-1.5 py-0.5 font-mono text-[10px] font-bold text-white">
              {item.badge}
            </span>
          )}
        </Link>
      ))}
    </nav>
  );
}

const WATCH_STATUS_META: Record<
  WatchStatus,
  { label: string; classes: string; icon: ReactNode }
> = {
  WATCHING: {
    label: 'Viendo',
    classes: 'border-emerald-500/40 bg-emerald-950/40 text-emerald-200',
    icon: <PlayCircle className="h-3 w-3 text-emerald-400" aria-hidden="true" />,
  },
  COMPLETED: {
    label: 'Completado',
    classes: 'border-zinc-700 bg-zinc-900 text-zinc-100',
    icon: <CheckCircle2 className="h-3 w-3 text-zinc-300" aria-hidden="true" />,
  },
  PLANNING: {
    label: 'Planificado',
    classes: 'border-zinc-700/80 bg-[#111114] text-zinc-300',
    icon: <Clock className="h-3 w-3 text-zinc-400" aria-hidden="true" />,
  },
  ON_HOLD: {
    label: 'En pausa',
    classes: 'border-amber-500/40 bg-amber-950/40 text-amber-200',
    icon: <PauseCircle className="h-3 w-3 text-amber-400" aria-hidden="true" />,
  },
  DROPPED: {
    label: 'Abandonado',
    classes: 'border-rose-500/40 bg-rose-950/30 text-rose-200',
    icon: <XCircle className="h-3 w-3 text-rose-400" aria-hidden="true" />,
  },
};

/**
 * Accesibilidad WCAG 2.2 (DdS Diseño pág. 28):
 * Nunca transmitir estado solo por color -> combina Color + Texto + Ícono.
 */
export function WatchStatusBadge({ status }: { status: WatchStatus }) {
  const meta = WATCH_STATUS_META[status];
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-[3px] border px-2 py-0.5 font-mono text-[10px] font-medium uppercase tracking-wider ${meta.classes}`}
    >
      {meta.icon}
      <span>{meta.label}</span>
    </span>
  );
}
