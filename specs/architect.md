# architect.md — Amane (Anime Tracker & Discovery)

> **Versión:** 2.1-final  
> **Metodología:** Spec-Driven Development (SDD) — Nivel 2: Arquitectura (SDD II)  
> **Estado:** FORMALIZADO (Cero TBDs — Consolidado sobre `ADR-001` a `ADR-013`)  
> **Especificación base:** [requirements.md](./requirements.md) (v2.1-final, 47 `RN-xxx`)

---

## 1. Visión Arquitectónica y Principios

**Amane** se construye como un **monolito modular en Java / Spring Boot** estructurado bajo **Arquitectura Hexagonal (Puertos y Adaptadores)** y enfoque **API-First**, optimizado para despliegue económico en **una sola instancia** (1 proceso Spring Boot + 1 PostgreSQL 16) pero preparado para evolucionar sin refactorizar el núcleo de negocio.

### Principios rectores
1. **Aislamiento del Dominio:** el paquete `domain` es Java puro (sin anotaciones de Spring, JPA, Jackson ni librerías de infraestructura), verificado automáticamente en CI con `ArchUnit` ([ADR-008](./adr/ADR-008-versionado-api-y-estrategia-testing.md)).
2. **Multi-cliente por diseño:** la UI Web (V1.0) y el futuro Bot de Discord (V2.0) consumen la misma API REST (`/api/v1/...`) y los mismos puertos de entrada.
3. **Independencia del catálogo externo:** la fuente externa (AniList GraphQL v2) vive encapsulada detrás de `AnimeCatalogPort` con `UUIDv7` interno propio ([ADR-001](./adr/ADR-001-fuente-externa-catalogo.md), [ADR-002](./adr/ADR-002-mapeo-ids-y-migracion-catalogo.md)).
4. **Resiliencia primero:** una caída o limitación de AniList o de Amazon SES jamás detiene el tracker ni las interacciones sociales ([ADR-003](./adr/ADR-003-cache-sincronizacion-y-resiliencia.md), `RN-019`).
5. **Integridad de datos en 3FN estricta:** las invariantes de negocio se protegen tanto en el dominio (*fail-fast*, [ADR-006](./adr/ADR-006-manejo-de-errores-dominio-y-rfc9457.md)) como mediante constraints e índices en PostgreSQL ([ADR-005](./adr/ADR-005-modelo-datos-postgresql-3nf.md)).

---

## 2. Stack Tecnológico

| Capa | Tecnología | Justificación / ADR |
| :--- | :--- | :--- |
| **Lenguaje y Runtime** | Java 21 LTS | Records, sealed classes, pattern matching y soporte LTS. |
| **Framework Backend** | Spring Boot 3.4+ (Web, Security, Data JPA, Cache, Actuator) | Ecosistema maduro, soporte nativo de `ProblemDetail` (RFC 9457) y OAuth2 Resource Server. |
| **Base de Datos y Migraciones** | PostgreSQL 16+ · Flyway · `pg_trgm` | Esquema 3FN estricta, índices parciales/simétricos y búsqueda difusa multi-idioma ([ADR-005](./adr/ADR-005-modelo-datos-postgresql-3nf.md)). |
| **Caché L1** | Caffeine (vía Spring `CacheManager`) | Caché acotada en RAM sin servicios extra para single-instance; intercambiable por Redis ([ADR-003](./adr/ADR-003-cache-sincronizacion-y-resiliencia.md)). |
| **Resiliencia y Rate Limiting** | Resilience4j · Bucket4j | Timeouts, retries, circuit breaker hacia AniList ([ADR-003](./adr/ADR-003-cache-sincronizacion-y-resiliencia.md)) y 15 req/min en endpoints sociales ([ADR-007](./adr/ADR-007-seguridad-oidc-autorizacion-y-rate-limiting.md)). |
| **Identidad / Auth** | IdP federado OIDC (Keycloak local / SaaS IdP prod) | Cero contraseñas en Amane; Google, Discord, Magic Link/OTP y nuevas vías sin cambios de código ([ADR-007](./adr/ADR-007-seguridad-oidc-autorizacion-y-rate-limiting.md)). |
| **Catálogo Externo** | AniList GraphQL API v2 · Jikan REST v4 compatible (`Tenrai v1` por defecto / `jikan-local` self-hosted por `malId`) | AniList para ficha/relaciones (`ADR-001`) y contrato Jikan v4 *on-demand* con fallback determinístico para episodios ([ADR-012](./adr/ADR-012-catalogo-episodios-jikan-y-puntuacion-imdb.md)). |
| **Email Transaccional** | Amazon SES (asíncrono detrás de `EmailSenderPort`) | Opt-in estricto y entrega desacoplada (`RN-018..019`). |
| **Contratos API** | OpenAPI 3.1 (`/api/v1/...`, `v1.4.0`) | API-First ([ADR-008](./adr/ADR-008-versionado-api-y-estrategia-testing.md)). |
| **Cliente Bot Oficial (V2.0)** | Node.js 22 · TypeScript · `discord.js` v14 · Vitest (`Amane/discord-bot/`) | Cliente externo *stateless* autenticado con OAuth2 Client Credentials (`ROLE_DISCORD_BOT`) y privacidad efímera ([ADR-010](./adr/ADR-010-bot-discord-auth-vinculacion-y-privacidad.md)). |
| **Testing y Calidad** | JUnit 5 · AssertJ · Testcontainers · WireMock · ArchUnit · JaCoCo · Vitest | Pirámide hexagonal, ≥ 90% dominio/aplicación y ≥ 80% global ([ADR-008](./adr/ADR-008-versionado-api-y-estrategia-testing.md)). |

