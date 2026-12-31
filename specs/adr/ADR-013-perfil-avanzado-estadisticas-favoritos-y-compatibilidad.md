# ADR-013: Perfil avanzado de usuario, estadísticas analíticas on-read, vitrina de favoritos y compatibilidad social (Fase 6 — V2.1)

- **Estado:** Aceptado
- **Fecha:** 2026-12-30
- **Fase SDD:** Fase 6 — Experiencia V2.1 (Perfil Avanzado, Estadísticas y Episodios)
- **Relacionado con:** [ADR-005](./ADR-005-modelo-datos-postgresql-3nf.md), [ADR-007](./ADR-007-seguridad-oidc-autorizacion-y-rate-limiting.md), [ADR-008](./ADR-008-versionado-api-y-estrategia-testing.md)
- **Requisitos trazables:** `F-PRF-001..003`, `F-AUTH-006`, `RN-005`, `RN-020`, `RN-022..025`, `RN-029..032`, `RN-041`, `RN-046..047`

---

## 1. Contexto

El perfil de usuario de V1.0 (`/profile` y `/users/:username`, respaldado por `GET /api/v1/users/{username}`) solo exponía 6 contadores planos (`totalEntries`, `watchingCount`, `completedCount`, `planningCount`, `totalEpisodesWatched`, `totalRewatches`, `meanScore`). Para brindar una experiencia de seguimiento personal profunda y socialmente útil —manteniendo la filosofía minimalista de Amane sin muros ni ruido social abierto— se requiere:
1. **Estadísticas analíticas completas:** tiempo total invertido (días/horas), distribución de los 5 estados con tasa de finalización, histograma de notas `1..10`, Top Géneros, Top Estudios y desglose por Formato (`RN-041`) y Década de estreno.
2. **Identidad curada (Vitrina de Favoritos):** permitir destacar y ordenar hasta 5 animes favoritos con portada en la cabecera del perfil.
3. **Contexto social al visitar otro perfil:** mostrar el estado/acción de amistad directa, el porcentaje de **compatibilidad de gustos** con el visitante y la actividad reciente del tracker, respetando estrictamente `RN-024..025` y los bloqueos silenciosos `404` (`RN-031`).

---

## 2. Decisión

### 2.1 Vitrina de Favoritos en 3FN estricta (Migración Flyway `V004`)
- Se incorpora en `V004` la tabla normalizada `user_favorite_animes`:
  - `user_id UUID NOT NULL FK -> users(id) ON DELETE CASCADE`
  - `anime_id UUID NOT NULL FK -> animes(id) ON DELETE CASCADE`
  - `display_order SMALLINT NOT NULL CHECK (display_order BETWEEN 1 AND 5)`
  - `added_at TIMESTAMPTZ NOT NULL`
  - `PRIMARY KEY (user_id, display_order)` y `UNIQUE (user_id, anime_id)`.
- La actualización se realiza de forma atómica e idempotente mediante **`PUT /api/v1/me/favorites`** recibiendo `{ "animeIds": [...] }` (de `0` a `5` UUIDs sin duplicados), reasignando `display_order = 1..N` en una sola transacción (`RN-046`).

### 2.2 Estadísticas Analíticas *On-Read* en el Dominio (`ProfileAnalyticsCalculator`)
- Dado que la lista personal de un usuario tiene una cardinalidad acotada ($N \sim 50 - 2.500$ entradas), las estadísticas analíticas se calculan **en tiempo de lectura (*on-read*)** dentro de la política pura de dominio `ProfileAnalyticsCalculator` sobre las entradas e información de catálogo en PostgreSQL L2, garantizando **consistencia inmediata** tras cualquier `+1`, edición de nota o importación MAL sin tablas snapshot propensas a desincronización:
  - **Tiempo visto (`totalMinutesWatched`, `RN-047`):** suma por entrada de `(episodesWatched + rewatchCount * COALESCE(totalEpisodes, 0)) * referenceDuration`, donde `referenceDuration` usa `anime.durationMinutes` si es `> 0`, o el respaldo canónico (`90` min para `MOVIE`; `24` min para `TV`, `OVA`, `ONA`, `SPECIAL`).
  - **Estados y tasa de finalización:** conteo exacto de los 5 `WatchStatus` (`watchingCount`, `completedCount`, `planningCount`, `onHoldCount`, `droppedCount`) y `completionRatePercent` sobre obras iniciadas (`completed / (watching + completed + onHold + dropped)`).
  - **Histograma de puntuaciones (`scoreDistribution`):** 10 cubetas ordenadas (`score: 1..10`, `count`) + `scoredEntriesCount`.
  - **Top Géneros (`topGenres`, máx. 8) y Top Estudios (`topStudios`, máx. 5):** ordenados por cantidad de obras consumidas/registradas (excluyendo `PLANNING` cuando el usuario ya tiene obras iniciadas; si solo tiene `PLANNING`, sobre el total) y desempate por minutos vistos y nota media personal.
  - **Formatos (`formatBreakdown`) y Décadas (`releaseYearBreakdown`):** distribución por los 5 formatos de `RN-041` y por década de `seasonYear` (ej. `"2020s"`, `"2010s"`, `"2000s"`, `"1990s"`, `"Classic"` para `< 1990`).

