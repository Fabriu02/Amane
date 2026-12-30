# ADR-010: Autenticación M2M, vinculación de cuenta y privacidad del Bot oficial de Discord (Fase 5 — V2.0)

- **Estado:** Aceptado
- **Fecha:** 2026-12-30
- **Fase SDD:** Fase 5 — Ecosistema V2.0
- **Relacionado con:** [ADR-005](./ADR-005-modelo-datos-postgresql-3nf.md), [ADR-006](./ADR-006-manejo-de-errores-dominio-y-rfc9457.md), [ADR-007](./ADR-007-seguridad-oidc-autorizacion-y-rate-limiting.md), [ADR-008](./ADR-008-versionado-api-y-estrategia-testing.md)
- **Requisitos trazables:** `F-BOT-001..004`, `RN-002..009`, `RN-013..016`, `RN-020..021`, `RN-024..025`, `RN-031`, `RN-033..034`, `RN-039..043`

---

## 1. Contexto

En la Fase 5 (Ecosistema V2.0), Amane incorpora un **Bot oficial de Discord** (`/vincular`, `/viendo`, `/recomendar`, `/novedades`) respetando el principio central de Arquitectura Hexagonal: **expandir clientes consumiendo los mismos contratos `/api/v1` sin duplicar lógica de negocio ni degradar las garantías de seguridad y privacidad**.

Para ello es necesario resolver tres problemas arquitectónicos:
1. **Autenticación del Bot contra `/api/v1` (`RN-013..016`):** En Discord, una interacción Slash entrega el *Snowflake ID* del usuario de Discord (`discord_user_id`), no un token OIDC de usuario de Amane. Sin embargo, `RN-015` exige que todo acceso protegido a la API utilice un Bearer JWT criptográficamente válido emitido por el IdP OIDC configurado.
2. **Vinculación multi-proveedor de cuentas (`ADR-005`):** Un usuario pudo haberse registrado en Amane Web mediante Google o Email/OIDC y desear vincular posteriormente su cuenta de Discord, sin perder la capacidad de desvincularla con seguridad.
3. **Privacidad en servidores públicos (`RN-024..025`, `RN-031`):** Los comandos Slash suelen ejecutarse en canales compartidos de servidores de Discord, donde una respuesta pública podría filtrar listas privadas (`PRIVATE` / `FRIENDS_ONLY`), notas confidenciales o revelar la existencia de un bloqueo silencioso (`RN-031`).

---

## 2. Decisión

### 2.1 Autenticación M2M vía OAuth2 Client Credentials (`amane-discord-bot`) y delegación acotada (`X-Discord-User-Id`)
- **Cliente confidencial OIDC:** Se registra en el IdP OIDC (Keycloak en desarrollo local y SaaS IdP/Keycloak en producción) el cliente confidencial **`amane-discord-bot`** con `serviceAccountsEnabled = true` (`grant_type = client_credentials`), audiencia `amane-api` y rol de servicio **`ROLE_DISCORD_BOT`**.
- **Validación criptográfica estricta (`RN-015`):**
  - El bot obtiene y renueva en memoria su JWT de servicio contra el endpoint OIDC estándar (`/protocol/openid-connect/token`) y lo envía en `Authorization: Bearer <bot_jwt>`.
  - `SecurityConfig` y `AmaneJwtValidator` validan firma digital (JWKS), `iss`, `aud` y `exp`. La exigencia `email_verified = true` (`RN-014`) se mantiene obligatoria para todos los tokens de usuario final y solo se exceptúa en el token M2M de servicio cuando el JWT porta explícitamente la autoridad verificada `ROLE_DISCORD_BOT` (`realm_access.roles` o `scope` `bot:act-as`), dado que una cuenta de servicio M2M no representa un buzón humano y el usuario delegado ya superó `RN-014` y `RN-016` durante su alta en Amane.
