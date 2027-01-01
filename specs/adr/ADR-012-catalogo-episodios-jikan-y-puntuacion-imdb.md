# ADR-012: Catálogo híbrido de episodios (Jikan v4 + fallback AniList) y puntuación comunitaria por episodio estilo IMDb (Fase 6 — V2.1)

- **Estado:** Aceptado
- **Fecha:** 2026-12-30
- **Fase SDD:** Fase 6 — Experiencia V2.1 (Perfil Avanzado, Estadísticas y Episodios)
- **Relacionado con:** [ADR-001](./ADR-001-fuente-externa-catalogo.md), [ADR-002](./ADR-002-mapeo-ids-y-migracion-catalogo.md), [ADR-003](./ADR-003-cache-sincronizacion-y-resiliencia.md), [ADR-005](./ADR-005-modelo-datos-postgresql-3nf.md), [ADR-008](./ADR-008-versionado-api-y-estrategia-testing.md), [ADR-009](./ADR-009-top-amane-deteccion-secuelas-e-i18n.md)
- **Requisitos trazables:** `F-TRK-008..009`, `F-AUTH-006`, `RN-004`, `RN-022..023`, `RN-039..041`, `RN-044..045`

---

## 1. Contexto

Los usuarios de Amane necesitan consultar el desglose de episodios de cada anime y ver/asignar la **puntuación individual de cada capítulo** (con un mapa de calor cromático y listado detallado al estilo **IMDb / SeriesGraph**).

Al evaluar la fuente externa actual (`AniList GraphQL API v2`, `ADR-001`), surgen dos limitaciones técnicas concretas:
1. **Metadatos de episodios incompletos en AniList:** el campo `streamingEpisodes` depende de enlaces de plataformas de streaming licenciadas (suele carecer de numeración estructurada, faltar en series clásicas o duplicarse por doblajes), mientras que `airingSchedule` solo provee número y timestamp de emisión sin títulos ni indicadores de relleno (*filler*) o recopilatorio (*recap*).
2. **Ausencia de calificaciones por episodio en AniList y baja de `api.jikan.moe` público:** AniList no expone puntuaciones por capítulo, y la instancia pública oficial `api.jikan.moe` fue discontinuada en octubre de 2026. En cambio, el contrato **Jikan REST API v4** (`GET /anime/{malId}/episodes`) —provisto públicamente sin credenciales por **Tenrai API v1** (`https://api.tenrai.org/v1`, 100% compatible con el esquema JSON de Jikan v4) o de forma autoalojada mediante el contenedor oficial `jikanme/jikan-rest` (`--profile jikan-local`), y direccionable directamente mediante el vínculo `('MAL', malId)` que Amane ya captura en `anime_external_ids` (`ADR-001`, `ADR-002`)— entrega numeración canónica `1..N`, títulos oficiales (inglés/romaji), fecha `aired`, banderas `filler` y `recap`, y un `score` externo de referencia basado en encuestas de episodios.

---

## 2. Decisión

### 2.1 Puerto hexagonal `AnimeEpisodeCatalogPort` y estrategia híbrida L2-On-Demand
- Se define el puerto de salida `AnimeEpisodeCatalogPort` en `com.amane.domain.port.out`, preservando a `com.amane.domain` 100% libre de detalles HTTP, Jikan o AniList (`ArchUnit`).
- **Hidratación perezosa por demanda (*Lazy L2 Read-Through*, sin *data hoarding*):** los episodios de un anime solo se consultan al proveedor externo cuando un usuario solicita `GET /api/v1/animes/{animeId}/episodes` (o califica un episodio) y la caché persistente en PostgreSQL (`animes.episodes_synced_at`) está ausente o vencida según el estado de la obra (`ADR-003`):
  - `FINISHED`: TTL **7 días**.
  - `AIRING`: TTL **12 horas**.
  - `NOT_YET_AIRED`: TTL **24 horas** (0 episodios calificables).
