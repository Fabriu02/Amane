# ADR-011: Importación y exportación compatible con MyAnimeList (XML/JSON), resolución en lote y sincronización comunitaria (Fase 5 — V2.0)

- **Estado:** Aceptado
- **Fecha:** 2026-12-30
- **Fase SDD:** Fase 5 — Ecosistema V2.0
- **Relacionado con:** [ADR-001](./ADR-001-fuente-externa-catalogo.md), [ADR-002](./ADR-002-mapeo-ids-y-migracion-catalogo.md), [ADR-003](./ADR-003-cache-sincronizacion-y-resiliencia.md), [ADR-005](./ADR-005-modelo-datos-postgresql-3nf.md), [ADR-009](./ADR-009-top-amane-deteccion-secuelas-e-i18n.md)
- **Requisitos trazables:** `F-IMP-001..002`, `F-AUTH-006`, `RN-001..004`, `RN-011..012`, `RN-023`, `RN-035`, `RN-039..042`

---

## 1. Contexto

Para facilitar la adopción de Amane sin fricción ni encierro de plataforma (*vendor lock-in*), los usuarios que provienen de **MyAnimeList (MAL)** o **AniList** necesitan migrar listas históricas de cientos de animes hacia Amane y poder exportar su lista de Amane de vuelta en formatos estándar compatibles (`XML` de MAL y `JSON`).

Esta capacidad enfrenta tres desafíos técnicos concretos:
1. **Presupuesto estricto hacia AniList (`ADR-003`):** `AniListCatalogAdapter` limita el tráfico saliente a **25 req/min**. Una lista de 400 obras resuelta individualmente agotaría la cuota y tardaría más de 15 minutos.
2. **Diferencias de invariantes entre MAL y Amane:** MAL utiliza `my_score = 0` para obras sin calificar (mientras `RN-004` exige `1..10` o `null`), permite marcar `Completed` en series aún en emisión o sin episodios confirmados (prohibido por `RN-040`), y puede contener obras antiguas sin ficha equivalente en AniList (`ADR-002`).
3. **Unicidad y colisiones (`RN-001`):** Si el usuario ya tenía entradas registradas en Amane antes de importar, el sistema debe ofrecer un comportamiento determinístico y predecible sin duplicar registros.

---

## 2. Decisión

### 2.1 Endpoint de importación segura (`POST /api/v1/me/list/import/mal`)
- **Formatos admitidos en una sola operación `multipart/form-data`:**
  1. **XML estándar `<myanimelist>` (`.xml`):** estructura oficial de exportación de MyAnimeList.
  2. **XML comprimido con GZIP (`.xml.gz`):** archivo tal como lo descarga MyAnimeList por defecto, descomprimido en streaming en el backend sin exigir pasos manuales al usuario.
  3. **JSON portable de lista (`.json`):** formato estructurado exportado por Amane (`mal-json` o sección `list` de `F-AUTH-006`).
- **Hardening y límites defensivos:**
  - Parser XML con **protección XXE estricta** (`disallow-doctype-decl = true`, `external-general-entities = false`, `external-parameter-entities = false`).
  - Límite de carga: **5 MB** de archivo recibido, tope de **15 MB** al descomprimir streams GZIP (prevención de *gzip bombs*) y máximo **2.500 entradas** por importación (`422 IMPORT_LIMIT_EXCEEDED`).

### 2.2 Resolución de catálogo L2-First + Batch GraphQL (`idMal_in`) + Fallback `UNLINKED`
Para resolver los `mal_id` (`<series_animedb_id>`) sin saturar AniList:
1. **Paso 1 — Caché persistente L2 (`PostgreSQL`):** consulta masiva en una sola query SQL sobre `anime_external_ids` (`WHERE provider = 'MAL' AND external_id IN (...)`). Todas las obras ya conocidas en Amane se resuelven con costo externo **cero**.
2. **Paso 2 — Resolución externa en lotes de 50 (`AnimeCatalogPort.fetchByMalIds`):**
   - Los `mal_id` no presentes en L2 se agrupan en lotes de hasta **50 IDs por request GraphQL** empleando `Page(page: 1, perPage: 50) { media(idMal_in: $malIds, type: ANIME, isAdult: false) { ... } }`.
   - Así, una lista de 500 animes completamente nuevos requiere a lo sumo **10 requests** (~2–3 segundos), manteniéndose holgadamente dentro del presupuesto de **25 req/min** (`ADR-003`).
   - Cada obra recuperada se persiste en PostgreSQL L2 con su `UUIDv7` y mapeo dual `(ANILIST, id)` + `(MAL, idMal)` (`ADR-002`).
3. **Paso 3 — Fallback resiliente `UNLINKED` (`ADR-002 §2.4`):**
   - Si una obra del archivo no existe en AniList, o si la cuota externa entra en zona de reserva (`shouldPauseBackgroundSync() == true`, `remaining <= 5`) o el Circuit Breaker de AniList está `OPEN`, el importador **no descarta la entrada del usuario**: crea una ficha local en `animes` con `catalog_status = 'UNLINKED'`, tomando título (`<series_title>`), formato mapeado (`<series_type>` → `TV|MOVIE|OVA|ONA|SPECIAL`, por defecto `TV`) y episodios (`<series_episodes>` > 0 o `null`), vinculándola a `('MAL', mal_id)` en `anime_external_ids`.

