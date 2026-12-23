# tasks.md — Desglose de Implementación Fase 2: Core Backend (Java / Spring Boot)

> **Versión:** 1.0-final  
> **Metodología:** Spec-Driven Development (SDD) — Puente Nivel 2 → Nivel 3 (TDD Red → Green → Refactor)  
> **Especificaciones de referencia:** [requirements.md](./requirements.md), [architect.md](./architect.md), [openapi.yaml](./openapi.yaml) y [ADR-001..008](./adr/)  
> **Regla de verificación:** Toda tarea se cierra únicamente con tests verdes verificados contra los criterios `Given/When/Then`, `ArchUnit` sin violaciones y cobertura JaCoCo ≥ 90% en `domain`+`application` / ≥ 80% global (`ADR-008`).

---

## Bloque 0 — Bootstrap del Proyecto, CI y Arquitectura Hexagonal

- [ ] **T-001:** Inicializar proyecto Spring Boot 3.4+ (Java 21 LTS, Maven o Gradle) con estructura de paquetes `com.amane.{domain,application,infrastructure}` (`architect.md §3`).
- [ ] **T-002:** Configurar `docker-compose.yml` local con PostgreSQL 16 + Keycloak (OIDC dev) y perfiles `local` / `test` (`architect.md §7`).
- [ ] **T-003:** Configurar suite base de calidad: JUnit 5, AssertJ, Testcontainers (PostgreSQL 16), WireMock, JaCoCo (umbrales 90%/80%) y tests `ArchUnit` validando 0 dependencias de Spring/JPA en `com.amane.domain` (`ADR-008`).
- [ ] **T-004:** Implementar `IdGeneratorPort` (`UuidV7GeneratorAdapter`) y `ClockPort` (`UtcClockAdapter` con soporte JST `Asia/Tokyo` para temporadas) (`ADR-002`, `ADR-004`).

---

## Bloque 1 — Esquema PostgreSQL 3FN (Flyway) y Excepciones de Dominio

- [ ] **T-005:** Crear migración Flyway `V001__initial_schema.sql` habilitando `pg_trgm` y las 15 tablas en 3FN estricta con todos sus constraints e índices parciales/simétricos (`ADR-005`).
- [ ] **T-006:** Escribir test de integración con Testcontainers verificando aplicación limpia de Flyway, unicidad de `LOWER(username)`, `UNIQUE (provider, external_id)`, índice simétrico de `friendships` y `UNIQUE (recipient_id, anime_id) WHERE status='PENDING'`.
- [ ] **T-007:** Implementar jerarquía de excepciones de dominio (`AmaneDomainException` y sus 5 familias) + `GlobalExceptionHandler` devolviendo RFC 9457 `ProblemDetail` (`ADR-006`).

---

## Bloque 2 — Seguridad OIDC, Identidad, Onboarding y GDPR (`F-AUTH-001..006`)

- [ ] **T-008:** Configurar `SecurityConfig` como OAuth2 Resource Server stateless (JWKS, `iss`, `aud`, `exp`, `email_verified`) y rutas públicas `GUEST` (`ADR-007`, `RN-013..015`).
- [ ] **T-009:** Implementar dominio y casos de uso de `User` + `UserIdentity`: auto-provisión en `PENDING_ONBOARDING`, filtro de estado (`ONBOARDING_REQUIRED` / `ACCOUNT_PENDING_DELETION`) y `CompleteOnboardingUseCase` (`RN-016`, `RN-018`, `F-AUTH-001..002`).
- [ ] **T-010:** Implementar `UpdatePrivacySettingsUseCase` (`RN-024..025`, `F-TRK-006`), `ManageAccountDeletionUseCase` (gracia 30 días + reactivación, `RN-020..021`, `F-AUTH-004..005`) y `ExportUserDataUseCase` (JSON con `externalIds`, `RN-023`, `F-AUTH-006`).
- [ ] **T-011:** Implementar `GdprPurgeJob` (anonimización `users`, purga física de listas/amistades/bloqueos/`PENDING` y `sender_id = null` en `recommendations` `ACCEPTED`) (`RN-022`).
- [ ] **T-012:** Tests unitarios + `MockMvc` cubriendo todos los criterios `Given/When/Then` de `F-AUTH-001..006`.

---

## Bloque 3 — Catálogo Externo (AniList), Caché L1/L2 y Resiliencia (`F-TRK-001`, `F-NOT-001`)