---

## 3. Arquitectura Hexagonal y Estructura de Paquetes

```mermaid
flowchart LR
    subgraph IN["Adaptadores de Entrada (Driving)"]
        WEB["Web REST API (/api/v1)"]
        BOT["Bot Discord (V2.0)"]
        JOBS["Scheduled Jobs (Sync / Batch / GDPR)"]
    end

    subgraph CORE["Núcleo Hexagonal (Sin dependencias de framework)"]
        INPORTS["Puertos de Entrada (Use Cases)"]
        APP["Servicios de Aplicación & Políticas"]
        DOM["Dominio Puro (Entidades, VOs, RN-001..043, Excepciones)"]
        OUTPORTS["Puertos de Salida (SPIs)"]
    end

    subgraph OUT["Adaptadores de Salida (Driven)"]
        PG["PostgreSQL 16 + JPA + Flyway"]
        CAF["Caffeine L1 Cache"]
        ANI["AniListCatalogAdapter (Resilience4j)"]
        SES["AmazonSesEmailAdapter (Async)"]
        OIDC["IdP OIDC (JWKS Validation)"]
    end

    WEB --> INPORTS
    BOT --> INPORTS
    JOBS --> INPORTS
    INPORTS --> APP --> DOM
    APP --> OUTPORTS
    OUTPORTS --> PG
    OUTPORTS --> CAF
    OUTPORTS --> ANI
    OUTPORTS --> SES
    WEB -.-> OIDC
```

### Estructura de paquetes Java (`com.amane`)

```text
com.amane
├── domain                              # Java PURO (0 imports de Spring/JPA/Jackson — verificado por ArchUnit)
│   ├── model                           # Entidades y Value Objects (User, Anime, AnimeEntry, Friendship, Recommendation, Notification, UserBlock)
│   ├── policy                          # Reglas puras reutilizables (PrivacyPolicy, RewatchPolicy, AffinityScoringEngine, BayesianMetricsCalculator, BayesianEpisodeScoreCalculator, ProfileAnalyticsCalculator, AffinityCompatibilityCalculator)
│   ├── exception                       # Jerarquía Page-Jones (AmaneDomainException, ResourceNotFoundException, ConflictException, ...)
│   └── port
│       ├── in                          # Puertos de entrada (casos de uso por módulo: auth, catalog, tracker, social, discovery, notification)
│       └── out                         # Puertos de salida (UserRepositoryPort, AnimeCatalogPort, AnimeRepositoryPort, EmailSenderPort, ClockPort, IdGeneratorPort)
├── application                         # Orquestación de casos de uso y transacciones
│   ├── service                         # Implementaciones de puertos de entrada (AuthUseCase, TrackerUseCase, SocialUseCase, DiscoveryUseCase, ...)
│   ├── event                           # Eventos de dominio internos (RecommendationSentEvent, SequelDetectedEvent, FriendshipAcceptedEvent)
│   └── job                             # Orquestadores de jobs (CatalogSyncJob, BayesianMetricsJob, GdprPurgeJob)
└── infrastructure                      # Adaptadores concretos y configuración Spring Boot
    ├── adapter
    │   ├── in
    │   │   ├── web                     # Controllers REST (/api/v1), DTOs, Mappers, GlobalExceptionHandler (RFC 9457), RateLimitFilter (Bucket4j)
    │   │   └── scheduler               # Triggers @Scheduled que invocan application.job
    │   └── out
    │       ├── persistence             # Entidades JPA, Spring Data Repositories, PersistenceAdapters, Flyway migrations
    │       ├── anilist                 # AniListCatalogAdapter (GraphQL client + Resilience4j + RateLimiter 25 req/min + mapper)
    │       ├── jikan                   # JikanEpisodeCatalogAdapter (REST v4 episodes by malId + Bucket4j + Resilience4j + fallback)
    │       ├── email                   # AmazonSesEmailAdapter (@Async listener desacoplado)
    │       └── system                  # UuidV7GeneratorAdapter, UtcClockAdapter
    └── config                          # SecurityConfig (OIDC Resource Server), CacheConfig (Caffeine), AsyncConfig, OpenApiConfig
```

