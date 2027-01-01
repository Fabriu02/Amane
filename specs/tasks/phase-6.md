# phase-6.md — Desglose de Implementación Fase 6: Experiencia V2.1 (Perfil Avanzado, Estadísticas y Episodios estilo IMDb)

> **Versión:** 1.0-final  
> **Metodología:** Spec-Driven Development (SDD v2) — TDD Red → Green → Refactor  
> **Especificaciones de referencia:** [requirements.md](../requirements.md) (`v2.1-final`), [architect.md](../architect.md) (`v2.1-final`), [openapi.yaml](../openapi.yaml) (`v1.4.0`), [ADR-012](../adr/ADR-012-catalogo-episodios-jikan-y-puntuacion-imdb.md) y [ADR-013](../adr/ADR-013-perfil-avanzado-estadisticas-favoritos-y-compatibilidad.md)  
> **Regla de verificación:** Toda tarea se cierra con tests en verde, `ArchUnit` sin violaciones, JaCoCo ≥ 90% en `domain`+`application` / ≥ 80% global y paridad 1:1 `client.ts` ↔ `mockApi.ts`.

---

## Bloque 1 — Backend: Catálogo Híbrido de Episodios y Puntuación Comunitaria estilo IMDb (`ADR-012`, `F-TRK-008..009`)

- [x] **T-040 — Migración `V004`, dominio de episodios, `BayesianEpisodeScoreCalculator` y adaptador Jikan v4 con fallback:**
  - **Requisitos / Invariantes:** `F-TRK-008..009`, `RN-004`, `RN-039..041`, `RN-044..045`, `ADR-002`, `ADR-003`, `ADR-005`, `ADR-012`.
  - **Alcance (`Amane/backend/`):**
    - Crear migración Flyway `V004__episodes_ratings_and_profile_favorites.sql` con `animes.episodes_synced_at`, `anime_episodes` (`UNIQUE(anime_id, episode_number)`), `anime_episode_ratings` (`UNIQUE(user_id, anime_id, episode_number)` + FK compuesta a `anime_episodes`) y `user_favorite_animes` (`PRIMARY KEY (user_id, display_order)`, `UNIQUE(user_id, anime_id)`).
    - Implementar modelos puros en `com.amane.domain.model` (`AnimeEpisode`, `AnimeEpisodeRating`, `ExternalEpisodeData`), política `BayesianEpisodeScoreCalculator` ($C = 5$, etiquetas `IN_CALIBRATION` / `REPRESENTATIVE_SAMPLE` y prior `amane_score -> global_score -> 7.00`), y puertos `AnimeEpisodeCatalogPort`, `AnimeEpisodeRepositoryPort`, `AnimeEpisodeRatingRepositoryPort`.
    - Implementar `JikanEpisodeCatalogAdapter` (`GET /v4/anime/{malId}/episodes?page={p}`) con `Bucket4j` (2 req/s, 45 req/min con pacing bloqueante acotado), `Resilience4j` (read-timeout 8s, retry 1, CircuitBreaker), normalización `score * 2.0` a escala `1..10`, fallback determinístico `1..N` no destructivo (`COALESCE`) y tests con `WireMock`.
  - **Criterio `Given / When / Then`:**
    - *Given* un anime con `malId` en `anime_external_ids`, *When* `JikanEpisodeCatalogAdapter` consulta Jikan v4, *Then* mapea títulos, fechas, `filler`, `recap` y normaliza `score` `1..5` a `1.00..10.00`; *Given* caída o `429` de Jikan, *Then* degrada sin excepción activando el fallback local.

