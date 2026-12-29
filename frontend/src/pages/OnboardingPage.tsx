import { useState, type FormEvent } from 'react';
import { api } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { Button, TextInput, ToggleSwitch, useToast } from '../components/ui';

const USERNAME_REGEX = /^[a-zA-Z0-9]{3,20}$/;

export function OnboardingPage() {
  const { refreshUser, logout } = useAuth();
  const { notify } = useToast();

  const [username, setUsername] = useState('');
  const [emailRecommendations, setEmailRecommendations] = useState(false);
  const [emailFriendRequests, setEmailFriendRequests] = useState(false);
  const [emailSequels, setEmailSequels] = useState(false);
  const [serverError, setServerError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const trimmed = username.trim();
  const inlineError =
    trimmed.length > 0 && !USERNAME_REGEX.test(trimmed)
      ? trimmed.length < 3
        ? 'Debe tener al menos 3 caracteres.'
        : trimmed.length > 20
          ? 'No puede superar los 20 caracteres.'
          : 'Usá únicamente letras (A-Z) y números (0-9), sin espacios ni símbolos.'
      : null;

  const isValid = USERNAME_REGEX.test(trimmed);

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    if (!isValid) return;
    setServerError(null);
    setSubmitting(true);
    try {
      await api.completeOnboarding(trimmed, {
        emailRecommendations,
        emailFriendRequests,
        emailSequels,
      });
      await refreshUser();
      notify(`¡Bienvenido a Amane, @${trimmed}!`, 'success');
    } catch (err: unknown) {
      setServerError(err instanceof Error ? err.message : 'No pudimos activar tu cuenta. Probá con otro usuario.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="mx-auto max-w-md space-y-6 rounded-[6px] border border-zinc-800 bg-[#111114]/60 p-6">
      <div>
        <p className="font-mono text-[11px] uppercase tracking-[0.16em] text-[#E11D48]">Paso único · Alta inicial</p>
        <h1 className="mt-1 font-display text-2xl font-bold text-white">Elegí tu nombre de usuario</h1>
        <p className="mt-1 text-xs leading-relaxed text-zinc-400">
          Tu `@usuario` será tu dirección pública para compartir tu lista y recibir recomendaciones de amigos.
        </p>
      </div>

      <form onSubmit={handleSubmit} className="space-y-6">
        <TextInput
          label="Nombre de usuario"
          required
          autoComplete="username"
          value={username}
          onChange={(e) => {
            setUsername(e.target.value);
            if (serverError) setServerError(null);
          }}
          placeholder="Ej.: Sakura01"
          hint="Entre 3 y 20 letras o números, sin espacios."
          error={inlineError ?? serverError}
        />

        <div className="space-y-2 border-y border-zinc-800/90 py-4">
          <p className="text-xs font-semibold text-zinc-200">Avisos opcionales por correo electrónico</p>
          <p className="text-[11px] text-zinc-400">Están desactivados por defecto. Podés cambiarlos cuando quieras.</p>
          <div className="divide-y divide-zinc-800/70 pt-1">
            <ToggleSwitch
              label="Recomendaciones directas"
              checked={emailRecommendations}
              onChange={setEmailRecommendations}
            />
            <ToggleSwitch
              label="Solicitudes de amistad"
              checked={emailFriendRequests}
              onChange={setEmailFriendRequests}
            />
            <ToggleSwitch
              label="Secuelas y nuevas temporadas"
              checked={emailSequels}
              onChange={setEmailSequels}
            />
          </div>
        </div>

        <div className="flex items-center justify-between gap-3">
          <Button variant="tertiary" onClick={() => void logout()} disabled={submitting}>
            Cerrar sesión
          </Button>
          <Button
            type="submit"
            variant="primary"
            loading={submitting}
            loadingText="Activando..."
            disabled={!isValid}
            disabledReason="Ingresá un nombre de usuario válido (3 a 20 letras o números)"
          >
            Activar cuenta
          </Button>
        </div>
      </form>
    </div>
  );
}