---

## 4. Catálogo de Puertos (Contratos Internos)

### Puertos de Entrada (`domain.port.in`)
| Módulo | Puerto / Caso de Uso | Features cubiertas |
| :--- | :--- | :--- |
| **Auth & Perfil** | `AuthenticateUserUseCase`, `CompleteOnboardingUseCase`, `ManageAccountDeletionUseCase`, `ExportUserDataUseCase`, `UpdatePrivacySettingsUseCase` | `F-AUTH-001..006`, `F-TRK-006` |
| **Catálogo & Novedades** | `SearchAnimeUseCase`, `GetAnimeDetailsUseCase`, `GetTrendingAndSeasonalUseCase`, `GetSequelFeedUseCase` | `F-TRK-001`, `F-NOT-001` |
| **Tracker Personal** | `AddAnimeToListUseCase`, `UpdateEpisodeProgressUseCase`, `ManageRewatchUseCase`, `DeleteAnimeEntryUseCase`, `GetUserAnimeListUseCase` | `F-TRK-002..007` |
| **Social & Buzón** | `ManageFriendshipUseCase`, `ManageUserBlockUseCase`, `SendRecommendationUseCase`, `ResolveRecommendationUseCase`, `GetRecommendationInboxUseCase` | `F-SOC-001..006` |
| **Descubrimiento** | `GetAffinityRecommendationsUseCase` | `F-REC-001` |
| **Notificaciones** | `GetNotificationsUseCase`, `MarkNotificationReadUseCase`, `UpdateNotificationPreferencesUseCase` | `F-NTF-001..002` |
| **Portabilidad MAL (V2.0)** | `ImportMalListUseCase`, `ExportMalListUseCase` | `F-IMP-001..002` |
| **Integración Discord (V2.0/V2.1)** | `ManageDiscordLinkUseCase` (emisión/canje de código efímero, estado, desvinculación y resolución anti-bloqueo; cliente de 9 comandos Slash sobre `/api/v1`) | `F-BOT-001..007` |
| **Episodios & Ratings (V2.1)** | `GetAnimeEpisodesUseCase`, `ManageAnimeEpisodeRatingUseCase` | `F-TRK-008..009` |
| **Perfil Avanzado & Favoritos (V2.1)** | `GetPublicUserProfileUseCase` (analíticas + compatibilidad + actividad), `ManageFavoriteAnimesUseCase` | `F-PRF-001..003` |

### Puertos de Salida (`domain.port.out`)
- **Persistencia:** `UserRepositoryPort`, `AnimeRepositoryPort`, `AnimeEntryRepositoryPort`, `AnimeEpisodeRepositoryPort`, `AnimeEpisodeRatingRepositoryPort`, `UserFavoriteAnimeRepositoryPort`, `FriendshipRepositoryPort`, `RecommendationRepositoryPort`, `UserBlockRepositoryPort`, `NotificationRepositoryPort`.
- **Integraciones:** `AnimeCatalogPort` (búsqueda, detalle por `externalId`, tendencias, temporada actual, relaciones/secuelas), `AnimeEpisodeCatalogPort` (episodios por `malId` con fallback local), `EmailSenderPort` (envío asíncrono).
- **Soporte determinístico:** `ClockPort` (UTC + conversión JST para temporadas), `IdGeneratorPort` (`UUIDv7`).