- **Resolución delegada segura en `AccountStatusFilter`:**
  - La cabecera **`X-Discord-User-Id`** (Snowflake numérico de Discord, `^[0-9]{17,20}$`) es aceptada **exclusivamente** cuando el JWT autenticado posee `ROLE_DISCORD_BOT`. Si cualquier token de usuario ordinario envía `X-Discord-User-Id`, el filtro rechaza la petición con **`403 Forbidden`** (`errorCode: FORBIDDEN_BOT_HEADER`), impidiendo suplantación de identidad.
  - Cuando un request con `ROLE_DISCORD_BOT` incluye `X-Discord-User-Id` hacia endpoints de usuario (`/api/v1/me/**`, `/api/v1/recommendations`, etc.):
    1. Consulta `user_identities` buscando `(auth_provider = 'discord', external_id = <snowflake>)`.
    2. **Prohibición de auto-provisión fantasma:** a diferencia del login OIDC interactivo Web, el flujo delegado del bot **jamás** auto-provisiona cuentas nuevas. Si no existe vínculo, responde **`403 Forbidden`** (`errorCode: DISCORD_ACCOUNT_NOT_LINKED`).
    3. Si existe vínculo, verifica la matriz de `AccountStatus` (`ADR-007 §2.2`: `ACTIVE` permitido; `PENDING_ONBOARDING` → `403 ONBOARDING_REQUIRED`; `PENDING_DELETION` → `403 ACCOUNT_PENDING_DELETION`; `DELETED` → `403 ACCOUNT_DELETED`) e inyecta el `AuthenticatedUser` resuelto en el request.
  - De este modo, `SocialRateLimitFilter` (`Bucket4j` 15 req/min por `userId`, `RN-034`), `PrivacyPolicy` (`RN-024..025`, `RN-031`) y todos los casos de uso existentes operan sin bifurcaciones ni duplicación.

### 2.2 Vinculación segura mediante códigos efímeros de un solo uso (`Flyway V003`)
- **Esquema 3FN (`V003__discord_link_tokens.sql`):**
  - Se incorpora la tabla `discord_link_tokens`:
    - `id UUID PRIMARY KEY` (`UUIDv7`)
    - `user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE`
    - `token_hash VARCHAR(64) NOT NULL UNIQUE` (hash SHA-256 hexadecimal del código legible `AMN-XXXXXX`, evitando almacenar secretos activos en claro)
    - `expires_at TIMESTAMPTZ NOT NULL` (TTL estricto de **10 minutos** UTC)
    - `consumed_at TIMESTAMPTZ` (nullable; garantiza un solo uso)
    - `created_at TIMESTAMPTZ NOT NULL`
  - Índice `(user_id, consumed_at, expires_at)` para invalidar tokens previos activos al emitir uno nuevo.
- **Flujo de vinculación y desvinculación (`F-BOT-001`):**
  1. En Amane Web (*Ajustes → Integraciones*), el usuario `ACTIVE` invoca `POST /api/v1/me/discord-link/token`, que invalida códigos previos no consumidos, persiste `token_hash` con TTL de 10 minutos y devuelve el código legible por única vez (ej. `AMN-8F3K2P`).
  2. En Discord, el usuario ejecuta `/vincular codigo:AMN-8F3K2P` (respuesta siempre efímera). El bot invoca `POST /api/v1/bot/discord/link` autenticado con `ROLE_DISCORD_BOT` enviando `{ code, discordUserId }`.
  3. El backend verifica vigencia y no consumo del hash, valida que `('discord', discordUserId)` no esté vinculado a otra cuenta (`409 DISCORD_IDENTITY_ALREADY_LINKED`), registra la fila en `user_identities` (`ADR-005`) y marca `consumed_at = now()`.
  4. El usuario puede consultar su estado con `GET /api/v1/me/discord-link` y desvincular su Discord con `DELETE /api/v1/me/discord-link`. Para evitar bloqueo accidental de cuenta, el backend impide eliminar la identidad `'discord'` si es el **único** método de acceso registrado del usuario en `user_identities` (`422 CANNOT_UNLINK_LAST_IDENTITY`).
