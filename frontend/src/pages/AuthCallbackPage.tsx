import { Loader2 } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { setAccessToken } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { exchangeCodeForToken } from '../auth/oidc';

export function AuthCallbackPage() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const { refreshUser } = useAuth();
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const code = params.get('code');
    if (!code) {
      setError('No recibimos la confirmación de inicio de sesión. Intentá ingresar nuevamente.');
      return;
    }
    exchangeCodeForToken(code)
      .then(async (token) => {
        setAccessToken(token);
        await refreshUser();
        navigate('/list', { replace: true });
      })
      .catch((err: unknown) => {
        setError(err instanceof Error ? err.message : 'No pudimos validar tu sesión. Volvé a intentarlo.');
      });
  }, [params, navigate, refreshUser]);

  return (
    <div className="mx-auto max-w-md py-20 text-center">
      {error ? (
        <div className="space-y-3 rounded-[6px] border border-rose-500/40 bg-[#111114] p-6">
          <p className="font-display text-base font-bold text-white">No pudimos iniciar tu sesión</p>
          <p className="text-xs leading-relaxed text-zinc-300">{error}</p>
          <Link
            to="/"
            className="mt-2 inline-flex min-h-10 items-center rounded-[4px] bg-[#E11D48] px-4 py-2 text-xs font-semibold text-white hover:bg-rose-500"
          >
            Volver al inicio
          </Link>
        </div>
      ) : (
        <div className="inline-flex items-center gap-2.5 text-xs text-zinc-300">
          <Loader2 className="h-4 w-4 animate-spin text-[#E11D48]" aria-hidden="true" />
          <span>Iniciando tu sesión...</span>
        </div>
      )}
    </div>
  );
}
