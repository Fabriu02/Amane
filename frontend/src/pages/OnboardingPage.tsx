import { useState, type FormEvent } from 'react';
import { api } from '../api/client';
import { useAuth } from '../auth/AuthContext';

export function OnboardingPage() {
  const { refreshUser, logout } = useAuth();
  const [username, setUsername] = useState('');
  // RN-018: strict opt-in (all false by default)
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
    <div className="mx-auto max-w-lg rounded-2xl border border-zinc-800 bg-zinc-900/80 p-8 shadow-xl">
      <h1 className="font-display text-2xl font-bold text-white">Bienvenido a Amane</h1>
      <p className="mt-1 text-sm text-zinc-400">
        Elegí tu nombre de usuario único para activar tu tracker y conectar con amigos (RN-016).
      </p>

      <form onSubmit={handleSubmit} className="mt-6 space-y-6">
        <div>
          <label className="block text-sm font-medium text-zinc-200">Nombre de usuario</label>
          <input
            type="text"
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            placeholder="Ej. Sakura01"
            pattern="^[a-zA-Z0-9]{3,20}$"
            required
            className="mt-1.5 w-full rounded-lg border border-zinc-700 bg-zinc-950 px-3.5 py-2 text-sm text-white placeholder-zinc-500 focus:border-indigo-500 focus:outline-none"
          />
          <p className="mt-1 text-xs text-zinc-500">3 a 20 caracteres alfanuméricos, sin espacios ni símbolos.</p>
        </div>

        <div className="rounded-xl border border-zinc-800 bg-zinc-950/60 p-4">
          <p className="text-sm font-medium text-zinc-200">Alertas por correo electrónico (opcional)</p>
          <p className="mt-0.5 text-xs text-zinc-500">
            Todas inician desactivadas por defecto (RN-018). Las notificaciones In-App siempre están activas.
          </p>
          <div className="mt-3 space-y-2.5 text-sm text-zinc-300">
            <label className="flex items-center gap-2.5">
              <input
                type="checkbox"
                checked={emailRecommendations}
                onChange={(e) => setEmailRecommendations(e.target.checked)}
                className="h-4 w-4 rounded border-zinc-600 bg-zinc-900 text-indigo-500"
              />
              Recomendaciones directas de amigos
            </label>
            <label className="flex items-center gap-2.5">
              <input
                type="checkbox"
                checked={emailFriendRequests}
                onChange={(e) => setEmailFriendRequests(e.target.checked)}
                className="h-4 w-4 rounded border-zinc-600 bg-zinc-900 text-indigo-500"
              />
              Solicitudes de amistad
            </label>
            <label className="flex items-center gap-2.5">
              <input
                type="checkbox"
                checked={emailSequels}
                onChange={(e) => setEmailSequels(e.target.checked)}
                className="h-4 w-4 rounded border-zinc-600 bg-zinc-900 text-indigo-500"
              />
              Estrenos y secuelas de obras en mi lista
            </label>
          </div>
        </div>

        {error && <p className="rounded-lg bg-rose-500/10 px-3 py-2 text-sm text-rose-300">{error}</p>}

        <div className="flex items-center justify-between pt-2">
          <button
            type="button"
            onClick={() => void logout()}
            className="text-xs font-medium text-zinc-400 hover:text-zinc-200"
          >
            Cerrar sesión
          </button>
          <button
            type="submit"
            disabled={submitting}
            className="rounded-lg bg-indigo-600 px-5 py-2 text-sm font-semibold text-white hover:bg-indigo-500 disabled:opacity-50"
          >
            {submitting ? 'Activando...' : 'Activar mi cuenta'}
          </button>
        </div>
      </form>
    </div>
  );
}
