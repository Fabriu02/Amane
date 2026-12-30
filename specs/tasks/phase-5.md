# phase-5.md — Desglose de Implementación Fase 5: Ecosistema V2.0 (Discord Bot + Import/Export MAL)

> **Versión:** 1.0-final  
> **Metodología:** Spec-Driven Development (SDD v2) — TDD Red → Green → Refactor  
> **Especificaciones de referencia:** [requirements.md](../requirements.md) (`v2.0-final`), [architect.md](../architect.md) (`v2.0-final`), [openapi.yaml](../openapi.yaml) (`v1.3.0`), [ADR-010](../adr/ADR-010-bot-discord-auth-vinculacion-y-privacidad.md) y [ADR-011](../adr/ADR-011-importacion-exportacion-mal-y-sincronizacion.md)  
> **Regla de verificación:** Toda tarea se cierra con tests en verde, `ArchUnit` sin violaciones, JaCoCo ≥ 90% en `domain`+`application` / ≥ 80% global y paridad `client.ts` ↔ `mockApi.ts`.

---

## Bloque 1 — Backend: Autenticación M2M y Vinculación Segura de Discord (`ADR-010`, `F-BOT-001`)

- [x] **T-032 — Migración `V003`, cliente OIDC `amane-discord-bot` y delegación M2M en Spring Security:**
  - **Requisitos / Invariantes:** `F-BOT-001..004`, `RN-013..016`, `RN-020..021`, `RN-034`, `ADR-007`, `ADR-010`.
  - **Alcance:**
    - Crear migración Flyway `V003__discord_link_tokens.sql` (`discord_link_tokens` en 3FN con `token_hash` SHA-256 único, `expires_at` y `consumed_at`).
    - Agregar cliente confidencial `amane-discord-bot` (`serviceAccountsEnabled: true`, rol `ROLE_DISCORD_BOT`, audiencia `amane-api`) en `Amane/infra/keycloak/amane-realm.json`.
    - Extender `AmaneJwtValidator` y `AccountStatusFilter`: aceptar tokens M2M con `ROLE_DISCORD_BOT` sin claim `email_verified`, rechazar `X-Discord-User-Id` en tokens de usuario ordinarios (`403 FORBIDDEN_BOT_HEADER`), y resolver `user_identities('discord', snowflake)` sin auto-provisión fantasma (`403 DISCORD_ACCOUNT_NOT_LINKED`) preservando `AccountStatus` y `SocialRateLimitFilter` (`Bucket4j` por `userId`).
  - **Criterio `Given / When / Then`:**
    - *Given* un JWT M2M válido con `ROLE_DISCORD_BOT` y `X-Discord-User-Id` vinculado a un usuario `ACTIVE`, *When* invoca `/api/v1/me/list`, *Then* responde `200` en nombre de ese usuario; *Given* un Snowflake no vinculado, *Then* responde `403 DISCORD_ACCOUNT_NOT_LINKED`; *Given* un JWT de usuario normal enviando `X-Discord-User-Id`, *Then* responde `403 FORBIDDEN_BOT_HEADER`.

- [x] **T-033 — Casos de uso y endpoints de vinculación, desvinculación y resolución Discord:**
  - **Requisitos / Invariantes:** `F-BOT-001`, `F-BOT-003`, `RN-014`, `RN-031`, `ADR-010`.
  - **Alcance:**
    - Implementar `ManageDiscordLinkUseCase` y endpoints: `GET /api/v1/me/discord-link`, `POST /api/v1/me/discord-link/token` (formato `AMN-XXXXXX`, TTL 10 min, invalidación de previos activos), `DELETE /api/v1/me/discord-link` (impidiendo borrar la última identidad del usuario con `422 CANNOT_UNLINK_LAST_IDENTITY`), `POST /api/v1/bot/discord/link` y `GET /api/v1/bot/discord/users/{discordUserId}` (restringidos a `ROLE_DISCORD_BOT` y aplicando `404` silencioso si media `UserBlock` entre solicitante y consultado, `RN-031`).
  - **Criterio `Given / When / Then`:**
    - *Given* un código efímero activo, *When* el bot lo canjea con `POST /api/v1/bot/discord/link`, *Then* persiste `('discord', snowflake)` en `user_identities` e impide reutilizar el código; *Given* un usuario bloqueado por el destinatario, *When* el bot consulta `GET /api/v1/bot/discord/users/{discordUserId}`, *Then* recibe `404 Not Found`.

---

## Bloque 2 — Backend: Importación y Exportación MyAnimeList XML/GZIP/JSON (`ADR-011`, `F-IMP-001..002`)