- **Flujo híbrido de resolución en `JikanEpisodeCatalogAdapter`:**
  1. **Fuente primaria de episodios (compatible Jikan REST v4 por `malId`, híbrida Tenrai v1 / `jikan-local`):** si el anime posee `('MAL', malId)` en `anime_external_ids`, `EpisodeService` coordina la hidratación bajo un lock *single-flight* por `animeId` (evitando llamadas duplicadas concurrentes) y consulta `GET {AMANE_JIKAN_BASE_URL}/anime/{malId}/episodes?page={p}` —apuntando por defecto a **`https://api.tenrai.org/v1`** y conmutando sin cambios de código a **`http://localhost:8085/v4`** (`http://jikan-rest:8080/v4` en red Docker) al activar el perfil opcional `--profile jikan-local` (`jikanme/jikan-rest` + `redis`)— mediante `HttpClient` con `User-Agent` explícito, protegido por **`Bucket4j`** (máximo **2 req/s y 45 req/min** con pacing bloqueante acotado de hasta `2.5s` por página para series multipágina) y **`Resilience4j`** (read-timeout `8s` para absorber caché fría upstream, máx. 1 retry con backoff `600ms` en red/`5xx`, sin retry en `429`, Circuit Breaker 50% en ventana de 10 llamadas y `OPEN` 60s), con tope defensivo de 15 páginas (1.500 episodios).
  2. **Normalización del score externo de referencia:** el campo `score` de Jikan (escala `1.0..5.0`) se normaliza linealmente a escala `1.00..10.00` (`external_score = ROUND(score * 2, 2)`), quedando en `null` cuando no registra votos válidos.
  3. **Fallback determinístico sin huecos ni pérdida de metadatos (Catálogo local / AniList):**
     - Si el anime carece de `malId`, si Jikan falla/abre circuito (preservando páginas parciales ya descargadas), o si una obra `FINISHED` / `MOVIE` tiene `total_episodes` mayor a los episodios devueltos por Jikan, el sistema completa determinísticamente las filas faltantes `1..N` (para `FINISHED` con `total_episodes` conocido; para `MOVIE` finalizada `1..1`; para `AIRING` sin datos de Jikan mantiene los episodios ya sincronizados o derivados sin bloquear la ficha) mediante un `upsert` con `COALESCE` que nunca sobrescribe con `NULL` metadatos cacheados previamente.
     - Si Jikan falla en red sin caché previa sincronizada, la respuesta incluye `catalogDegraded: true` sirviendo los episodios locales disponibles.

### 2.2 Modelo relacional en 3FN estricta (Migración Flyway `V004`)
1. **Columna de control en `animes`:**
   - `episodes_synced_at TIMESTAMPTZ NULL` para registrar la última sincronización exitosa de episodios (incluyendo obras válidas con 0 episodios emitidos aún).
2. **Tabla `anime_episodes` (metadatos canónicos por capítulo en 3FN):**
   - `id UUID PK` (`UUIDv7`), `anime_id UUID NOT NULL FK -> animes(id) ON DELETE CASCADE`, `episode_number INT NOT NULL CHECK (episode_number > 0)`, `title VARCHAR(300)` (nullable; la UI localiza `"Episodio N"` / `"Episode N"` cuando el proveedor no informa título propio), `romanji_title VARCHAR(300)`, `aired_date DATE`, `is_filler BOOLEAN NOT NULL DEFAULT FALSE`, `is_recap BOOLEAN NOT NULL DEFAULT FALSE`, `external_score NUMERIC(4,2) CHECK (external_score BETWEEN 1.00 AND 10.00)`, `synced_at TIMESTAMPTZ NOT NULL`.
   - *Constraints e índices:* `UNIQUE (anime_id, episode_number)` e índice `(anime_id, episode_number ASC)`.
3. **Tabla `anime_episode_ratings` (calificaciones individuales 1–10 en 3FN):**
   - `id UUID PK` (`UUIDv7`), `user_id UUID NOT NULL FK -> users(id) ON DELETE CASCADE`, `anime_id UUID NOT NULL`, `episode_number INT NOT NULL CHECK (episode_number > 0)`, `score SMALLINT NOT NULL CHECK (score BETWEEN 1 AND 10)`, `created_at TIMESTAMPTZ NOT NULL`, `updated_at TIMESTAMPTZ NOT NULL`.
   - *Constraints e índices:* `UNIQUE (user_id, anime_id, episode_number)`, `FOREIGN KEY (anime_id, episode_number) REFERENCES anime_episodes(anime_id, episode_number) ON DELETE CASCADE`, índice `(anime_id, episode_number)` para agregación instantánea e índice `(user_id, updated_at DESC)` para portabilidad GDPR.

