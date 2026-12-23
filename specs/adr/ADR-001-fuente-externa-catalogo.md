# ADR-001: Elección de la fuente externa de catálogo de anime

- **Estado:** Aceptado
- **Fecha:** 2026-12-23
- **Fase SDD:** Fase 1 — Arquitectura (SDD II)
- **Requisitos trazables:** `F-TRK-001`, `F-TRK-002`, `F-REC-001`, `F-NOT-001`, `RN-039`, `RN-040`, `RN-041`, `RN-042`, `RN-043`

---

## 1. Contexto

Amane requiere un catálogo externo de obras de anime que provea metadatos oficiales para:
- Búsqueda multi-idioma (títulos en romaji, inglés, nativo y sinónimos) con filtrado por los 5 formatos canónicos (`TV`, `MOVIE`, `OVA`, `ONA`, `SPECIAL`) (`F-TRK-001`, `RN-041..043`).
- Estado de emisión (`AIRING`, `FINISHED`, `NOT_YET_AIRED`) y soporte para obras en emisión abierta con `totalEpisodios` indefinido (`RN-039..040`).
- Géneros, estudios de animación y puntuación global para el motor de afinidad (`F-REC-001`, `RN-036..038`).
- Relaciones de franquicia (secuelas, películas y spin-offs) para el feed inteligente de novedades (`F-NOT-001`).
- Compatibilidad futura con importación de listas desde MyAnimeList (Fase 5 / V2.0).

El proyecto se desarrolla inicialmente como **proyecto personal y open-source (licencia MIT)**, contemplando la posibilidad de evolucionar o cambiar de proveedor si el proyecto escala en el futuro.

---

## 2. Decisión

Se adopta **AniList GraphQL API v2** (`https://graphql.anilist.co`) como **fuente externa inicial del catálogo de anime**, encapsulada estrictamente detrás del puerto de salida `AnimeCatalogPort` de la Arquitectura Hexagonal.

### Contrato de consumo y reglas de integración
1. **Desacoplamiento total del dominio:** Ninguna entidad ni caso de uso del core conoce el esquema GraphQL ni los identificadores de AniList. El adaptador `AniListCatalogAdapter` traduce las respuestas al modelo de dominio `Anime`.
2. **Caché por demanda (sin *data hoarding*):** Amane solo consulta y cachea localmente las fichas, búsquedas, tendencias y secuelas necesarias para servir a sus usuarios. Queda prohibido el scraping o clonado masivo del catálogo completo de AniList.
3. **Captura de identificador cruzado (`idMal`):** Cada ficha obtenida desde AniList conserva su `anilistId` y, cuando esté disponible, su `malId` (`idMal`), preparando el terreno para la migración entre proveedores y la futura importación de listas MAL en V2.0.
4. **Mapeo canónico de formatos (`RN-041`):**
   - `TV`, `TV_SHORT` → `TV`
   - `MOVIE` → `MOVIE`
   - `OVA` → `OVA`
   - `ONA` → `ONA`
   - `SPECIAL` → `SPECIAL`
   - Formatos fuera de alcance (`MUSIC`, `MANGA`, `NOVEL`, `ONE_SHOT`) se filtran en el adaptador.
5. **Mapeo canónico de estados de emisión (`RN-039..040`):**
   - `RELEASING` → `AIRING`
   - `FINISHED` → `FINISHED`
   - `NOT_YET_RELEASED` → `NOT_YET_AIRED`
   - Obras `CANCELLED` o `HIATUS` se normalizan según disponibilidad de episodios y estado operativo definido en el adaptador.

---

## 3. Alternativas evaluadas y descartadas

| Alternativa | Motivo de descarte como fuente inicial |
| :--- | :--- |
| **Jikan API v4 (REST no oficial MAL)** | Depende de scraping/mirroring sobre MAL, presenta caché de 24 h (menor frescura para secuelas/estrenos) y mayor exposición a errores `429`/`503` en la instancia pública. Queda como **principal alternativa de respaldo o migración** (self-hostable bajo MIT) si Amane requiere sustituir a AniList en el futuro. |
| **MyAnimeList API Oficial v2** | Documentación deficiente, onboarding con registro obligatorio de aplicación/OAuth incluso para catálogo público y metadatos menos completos en una sola llamada. |
| **Kitsu API (JSON:API)** | Mayor verbosidad/complejidad de parseo (JSON:API) en Java, ecosistema más reducido y menor alineación directa con identificadores MAL/AniList. |

---

## 4. Consecuencias y riesgos aceptados

### Positivas
- Una única consulta GraphQL obtiene ficha completa, títulos multi-idioma, géneros, estudios, relaciones de secuelas, próximo episodio en emisión e `idMal`.
- Sin API Key ni OAuth para consultas públicas de catálogo; arranque ágil para V1.0.
- Alta frescura de datos para obras en emisión y anuncios de secuelas.

### Riesgos aceptados y mitigación
1. **Términos de Uso de AniList (cláusula de servicios competidores y tope comercial de \$150 USD/mes):**
   - *Contexto:* Compatible con el alcance actual de proyecto personal open-source.
   - *Mitigación:* Si Amane evoluciona a plataforma pública masiva o comercial, la Arquitectura Hexagonal (`AnimeCatalogPort`) y el uso de IDs internos propios (ver Decisión #2) permiten reemplazar o complementar `AniListCatalogAdapter` por un adaptador Jikan self-hosted o un catálogo propio sin modificar el dominio ni los contratos de API.
2. **Rate limit estricto por IP (90 req/min nominales, potencialmente menor bajo carga):**
   - *Mitigación:* Se abordará explícitamente en la Decisión #3 (caché local por demanda, throttling de salida, circuit breaker y degradación controlada).
