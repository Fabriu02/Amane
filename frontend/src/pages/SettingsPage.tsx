import { useQuery } from '@tanstack/react-query';
import { ArrowRightLeft, Copy, Download, Unlink } from 'lucide-react';
import { useEffect, useState, type FormEvent } from 'react';
import { api } from '../api/client';
import type { DiscordLinkTokenResponse, Visibility } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { MalTransferModal } from '../components/MalTransferModal';
import { useI18n } from '../i18n/I18nContext';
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
  const { lang, t } = useI18n();

  const [bio, setBio] = useState(user?.bio ?? '');
  const [listVisibility, setListVisibility] = useState<Visibility>(user?.listVisibility ?? 'PUBLIC');
  const [notesVisibility, setNotesVisibility] = useState<Visibility>(user?.notesVisibility ?? 'PRIVATE');
  const [savingProfile, setSavingProfile] = useState(false);

  const [exporting, setExporting] = useState(false);
  const [confirmUsername, setConfirmUsername] = useState('');
  const [showDeleteModal, setShowDeleteModal] = useState(false);
  const [deleting, setDeleting] = useState(false);

  const [linkToken, setLinkToken] = useState<DiscordLinkTokenResponse | null>(null);
  const [generatingToken, setGeneratingToken] = useState(false);
  const [showUnlinkModal, setShowUnlinkModal] = useState(false);
  const [unlinkingDiscord, setUnlinkingDiscord] = useState(false);
  const [transferOpen, setTransferOpen] = useState(false);

  const {
    data: discordStatus,
    isLoading: loadingDiscordStatus,
    refetch: refetchDiscordStatus,
  } = useQuery({
    queryKey: ['discord-link-status'],
    queryFn: () => api.getDiscordLinkStatus(),
  });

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

  function formatDateTime(iso: string | null | undefined): string {
    if (!iso) return '—';
    const date = new Date(iso);
    if (Number.isNaN(date.getTime())) return iso;
    return date.toLocaleString(lang === 'en' ? 'en-US' : 'es-AR', {
      dateStyle: 'medium',
      timeStyle: 'short',
    });
  }

  async function handleGenerateDiscordToken() {
    setGeneratingToken(true);
    try {
      const token = await api.generateDiscordLinkToken();
      setLinkToken(token);
      notify(t.discordGenerateSuccess, 'success');
    } catch (err: unknown) {
      notify(err instanceof Error ? err.message : t.discordGenerateError, 'error');
    } finally {
      setGeneratingToken(false);
    }
  }

  async function handleCopyDiscordCommand() {
    if (!linkToken) return;
    const command = `/vincular codigo:${linkToken.code}`;
    try {
      if (!navigator.clipboard) {
        throw new Error('Clipboard unavailable');
      }
      await navigator.clipboard.writeText(command);
      notify(t.discordCopied, 'success');
    } catch {
      notify(t.discordCopyError, 'error');
    }
  }

  async function confirmUnlinkDiscord() {
    setUnlinkingDiscord(true);
    try {
      await api.unlinkDiscordAccount();
      setShowUnlinkModal(false);
      setLinkToken(null);
      await refetchDiscordStatus();
      notify(t.discordUnlinkSuccess, 'success');
    } catch (err: unknown) {
      setShowUnlinkModal(false);
      notify(err instanceof Error ? err.message : t.discordUnlinkError, 'error');
    } finally {
      setUnlinkingDiscord(false);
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

        <section className="space-y-4 py-8">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div>
              <h2 className="font-display text-base font-bold text-white">{t.discordTitle}</h2>
              <p className="mt-0.5 text-xs text-zinc-400">{t.discordSubtitle}</p>
            </div>
            {discordStatus && (
              <span
                className={[
                  'inline-flex items-center rounded-[3px] border px-2 py-0.5 font-mono text-[10px] font-semibold uppercase tracking-wider',
                  discordStatus.linked
                    ? 'border-emerald-500/40 bg-emerald-950/40 text-emerald-200'
                    : 'border-zinc-700 bg-zinc-900 text-zinc-300',
                ].join(' ')}
              >
                {discordStatus.linked ? t.discordLinkedBadge : t.discordNotLinkedBadge}
              </span>
            )}
          </div>

          {loadingDiscordStatus ? (
            <p className="font-mono text-[11px] text-zinc-400">{t.loading}</p>
          ) : discordStatus?.linked ? (
            <div className="space-y-4 rounded-[6px] border border-zinc-800 bg-[#111114] p-4">
              <dl className="grid gap-3 sm:grid-cols-2">
                <div>
                  <dt className="font-mono text-[10px] uppercase tracking-wider text-zinc-400">
                    {t.discordIdLabel}
                  </dt>
                  <dd className="mt-1 font-mono text-xs text-white">{discordStatus.discordUserId ?? '—'}</dd>
                </div>
                <div>
                  <dt className="font-mono text-[10px] uppercase tracking-wider text-zinc-400">
                    {t.discordLinkedAtLabel}
                  </dt>
                  <dd className="mt-1 text-xs text-zinc-200">{formatDateTime(discordStatus.linkedAt)}</dd>
                </div>
              </dl>
              <p className="text-[11px] text-zinc-400">{t.discordIdentityGuardNote}</p>
              <div className="flex justify-end">
                <Button
                  variant="secondary"
                  tone="danger"
                  leftIcon={<Unlink className="h-3.5 w-3.5" />}
                  onClick={() => setShowUnlinkModal(true)}
                >
                  {t.discordUnlinkButton}
                </Button>
              </div>
            </div>
          ) : (
            <div className="space-y-4 rounded-[6px] border border-zinc-800 bg-[#111114] p-4">
              <p className="text-xs text-zinc-300">{t.discordNotLinkedDescription}</p>
              <div className="flex flex-wrap items-center gap-2">
                <Button
                  variant="primary"
                  loading={generatingToken}
                  loadingText={t.discordGenerating}
                  onClick={() => void handleGenerateDiscordToken()}
                >
                  {linkToken ? t.discordRegenerateButton : t.discordGenerateButton}
                </Button>
              </div>

              {linkToken && (
                <div className="space-y-3 rounded-[6px] border border-[#E11D48]/50 bg-[#111114] p-4">
                  <div className="flex flex-wrap items-start justify-between gap-2">
                    <div>
                      <p className="font-mono text-[10px] uppercase tracking-wider text-zinc-400">
                        {t.discordCodeTitle}
                      </p>
                      <p className="mt-1 font-mono text-2xl font-semibold tracking-[0.18em] text-white">
                        {linkToken.code}
                      </p>
                    </div>
                    <div className="text-right">
                      <p className="text-[11px] text-zinc-400">{t.discordCodeExpiry}</p>
                      <p className="mt-1 font-mono text-[10px] text-zinc-500">
                        {t.discordCodeExpiresAt} {formatDateTime(linkToken.expiresAt)}
                      </p>
                    </div>
                  </div>

                  <div className="space-y-1.5">
                    <p className="font-mono text-[10px] uppercase tracking-wider text-zinc-400">
                      {t.discordCommandLabel}
                    </p>
                    <div className="flex flex-col gap-2 sm:flex-row sm:items-center">
                      <code className="flex-1 overflow-x-auto rounded-[4px] border border-zinc-800 bg-[#09090B] px-3 py-2 font-mono text-xs text-zinc-100">
                        /vincular codigo:{linkToken.code}
                      </code>
                      <Button
                        variant="secondary"
                        size="sm"
                        leftIcon={<Copy className="h-3.5 w-3.5" />}
                        onClick={() => void handleCopyDiscordCommand()}
                      >
                        {t.discordCopyCommand}
                      </Button>
                    </div>
                  </div>
                </div>
              )}
            </div>
          )}
        </section>

        <section className="flex flex-col justify-between gap-4 py-8 sm:flex-row sm:items-center">
          <div>
            <h2 className="font-display text-base font-bold text-white">Descargar copia de tus datos</h2>
            <p className="mt-0.5 text-xs text-zinc-400">
              Exportá tu perfil, calificaciones, progreso y notas en un archivo JSON portable.
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <Button
              variant="secondary"
              leftIcon={<ArrowRightLeft className="h-3.5 w-3.5" />}
              onClick={() => setTransferOpen(true)}
            >
              {t.malTransferSettingsAction}
            </Button>
            <Button
              variant="secondary"
              loading={exporting}
              loadingText="Generando..."
              leftIcon={<Download className="h-3.5 w-3.5" />}
              onClick={() => void handleExportJson()}
            >
              Descargar JSON
            </Button>
          </div>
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

      <ConfirmModal
        open={showUnlinkModal}
        title={t.discordUnlinkConfirmTitle}
        description={t.discordUnlinkConfirmDescription}
        confirmLabel={t.discordUnlinkConfirmLabel}
        cancelLabel={t.cancel}
        loading={unlinkingDiscord}
        onCancel={() => setShowUnlinkModal(false)}
        onConfirm={() => void confirmUnlinkDiscord()}
      />

      <MalTransferModal open={transferOpen} onClose={() => setTransferOpen(false)} />
    </div>
  );
}