- **Resolución de destinatarios mencionados en Discord (`/recomendar`):**
  - Se expone `GET /api/v1/bot/discord/users/{discordUserId}` (restringido a `ROLE_DISCORD_BOT` + `X-Discord-User-Id` del emisor) que resuelve el `username` en Amane de un miembro mencionado en Discord **únicamente** si está vinculado, `ACTIVE` y no existe bloqueo silencioso en ninguna dirección entre ambos (`RN-031` → `404 Not Found` uniforme tanto si no está vinculado como si media un bloqueo).

### 2.3 Topología desacoplada (`Amane/discord-bot/`) y privacidad por defecto
- **Cliente externo independiente:** El bot vive en `Amane/discord-bot/` implementado en **Node.js 22 + TypeScript + `discord.js` v14 + Vitest**, conectándose a Discord vía Gateway WebSocket (operable en desarrollo local detrás de NAT sin exponer puertos) y comunicándose con el backend **exclusivamente por HTTP `/api/v1`**.
- **Comandos Slash y reglas de privacidad en canales compartidos:**
  - `/vincular codigo:<AMN-XXXXXX>` → **siempre `ephemeral: true`**.
  - `/viendo [accion:ver | sumar] [anime:<búsqueda>] [publico:false]` → por defecto **`ephemeral: true`**. Permite consultar las entradas en `WATCHING` o incrementar `+1` episodio (`PATCH /api/v1/me/list/{animeId}/progress` con Optimistic Locking). Solo admite respuesta visible en el canal (`ephemeral: false`) cuando el usuario selecciona explícitamente `publico: true` **y** su perfil tiene `listVisibility == PUBLIC` (`RN-024`), omitiendo siempre las `notes` privadas (`RN-025`).
  - `/recomendar anime:<búsqueda> motivo:<10..280> [usuario_discord:@miembro | username_amane:<nick>]` → **siempre `ephemeral: true`** para no exponer rechazos por privacidad, cuotas (`RN-033..034`), estados previos (`RN-007`) ni bloqueos silenciosos (`RN-031`).
  - `/novedades [seccion:secuelas | top | tendencias]` → **siempre `ephemeral: true`** al consultar secuelas personalizadas (`GET /api/v1/me/news/sequels`, `F-NOT-001`), y permite consultar el Top Comunitario (`GET /api/v1/catalog/top`) o Tendencias (`GET /api/v1/catalog/trending`).

---

## 3. Alternativas evaluadas y descartadas

| Alternativa | Motivo de descarte |
| :--- | :--- |
| **API Key estática o firma HMAC ad-hoc fuera de OIDC** | Incumple `RN-015` (que exige validación criptográfica de JWT emitidos por el IdP configurado) e introduce gestión paralela de credenciales. |
| **Persistir Refresh Tokens OIDC individuales por usuario en una DB del Bot** | Vuelve *stateful* al bot y crea un almacén innecesario de credenciales sensibles de largo plazo. |
| **Embeber JDA dentro del mismo proceso JVM de `Amane/backend/`** | Acopla la disponibilidad y memoria del WebSocket persistente de Discord al servidor principal y no valida `/api/v1` como cliente externo real. |

---

## 4. Consecuencias

- **Positivas:** el bot es 100% *stateless* (cero base de datos propia), reutiliza la tabla 1:N `user_identities` prevista desde Fase 1 (`ADR-005`), preserva todas las invariantes `RN-001..043` en un único núcleo Java y protege la privacidad en servidores públicos de Discord mediante respuestas efímeras obligatorias.
- **Trade-offs asumidos:** agrega una migración ligera (`V003__discord_link_tokens.sql`), el cliente confidencial `amane-discord-bot` en la configuración del IdP y un módulo cliente independiente (`Amane/discord-bot/`) en el repositorio.