- [x] **T-034 — Resolución en lote `fetchByMalIds` en AniList y parser seguro MAL (XML / `.xml.gz` / JSON):**
  - **Requisitos / Invariantes:** `F-IMP-001`, `ADR-002`, `ADR-003`, `ADR-011`.
  - **Alcance:**
    - Extender `AnimeCatalogPort` con `List<ExternalAnimeData> fetchByMalIds(Collection<String> malIds)` e implementarlo en `AniListCatalogAdapter` usando lotes GraphQL `Page(perPage: 50) { media(idMal_in: $malIds, type: ANIME, isAdult: false) }` bajo el mismo `RateLimiter` (25 req/min) y `Resilience4j`.
    - Implementar parser determinístico para XML `<myanimelist>` (texto plano y stream `.xml.gz` con tope anti-gzip-bomb de 15 MB y protección XXE estricta) y JSON portable, validando el límite de 2.500 entradas (`422 IMPORT_LIMIT_EXCEEDED`).
  - **Criterio `Given / When / Then`:**
    - *Given* un archivo `.xml.gz` de MAL con 120 obras nuevas, *When* se parsea y consulta el catálogo, *Then* resuelve las obras en 3 lotes GraphQL `idMal_in` (≤ 50 IDs c/u) y rechaza cualquier intento de entidad externa XML (XXE).

- [x] **T-035 — Casos de uso y endpoints de importación (`MalImportReport`) y exportación (`mal-xml` / `mal-json`):**
  - **Requisitos / Invariantes:** `F-IMP-001..002`, `RN-001..004`, `RN-011..012`, `RN-035`, `RN-039..042`, `ADR-002`, `ADR-009`, `ADR-011`.
  - **Alcance:**
    - Implementar `ImportMalListUseCase` y `ExportMalListUseCase` + endpoints `POST /api/v1/me/list/import/mal` y `GET /api/v1/me/list/export?format=mal-xml|mal-json`.
    - Resolución L2-First (`anime_external_ids` `provider='MAL'`) → batch `fetchByMalIds` → fallback `UNLINKED` si falta en AniList o cuota/circuito degradado.
    - Aplicar políticas `SKIP` / `OVERWRITE`, mapeo de `score=0 -> null` (`RN-004`), ajuste automático de `Completed` a `WATCHING` en obras no `FINISHED` o sin `totalEpisodes` (`RN-040`) registrado en `MalImportReport.adjustments`, y disparo de recálculo de métricas bayesianas cuando `imported + updated > 0`.
  - **Criterio `Given / When / Then`:**
    - *Given* una lista MAL con una obra `Completed` aún `AIRING`, una obra ya existente en Amane y un `mal_id` sin ficha en AniList, *When* se importa con `onConflict=SKIP`, *Then* omite la existente, ajusta la obra `AIRING` a `WATCHING` informando `RN-040`, crea el stub `UNLINKED` para la faltante y la exportación `mal-xml` posterior genera un XML `<myanimelist>` válido y re-importable.

---

## Bloque 3 — Frontend Web V2.0: UI de Vinculación Discord y Migración MAL (`F-BOT-001`, `F-IMP-001..002`)

- [ ] **T-036 — Integración Web de Vinculación Discord e Importación/Exportación MAL (`ES/EN`):**
  - **Requisitos / Invariantes:** `F-BOT-001`, `F-IMP-001..002`, `ADR-009`, `ADR-010`, `ADR-011`.
  - **Alcance (`Amane/frontend/`):**
    - Añadir métodos tipados en `src/api/client.ts` y paridad completa en `src/api/mockApi.ts` (`getDiscordLinkStatus`, `generateDiscordLinkToken`, `unlinkDiscordAccount`, `importMalAnimeList`, `exportMyAnimeList`).
    - En `SettingsPage`: tarjeta **Integración con Discord** mostrando estado vinculado/no vinculado, generación de código `AMN-XXXXXX` con botón de copiado rápido del comando `/vincular codigo:...` y opción de desvincular con confirmación.
    - En `MyListPage` (y acceso desde `SettingsPage`): panel/modal **Importar / Exportar Lista (MyAnimeList XML / `.xml.gz` / JSON)** con selector `SKIP` vs `OVERWRITE`, visualización clara de contadores y ajustes del `MalImportReport`, botones de descarga `XML (MAL)` y `JSON`, traducciones `ES/EN` y tests Vitest.
  - **Criterio `Given / When / Then`:**
    - *Given* el usuario en `MyListPage` o `SettingsPage`, *When* sube un archivo `.xml.gz` o genera un código de Discord, *Then* visualiza el resumen detallado de importación (`MalImportReport`) o el código efímero listo para copiar, pasando `npm test` y `npm run build`.

