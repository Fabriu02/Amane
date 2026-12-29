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
    <div className="py-20 text-center">
      {error ? (
        <div className="space-y-2">
          <p className="font-mono text-xs uppercase tracking-widest text-[#E11D48]">Error de autenticación</p>
          <p className="text-xs text-zinc-400">{error}</p>
        </div>
      ) : (
        <p className="font-mono text-xs uppercase tracking-[0.2em] text-zinc-400">Verificando sesión OIDC...</p>
      )}
    </div>
  );
}