---

## 5. Modelo de Datos y Persistencia

Definido en detalle en [ADR-005](./adr/ADR-005-modelo-datos-postgresql-3nf.md), [ADR-009](./adr/ADR-009-top-amane-deteccion-secuelas-e-i18n.md), [ADR-010](./adr/ADR-010-bot-discord-auth-vinculacion-y-privacidad.md), [ADR-012](./adr/ADR-012-catalogo-episodios-jikan-y-puntuacion-imdb.md) y [ADR-013](./adr/ADR-013-perfil-avanzado-estadisticas-favoritos-y-compatibilidad.md) (**PostgreSQL 16+ · Flyway `V001..V004` · 3FN estricta · 20 tablas**):
- **Identidad, vinculación, favoritos y notificaciones:** `users`, `user_identities` (1:N), `discord_link_tokens` (códigos efímeros SHA-256 con TTL 10m de un solo uso, `V003`), `user_favorite_animes` (vitrina ordenada 1..5, `V004`), `notification_preferences` (1:1, opt-in `FALSE` por defecto), `notifications`.
- **Catálogo normalizado y episodios:** `animes` (con `episodes_synced_at` en `V004`), `anime_external_ids` (`UNIQUE (provider, external_id)`), `anime_titles` (índice GIN `pg_trgm`), `genres`/`anime_genres`, `studios`/`anime_studios`, `anime_relations`, `anime_episodes` (metadatos canónicos por capítulo con `is_filler`, `is_recap` y `external_score`, `V004`), `anime_metrics` (read-model 1:1 con `rewatch_index` de `RN-012` y `amane_score` bayesiano $C=10$ de Fase 4), `sequel_alert_deliveries` (`V002`).
- **Tracker, calificaciones por episodio y social:** `anime_entries` (con `version BIGINT` para Optimistic Locking en `+1`), `anime_episode_ratings` (votos `1..10` por capítulo con FK compuesta a `anime_episodes`, `V004`), `friendships` (índice único simétrico parcial + retención de `REJECTED`/`CANCELLED` para `RN-029` y `RN-032`), `recommendations` (`sender_id` nullable para `RN-022` e índice único parcial `PENDING` para `RN-008`), `user_blocks`.

---

## 6. Flujos Arquitectónicos Críticos

### 6.1 Autenticación OIDC y control de estado de cuenta (`ADR-007`)
1. El cliente envía `Authorization: Bearer <JWT>` emitido por el IdP OIDC.
2. Spring Security valida firma (JWKS), `iss`, `aud`, `exp` y `email_verified = true` (`RN-015`).
3. El filtro de identidad resuelve `(auth_provider, sub)` en `user_identities`:
   - Si no existe → crea cuenta en `PENDING_ONBOARDING` (`RN-016`).
   - Si está en `PENDING_ONBOARDING` → solo permite `/me`, `/me/onboarding`, `/auth/logout` (`403 ONBOARDING_REQUIRED`).
   - Si está en `PENDING_DELETION` → solo permite `/me`, `/me/reactivate`, `/auth/logout` (`403 ACCOUNT_PENDING_DELETION`, invalidando sesiones previas).
   - Si está en `ACTIVE` → actualiza `last_login_at` y habilita acceso completo.

### 6.2 Búsqueda, caché L1/L2 y fallback degradado (`ADR-001`, `ADR-003`, `ADR-004`)
1. `GET /api/v1/animes?q=...&format=...` consulta primero **Caffeine L1** (`animeSearchCache`, TTL 15m, max 2.000 entradas).
2. En *cache miss*, invoca `AniListCatalogAdapter` protegido por **RateLimiter (25 req/min)** + **Resilience4j** (timeouts 3s/5s/6s, máx. 2 retries en red/`5xx`, sin retry en `429`, Circuit Breaker 50%/10 llamadas, `OPEN` 60s).
3. Las obras retornadas se sincronizan (*upsert*) en **PostgreSQL L2** asignando `UUIDv7` interno y guardando `(ANILIST, id)` + `(MAL, idMal)` en `anime_external_ids` (`ADR-002`).
4. Si el circuito está abierto o AniList falla → **fallback automático** a búsqueda local `pg_trgm` sobre `anime_titles` en PostgreSQL devolviendo `catalogDegraded: true`.