- [x] **T-041 — Casos de uso y endpoints REST de Episodios, Calificación `1..10` en tiempo real y GDPR:**
  - **Requisitos / Invariantes:** `F-TRK-008..009`, `F-AUTH-006`, `RN-004`, `RN-022..023`, `RN-044..045`, `ADR-012`.
  - **Alcance (`Amane/backend/`):**
    - Implementar `GetAnimeEpisodesUseCase` y `ManageAnimeEpisodeRatingUseCase` en `EpisodeService` con refresco perezoso L2 (`TTL 7d FINISHED / 12h AIRING / 24h NOT_YET_AIRED`), rechazo `422 EPISODE_NOT_YET_AIRED` / `EPISODE_OUT_OF_RANGE` en capítulos no emitidos (`RN-044`) y recálculo instantáneo del score comunitario.
    - Exponer `GET /api/v1/animes/{animeId}/episodes` (`GUEST` + `ACTIVE`, devolviendo `summary`, `heatmap` completo y `page` paginada), `PUT /api/v1/animes/{animeId}/episodes/{episodeNumber}/rating` y `DELETE /api/v1/animes/{animeId}/episodes/{episodeNumber}/rating` (`ACTIVE`).
    - Integrar `episodeRatings` en `ExportUserDataUseCase` (`GET /api/v1/me/export`) y limpieza en `GdprPurgeJob`.
  - **Criterio `Given / When / Then`:**
    - *Given* un usuario `ACTIVE` y un episodio emitido, *When* envía `PUT .../rating` con `score: 9`, *Then* retorna `200` con `communityScore` bayesiano actualizado y `userScore: 9`; *Given* un episodio con `airedDate` futura o anime `NOT_YET_AIRED`, *Then* retorna `422 EPISODE_NOT_YET_AIRED`.

---

## Bloque 2 — Backend: Perfil Avanzado, Analíticas On-Read, Favoritos y Compatibilidad (`ADR-013`, `F-PRF-001..003`)

- [x] **T-042 — `ProfileAnalyticsCalculator`, `AffinityCompatibilityCalculator`, Vitrina de Favoritos y Perfil Social:**
  - **Requisitos / Invariantes:** `F-PRF-001..003`, `F-AUTH-006`, `RN-005`, `RN-020`, `RN-022..025`, `RN-031`, `RN-041`, `RN-046..047`, `ADR-013`.
  - **Alcance (`Amane/backend/`):**
    - Implementar políticas puras `ProfileAnalyticsCalculator` (`totalMinutesWatched` con fallback `90m MOVIE / 24m resto`, `onHoldCount`, `droppedCount`, `completionRatePercent`, `scoreDistribution 1..10`, `topGenres`, `topStudios`, `formatBreakdown`, `releaseYearBreakdown`) y `AffinityCompatibilityCalculator` (`0..100%` + `sharedAnimesCount`).
    - Implementar `ManageFavoriteAnimesUseCase` + `UserFavoriteAnimePersistenceAdapter` y endpoints `GET /api/v1/me/favorites` y `PUT /api/v1/me/favorites` (máx. 5 obras únicas ordenadas `1..N`), más inclusión de `favorites` en `GET /api/v1/me/export`.
    - Enriquecer `GET /api/v1/users/{username}` con `canViewContent`, `stats` extendidas, `favorites`, `recentActivity` (últimas 5 entradas sin exponer jamás `notes`, `RN-025`) y `socialContext` (`relationship`, `friendshipId`, `compatibilityPercent`, `sharedAnimesCount`), garantizando cero filtración cuando `!canViewContent` (`RN-024`) y `404` ante bloqueos (`RN-031`).
  - **Criterio `Given / When / Then`:**
    - *Given* dos usuarios con obras calificadas en común y lista accesible, *When* uno consulta `GET /api/v1/users/{username}`, *Then* recibe estadísticas completas, favoritos ordenados, actividad reciente sin notas y `compatibilityPercent` determinístico; *Given* `listVisibility = PRIVATE` para un tercero, *Then* `canViewContent = false`, `favorites = []`, `recentActivity = []` y `compatibilityPercent = null`.

---

## Bloque 3 — Frontend Web V2.1: Mapa de Calor de Episodios IMDb y Perfil Analítico (`F-TRK-008..009`, `F-PRF-001..003`)