### 2.3 Mapeo determinístico e invariantes de dominio (`RN-001..004`, `RN-039..042`)
- **Mapeo de estados MAL ↔ `WatchStatus`:**
  - `Watching` / código `1` → `WATCHING`
  - `Completed` / código `2` → `COMPLETED` *(sujeto a validación `RN-040`)*
  - `On-Hold` / código `3` → `ON_HOLD`
  - `Dropped` / código `4` → `DROPPED`
  - `Plan to Watch` / código `6` → `PLANNING`
- **Adaptación automática a reglas de negocio (registrada en `MalImportReport`):**
  - **`RN-040` (Obras en emisión o sin episodios confirmados):** si la entrada viene como `Completed` pero en el catálogo la obra tiene `airingStatus != FINISHED` o `totalEpisodes == null`, el estado se ajusta automáticamente a `WATCHING` preservando sus episodios vistos, y se suma al contador `adjustedByDomainRules` con detalle legible.
  - **`RN-002`, `RN-003`, `RN-039`, `RN-042` (Episodios vistos):** valores negativos se normalizan a `0`; si `totalEpisodes != null` y `episodesWatched > totalEpisodes`, se acota a `totalEpisodes`; si el estado resultante es `COMPLETED`, `episodesWatched` se alinea a `totalEpisodes` (o `1` en `MOVIE` finalizada).
  - **`RN-004` (Calificación):** `my_score = 0` (o nulo) se importa como `score = null` (*sin calificar*); valores `1..10` se conservan íntegros; valores fuera de rango reportan error en la fila sin abortar el resto del archivo.
  - **Rewatches y notas:** `<my_times_watched>` se mapea a `rewatchCount` (`>= 0`, `0` si la obra no está finalizada) y `<my_comments>` a `notes` (recortado a 500 caracteres).
- **Política de colisión (`onConflict`, `RN-001`):**
  - `SKIP` *(valor por defecto)*: si el usuario ya posee una `AnimeEntry` para ese `anime_id`, la entrada existente se conserva intacta y se contabiliza en `skippedExisting`.
  - `OVERWRITE`: actualiza la `AnimeEntry` existente con los datos importados respetando Optimistic Locking (`version`).

### 2.4 Exportación interoperable (`GET /api/v1/me/list/export`) y sincronización comunitaria
- **Exportación dedicada de lista (`F-IMP-002`):**
  - `GET /api/v1/me/list/export?format=mal-xml`: genera un archivo XML UTF-8 válido `<myanimelist>` con cabecera `Content-Disposition: attachment; filename="amane-animelist.xml"`, traduciendo `WatchStatus` a las etiquetas oficiales de MAL, `score == null` a `0`, `malId` desde `anime_external_ids` (o `0` si aún no posee vínculo MAL) y notas protegidas en secciones `<![CDATA[...]]>`.
  - `GET /api/v1/me/list/export?format=mal-json`: descarga la representación JSON portable de la lista (`amane-animelist.json`), compatible con reimportación directa en Amane.
  - El endpoint `GET /api/v1/me/export` (`F-AUTH-006`, `RN-023`) se mantiene intacto para la exportación integral de portabilidad GDPR (perfil + preferencias + lista completa).
- **Sincronización comunitaria inmediata:** cuando una importación persiste cambios (`imported + updated > 0`), las entradas quedan disponibles de inmediato para el Motor de Afinidad (`F-REC-001`) y el Feed de Secuelas (`F-NOT-001`), y disparan una actualización asíncrona de `BayesianMetricsJob` para refrescar `rewatch_index` ($C = 15$) y `amane_score` ($C = 10$, `ADR-009`).

---

## 3. Alternativas evaluadas y descartadas

| Alternativa | Motivo de descarte |
| :--- | :--- |
| **Cola asíncrona `import_jobs` con resolución 1-a-1 contra AniList** | A 25 req/min una lista de 300 obras tardaría >12 minutos y añadiría complejidad de tablas de estado y polling en UI innecesaria frente al batch `idMal_in` (50 IDs/query). |
| **Descartar entradas cuyo `mal_id` no responda en AniList** | Provoca pérdida silenciosa del historial del usuario al migrar y desaprovecha el estado `UNLINKED` diseñado en `ADR-002`. |

---

## 4. Consecuencias

- **Positivas:** migración bidireccional completa en segundos sin agotar el límite de 25 req/min de AniList; cero pérdida de entradas gracias al fallback `UNLINKED`; reporte transparente al usuario (`MalImportReport`) explicando cualquier ajuste por reglas del dominio.
- **Trade-offs asumidos:** las fichas creadas en modo fallback `UNLINKED` carecen inicialmente de portada o relaciones de secuela hasta una futura vinculación en catálogo, lo cual se informa explícitamente en `unlinkedStubsCreated` dentro del reporte de importación.
