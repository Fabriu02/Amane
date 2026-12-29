import { useQuery } from '@tanstack/react-query';
import { Download } from 'lucide-react';
import { useEffect, useState, type FormEvent } from 'react';
import { api } from '../api/client';
import type { Visibility } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import {
  Breadcrumb,
  Button,
  ConfirmModal,
  RadioGroup,
  TextArea,
  TextInput,
  ToggleSwitch,
  useToast,
  type RadioOption,
} from '../components/ui';

const LIST_VISIBILITY_OPTIONS: Array<RadioOption<Visibility>> = [
  {
    value: 'PUBLIC',
    label: 'Pública',
    description: 'Cualquier persona con sesión iniciada puede ver tu lista.',
  },
  {
    value: 'FRIENDS_ONLY',
    label: 'Solo amigos',
    description: 'Visible únicamente para tus amistades aceptadas.',
  },
  {
    value: 'PRIVATE',
    label: 'Privada',
    description: 'Solo vos podés consultar las obras de tu lista.',
  },
];

const NOTES_VISIBILITY_OPTIONS: Array<RadioOption<Visibility>> = [
  {
    value: 'PRIVATE',
    label: 'Privadas',
    description: 'Tus comentarios personales quedan ocultos para todos.',
  },
  {
    value: 'FRIENDS_ONLY',
    label: 'Solo amigos',
    description: 'Tus amigos pueden leer las notas de tu lista.',
  },
  {
    value: 'PUBLIC',
    label: 'Públicas',
    description: 'Visibles junto a tu lista cuando tu perfil es público.',
  },
];

