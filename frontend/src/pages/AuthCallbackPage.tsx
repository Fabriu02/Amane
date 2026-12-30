import { Loader2 } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { setAccessToken } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { exchangeCodeForToken } from '../auth/oidc';
import { useI18n } from '../i18n/I18nContext';

export function AuthCallbackPage() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const { refreshUser } = useAuth();
  const { t } = useI18n();
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const code = params.get('code');
    if (!code) {
      setError(t.authMissingCodeError);
      return;
    }
    exchangeCodeForToken(code)
      .then(async (token) => {
        setAccessToken(token);
        await refreshUser();
        navigate('/list', { replace: true });
      })
      .catch((err: unknown) => {
        setError(err instanceof Error ? err.message : t.authValidationError);
      });
  }, [params, navigate, refreshUser, t.authMissingCodeError, t.authValidationError]);

  return (
    <div className="mx-auto max-w-md py-20 text-center">
      {error ? (
        <div className="space-y-3 rounded-[6px] border border-rose-500/40 bg-[#111114] p-6">
          <p className="font-display text-lg font-bold text-white">{t.authCallbackErrorTitle}</p>
          <p className="text-sm leading-relaxed text-zinc-300">{error}</p>
          <Link
            to="/"
            className="mt-2 inline-flex min-h-10 items-center rounded-[4px] bg-[#E11D48] px-4 py-2 text-sm font-semibold text-white hover:bg-rose-500"
          >
            {t.backToHome}
          </Link>
        </div>
      ) : (
        <div className="inline-flex items-center gap-2.5 text-sm text-zinc-300">
          <Loader2 className="h-4 w-4 animate-spin text-[#E11D48]" aria-hidden="true" />
          <span>{t.signingInProgress}</span>
        </div>
      )}
    </div>
  );
}
