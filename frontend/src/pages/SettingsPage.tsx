import { useQuery } from '@tanstack/react-query';
import { Download, ShieldAlert, Trash2 } from 'lucide-react';
import { useEffect, useState, type FormEvent } from 'react';
import { api } from '../api/client';
import type { Visibility } from '../api/types';
import { useAuth } from '../auth/AuthContext';

export function SettingsPage() {
  const { user, refreshUser } = useAuth();
  const [bio, setBio] = useState(user?.bio ?? '');
  const [listVisibility, setListVisibility] = useState<Visibility>(user?.listVisibility ?? 'PUBLIC');
  const [notesVisibility, setNotesVisibility] = useState<Visibility>(user?.notesVisibility ?? 'PRIVATE');
  const [confirmUsername, setConfirmUsername] = useState('');
  const [statusMsg, setStatusMsg] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const { data: prefs, refetch: refetchPrefs } = useQuery({
    queryKey: ['notification-preferences'],
    queryFn: () => api.getNotificationPreferences(),
  });

  const [emailRecs, setEmailRecs] = useState(false);
  const [emailFriends, setEmailFriends] = useState(false);
  const [emailSequels, setEmailSequels] = useState(false);

  useEffect(() => {
    if (prefs) {
      setEmailRecs(prefs.emailRecommendations);
      setEmailFriends(prefs.emailFriendRequests);
      setEmailSequels(prefs.emailSequels);
    }
  }, [prefs]);

  async function saveProfile(e: FormEvent) {
    e.preventDefault();
    setStatusMsg(null);
    setErrorMsg(null);
    try {
      await api.updateMe({ bio, listVisibility, notesVisibility });
      await refreshUser();
      setStatusMsg('Perfil y privacidad actualizados.');
    } catch (err: unknown) {
      setErrorMsg(err instanceof Error ? err.message : 'Error al guardar perfil.');
    }
  }

  async function saveEmailPrefs(e: FormEvent) {
    e.preventDefault();
    setStatusMsg(null);
    setErrorMsg(null);
    try {
      await api.updateNotificationPreferences({
        emailRecommendations: emailRecs,
        emailFriendRequests: emailFriends,
        emailSequels,
      });
      await refetchPrefs();
      setStatusMsg('Preferencias de correo guardadas.');
    } catch (err: unknown) {
      setErrorMsg(err instanceof Error ? err.message : 'Error al guardar preferencias.');
    }
  }

  async function handleExportJson() {
    const data = await api.exportUserData();
    const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `amane-export-${user?.username ?? 'user'}.json`;
    a.click();
    URL.revokeObjectURL(url);
  }

  async function handleDeleteAccount(e: FormEvent) {
    e.preventDefault();
    setErrorMsg(null);
    try {
      await api.requestDeletion(confirmUsername);
      await refreshUser();
    } catch (err: unknown) {
      setErrorMsg(err instanceof Error ? err.message : 'Error al solicitar baja.');
    }
  }

  return (
    <div className="mx-auto max-w-3xl space-y-8">
      <div>
        <h1 className="font-display text-2xl font-extrabold text-white">Ajustes de cuenta y privacidad</h1>
        <p className="mt-1 text-sm text-zinc-400">
          @{user?.username} · {user?.email}
        </p>
      </div>

      {statusMsg && (
        <p className="rounded-xl border border-emerald-500/30 bg-emerald-500/10 px-4 py-2.5 text-sm text-emerald-300">
          {statusMsg}
        </p>
      )}
      {errorMsg && (
        <p className="rounded-xl border border-red-500/30 bg-red-500/10 px-4 py-2.5 text-sm text-red-300">{errorMsg}</p>
      )}

      <form onSubmit={saveProfile} className="space-y-4 rounded-2xl border border-white/[0.07] bg-zinc-900/60 p-6">
        <h2 className="text-base font-bold text-white">Perfil y Visibilidad (RN-024..025)</h2>
        <div>
          <label htmlFor="settings-bio" className="block text-xs font-medium text-zinc-400">
            Biografía (máx. 250 caracteres)
          </label>
          <textarea
            id="settings-bio"
            value={bio}
            onChange={(e) => setBio(e.target.value)}
            maxLength={250}
            rows={3}
            className="mt-1.5 w-full rounded-xl border border-white/10 bg-zinc-950 p-3 text-sm text-white focus:border-rose-500/70"
          />
        </div>
        <div className="grid gap-4 sm:grid-cols-2">
          <div>
            <label htmlFor="settings-list-vis" className="block text-xs font-medium text-zinc-400">
              Visibilidad de mi lista
            </label>
            <select
              id="settings-list-vis"
              value={listVisibility}
              onChange={(e) => setListVisibility(e.target.value as Visibility)}
              className="mt-1.5 w-full rounded-xl border border-white/10 bg-zinc-950 px-3 py-2.5 text-sm text-white"
            >
              <option value="PUBLIC">Pública (por defecto)</option>
              <option value="FRIENDS_ONLY">Solo amigos</option>
              <option value="PRIVATE">Privada (solo yo)</option>
            </select>
          </div>
          <div>
            <label htmlFor="settings-notes-vis" className="block text-xs font-medium text-zinc-400">
              Visibilidad de notas personales
            </label>
            <select
              id="settings-notes-vis"
              value={notesVisibility}
              onChange={(e) => setNotesVisibility(e.target.value as Visibility)}
              className="mt-1.5 w-full rounded-xl border border-white/10 bg-zinc-950 px-3 py-2.5 text-sm text-white"
            >
              <option value="PRIVATE">Privadas (por defecto)</option>
              <option value="FRIENDS_ONLY">Solo amigos</option>
              <option value="PUBLIC">Públicas</option>
            </select>
          </div>
        </div>
        <button
          type="submit"
          className="rounded-xl bg-rose-600 px-4 py-2 text-sm font-semibold text-white shadow-md shadow-rose-600/25 transition-colors hover:bg-rose-500"
        >
          Guardar cambios
        </button>
      </form>

      <form onSubmit={saveEmailPrefs} className="space-y-3 rounded-2xl border border-white/[0.07] bg-zinc-900/60 p-6">
        <h2 className="text-base font-bold text-white">Notificaciones por Email (Opt-In estricto, RN-018)</h2>
        <label className="flex cursor-pointer items-center gap-2.5 text-sm text-zinc-300">
          <input
            type="checkbox"
            checked={emailRecs}
            onChange={(e) => setEmailRecs(e.target.checked)}
            className="h-4 w-4 accent-rose-600"
          />
          Recomendaciones recibidas de amigos
        </label>
        <label className="flex cursor-pointer items-center gap-2.5 text-sm text-zinc-300">
          <input
            type="checkbox"
            checked={emailFriends}
            onChange={(e) => setEmailFriends(e.target.checked)}
            className="h-4 w-4 accent-rose-600"
          />
          Solicitudes de amistad
        </label>
        <label className="flex cursor-pointer items-center gap-2.5 text-sm text-zinc-300">
          <input
            type="checkbox"
            checked={emailSequels}
            onChange={(e) => setEmailSequels(e.target.checked)}
            className="h-4 w-4 accent-rose-600"
          />
          Alertas de secuelas y nuevas temporadas
        </label>
        <button
          type="submit"
          className="mt-2 rounded-xl border border-white/10 bg-zinc-800 px-4 py-2 text-sm font-semibold text-white transition-colors hover:border-rose-500/40 hover:bg-zinc-700"
        >
          Guardar preferencias
        </button>
      </form>

      <div className="flex flex-col justify-between gap-4 rounded-2xl border border-white/[0.07] bg-zinc-900/60 p-6 sm:flex-row sm:items-center">
        <div>
          <h2 className="text-base font-bold text-white">Portabilidad de datos (GDPR · F-AUTH-006)</h2>
          <p className="mt-1 text-xs text-zinc-400">
            Descargá tu perfil, preferencias y lista completa en JSON (incluye IDs externos AniList y MAL).
          </p>
        </div>
        <button
          onClick={() => void handleExportJson()}
          className="flex items-center gap-2 rounded-xl border border-white/10 bg-zinc-950 px-4 py-2 text-sm font-semibold text-zinc-100 transition-colors hover:border-rose-500/50"
        >
          <Download className="h-4 w-4 text-rose-400" />
          Exportar JSON
        </button>
      </div>

      <form onSubmit={handleDeleteAccount} className="space-y-4 rounded-2xl border border-red-500/30 bg-red-950/20 p-6">
        <div className="flex items-center gap-2 text-red-400">
          <ShieldAlert className="h-5 w-5" />
          <h2 className="text-base font-bold">Eliminar mi cuenta (30 días de gracia · F-AUTH-004)</h2>
        </div>
        <p className="text-xs text-zinc-400">
          Escribí tu username exacto (<span className="font-mono text-zinc-200">{user?.username}</span>) para confirmar.
        </p>
        <div className="flex flex-col gap-3 sm:flex-row">
          <input
            type="text"
            aria-label="Confirmar username para eliminar cuenta"
            value={confirmUsername}
            onChange={(e) => setConfirmUsername(e.target.value)}
            placeholder={user?.username ?? ''}
            className="flex-1 rounded-xl border border-white/10 bg-zinc-950 px-3.5 py-2 text-sm text-white"
          />
          <button
            type="submit"
            disabled={confirmUsername !== user?.username}
            className="flex items-center justify-center gap-1.5 rounded-xl bg-red-600 px-4 py-2 text-sm font-semibold text-white hover:bg-red-500 disabled:opacity-40"
          >
            <Trash2 className="h-4 w-4" />
            Confirmar eliminación
          </button>
        </div>
      </form>
    </div>
  );
}