### 6.3 Progreso `+1` concurrente y transiciones de estado (`RN-002..003`, `RN-011`, `RN-027..028`, `RN-039..042`)
1. El cliente envía `PATCH /api/v1/me/list/{animeId}/progress` (operación `+1`, `-1` o valor explícito).
2. `AnimeEntry` valida en memoria contra `Anime` (`totalEpisodes`, `airingStatus`, `format`):
   - Si `totalEpisodes == null` → incremento libre sin tope (`RN-039`) y nunca auto-completa (`RN-040`).
   - Si `airingStatus == FINISHED` y `episodesWatched == totalEpisodes` → transiciona a `COMPLETED`; si `rewatchActive == true`, incrementa `rewatchCount` y limpia `rewatchActive` (`RN-011`).
   - Si `COMPLETED` baja de `totalEpisodes` → revierte automáticamente a `WATCHING` (`RN-027`).
3. Al persistir, JPA verifica `version` (**Optimistic Locking**). Si hubo una escritura concurrente, el caso de uso reintenta hasta 2 veces o retorna `409 Conflict` (`CONCURRENT_UPDATE`).

### 6.4 Recomendación directa + Notificación In-App + Email asíncrono (`RN-005..008`, `RN-017..019`, `RN-033..034`)
1. `Bucket4j` verifica el rate limit técnico de 15 req/min (`RN-034`).
2. Dentro de una única transacción PostgreSQL: valida amistad `ACCEPTED` (`RN-005`), bloqueo (`RN-031`), estado previo del destinatario (`RN-007`), no duplicado `PENDING` (`RN-008`) y cuotas 15/amigo + 60/24h (`RN-033`); persiste `Recommendation` y crea `Notification` In-App (`RN-017`).
3. Tras el **commit** (`@TransactionalEventListener(phase = AFTER_COMMIT)` + `@Async`), se verifica `notification_preferences.email_recommendations` (`RN-018`) y, solo si es `true`, se despacha vía `AmazonSesEmailAdapter`. Un fallo de SES se registra en logs pero jamás revierte la transacción (`RN-019`).

### 6.5 Motor de Afinidad y Jobs Asíncronos
- **Motor de afinidad (`F-REC-001`, `RN-010`, `RN-036..038`):** consulta entradas del usuario con `score >= 7` (doble peso a `9` y `10`). Si tiene `< 3`, devuelve tendencias globales (`coldStart: true`). Si tiene `>= 3`, construye el vector normalizado de géneros (60%) y estudios (25%), lo cruza contra candidatos en PostgreSQL excluyendo toda obra ya en `anime_entries` (`RN-010`), suma `global_score` normalizado (15%) y genera la frase explicativa natural a partir de los factores dominantes (`RN-037`).
- **Jobs programados (`application.job`):**
  1. `CatalogSyncJob`: refresca obras `AIRING` (cada 6h) y `NOT_YET_AIRED` (cada 24h) presentes en listas activas, lotes espaciados de `FINISHED` para secuelas (`F-NOT-001`), y tendencias/temporada cada 1h (`ADR-003`, `ADR-004`). Se pausa automáticamente si `X-RateLimit-Remaining <= 5`.
  2. `BayesianMetricsJob` (diario / cada 6h): recalcula `anime_metrics.rewatch_index` (`RN-012`, $C = 15$) y, a partir de Fase 4, `amane_score` bayesiano (`ADR-004`).
  3. `GdprPurgeJob` (diario a las 03:00 UTC): purga cuentas en `PENDING_DELETION` con `scheduled_deletion_at <= now()` ejecutando anonimización en `users`, borrado de `user_identities`, `anime_entries`, `friendships`, `user_blocks`, solicitudes/recomendaciones `PENDING` y anonimización `sender_id = null` en `recommendations` `ACCEPTED` (`RN-022`).

---

## 7. Manejo de Errores, Observabilidad y Despliegue

