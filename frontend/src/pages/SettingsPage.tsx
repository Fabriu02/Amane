import { useQuery } from '@tanstack/react-query';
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
      setStatusMsg('Perfil actualizado.');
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
      setStatusMsg('Preferencias guardadas.');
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
    <div className="mx-auto max-w-2xl divide-y divide-zinc-800/90">
      <header className="pb-6">
        <p className="font-mono text-[10px] uppercase tracking-[0.18em] text-zinc-500">
          @{user?.username} · {user?.email}
        </p>
        <h1 className="mt-1 font-display text-2xl font-bold text-white">Ajustes</h1>
        {statusMsg && <p className="mt-3 border-l-2 border-emerald-500 pl-3 text-xs text-emerald-300">{statusMsg}</p>}
        {errorMsg && <p className="mt-3 border-l-2 border-[#E11D48] pl-3 text-xs text-rose-300">{errorMsg}</p>}
      </header>

      <form onSubmit={saveProfile} className="space-y-4 py-7">
        <h2 className="font-mono text-xs uppercase tracking-[0.15em] text-zinc-300">
          01 / Perfil y Privacidad (RN-024..025)
        </h2>
        <div>
          <label htmlFor="settings-bio" className="block text-xs text-zinc-400">
            Biografía (máx. 250 caracteres)
          </label>
          <textarea
            id="settings-bio"
            value={bio}
            onChange={(e) => setBio(e.target.value)}
            maxLength={250}
            rows={2}
            className="mt-1.5 w-full rounded-[4px] border border-zinc-800 bg-[#111114] p-2.5 text-xs text-white focus:border-[#E11D48]"
          />
        </div>
        <div className="grid gap-4 sm:grid-cols-2">
          <div>
            <label htmlFor="settings-list-vis" className="block text-xs text-zinc-400">
              Visibilidad de lista
            </label>
            <select
              id="settings-list-vis"
              value={listVisibility}
              onChange={(e) => setListVisibility(e.target.value as Visibility)}
              className="mt-1.5 w-full rounded-[4px] border border-zinc-800 bg-[#111114] px-3 py-2 text-xs text-white"
            >
              <option value="PUBLIC">Pública</option>
              <option value="FRIENDS_ONLY">Solo amigos</option>
              <option value="PRIVATE">Privada</option>
            </select>
          </div>
          <div>
            <label htmlFor="settings-notes-vis" className="block text-xs text-zinc-400">
              Visibilidad de notas
            </label>
            <select
              id="settings-notes-vis"
              value={notesVisibility}
              onChange={(e) => setNotesVisibility(e.target.value as Visibility)}
              className="mt-1.5 w-full rounded-[4px] border border-zinc-800 bg-[#111114] px-3 py-2 text-xs text-white"
            >
              <option value="PRIVATE">Privadas</option>
              <option value="FRIENDS_ONLY">Solo amigos</option>
              <option value="PUBLIC">Públicas</option>
            </select>
          </div>
        </div>
        <button
          type="submit"
          className="rounded-[4px] bg-[#E11D48] px-4 py-1.5 text-xs font-semibold text-white hover:bg-rose-500"
        >
          Guardar perfil
        </button>
      </form>

      <form onSubmit={saveEmailPrefs} className="space-y-3 py-7">
        <h2 className="font-mono text-xs uppercase tracking-[0.15em] text-zinc-300">
          02 / Correo Electrónico (Opt-In · RN-018)
        </h2>
        <label className="flex items-center gap-2.5 text-xs text-zinc-300">
          <input
            type="checkbox"
            checked={emailRecs}
            onChange={(e) => setEmailRecs(e.target.checked)}
            className="h-3.5 w-3.5 accent-[#E11D48]"
          />
          Recomendaciones recibidas
        </label>
        <label className="flex items-center gap-2.5 text-xs text-zinc-300">
          <input
            type="checkbox"
            checked={emailFriends}
            onChange={(e) => setEmailFriends(e.target.checked)}
            className="h-3.5 w-3.5 accent-[#E11D48]"
          />
          Solicitudes de amistad
        </label>
        <label className="flex items-center gap-2.5 text-xs text-zinc-300">
          <input
            type="checkbox"
            checked={emailSequels}
            onChange={(e) => setEmailSequels(e.target.checked)}
            className="h-3.5 w-3.5 accent-[#E11D48]"
          />
          Alertas de secuelas
        </label>
        <button
          type="submit"
          className="mt-1 rounded-[4px] border border-zinc-800 bg-[#111114] px-3.5 py-1.5 text-xs text-zinc-200 hover:border-zinc-600 hover:text-white"
        >
          Guardar preferencias
        </button>
      </form>

      <div className="flex flex-col justify-between gap-4 py-7 sm:flex-row sm:items-center">
        <div>
          <h2 className="font-mono text-xs uppercase tracking-[0.15em] text-zinc-300">
            03 / Portabilidad GDPR (F-AUTH-006)
          </h2>
          <p className="mt-1 text-xs text-zinc-500">Exportación íntegra en JSON con identificadores AniList y MAL.</p>
        </div>
        <button
          onClick={() => void handleExportJson()}
          className="rounded-[4px] border border-zinc-800 bg-[#111114] px-3.5 py-1.5 font-mono text-xs text-zinc-200 hover:border-[#E11D48] hover:text-white"
        >
          Exportar JSON
        </button>
      </div>

      <form onSubmit={handleDeleteAccount} className="space-y-3 py-7">
        <h2 className="font-mono text-xs uppercase tracking-[0.15em] text-red-400">
          04 / Eliminación de cuenta (30 días de gracia · F-AUTH-004)
        </h2>
        <p className="text-xs text-zinc-500">
          Ingresá <span className="font-mono text-zinc-300">{user?.username}</span> para programar la baja.
        </p>
        <div className="flex flex-col gap-2 sm:flex-row">
          <input
            type="text"
            aria-label="Confirmar username para eliminar cuenta"
            value={confirmUsername}
            onChange={(e) => setConfirmUsername(e.target.value)}
            placeholder={user?.username ?? ''}
            className="flex-1 rounded-[4px] border border-zinc-800 bg-[#111114] px-3 py-1.5 font-mono text-xs text-white"
          />
          <button
            type="submit"
            disabled={confirmUsername !== user?.username}
            className="rounded-[4px] border border-red-500/50 px-4 py-1.5 text-xs font-semibold text-red-400 hover:bg-red-600 hover:text-white disabled:opacity-30"
          >
            Solicitar baja
          </button>
        </div>
      </form>
    </div>
  );
}