### 2.3 Contexto Social, Compatibilidad de Gustos y Privacidad (`AffinityCompatibilityCalculator`)
- Al consultar `GET /api/v1/users/{username}`:
  1. Si el usuario objetivo no existe, no está `ACTIVE` (`RN-020`) o existe `UserBlock` en cualquier dirección (`RN-031`), retorna `404 Not Found` silencioso.
  2. Se evalúa `canViewContent` según `RN-024` (`PUBLIC`, `FRIENDS_ONLY` con amistad `ACCEPTED`, o el propio dueño `SELF`):
     - Si `canViewContent == false`: `stats` retorna todos sus contadores y listas en cero/vacío, `favorites = []`, `recentActivity = []` y `socialContext.compatibilityPercent = null`, sin filtrar ningún dato privado.
     - Si `canViewContent == true`: se incluyen `stats` completas, `favorites` (`0..5` `AnimeSummary`), `recentActivity` (las 5 `AnimeEntry` con `updated_at` más reciente, sin exponer jamás `notes` privadas en el resumen de actividad para proteger `RN-025`) y, cuando el visitante no es `SELF`, el cálculo de compatibilidad (`RN-047`).
  3. **Algoritmo determinístico de Compatibilidad (`AffinityCompatibilityCalculator`, `0..100%`):**
     - `sharedAnimesCount`: cantidad de obras presentes en ambas listas (excluyendo entradas únicamente en `PLANNING` de ambos lados cuando existen obras vistas, o sobre listas completas en caso contrario).
     - `scoreSimilarity` ($S_{\text{score}} \in [0, 1]$): para obras calificadas por ambos usuarios, $1 - \frac{1}{k}\sum \frac{|s_A - s_B|}{9}$.
     - `tasteOverlap` ($S_{\text{taste}} \in [0, 1]$): combinación entre similitud de coseno de sus vectores de géneros ponderados por nota/presencia (70%) e intersección Jaccard de animes compartidos (30%).
     - Si comparten $\ge 2$ obras calificadas: $\text{compatibility} = \text{round}((0.70 \cdot S_{\text{score}} + 0.30 \cdot S_{\text{taste}}) \times 100)$; si comparten $< 2$ obras calificadas pero ambos poseen listas no vacías con al menos 1 anime o género en común: $\text{compatibility} = \text{round}(S_{\text{taste}} \times 100)$; si alguna lista está vacía: `null`.
  4. **Estado de amistad contextual (`socialContext`):** expone `relationship` (`SELF | NONE | FRIENDS | PENDING_OUTGOING | PENDING_INCOMING`) y `friendshipId` (cuando es `FRIENDS`, `PENDING_OUTGOING` o `PENDING_INCOMING`) para permitir enviar o aceptar solicitud directamente desde `ProfilePage` reutilizando los endpoints existentes de `/api/v1/friendships`.

### 2.4 Evolución aditiva y GDPR (`ADR-008`, `RN-022..023`)
- Todos los campos nuevos en `UserTrackerStats`, `PublicUserProfile` y `UserDataExport` son **100% aditivos** sobre `/api/v1` (`openapi.yaml v1.4.0`), sin romper el Bot de Discord ni clientes previos.
- `GET /api/v1/me/export` incluye `favorites` ordenados; `GdprPurgeJob` y `ON DELETE CASCADE` eliminan `user_favorite_animes` al purgar cuentas vencidas.

---

## 3. Alternativas evaluadas y descartadas

| Alternativa | Motivo de descarte |
| :--- | :--- |
| **Tabla desnormalizada `user_stats_snapshot` actualizada por eventos** | Complejidad innecesaria de invalidación ante `+1`, rewatches, borrados e importaciones MAL masivas para cardinalidades de lista individual que PostgreSQL + Java procesan en milisegundos. |
| **Mostrar favoritos o actividad aunque `listVisibility = PRIVATE`** | Violaría la expectativa de confidencialidad de `RN-024`, revelando indirectamente qué animes consume un usuario con lista privada. |

---

## 4. Consecuencias

- **Positivas:** perfil visualmente expresivo (vitrina de favoritos, barras e histogramas claros, horas/días vistos, géneros/estudios dominantes y % de compatibilidad entre amigos) con cero deuda de sincronización de caché y respeto absoluto por `RN-024..025` y `RN-031`.
- **Trade-offs asumidos:** `GET /api/v1/users/{username}` hidrata los metadatos de catálogo de las entradas del usuario consultado en una consulta por lote (`findAllByIds`) para evitar problemas `N+1`.