- **Manejo de errores:** jerarquía polimórfica de dominio basada en principios de Page-Jones + `@RestControllerAdvice` devolviendo **RFC 9457 (`ProblemDetail`)** con `errorCode` estable ([ADR-006](./adr/ADR-006-manejo-de-errores-dominio-y-rfc9457.md)).
- **Observabilidad:**
  - Logs estructurados en JSON con `correlationId` (MDC) por request; prohibido loguear tokens JWT, emails en claro en logs de debug o datos sensibles.
  - Endpoints `Spring Boot Actuator`: `/actuator/health` (liveness/readiness DB) y `/actuator/metrics` (Micrometer: latencia HTTP, hit-rate de Caffeine, estado del Circuit Breaker de AniList, cuota restante de AniList y fallos de SES).
- **Despliegue (Single-Instance V1.0):**
  - **Local:** `docker-compose.yml` con PostgreSQL 16 + Keycloak (OIDC dev) + backend Spring Boot.
  - **Producción V1.0:** 1 contenedor Spring Boot (con Caffeine acotado en RAM) + 1 PostgreSQL 16 gestionado + IdP OIDC + Amazon SES.

---

## 8. Matriz de Trazabilidad (Requisitos → Arquitectura → ADRs)

| Bloque de Requisitos | Módulos / Componentes | ADRs aplicables |
| :--- | :--- | :--- |
| `F-AUTH-001..006`, `RN-013..016`, `RN-020..023` | `AuthUseCase`, `GdprPurgeJob`, `SecurityConfig`, `users`, `user_identities` | `ADR-004`, `ADR-005`, `ADR-006`, `ADR-007` |
| `F-TRK-001..007`, `RN-001..004`, `RN-011..012`, `RN-024..028`, `RN-035`, `RN-039..042` | `TrackerUseCase`, `AnimeCatalogPort`, `AniListCatalogAdapter`, `anime_entries`, `anime_metrics` | `ADR-001`, `ADR-002`, `ADR-003`, `ADR-005`, `ADR-006` |
| `F-SOC-001..006`, `RN-005..009`, `RN-029..034` | `SocialUseCase`, `PrivacyPolicy`, `RateLimitFilter`, `friendships`, `recommendations`, `user_blocks` | `ADR-004`, `ADR-005`, `ADR-006`, `ADR-007` |
| `F-REC-001`, `RN-010`, `RN-036..038` | `DiscoveryUseCase`, `AffinityScoringEngine`, `anime_genres`, `anime_studios` | `ADR-004`, `ADR-005` |
| `F-NOT-001`, `RN-043` | `GetSequelFeedUseCase`, `CatalogSyncJob`, `anime_relations` | `ADR-001`, `ADR-003`, `ADR-004`, `ADR-005` |
| `F-NTF-001..002`, `RN-017..019` | `NotificationUseCase`, `AmazonSesEmailAdapter`, `notifications`, `notification_preferences` | `ADR-005`, `ADR-006` |
| `F-IMP-001..002`, `RN-001..004`, `RN-039..042` | `ImportMalListUseCase`, `ExportMalListUseCase`, `AniListCatalogAdapter.fetchByMalIds`, `anime_external_ids` | `ADR-002`, `ADR-003`, `ADR-009`, `ADR-011` |
| `F-BOT-001..007`, `RN-015`, `RN-024..025`, `RN-031`, `RN-034` | `ManageDiscordLinkUseCase`, `AccountStatusFilter`, `discord_link_tokens`, `Amane/discord-bot` | `ADR-005`, `ADR-007`, `ADR-010`, `ADR-012`, `ADR-013` |
| `F-TRK-008..009`, `RN-044..045` | `GetAnimeEpisodesUseCase`, `ManageAnimeEpisodeRatingUseCase`, `AnimeEpisodeCatalogPort`, `JikanEpisodeCatalogAdapter`, `BayesianEpisodeScoreCalculator`, `anime_episodes`, `anime_episode_ratings` | `ADR-002`, `ADR-003`, `ADR-005`, `ADR-009`, `ADR-012` |
| `F-PRF-001..003`, `RN-046..047` | `GetPublicUserProfileUseCase`, `ManageFavoriteAnimesUseCase`, `ProfileAnalyticsCalculator`, `AffinityCompatibilityCalculator`, `user_favorite_animes` | `ADR-005`, `ADR-007`, `ADR-008`, `ADR-013` |
| Contratos API y Calidad | `specs/openapi.yaml` (`v1.4.0`), JUnit 5, Testcontainers, WireMock, ArchUnit, JaCoCo, Vitest | `ADR-006`, `ADR-008` |