- [x] **T-043 — Sección de Episodios estilo IMDb / SeriesGraph y Puntuación `1..10` en `AnimeDetailPage` (`ES/EN`):**
  - **Requisitos / Invariantes:** `F-TRK-008..009`, `RN-044..045`, `ADR-009`, `ADR-012`.
  - **Alcance (`Amane/frontend/`):**
    - Extender `src/api/types.ts`, `src/api/client.ts` y `src/api/mockApi.ts` con paridad 1:1 para `getAnimeEpisodes`, `rateAnimeEpisode`, `deleteAnimeEpisodeRating`, `getMyFavoriteAnimes` y `updateMyFavoriteAnimes` (con datos realistas de episodios, fillers y puntuaciones en `mockApi.ts`).
    - Construir componente `AnimeEpisodesSection` integrado en `AnimeDetailPage`:
      - **Mapa de calor cromático tipo IMDb / SeriesGraph** (celdas interactivas por capítulo coloreadas según score `≥9.0`, `8.0–8.9`, `7.0–7.9`, `6.0–6.9`, `<6.0`, sin votos, con tooltip/selección rápida y destaque del capítulo mejor valorado).
      - **Lista paginada de episodios** con título, fecha, badges `Filler` / `Recap`, nota comunitaria + votos, score externo de referencia y selector inline `1..10` (deshabilitado en capítulos aún no emitidos) + acción rápida `★ Favorito` en la ficha del anime.
      - Cobertura 100% bilingüe `ES/EN` en `I18nContext.tsx` y tests Vitest.
  - **Criterio `Given / When / Then`:**
    - *Given* el usuario en `/anime/:animeId`, *When* consulta la sección de episodios y califica un episodio emitido con `10`, *Then* el mapa de calor y la fila del capítulo reflejan la nueva puntuación comunitaria y personal inmediatamente.

- [x] **T-044 — Rediseño de `ProfilePage` con Panel de Estadísticas Avanzadas, Vitrina de Favoritos y Perfil Social (`ES/EN`):**
  - **Requisitos / Invariantes:** `F-PRF-001..003`, `RN-024..025`, `RN-031`, `RN-046..047`, `ADR-013`.
  - **Alcance (`Amane/frontend/`):**
    - Rediseñar `ProfilePage` manteniendo la estética minimalista dark/crimson de Amane:
      - **Cabecera enriquecida:** tiempo total visto expresado en días/horas, estado social contextual en perfiles ajenos (botón Enviar solicitud / Aceptar solicitud / badge Amigos + badge `% Compatibilidad` con animes en común).
      - **Vitrina de Favoritos (hasta 5 portadas):** visualización en perfiles accesibles y modal/controles propios para agregar, quitar y reordenar favoritos (`← / →`).
      - **Vista conmutada o sección colapsable "Estadísticas / Lista":** barra proporcional de los 5 estados + tasa de finalización, histograma visual de notas `1..10`, tarjetas de Top Géneros, Top Estudios, desglose por Formato y Décadas, y bloque de Actividad Reciente.
      - Cobertura 100% bilingüe `ES/EN` y tests Vitest verificando privacidad (`canViewContent = false`), favoritos y estadísticas.
  - **Criterio `Given / When / Then`:**
    - *Given* un usuario viendo su perfil o el de un amigo accesible, *When* alterna a las estadísticas o gestiona sus 5 favoritos, *Then* visualiza las distribuciones completas, la vitrina ordenada y el `%` de compatibilidad pasando `npm test` y `npm run build`.

---

## Bloque 4 — Verificación Integral Multi-Gate y Cierre de Fase 6

- [x] **T-045 — Verificación E2E en 4 gates (`sdd-verify`) y cierre documental V2.1 (`sdd-phase-close`):**
  - **Requisitos / Invariantes:** `F-TRK-008..009`, `F-PRF-001..003`, `RN-044..047`, `ADR-008`, `ADR-012`, `ADR-013`.
  - **Alcance:**
    - Ejecutar `.agents/skills/sdd-verify/scripts/verify-all.ps1` validando los 4 gates (`specs` OpenAPI `v1.4.0` con 0 TBDs, `frontend`, `discord-bot` sin regresiones aditivas y `backend` Maven + `ArchUnit` + `JaCoCo`).
    - Sincronizar `Roadmap_decisiones.md`, `AGENTS.md`, `Amane/README.md`, persistir en Engram y cerrar con commit convencional limpio.
  - **Criterio `Given / When / Then`:**
    - *Given* toda la Fase 6 implementada, *When* corre `verify-all.ps1`, *Then* los 4 quality gates terminan en `PASS` con cobertura JaCoCo dentro de umbral.