---

## Bloque 4 — Bot Oficial de Discord Multi-Cliente (`Amane/discord-bot/`, `ADR-010`, `F-BOT-001..004`)

- [ ] **T-037 — Bootstrap de `Amane/discord-bot/`, cliente OIDC M2M y cliente HTTP `/api/v1`:**
  - **Requisitos / Invariantes:** `F-BOT-001..004`, `RN-015`, `RN-034`, `ADR-006`, `ADR-010`.
  - **Alcance (`Amane/discord-bot/`):**
    - Inicializar paquete Node.js 22 + TypeScript + `discord.js` v14 + Vitest (`package.json`, `tsconfig.json`).
    - Implementar `OidcBotTokenProvider` (`client_credentials` con caché en memoria y renovación preventiva antes de `exp`) y `AmaneApiClient` tipado enviando `Authorization: Bearer <jwt>` + `X-Discord-User-Id` y traduciendo errores `RFC 9457` (`ProblemDetail` + `Retry-After`) a mensajes amigables bilingües.
  - **Criterio `Given / When / Then`:**
    - *Given* un token M2M próximo a expirar o una respuesta `403 DISCORD_ACCOUNT_NOT_LINKED` / `429 RATE_LIMIT_EXCEEDED`, *When* `AmaneApiClient` ejecuta una llamada, *Then* renueva automáticamente el JWT M2M y mapea los códigos `errorCode` de Amane sin exponer trazas internas.

- [ ] **T-038 — Comandos Slash `/vincular`, `/viendo`, `/recomendar` y `/novedades` con privacidad efímera:**
  - **Requisitos / Invariantes:** `F-BOT-001..004`, `RN-002..003`, `RN-005..008`, `RN-024..025`, `RN-031`, `RN-033..034`, `RN-039..043`, `ADR-010`.
  - **Alcance (`Amane/discord-bot/`):**
    - Implementar handlers desacoplados y script de registro de comandos Slash:
      - `/vincular codigo:<AMN-XXXXXX>` (siempre `ephemeral: true`).
      - `/viendo` (listar series en `WATCHING` y subcomando/opción para sumar `+1` episodio con autocompletado; `ephemeral: true` por defecto, permitiendo salida pública solo si `publico: true` y `listVisibility == PUBLIC`, sin mostrar jamás `notes`).
      - `/recomendar` (por `@usuario` de Discord resuelto vía `/bot/discord/users/{id}` o `username` de Amane + autocompletado de anime + motivo 10..280 chars; siempre `ephemeral: true`).
      - `/novedades` (alertas de secuelas `F-NOT-001`, Top Comunitario Amane o Tendencias; siempre `ephemeral: true` en secuelas personales).
    - Suite unitaria/integración con Vitest cubriendo todos los comandos, errores de negocio y reglas de privacidad efímera.
  - **Criterio `Given / When / Then`:**
    - *Given* un usuario vinculado con lista `PRIVATE`, *When* ejecuta `/viendo publico:true`, *Then* el bot fuerza respuesta `ephemeral: true` protegiendo `RN-024`; *When* ejecuta `/viendo` sumando `+1` o `/recomendar`, *Then* invoca `/api/v1` y presenta confirmación limpia con todos los tests Vitest en verde.

---

## Bloque 5 — Verificación Integral Multi-Cliente y Cierre de Fase 5

- [ ] **T-039 — Verificación E2E, sincronización de `sdd-verify` y documentación del Ecosistema V2.0:**
  - **Requisitos / Invariantes:** `F-IMP-001..002`, `F-BOT-001..004`, `ADR-008`, `ADR-010`, `ADR-011`.
  - **Alcance:**
    - Extender `.agents/skills/sdd-verify/scripts/verify-all.ps1` (y `.github/workflows/ci.yml` si aplica) para incluir la verificación `npm test` + `npm run build` de `Amane/discord-bot/`.
    - Actualizar `Amane/README.md` y `docker-compose.yml` documentando la configuración del Bot de Discord y la migración bidireccional con MyAnimeList, cerrando la Fase 5 con `sdd-phase-close`.
  - **Criterio `Given / When / Then`:**
    - *Given* el repositorio completo con Backend + Frontend + Discord Bot + Specs V2.0, *When* se ejecuta `verify-all.ps1`, *Then* los 4 gates (Specs OpenAPI 3.1, Backend Maven/ArchUnit/JaCoCo, Frontend React y Discord Bot) finalizan en `PASS`.