### 2.3 Reglas de validación y Ponderación Bayesiana en tiempo real ($C = 5$)
- **Validación de emisión (`RN-044`):** solo usuarios `ACTIVE` pueden crear, editar o borrar su nota (`1..10`) en un episodio. Se rechaza con `422 Unprocessable Entity` (`EPISODE_NOT_YET_AIRED` o `EPISODE_OUT_OF_RANGE`) cualquier intento de puntuar:
  - Obras en estado `NOT_YET_AIRED`.
  - Episodios cuya `aired_date` oficial sea posterior a la fecha actual UTC (`clockPort.todayUtc()`).
  - Episodios con `episode_number > total_episodes` cuando `total_episodes` está definido, o episodios inexistentes aún no emitidos en obras `AIRING`.
- **Cálculo comunitario instantáneo (`BayesianEpisodeScoreCalculator`, `RN-045`):**
  - Dado que un anime individual posee una cardinalidad acotada de capítulos, las métricas `(COUNT(*), AVG(score))` agrupadas por `episode_number` para un `anime_id` se obtienen en una única consulta indexada en tiempo real:
    $$\text{communityScore} = \frac{v \cdot R_{\text{ep}} + C \cdot M_{\text{prior}}}{v + C}, \quad C = 5$$
  - El prior $M_{\text{prior}}$ utiliza el `amane_score` de la serie si `amane_score_count >= 10`, en su defecto `global_score` (escala `1..10`), o `7.00` como prior neutro.
  - Si $v = 0$, `communityScore = null`; si $0 < v < 5$, `confidenceLabel = IN_CALIBRATION`; si $v \ge 5$, `confidenceLabel = REPRESENTATIVE_SAMPLE`.

### 2.4 Contrato API aditivo (`OpenAPI v1.4.0`) y cumplimiento GDPR
- `GET /api/v1/animes/{animeId}/episodes?page=0&size=25` (público `GUEST` + `ACTIVE`; si envía JWT `ACTIVE`, hidrata `userScore` del usuario autenticado):
  - Retorna `summary` (totales, episodio mejor/peor valorado, `catalogDegraded`), `heatmap` (celdas compactas de todos los episodios para renderizar el **mapa de calor tipo SeriesGraph/IMDb** completo en una sola llamada) y `page` (listado detallado paginado).
- `PUT /api/v1/animes/{animeId}/episodes/{episodeNumber}/rating` (`{ "score": 1..10 }`) y `DELETE /api/v1/animes/{animeId}/episodes/{episodeNumber}/rating`: actualizan o eliminan el voto del usuario `ACTIVE` y devuelven el episodio recalculado al instante.
- **GDPR (`RN-022`, `RN-023`):** `GET /api/v1/me/export` incluye `episodeRatings` y `GdprPurgeJob` / `ON DELETE CASCADE` elimina todos los votos individuales al purgar una cuenta.

---

## 3. Alternativas evaluadas y descartadas

| Alternativa | Motivo de descarte |
| :--- | :--- |
| **Usar únicamente `streamingEpisodes` de AniList GraphQL** | Carece de numeración confiable, omite banderas `filler`/`recap`, falta en numerosas obras no licenciadas en Crunchyroll y no aporta score externo de referencia por capítulo. |
| **Recalcular scores de episodios solo cada 6h en `BayesianMetricsJob`** | Generaría una mala experiencia UX al puntuar un episodio y no ver reflejado el voto en el mapa de calor; la agregación `GROUP BY episode_number` para un solo `anime_id` toma < 2 ms en PostgreSQL. |

---

## 4. Consecuencias

- **Positivas:** experiencia visual estilo IMDb / SeriesGraph rica (títulos oficiales, indicadores `Filler`/`Recap`, referencia externa y score comunitario bayesiano propio en tiempo real) sin comprometer el límite de 25 req/min de AniList ni el aislamiento hexagonal del dominio.
- **Trade-offs asumidos:** incorpora un adaptador HTTP de salida hacia Jikan v4 con su propio `Bucket4j` y `CircuitBreaker` independientes, cubierto en tests de integración con `WireMock`.
