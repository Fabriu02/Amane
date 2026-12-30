import { useState, type FormEvent } from 'react';
import { api } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { Button, TextInput, ToggleSwitch, useToast } from '../components/ui';
import { formatMessage, useI18n } from '../i18n/I18nContext';

const USERNAME_REGEX = /^[a-zA-Z0-9]{3,20}$/;

export function OnboardingPage() {
  const { refreshUser, logout } = useAuth();
  const { t } = useI18n();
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
        ? t.usernameMinError
        : trimmed.length > 20
          ? t.usernameMaxError
          : t.usernameCharsError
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
      notify(formatMessage(t.onboardingWelcomeToast, { username: trimmed }), 'success');
    } catch (err: unknown) {
      setServerError(err instanceof Error ? err.message : t.onboardingError);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="mx-auto max-w-md space-y-6 rounded-[6px] border border-zinc-800 bg-[#111114]/60 p-6">
      <div>
        <p className="font-mono text-xs uppercase tracking-[0.16em] text-[#E11D48]">{t.onboardingEyebrow}</p>
        <h1 className="mt-1 font-display text-2xl font-bold text-white">{t.onboardingTitle}</h1>
        <p className="mt-1 text-sm leading-relaxed text-zinc-400">{t.onboardingSubtitle}</p>
      </div>

      <form onSubmit={handleSubmit} className="space-y-6">
        <TextInput
          label={t.usernameLabel}
          required
          autoComplete="username"
          value={username}
          onChange={(e) => {
            setUsername(e.target.value);
            if (serverError) setServerError(null);
          }}
          placeholder={t.usernamePlaceholder}
          hint={t.usernameHint}
          error={inlineError ?? serverError}
        />

        <div className="space-y-2 border-y border-zinc-800/90 py-4">
          <p className="text-sm font-semibold text-zinc-200">{t.onboardingEmailTitle}</p>
          <p className="text-xs text-zinc-400">{t.onboardingEmailSubtitle}</p>
          <div className="divide-y divide-zinc-800/70 pt-1">
            <ToggleSwitch
              label={t.onboardingEmailRecs}
              checked={emailRecommendations}
              onChange={setEmailRecommendations}
            />
            <ToggleSwitch
              label={t.onboardingEmailFriends}
              checked={emailFriendRequests}
              onChange={setEmailFriendRequests}
            />
            <ToggleSwitch
              label={t.onboardingEmailSequels}
              checked={emailSequels}
              onChange={setEmailSequels}
            />
          </div>
        </div>

        <div className="flex items-center justify-between gap-3">
          <Button variant="tertiary" onClick={() => void logout()} disabled={submitting}>
            {t.signOut}
          </Button>
          <Button
            type="submit"
            variant="primary"
            loading={submitting}
            loadingText={t.activating}
            disabled={!isValid}
            disabledReason={t.onboardingDisabledReason}
          >
            {t.activateAccount}
          </Button>
        </div>
      </form>
    </div>
  );
}
