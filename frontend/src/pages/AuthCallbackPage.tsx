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
    <div className="mx-auto max-w-md rounded-2xl border border-zinc-800 bg-zinc-900/70 p-8 text-center">
      {error ? (
        <>
          <h1 className="text-lg font-semibold text-rose-400">Error de autenticación</h1>
          <p className="mt-2 text-sm text-zinc-400">{error}</p>
        </>
      ) : (
        <p className="text-sm text-zinc-300">Validando credencial OIDC con Amane...</p>
      )}
    </div>
  );
}