---

## Bloque 5 — Expansión V2.1 del Bot Oficial de Discord con Rich Embeds (`F-BOT-005..007`, `ADR-010`, `ADR-012`, `ADR-013`)

- [x] **T-046 — Comandos `/ayuda`, `/perfil`, `/anime`, `/buzon` y `/descubrir` con Rich Embeds (`ES/EN`) y privacidad efímera:**
  - **Requisitos / Invariantes:** `F-BOT-005..007`, `F-PRF-001..003`, `F-TRK-008`, `F-SOC-003`, `F-REC-001`, `RN-009`, `RN-012`, `RN-024..025`, `RN-031`, `RN-037..038`, `RN-045..047`, `ADR-010`, `ADR-012`, `ADR-013`.
  - **Alcance (`Amane/discord-bot/`):**
    - Extender `src/api/types.ts` y `src/api/amaneApiClient.ts` alineados 1:1 con `openapi.yaml v1.4.0`: `getPublicUserProfile(discordUserId, username, lang)`, `getAnimeDetailPublic(animeId, lang)`, `getAnimeEpisodesPublic(animeId, lang)` y `suggestAnimesPublic(q, limit, lang)` (modo `GUEST` sin `Authorization` ni `X-Discord-User-Id`), `getRecommendationInbox(discordUserId, params, lang)`, `acceptRecommendation(discordUserId, recommendationId, targetStatus, lang)`, `dismissRecommendation(discordUserId, recommendationId, lang)` y `getDiscovery(discordUserId, lang)`.
    - Implementar los 5 nuevos comandos con `EmbedBuilder` (`discord.js` v14), localizaciones de comando/opciones `ES` / `en-US` y enrutamiento completo en `definitions.ts` y `router.ts`:
      - `/ayuda` (`en-US: help`): Embed categorizado de los 9 comandos + guía rápida de `/vincular`, siempre `ephemeral: true` y sin requerir cuenta vinculada.
      - `/perfil` (`en-US: profile`): Embed analítico con días/horas vistas, 5 estados + `%` finalización, nota media, Top Géneros/Estudios, Vitrina de 5 Favoritos y `%` de compatibilidad con amigos; `publico: true` permitido solo en perfil propio con `listVisibility === 'PUBLIC'`; terceros estrictamente `ephemeral: true`.
      - `/anime`: Embed visual en modo `GUEST` (usable sin cuenta vinculada) con autocompletado de catálogo, portada `thumbnail`, formato, episodios, emisión, estudios, géneros, Score Amane vs Global, Índice de Revisitado y mejor episodio IMDb; `ephemeral: true` por defecto con `publico: true` habilitado.
      - `/buzon` (`en-US: inbox`): listado de recomendaciones pendientes recibidas + autocompletado para aceptar a `PLANNING` o descartar en 1 paso; siempre `ephemeral: true`.
      - `/descubrir` (`en-US: discover`): Embed con sugerencias del motor de afinidad y explicación natural `ES`/`EN` (o estado `coldStart`); siempre `ephemeral: true`.
    - Cubrir todos los flujos, localizaciones y reglas de privacidad con tests unitarios en `Amane/discord-bot/test/` verificando `npm test`, `npm run typecheck` y `npm run build`.
  - **Criterio `Given / When / Then`:**
    - *Given* cualquier miembro en Discord sin cuenta vinculada, *When* ejecuta `/ayuda` o `/anime`, *Then* recibe el *Rich Embed* correspondiente sin error `DISCORD_ACCOUNT_NOT_LINKED`; *Given* un usuario vinculado que ejecuta `/perfil` hacia otro miembro o `/buzon` / `/descubrir`, *Then* recibe siempre respuesta `ephemeral: true` respetando `RN-024..025` y `RN-031`.