export function SettingsPage() {
  const { user, refreshUser } = useAuth();
  const { notify } = useToast();

  const [bio, setBio] = useState(user?.bio ?? '');
  const [listVisibility, setListVisibility] = useState<Visibility>(user?.listVisibility ?? 'PUBLIC');
  const [notesVisibility, setNotesVisibility] = useState<Visibility>(user?.notesVisibility ?? 'PRIVATE');
  const [savingProfile, setSavingProfile] = useState(false);

  const [exporting, setExporting] = useState(false);
  const [confirmUsername, setConfirmUsername] = useState('');
  const [showDeleteModal, setShowDeleteModal] = useState(false);
  const [deleting, setDeleting] = useState(false);

  const { data: prefs, refetch: refetchPrefs } = useQuery({
    queryKey: ['notification-preferences'],
    queryFn: () => api.getNotificationPreferences(),
  });

  const [emailRecs, setEmailRecs] = useState(false);
  const [emailFriends, setEmailFriends] = useState(false);
  const [emailSequels, setEmailSequels] = useState(false);
  const [savingPrefKey, setSavingPrefKey] = useState<'recs' | 'friends' | 'sequels' | null>(null);

  useEffect(() => {
    if (prefs) {
      setEmailRecs(prefs.emailRecommendations);
      setEmailFriends(prefs.emailFriendRequests);
      setEmailSequels(prefs.emailSequels);
    }
  }, [prefs]);

  async function saveProfile(e: FormEvent) {
    e.preventDefault();
    setSavingProfile(true);
    try {
      await api.updateMe({ bio, listVisibility, notesVisibility });
      await refreshUser();
      notify('Perfil y opciones de privacidad guardados.', 'success');
    } catch (err: unknown) {
      notify(err instanceof Error ? err.message : 'No se pudo guardar tu perfil.', 'error');
    } finally {
      setSavingProfile(false);
    }
  }

  async function handleTogglePref(
    key: 'recs' | 'friends' | 'sequels',
    nextValue: boolean,
  ) {
    const nextPayload = {
      emailRecommendations: key === 'recs' ? nextValue : emailRecs,
      emailFriendRequests: key === 'friends' ? nextValue : emailFriends,
      emailSequels: key === 'sequels' ? nextValue : emailSequels,
    };

    if (key === 'recs') setEmailRecs(nextValue);
    if (key === 'friends') setEmailFriends(nextValue);
    if (key === 'sequels') setEmailSequels(nextValue);

    setSavingPrefKey(key);
    try {
      await api.updateNotificationPreferences(nextPayload);
      await refetchPrefs();
      notify(nextValue ? 'Aviso por correo activado.' : 'Aviso por correo desactivado.', 'success');
    } catch (err: unknown) {
      if (key === 'recs') setEmailRecs(!nextValue);
      if (key === 'friends') setEmailFriends(!nextValue);
      if (key === 'sequels') setEmailSequels(!nextValue);
      notify(err instanceof Error ? err.message : 'No pudimos actualizar esa preferencia.', 'error');
    } finally {
      setSavingPrefKey(null);
    }
  }

  async function handleExportJson() {
    setExporting(true);
    try {
      const data = await api.exportUserData();
      const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `amane-datos-${user?.username ?? 'usuario'}.json`;
      a.click();
      URL.revokeObjectURL(url);
      notify('Descarga iniciada en formato JSON.', 'success');
    } catch (err: unknown) {
      notify(err instanceof Error ? err.message : 'No pudimos generar el archivo.', 'error');
    } finally {
      setExporting(false);
    }
  }

  async function confirmDeleteAccount() {
    setDeleting(true);
    try {
      await api.requestDeletion(confirmUsername);
      setShowDeleteModal(false);
      await refreshUser();
    } catch (err: unknown) {
      notify(err instanceof Error ? err.message : 'No se pudo programar la eliminación.', 'error');
    } finally {
      setDeleting(false);
    }
  }

  const usernameMatches = Boolean(user?.username) && confirmUsername === user?.username;

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <Breadcrumb items={[{ label: 'Perfil', to: '/profile' }, { label: 'Ajustes y privacidad' }]} />

      <div className="divide-y divide-zinc-800/90">
        <header className="pb-6">
          <p className="font-mono text-xs text-zinc-400">
            @{user?.username} · {user?.email}
          </p>
          <h1 className="mt-1 font-display text-2xl font-bold text-white">Ajustes y privacidad</h1>
        </header>

        <form onSubmit={saveProfile} className="space-y-6 py-8">
          <div>
            <h2 className="font-display text-base font-bold text-white">Perfil y visibilidad</h2>
            <p className="mt-0.5 text-xs text-zinc-400">
              Decidí quién puede consultar tu lista de seguimiento y tus notas personales.
            </p>
          </div>

          <TextArea
            label="Biografía"
            value={bio}
            onChange={(e) => setBio(e.target.value)}
            maxLength={250}
            rows={2}
            placeholder="Contá brevemente qué géneros o directores te gustan..."
          />

          <RadioGroup
            label="¿Quién puede ver tu lista de anime?"
            value={listVisibility}
            options={LIST_VISIBILITY_OPTIONS}
            onChange={setListVisibility}
          />

          <RadioGroup
            label="¿Quién puede leer tus notas personales?"
            value={notesVisibility}
            options={NOTES_VISIBILITY_OPTIONS}
            onChange={setNotesVisibility}
          />

          <div className="flex justify-end">
            <Button type="submit" variant="primary" loading={savingProfile} loadingText="Guardando...">
              Guardar cambios de perfil
            </Button>
          </div>
        </form>

        <section className="space-y-3 py-8">
          <div>
            <h2 className="font-display text-base font-bold text-white">Avisos por correo electrónico</h2>
            <p className="mt-0.5 text-xs text-zinc-400">
              Cada interruptor se guarda al instante. Solo enviamos correos de los avisos que actives.
            </p>
          </div>

          <div className="divide-y divide-zinc-800/70 rounded-[6px] border border-zinc-800 bg-[#111114] px-4">
            <ToggleSwitch
              label="Recomendaciones recibidas"
              description="Recibí un aviso cuando un amigo te sugiera una serie o película."
              checked={emailRecs}
              loading={savingPrefKey === 'recs'}
              onChange={(next) => void handleTogglePref('recs', next)}
            />
            <ToggleSwitch
              label="Solicitudes de amistad"
              description="Enterate cuando alguien quiera sumarte a su círculo."
              checked={emailFriends}
              loading={savingPrefKey === 'friends'}
              onChange={(next) => void handleTogglePref('friends', next)}
            />
            <ToggleSwitch
              label="Nuevas temporadas y secuelas"
              description="Avisos cuando se anuncie una continuación de obras que ya viste."
              checked={emailSequels}
              loading={savingPrefKey === 'sequels'}
              onChange={(next) => void handleTogglePref('sequels', next)}
            />
          </div>
        </section>

        <section className="flex flex-col justify-between gap-4 py-8 sm:flex-row sm:items-center">
          <div>
            <h2 className="font-display text-base font-bold text-white">Descargar copia de tus datos</h2>
            <p className="mt-0.5 text-xs text-zinc-400">
              Exportá tu perfil, calificaciones, progreso y notas en un archivo JSON portable.
            </p>
          </div>
          <Button
            variant="secondary"
            loading={exporting}
            loadingText="Generando..."
            leftIcon={<Download className="h-3.5 w-3.5" />}
            onClick={() => void handleExportJson()}
          >
            Descargar JSON
          </Button>
        </section>

        <section className="space-y-4 py-8">
          <div>
            <h2 className="font-display text-base font-bold text-red-300">Eliminar cuenta</h2>
            <p className="mt-0.5 text-xs text-zinc-400">
              Tu cuenta entrará en un período de gracia de 30 días durante el cual podrás recuperarla iniciando sesión.
              Pasado ese plazo, tus datos personales se borrarán de forma irreversible.
            </p>
          </div>

          <div className="grid gap-3 sm:grid-cols-[1fr_auto] sm:items-end">
            <TextInput
              label={`Escribí "${user?.username ?? ''}" para habilitar la baja`}
              autoComplete="off"
              value={confirmUsername}
              onChange={(e) => setConfirmUsername(e.target.value)}
              placeholder={user?.username ?? ''}
            />
            <Button
              variant="secondary"
              tone="danger"
              disabled={!usernameMatches}
              disabledReason="Escribí tu nombre de usuario exacto en el campo anterior para continuar"
              onClick={() => setShowDeleteModal(true)}
            >
              Programar baja
            </Button>
          </div>
        </section>
      </div>

      <ConfirmModal
        open={showDeleteModal}
        title="¿Programar la eliminación de tu cuenta?"
        description={`Se cerrará tu sesión activa y @${user?.username ?? ''} quedará oculto de inmediato. Si cambiás de opinión, tenés 30 días para iniciar sesión y cancelar la baja sin perder tu lista.`}
        confirmLabel="Sí, programar eliminación"
        loading={deleting}
        onCancel={() => setShowDeleteModal(false)}
        onConfirm={() => void confirmDeleteAccount()}
      />
    </div>
  );
}