- [ ] **T-013:** Implementar entidades y repositorios de catálogo (`Anime`, `AnimeExternalId`, `AnimeTitle`, `Genre`, `Studio`, `AnimeRelation`, `AnimeMetrics`) con resolución de identidad dual `ANILIST` + `MAL` (`ADR-002`, `ADR-005`).
- [ ] **T-014:** Implementar `AniListCatalogAdapter` (GraphQL v2) con mapeo canónico de formatos (`RN-041`), estados (`RN-039..040`), `idMal`, rate limiter saliente 25 req/min y lectura de `X-RateLimit-Remaining`/`Retry-After` (`ADR-001`, `ADR-003`).
- [ ] **T-015:** Configurar Caffeine L1 (`animeSearchCache` 15m/max 2000, `trendingSeasonCache` 1h/max 50) + `Resilience4j` (timeouts 3s/5s/6s, 2 retries sin `429`, Circuit Breaker 50%/10/60s) + fallback a búsqueda local `pg_trgm` con `catalogDegraded: true` (`ADR-003`).
- [ ] **T-016:** Implementar `SearchAnimeUseCase`, `GetAnimeDetailsUseCase`, `GetTrendingAndSeasonalUseCase` (temporada JST, `isAdult = false`, top 20) y `CatalogSyncJob` (`ADR-004`, `F-TRK-001`, `F-NOT-001`).
- [ ] **T-017:** Tests con **WireMock** (`200`, `429`, `503`, timeout) y **Testcontainers** (`pg_trgm` multi-idioma) validando resiliencia y fallback.

---

## Bloque 4 — Tracker Personal, Rewatch y Métricas Bayesianas (`F-TRK-002..007`)

- [ ] **T-018:** Implementar agregado `AnimeEntry` en dominio puro con todas las invariantes: unicidad `RN-001`, límites `RN-002`, auto-completado `RN-003`, nota 1–10 `RN-004`, emisión abierta sin tope `RN-039..040`, películas/1 ep `RN-042`, corrección `-1`/reversión `RN-027`, rewatch y cancelación `RN-011`, `RN-028`, `RN-035`.
- [ ] **T-019:** Implementar casos de uso del tracker + Optimistic Locking (`version`) con reintento acotado ante `+1` simultáneo y endpoints `/api/v1/me/list/**` + `/api/v1/users/{username}/list` (`PrivacyPolicy` + `RN-024..026`).
- [ ] **T-020:** Implementar `BayesianMetricsCalculator` ($C = 15$, etiquetas `IN_CALIBRATION` / `REPRESENTATIVE_SAMPLE`) y `BayesianMetricsJob` (`RN-012`).
- [ ] **T-021:** Suite de tests unitarios de dominio (100% de transiciones de estado y reglas `RN-001..004`, `RN-011..012`, `RN-026..028`, `RN-035`, `RN-039..042`) + test de concurrencia Optimistic Locking en Testcontainers.

---

## Bloque 5 — Capa Social, Bloqueos, Buzón y Notificaciones (`F-SOC-001..006`, `F-NTF-001..002`)

- [ ] **T-022:** Implementar `ManageUserBlockUseCase` (bloqueo silencioso, disolución de amistad, purga de `PENDING` en ambas direcciones, desbloqueo) y `PrivacyPolicy` devolviendo `404` ante bloqueos (`RN-031`, `F-SOC-006`).
- [ ] **T-023:** Implementar `ManageFriendshipUseCase`: envío con cuotas 25/24h y 20 pendientes (`RN-032`), enfriamiento 24h en rechazo/cancelación (`RN-029`), aceptación bilateral y disolución (`RN-030`, `F-SOC-001`, `F-SOC-004..005`).
- [ ] **T-024:** Implementar `SendRecommendationUseCase` y `ResolveRecommendationUseCase`: amistad `ACCEPTED` (`RN-005`), no auto-recomendación (`RN-006`), estados previos + confirmación `DROPPED` (`RN-007`), unicidad `PENDING` (`RN-008`), sincronización sin duplicar (`RN-009`) y cuotas 15/amigo + 60/24h (`RN-033`, `F-SOC-002..003`).
- [ ] **T-025:** Implementar filtro `Bucket4j` (15 req/min por `userId` → `429` + `Retry-After`) en `POST /friendships` y `POST /recommendations` (`RN-034`, `ADR-007`).
- [ ] **T-026:** Implementar `NotificationUseCase` (In-App `RN-017`, preferencias opt-in `RN-018`) + `AmazonSesEmailAdapter` escuchando eventos `AFTER_COMMIT` en `@Async` sin afectar transacciones (`RN-019`, `F-NTF-001..002`).

---

## Bloque 6 — Descubrimiento por Afinidad y Feed de Secuelas (`F-REC-001`, `F-NOT-001`)

- [ ] **T-027:** Implementar `AffinityScoringEngine` (60% géneros, 25% estudios, 15% calidad global, doble peso a 9–10, exclusión total `RN-010`, umbral 3 obras ≥ 7 / cold start `RN-038` y generador de frases explicativas naturales `RN-037`).
- [ ] **T-028:** Implementar `GetSequelFeedUseCase` detectando secuelas multiformato (`TV`, `MOVIE`, `OVA`, `ONA`, `SPECIAL`) de obras seguidas (`F-NOT-001`, `RN-043`) + generación de `SEQUEL_AIRING_ALERT`.
- [ ] **T-029:** Verificación final de Fase 2: validar conformidad de todos los endpoints contra `specs/openapi.yaml`, correr suite completa (`ArchUnit` + unitarios + Testcontainers + WireMock) y verificar umbrales JaCoCo (`≥ 90%` dominio/aplicación, `≥ 80%` global).
