import { Loader2 } from 'lucide-react';
import { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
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
      setError('No se recibió el código de autorización OIDC.');
      return;
    }
    exchangeCodeForToken(code)
      .then(async (token) => {
        setAccessToken(token);
        await refreshUser();
        navigate('/list', { replace: true });
      })
      .catch((err: unknown) => {
        setError(err instanceof Error ? err.message : 'Error al validar sesión OIDC.');
      });
  }, [params, navigate, refreshUser]);

  return (
    <div className="mx-auto max-w-md rounded-3xl border border-white/10 bg-zinc-900/80 p-8 text-center shadow-2xl">
      {error ? (
        <>
          <h1 className="font-display text-lg font-bold text-red-400">Error de autenticación</h1>
          <p className="mt-2 text-sm text-zinc-400">{error}</p>
        </>
      ) : (
        <div className="flex flex-col items-center gap-3">
          <Loader2 className="h-6 w-6 animate-spin text-rose-500" />
          <p className="text-sm font-medium text-zinc-200">Validando credencial OIDC con Amane...</p>
        </div>
      )}
    </div>
  );
}
