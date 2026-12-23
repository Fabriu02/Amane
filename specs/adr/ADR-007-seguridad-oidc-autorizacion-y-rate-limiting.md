# ADR-007: Diseño de seguridad (IdP federado OIDC, autorización por estado/privacidad y rate limiting técnico)

- **Estado:** Aceptado
- **Fecha:** 2026-12-23
- **Fase SDD:** Fase 1 — Arquitectura (SDD II)
- **Relacionado con:** [ADR-005](./ADR-005-modelo-datos-postgresql-3nf.md), [ADR-006](./ADR-006-manejo-de-errores-dominio-y-rfc9457.md)
- **Requisitos trazables:** `RN-013`, `RN-014`, `RN-015`, `RN-016`, `RN-020`, `RN-021`, `RN-024`, `RN-025`, `RN-031`, `RN-034`, `F-AUTH-001..005`, `F-TRK-006`, `F-SOC-006`

---

## 1. Contexto

Amane delega el 100% de la autenticación y gestión de credenciales en proveedores externos (`RN-013`), requiere soporte multi-proveedor (Google, Discord y otros métodos sin encerrar a los usuarios ni tocar código backend al sumar nuevas vías), exige validación criptográfica estricta de JWT (`RN-015`), controla acceso granular por estado de cuenta, privacidad de listas/notas y bloqueos silenciosos (`RN-016`, `RN-020..021`, `RN-024..025`, `RN-031`), y aplica un rate limit técnico de 15 req/min en endpoints sociales (`RN-034`).

---

## 2. Decisión

### 2.1 Autenticación delegada vía IdP federado OIDC (stateless Resource Server)
- **IdP federado OIDC:** Amane delega el flujo de login a un proveedor OIDC estándar configurable por entorno (`ISSUER_URI`, `AUDIENCE`, `JWK_SET_URI` — ej. Keycloak en Docker para local, o SaaS IdP como Clerk/Auth0/Supabase Auth o Keycloak gestionado en producción).
- **Proveedores habilitados sin código extra en backend:** V1.0 habilita **Google**, **Discord** y **Email sin contraseña (Magic Link / OTP)** vía IdP; cualquier vía futura (Apple, GitHub, Passkeys, etc.) se activa por configuración en el IdP sin modificar Spring Boot.
- **Spring Security 6 (`oauth2ResourceServer` JWT):**
  - Valida firma digital vía JWKS, emisor (`iss`), audiencia (`aud`), vigencia (`exp`) y `email_verified = true` (`RN-014`, `RN-015`).
  - Mapea `(auth_provider, sub)` contra `user_identities` (`ADR-005`). Si no existe, provisiona el usuario en `PENDING_ONBOARDING` (`F-AUTH-001`, `RN-016`).
  - Cero contraseñas almacenadas o procesadas por Amane (`RN-013`).

### 2.2 Roles, estados de cuenta y matriz de autorización
Un filtro/interceptor posterior a la validación JWT resuelve el `account_status` del usuario y aplica la matriz:

| Rol / Estado | Acceso permitido | Restricción |
| :--- | :--- | :--- |
| **`GUEST`** (sin token) | Lectura pública de catálogo (`GET /animes`, búsqueda `F-TRK-001`, ficha, tendencias y temporada `F-NOT-001`). | Sin acceso a perfiles/listas de usuarios (`RN-024`) ni endpoints de escritura. |
| **`PENDING_ONBOARDING`** (`RN-016`) | `GET /me`, `POST /me/onboarding` (`username` + opt-in email), `POST /auth/logout`. | Todo otro endpoint protegido responde `403` (`errorCode: ONBOARDING_REQUIRED`). |
| **`ACTIVE`** | Acceso completo a tracker, social, buzón, afinidad, novedades, notificaciones y exportación GDPR (`F-AUTH-006`). | Sujeto a políticas de privacidad, bloqueos y cuotas. |
| **`PENDING_DELETION`** (`RN-020..021`) | `GET /me`, `POST /me/reactivate`, `POST /auth/logout`. | Perfil oculto a terceros; todo otro endpoint protegido responde `403` (`errorCode: ACCOUNT_PENDING_DELETION`), garantizando invalidación inmediata de sesiones activas aunque el JWT siga vigente. |
| **`ROLE_ADMIN`** | Reservado para tareas operativas futuras (sin UI en V1.0). | — |

### 2.3 Políticas de privacidad (`RN-024..025`) y bloqueos silenciosos (`RN-031`)
Evaluadas en un servicio de políticas de dominio/aplicación reutilizable por Web y futuro Bot de Discord:
- **Bloqueo silencioso (`RN-031`):** si existe `user_blocks` en cualquier dirección entre visor y objetivo, la consulta de perfil o lista lanza `ResourceNotFoundException` → **`404 Not Found`** (nunca `403`, evitando revelar la existencia del bloqueo) y excluye al usuario de búsquedas.
- **Visibilidad de lista (`RN-024`):**
  - `PUBLIC`: accesible por cualquier usuario `ACTIVE` no bloqueado.
  - `FRIENDS_ONLY`: accesible solo por el dueño o amistad `ACCEPTED`; en caso contrario `403` (`LIST_PRIVATE`).
  - `PRIVATE`: accesible solo por el dueño; en caso contrario `403` (`LIST_PRIVATE`).
- **Visibilidad de notas (`RN-025`):** si la lista es accesible pero el visor no cumple `notes_visibility`, las entradas se devuelven con `notes: null` sin rechazar la consulta. Si la lista es `PRIVATE`, las notas son inaccesibles por transitividad.

### 2.4 Rate limiting técnico (`RN-034`) y hardening HTTP
- **Rate limit social (`RN-034`):** `Bucket4j` en memoria JVM (coherente con single-instance `ADR-003`) por `userId` autenticado: **máximo 15 req/min** en `POST /api/v1/friendships` y `POST /api/v1/recommendations`. Al excederlo responde **`HTTP 429 Too Many Requests`** (`application/problem+json`, `ADR-006`) + cabecera `Retry-After`.
- **CORS:** lista blanca estricta de orígenes permitidos configurada por entorno (prohibido `*` con credenciales).
- **Cabeceras de seguridad:** `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY` y HSTS en producción.

---

## 3. Alternativas evaluadas y descartadas

| Alternativa | Motivo de descarte |
| :--- | :--- |
| **OAuth2 directo en Spring Boot + JWT propio de Amane** | Discord no emite ID Tokens OIDC estándar; obligaría a implementar emisión, firma, rotación y revocación propia de tokens y a programar manualmente cada nuevo método de acceso futuro. |

---

## 4. Consecuencias

- **Positivas:** cero manejo de contraseñas ni emisión manual de tokens; sumar nuevos métodos de login (Apple, GitHub, Passkeys, Magic Link) es solo configuración en el IdP; el IdP es intercambiable cambiando `ISSUER_URI`/`AUDIENCE`.
- **Trade-offs asumidos:** requiere configurar un IdP externo (Keycloak local en Docker para desarrollo; SaaS IdP o Keycloak en producción).
