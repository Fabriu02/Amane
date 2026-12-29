import { useState, type FormEvent } from 'react';
import { api } from '../api/client';
import { useAuth } from '../auth/AuthContext';

export function OnboardingPage() {
  const { refreshUser, logout } = useAuth();
  const [username, setUsername] = useState('');
  const [emailRecommendations, setEmailRecommendations] = useState(false);
  const [emailFriendRequests, setEmailFriendRequests] = useState(false);
  const [emailSequels, setEmailSequels] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      await api.completeOnboarding(username.trim(), {
        emailRecommendations,
        emailFriendRequests,
        emailSequels,
      });
      await refreshUser();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'No se pudo completar el onboarding.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="mx-auto max-w-md space-y-6 border-t-2 border-[#E11D48] pt-6">
      <div>
        <p className="font-mono text-[10px] uppercase tracking-[0.18em] text-zinc-500">Activación de cuenta</p>
        <h1 className="mt-1 font-display text-2xl font-bold text-white">Elegí tu identificador</h1>
        <p className="mt-1 text-xs text-zinc-400">
          Tu `@username` será tu dirección única para compartir listas y recibir recomendaciones (RN-016).
        </p>
      </div>

      <form onSubmit={handleSubmit} className="space-y-6">
        <div>
          <label htmlFor="onboarding-username" className="block font-mono text-[11px] uppercase text-zinc-400">
            Username
          </label>
          <input
            id="onboarding-username"
            type="text"
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            placeholder="Sakura01"
            pattern="^[a-zA-Z0-9]{3,20}$"
            required
            className="mt-1.5 w-full rounded-[4px] border border-zinc-800 bg-[#111114] px-3 py-2 font-mono text-sm text-white placeholder-zinc-600 focus:border-[#E11D48]"
          />
          <p className="mt-1 text-[11px] text-zinc-500">3 a 20 caracteres alfanuméricos.</p>
        </div>

        <div className="space-y-2.5 border-y border-zinc-800/90 py-4">
          <p className="font-mono text-[11px] uppercase tracking-wider text-zinc-300">
            Notificaciones por email (Opt-In · RN-018)
          </p>
          <label className="flex items-center gap-2.5 text-xs text-zinc-400">
            <input
              type="checkbox"
              checked={emailRecommendations}
              onChange={(e) => setEmailRecommendations(e.target.checked)}
              className="h-3.5 w-3.5 accent-[#E11D48]"
            />
            Recomendaciones directas
          </label>
          <label className="flex items-center gap-2.5 text-xs text-zinc-400">
            <input
              type="checkbox"
              checked={emailFriendRequests}
              onChange={(e) => setEmailFriendRequests(e.target.checked)}
              className="h-3.5 w-3.5 accent-[#E11D48]"
            />
            Solicitudes de amistad
          </label>
          <label className="flex items-center gap-2.5 text-xs text-zinc-400">
            <input
              type="checkbox"
              checked={emailSequels}
              onChange={(e) => setEmailSequels(e.target.checked)}
              className="h-3.5 w-3.5 accent-[#E11D48]"
            />
            Secuelas y nuevas temporadas
          </label>
        </div>

        {error && <p className="border-l-2 border-[#E11D48] pl-3 text-xs text-rose-300">{error}</p>}

        <div className="flex items-center justify-between">
          <button
            type="button"
            onClick={() => void logout()}
            className="font-mono text-xs text-zinc-500 hover:text-zinc-200"
          >
            Salir
          </button>
          <button
            type="submit"
            disabled={submitting}
            className="rounded-[4px] bg-[#E11D48] px-5 py-2 text-xs font-semibold text-white hover:bg-rose-500 disabled:opacity-50"
          >
            {submitting ? 'Activando...' : 'Continuar'}
          </button>
        </div>
      </form>
    </div>
  );
}
